/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.lang.reflect.Field;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.entity.Player;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Locatable;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.SpawnRequest;
import run.cxtech.fakeplayer.bot.WorldKey;

/**
 * Spigot 侧的假人实现。
 *
 * <p>Spigot 26.3 的服务端内部已经是 Mojang 类名与成员名，所以这里能直接写类型化调用，不必像旧版那样全反射；但编译期要对着
 * spigot 服务端 jar，而不是 paperweight 的 dev bundle。符号上的版本差异由 {@link SpigotSymbols} 在启动时自检，
 * 对不上就明确报错，不会带着错误的假设上线。
 *
 * <p>创建同样走 {@code PlayerList#placeNewPlayer}：假人会出现在玩家列表、触发 join 事件、被其他插件当成正常玩家，
 * 而不是一个只存在实体表里的半吊子。
 */
public final class SpigotBridge implements BotBridge {

  private final MinecraftServer server;
  private final Scheduler scheduler;
  private final Logger log;
  private final SpigotSymbols symbols;
  private final Map<UUID, ServerPlayer> online = new ConcurrentHashMap<>();

  /** 延迟字段的探测结果: null 表示没找到, 只探一次。 */
  private volatile Field latencyField;

  private volatile boolean latencyProbed;

  private final Object pingLock = new Object();

  /** 档案字段(gameProfile)的探测结果。 */
  private volatile Field profileField;

  private volatile boolean profileProbed;

  private final Object profileLock = new Object();

  public SpigotBridge(Scheduler scheduler, Logger log) {
    this.server = MinecraftServer.getServer();
    this.scheduler = scheduler;
    this.log = log;
    this.symbols = SpigotSymbols.detect();
    check();
  }

  /** 启动期符号自检: 报出实际版本和探测到的名字, 版本不支持时早失败。 */
  private void check() {
    String[] required = symbols.playerEntity();
    boolean found = false;
    for (String name : required) {
      try {
        Class.forName(name, false, getClass().getClassLoader());
        symbols.note("playerEntity", name);
        found = true;
        break;
      } catch (ClassNotFoundException ignored) {
        // 试下一个
      }
    }
    if (!found) {
      log.severe(
          "当前服务端 " + symbols.version() + " 找不到玩家实体类, 候选: " + String.join(", ", required));
    }
    if (server == null) {
      log.severe("服务端尚未就绪, 假人功能不可用");
    }
  }

  public MinecraftServer server() {
    return server;
  }

