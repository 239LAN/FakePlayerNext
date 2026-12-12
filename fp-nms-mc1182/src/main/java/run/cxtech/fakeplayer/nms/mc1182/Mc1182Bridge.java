/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.nms.mc1182;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Locatable;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.SpawnRequest;
import run.cxtech.fakeplayer.bot.WorldKey;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoPacket;

/**
 * 1.18.2 的假人实现。
 *
 * <p>这一代与本项目主线(26.x)的差别, 全部集中在创建与挥手两处:
 *
 * <ul>
 *   <li>{@code ServerPlayer} 构造函数只有三参, 还没有 ClientInformation;
 *   <li>{@code PlayerList#placeNewPlayer} 只有两参, 还没有 CommonListenerCookie;
 *   <li>挥手是 {@code swing(InteractionHand)}, 26.x 换成了 {@code swingAndResetAttackStrength(...)};
 *   <li>注册表 id 类型是 {@code ResourceLocation}, 26.x 改名成 {@code Identifier} 且 {@code location()} 变 {@code identifier()};
 *   <li>容器取手持物是 {@code getSelected()}, 26.x 是 {@code getSelectedItem()}。
 * </ul>
 *
 * <p>其余交互(破坏方块、攻击、交互、丢弃、传送)在这一代签名已经与主线一致, 因此逻辑照搬, 不做多余分支。
 */
public final class Mc1182Bridge implements BotBridge {

  private final MinecraftServer server;
  private final Scheduler scheduler;
  private final Logger log;
  private final Map<UUID, ServerPlayer> online = new ConcurrentHashMap<>();
  /** 还在等 playerJoinReady 的假人: id -> 已等的 tick 数, 只用于超时提示。 */
  private final Map<UUID, Integer> pendingJoinTicks = new ConcurrentHashMap<>();

  public Mc1182Bridge(Scheduler scheduler, Logger log) {
    this.server = MinecraftServer.getServer();
    this.scheduler = scheduler;
    this.log = log;
  }

  public ServerPlayer playerOf(UUID id) {
    return online.get(id);
  }

  @Override
  public boolean exists(String name) {
    return server != null && server.getPlayerList().getPlayerByName(name) != null;
  }

  @Override
  public boolean spawn(Bot bot) {
    ServerLevel level = level(bot.world());
    if (level == null) {
      log.warning("创建假人 " + bot.name() + " 失败: 找不到世界 " + bot.world());
      return false;
    }
    return create(bot, level, bot.x(), bot.y(), bot.z(), bot.yaw(), bot.pitch());
  }