  public SpigotSymbols symbols() {
    return symbols;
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
      player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
      player.setPos(x, y, z);
      player.setYRot(yaw);
      player.setXRot(pitch);
      player.setOldPosAndRot();

      SpigotConnection connection = new SpigotConnection();
      server
          .getPlayerList()
          .placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
      online.put(bot.id(), player);
      return true;
    } catch (RuntimeException e) {
      log.log(Level.WARNING, "创建假人 " + bot.name() + " 时异常", e);
      // placeNewPlayer 有一半失败的可能: 已经进了玩家列表却抛异常, 必须回收, 否则留下幽灵玩家
      if (player != null) {
        try {
          if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
            server.getPlayerList().remove(player);
          }
        } catch (RuntimeException cleanup) {
          log.warning("回收失败残留的假人实体: " + bot.name());
        }
      }
      return false;
    }
  }

  @Override
  public void despawn(Bot bot, Runnable onDone) {
    scheduler.atEntity(
        bot.id(),
        () -> {
          ServerPlayer player = online.remove(bot.id());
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
        });
  }

  @Override
  public void tick(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return;
    }
    // 实体由服务端自己 tick, 这里只把真实坐标回写给公共层
    bot.at(bot.world(), player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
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
    return player.gameMode.destroyBlock(new BlockPos(x, y, z));
  }

  @Override
  public boolean use(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    if (player == null || !(player.level() instanceof ServerLevel level)) {
      return false;
    }
    ItemStack stack = player.getInventory().getSelectedItem();
    Vec3 eye = player.getEyePosition();
    BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.5, player.getZ());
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
    if (player == null || !(player.level() instanceof ServerLevel level)) {
      return 0;
    }
    BlockPos pos = new BlockPos(x, y, z);
    BlockState target = level.getBlockState(pos);
    if (!target.canBeReplaced()) {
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
      if (state.isAir() || state.canBeReplaced()) {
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
    ItemStack stack = player.getInventory().getSelectedItem();
    player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, result);
    return 1;
  }

  @Override
  public int useItem(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    if (player == null || !(player.level() instanceof ServerLevel level)) {
      return 0;
    }
    // 走物品自己的使用逻辑: 钓竿在这里抛钩, 再调一次就是收竿。
    ItemStack stack = player.getInventory().getSelectedItem();
    player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
    return 1;
  }

  @Override
  public void swing(Bot bot, int hand) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return;
    }
    InteractionHand which = hand == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    player.swingAndResetAttackStrength(which, SwingAnimation.DEFAULT, true);
  }

  @Override
  public void rotate(Bot bot, float yaw, float pitch) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return;
    }
    player.setYRot(yaw);
    player.setXRot(pitch);
    player.setOldPosAndRot();
    if (player.connection != null) {
      // 位置不变、只改朝向: 走一次 teleport 让服务端把新朝向同步给其他客户端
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
    // 控制台/命令方块: 落到默认世界的出生点, 用 Bukkit 层取, 避免依赖各版本不同的 ServerLevel 出生点 API
    Location spawn = Bukkit.getWorlds().get(0).getSpawnLocation();
    String key = spawn.getWorld() != null ? spawn.getWorld().getName() : "world";
    return new SpawnRequest(
        "", actor.name(), WorldKey.normalize(key), spawn.getX(), spawn.getY(), spawn.getZ(), 0f, 0f);
  }

  @Override
  public UUID resolveEntity(String name) {
    ServerPlayer player = server.getPlayerList().getPlayerByName(name);
    if (player != null) {
      return player.getUUID();
    }
    for (World world : Bukkit.getWorlds()) {
      for (org.bukkit.entity.Entity entity : world.getEntities()) {
        if (entity.getName().equalsIgnoreCase(name)) {
          return entity.getUniqueId();
        }
        if (entity instanceof Player p && p.getName().equalsIgnoreCase(name)) {
          return p.getUniqueId();
        }
      }
    }
    return null;
  }

  @Override
  public void rename(Bot bot, String oldName, String newName) {
    // 名字写在 GameProfile 里(不可变), 只能重建实体; 坐标与朝向原样带过去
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
          ServerLevel level = (ServerLevel) player.level();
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
   * 换掉档案里的 textures 属性: 复制成可变表、换掉 textures、造一份新档案装回实体。
   *
   * <p>Spigot 这边档案字段是私有的(Paper 打的那份是公有的), 所以走反射; 字段名在版本间可能变,
   * 找不到就明确回失败, 不做「猜一个名字乱写」这种事。
   */
  private boolean replaceTexture(ServerPlayer player, Property textures) {
    Field field = profileField(player);
    if (field == null) {
      return false;
    }
    try {
      GameProfile current = (GameProfile) field.get(player);
      if (current == null) {
        return false;
      }
      Multimap<String, Property> bag = HashMultimap.create(current.properties());
      bag.removeAll("textures");
      if (textures != null) {
        bag.put("textures", textures);
      }
      field.set(player, new GameProfile(current.id(), current.name(), new PropertyMap(bag)));
      return true;
    } catch (ReflectiveOperationException | RuntimeException e) {
      log.fine("写入档案字段失败: " + e);
      return false;
    }
  }

  /** 找档案字段(类型必须是 GameProfile), 命中一次就缓存。 */
  private Field profileField(Object player) {
    Field cached = profileField;
    if (cached != null || profileProbed) {
      return cached;
    }
    synchronized (profileLock) {
      if (profileProbed) {
        return profileField;
      }
      profileProbed = true;
      for (Class<?> c = player.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
        for (String name : new String[] {"gameProfile", "profile"}) {
          try {
            Field f = c.getDeclaredField(name);
            if (f.getType() != GameProfile.class) {
              continue;
            }
            f.setAccessible(true);
            profileField = f;
            return f;
          } catch (NoSuchFieldException ignored) {
            // 试下一个候选名 / 父类
          } catch (RuntimeException e) {
            log.fine("档案字段不可访问: " + c.getSimpleName() + "." + name + " (" + e + ")");
          }
        }
      }
      log.warning("当前服务端找不到档案字段, skin 不可用(已试 gameProfile / profile)");
      return null;
    }
  }

  /**
   * 让在场客户端重新认一遍这个人: 先从玩家列表摘掉, 再加回去。
   *
   * <p>客户端只在这人「加入列表」时读皮肤属性, 光改服务端档案没用。与 Mojang 映射那份实现同理,
   * 只是 Spigot 这边要自己保证构造出来的包与它自己的协议版本一致 —— 用的是同一套 NMS 类, 所以照抄即可。
   */
  private void refreshProfile(ServerPlayer player) {
    if (server == null) {
      return;
    }
    server
        .getPlayerList()
        .broadcastAll(new ClientboundPlayerInfoRemovePacket(List.of(player.getUUID())));
    server
        .getPlayerList()
        .broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(player)));
  }

  @Override
  public String[] skinOf(String playerName) {
    ServerPlayer player = server == null ? null : server.getPlayerList().getPlayerByName(playerName);
    if (player == null || player.getGameProfile() == null) {
      return null;
    }
    for (Property property : player.getGameProfile().properties().get("textures")) {
      return new String[] {property.value(), property.signature()};
    }
    return null;
  }

  @Override
  public boolean setPing(Bot bot, int millis) {
    ServerPlayer player = online.get(bot.id());
    if (player == null || player.connection == null) {
      return false;
    }
    Field field = latencyField(player.connection);
    if (field == null) {
      return false;
    }
    try {
      field.setInt(player.connection, millis);
    } catch (ReflectiveOperationException | RuntimeException e) {
      log.fine("写入延迟字段失败: " + e);
      return false;
    }
    server
        .getPlayerList()
        .broadcastAll(
            new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY),
                List.of(player)));
    return true;
  }

  /**
   * 延迟字段按候选名往上找: 版本改名时只改这里, 不改命令与核心层。
   *
   * <p>找不到就明确说一句不可用, 不做「猜一个字段名乱写」这种事 —— 写错字段比不写危险得多。
   */
  private Field latencyField(Object listener) {
    Field cached = latencyField;
    if (cached != null || latencyProbed) {
      return cached;
    }
    synchronized (pingLock) {
      if (latencyProbed) {
        return latencyField;
      }
      latencyProbed = true;
      for (Class<?> c = listener.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
        for (String name : new String[] {"latency", "ping"}) {
          try {
            Field f = c.getDeclaredField(name);
            if (f.getType() != int.class) {
              continue;
            }
            f.setAccessible(true);
            latencyField = f;
            return f;
          } catch (NoSuchFieldException ignored) {
            // 试下一个候选名 / 父类
          } catch (RuntimeException e) {
            log.fine("延迟字段不可访问: " + c.getSimpleName() + "." + name + " (" + e + ")");
          }
        }
      }
      log.warning("当前服务端找不到延迟字段, setping 不可用(已试 latency / ping)");
      return null;
    }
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

  /** 世界解析: 先按三维度短名找 Bukkit 世界, 找不到再退回默认世界。 */
  private ServerLevel level(String world) {
    if (server == null) {
      return null;
    }
    if (world == null || world.isEmpty()) {
      return server.overworld();
    }
    String display = WorldKey.display(WorldKey.normalize(world));
    World bukkit = Bukkit.getWorld(display);
    if (bukkit == null && "overworld".equals(display)) {
      bukkit = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
    }
    if (bukkit == null) {
      return null;
    }
    return ((CraftWorld) bukkit).getHandle();
  }
}