  private boolean create(
      Bot bot, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
    ServerPlayer player = null;
    try {
      GameProfile profile = new GameProfile(bot.id(), bot.name());
      player = new ServerPlayer(server, level, profile);
      // Paper 系的这个标记决定它被当成「真人」还是「假人」对待(统计、事件分支); 1.18.2 就已经有了
      player.isRealPlayer = false;
      player.setPos(x, y, z);
      player.setYRot(yaw);
      player.setXRot(pitch);
      player.setOldPosAndRot();

      Mc1182Connection connection = new Mc1182Connection();
      server.getPlayerList().placeNewPlayer(connection, player);
      // placeNewPlayer 开头会把 isRealPlayer 置回 true, 这里按我们的口径压回 false,
      // 免得假人被统计 / 反作弊当成真人。
      player.isRealPlayer = false;
      // 这一代的入列是两段式的: placeNewPlayer 先登记登入票据、异步加载出生区块, 拿到区块之后才把
      // 「真正入列」的 Runnable 挂到 connection.playerJoinReady 上, 由 listener.tick() 消费。
      // 假人没有真实网卡, 我们也不会去 tick 它的连接(那会连心跳超时一起跑), 所以要在这里替它消费,
      // 详见 pumpPendingJoin。
      online.put(bot.id(), player);
      pendingJoinTicks.put(bot.id(), 0);
      return true;
    } catch (RuntimeException e) {
      log.log(Level.WARNING, "创建假人 " + bot.name() + " 时异常", e);
      // placeNewPlayer 可能已经把假人塞进玩家列表, 失败时必须回收, 否则留下一个半死不活的幽灵玩家
      if (player != null) {
        try {
          if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
            server.getPlayerList().remove(player);
          }
        } catch (RuntimeException ignored) {
          log.warning("回收失败残留的假人实体: " + bot.name());
        }
      }
      return false;
    }
  }


  /**
   * 替假人消费一次「延迟入列」回调。
   *
   * <p>1.18.2 的 placeNewPlayer 不直接把人塞进玩家列表: 它先给出生区块挂 LOGIN 票据、异步加载,
   * 拿到区块后才把「真正入列」的 Runnable 写进 {@code connection.playerJoinReady}, 等
   * {@code PlayerConnection#tick()} 取走执行。而 listener 的 tick 又是由 NetworkManager 的 tick 驱动的,
   * 假人没有真实网卡, 那条链路根本不会跑, 于是假人一直留在 pendingPlayers:
   * 建得出来、插件自己认得, 但 Bukkit 查不到、选择器选不到。
   *
   * <p>这里每个 tick 看一眼那个字段: 一旦非空就取走并在主线程执行, 等价于补上那次 tick。
   * 只执行一次, 且不碰 listener 的其余逻辑(心跳、超时), 所以假人不会被判超时踢掉。
   */
  private void pumpPendingJoin(Bot bot, ServerPlayer player) {
    ServerGamePacketListenerImpl connection = player.connection;
    if (connection == null) {
      return;
    }
    Runnable ready = connection.playerJoinReady;
    if (ready == null) {
      Integer waited = pendingJoinTicks.merge(bot.id(), 1, Integer::sum);
      // 区块异步加载偶尔要等一两秒, 20 秒还没落地说明卡住了, 提醒一次即可
      if (waited == 400 && server.getPlayerList().getPlayer(player.getUUID()) == null) {
        log.warning("假人 " + bot.name() + " 20 秒仍未入列: 出生区块的异步加载没有完成");
      }
      return;
    }
    connection.playerJoinReady = null;
    pendingJoinTicks.remove(bot.id());
    try {
      ready.run();
    } catch (RuntimeException e) {
      log.log(Level.WARNING, "假人 " + bot.name() + " 执行入列回调时异常", e);
      return;
    }
    // 入列回调里重新按「真人」处理的部分再压回去
    player.isRealPlayer = false;
    if (server.getPlayerList().getPlayer(player.getUUID()) == null) {
      log.warning("假人 " + bot.name() + " 入列回调已执行, 但仍不在玩家列表");
    }
  }

  @Override
  public void despawn(Bot bot, Runnable onDone) {
    Runnable cleanup =
        () -> {
          ServerPlayer player = online.remove(bot.id());
          pendingJoinTicks.remove(bot.id());
          try {
            if (player != null) {
              server.getPlayerList().remove(player);
            }
          } catch (RuntimeException e) {
            log.log(Level.WARNING, "注销假人 " + bot.name() + " 时异常", e);
          } finally {
            if (onDone != null) {
              onDone.run();
            }
          }
        };
    scheduler.atEntity(bot.id(), cleanup, () -> scheduler.global(cleanup));
  }

  @Override
  public void tick(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return;
    }
    pumpPendingJoin(bot, player);
    // 实体本身由服务端 tick, 这里只把坐标回写给公共层, 让 list 看到的是真实位置
    bot.at(
        bot.world(), player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
  }

  @Override
  public boolean alive(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    return player != null && !player.isRemoved() && player.connection != null;
  }

  @Override
  public boolean attack(Bot bot, UUID target) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return false;
    }
    Entity entity = findEntity(target);
    if (entity == null) {
      return false;
    }
    player.attack(entity);
    return true;
  }

  @Override
  public boolean mine(Bot bot, int x, int y, int z) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return false;
    }
    boolean ok = player.gameMode.destroyBlock(new BlockPos(x, y, z));
    if (!ok) {
      log.fine(bot.name() + " 挖掘 " + x + " " + y + " " + z + " 未生效(方块可能已不存在)");
    }
    return ok;
  }

  @Override
  public boolean use(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return false;
    }
    ServerLevel level = player.getLevel();
    ItemStack stack = player.getInventory().getSelected();
    Vec3 eye = player.getEyePosition();
    BlockPos below = new BlockPos(player.getX(), player.getY() - 0.5, player.getZ());
    BlockHitResult hit = new BlockHitResult(eye, Direction.UP, below, false);
    player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit);
    return true;
  }

  /**
   * 在指定坐标放置方块。
   *
   * <p>不直接改方块, 而是走原版「用手中的物品点某个面」这条路: 只有这样才会触发保护插件与领地插件的事件,
   * 也才会让火把、告示牌这类需要依据面朝向的方块长对方向。命中面按上、下、北、南、东、西的顺序找相邻实体方块,
   * 找不到就说明目标四周都是空气, 原版也放不上。
   *
   * @return 1 = 已发起放置(是否真放上由调用方读方块复核), 0 = 条件不满足, -1 不会被返回
   */
  @Override
  public int place(Bot bot, int x, int y, int z) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return 0;
    }
    ServerLevel level = player.getLevel();
    BlockPos pos = new BlockPos(x, y, z);
    BlockState target = level.getBlockState(pos);
    if (!target.getMaterial().isReplaceable()) {
      return 0;
    }
    Direction[] order = {
      Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };
    Direction toward = null;
    BlockPos anchor = null;
    for (Direction d : order) {
      BlockPos near = pos.relative(d);
      BlockState state = level.getBlockState(near);
      if (state.isAir() || state.getMaterial().isReplaceable()) {
        continue;
      }
      toward = d;
      anchor = near;
      break;
    }
    if (toward == null || anchor == null) {
      return 0;
    }
    // 命中点在相邻方块朝目标的那一面上; 面朝方向是 toward 的反向。
    Vec3 hit =
        Vec3.atCenterOf(anchor)
            .add(toward.getStepX() * 0.5d, toward.getStepY() * 0.5d, toward.getStepZ() * 0.5d);
    Direction face = toward.getOpposite();
    // 4.5 格的平方: 生存模式下方块交互距离, 超出手够不到, 原版本身也会拒绝。
    if (player.getEyePosition().distanceToSqr(hit) > 20.25d) {
      return 0;
    }
    BlockHitResult result = new BlockHitResult(hit, face, anchor, false);
    ItemStack stack = player.getInventory().getSelected();
    player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, result);
    return 1;
  }

  @Override
  public int useItem(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return 0;
    }
    ServerLevel level = player.getLevel();
    // 走物品自己的使用逻辑: 钓竿在这里抛钩, 再调一次就是收竿。
    ItemStack stack = player.getInventory().getSelected();
    player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
    return 1;
  }

  @Override
  public void swing(Bot bot, int hand) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return;
    }
    player.swing(hand == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
  }

  @Override
  public void rotate(Bot bot, float yaw, float pitch) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return;
    }
    player.setYRot(yaw);
    player.setXRot(pitch);
    if (player.connection != null) {
      player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, pitch);
    }
  }

  @Override
  public void dropItem(Bot bot, boolean allStack) {
    ServerPlayer player = online.get(bot.id());
    if (player != null) {
      player.drop(allStack);
    }
  }

  @Override
  public void send(Actor actor, String message) {
    actor.send(message);
  }

  @Override
  public SpawnRequest spawnPointOf(Actor actor) {
    if (actor instanceof Locatable loc && actor.isPlayer() && loc.worldName() != null) {
      return new SpawnRequest(
          "", actor.name(), loc.worldName(), loc.x(), loc.y(), loc.z(), loc.yaw(), loc.pitch());
    }
    ServerLevel world = server.overworld();
    BlockPos spawn = world.getSharedSpawnPos();
    return new SpawnRequest(
        "",
        actor.name(),
        world.dimension().location().toString(),
        spawn.getX() + 0.5,
        spawn.getY(),
        spawn.getZ() + 0.5,
        0f,
        0f);
  }

  @Override
  public UUID resolveEntity(String name) {
    ServerPlayer player = server.getPlayerList().getPlayerByName(name);
    if (player != null) {
      return player.getUUID();
    }
    for (ServerLevel level : server.getAllLevels()) {
      for (Entity entity : level.getEntities().getAll()) {
        if (entity.getName().getString().equalsIgnoreCase(name)) {
          return entity.getUUID();
        }
      }
    }
    return null;
  }

  @Override
  public void rename(Bot bot, String oldName, String newName) {
    // 名字是 GameProfile 的一部分(不可变), 只能重建实体; 位置、状态原样带过去
    scheduler.atEntity(
        bot.id(),
        () -> {
          ServerPlayer player = online.remove(bot.id());
          if (player == null) {
            return;
          }
          double x = player.getX();
          double y = player.getY();
          double z = player.getZ();
          float yaw = player.getYRot();
          float pitch = player.getXRot();
          ServerLevel level = player.getLevel();
          try {
            server.getPlayerList().remove(player);
          } catch (RuntimeException e) {
            log.log(Level.WARNING, "改名时注销旧实体失败: " + oldName, e);
          }
          if (!create(bot, level, x, y, z, yaw, pitch)) {
            log.warning("改名后重建假人失败: " + oldName + " -> " + newName);
          }
        });
  }

  private Entity findEntity(UUID id) {
    for (ServerLevel level : server.getAllLevels()) {
      Entity entity = level.getEntity(id);
      if (entity != null) {
        return entity;
      }
    }
    return null;
  }

  private ServerLevel level(String world) {
    if (server == null) {
      return null;
    }
    if (world == null || world.isEmpty()) {
      return server.overworld();
    }
    ResourceLocation id = ResourceLocation.tryParse(WorldKey.normalize(world));
    if (id == null) {
      return server.overworld();
    }
    ResourceKey<net.minecraft.world.level.Level> key = ResourceKey.create(Registry.DIMENSION_REGISTRY, id);
    ServerLevel level = server.getLevel(key);
    return level != null ? level : server.overworld();
  }

  @Override
  public int setSkin(Bot bot, String value, String signature) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return 0;
    }
    if (!replaceTexture(player, new Property("textures", value, signature))) {
      return 0;
    }
    refreshProfile(player);
    return 1;
  }

  @Override
  public int clearSkin(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return 0;
    }
    if (!replaceTexture(player, null)) {
      return 0;
    }
    refreshProfile(player);
    return 1;
  }

  /**
   * 换掉档案里的 textures 属性。
   *
   * <p>这一代 authlib 的档案属性表是可变的(两参构造出来就是空的可写表), 就地换掉即可。
   * 只动 textures 这一项是刻意的 —— 别把别的插件塞进来的属性一起抹了。
   */
  private boolean replaceTexture(ServerPlayer player, Property textures) {
    GameProfile current = player.gameProfile;
    if (current == null) {
      return false;
    }
    PropertyMap bag = current.getProperties();
    bag.removeAll("textures");
    if (textures != null) {
      bag.put("textures", textures);
    }
    return true;
  }


  @Override
  public String[] skinOf(String playerName) {
    ServerPlayer player = server == null ? null : server.getPlayerList().getPlayerByName(playerName);
    if (player == null || player.getGameProfile() == null) {
      return null;
    }
    for (Property property : player.getGameProfile().getProperties().get("textures")) {
      return new String[] {property.getValue(), property.getSignature()};
    }
    return null;
  }

  /**
   * 让在场客户端重新认一遍这个人。
   *
   * <p>客户端只在「这个人加入玩家列表」的时候读一次皮肤属性, 光改服务端档案是没用的;
   * 所以先把自己的条目从列表里摘掉, 再重新加回去, 客户端就当来了个新人, 按新属性重拉一次皮肤。
   */
  private void refreshProfile(ServerPlayer player) {
    if (server == null) {
      return;
    }
    server
        .getPlayerList()
        .broadcastAll(
            new ClientboundPlayerInfoPacket(
                ClientboundPlayerInfoPacket.Action.REMOVE_PLAYER, List.of(player)));
    server
        .getPlayerList()
        .broadcastAll(
            new ClientboundPlayerInfoPacket(
                ClientboundPlayerInfoPacket.Action.ADD_PLAYER, List.of(player)));
  }

  @Override
  public boolean setPing(Bot bot, int millis) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return false;
    }
    // 这一代延迟字段就在实体上, 客户端的玩家列表也从这里读。
    player.latency = millis;
    if (server == null) {
      return true;
    }
    server
        .getPlayerList()
        .broadcastAll(
            new ClientboundPlayerInfoPacket(
                ClientboundPlayerInfoPacket.Action.UPDATE_LATENCY, List.of(player)));
    return true;
  }



}
