/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms.mc12111;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Locatable;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.SpawnRequest;
import run.cxtech.fakeplayer.bot.WorldKey;

/**
 * Mojang 映射下的假人实现。
 *
 * <p>Paper / Purpur / Leaf / Folia / Lophine 运行期都是 Mojang 映射，所以这份代码在它们上面零反射直接跑； 差异只由 {@link Scheduler} 承担。
 *
 * <p>1.21.11 与 26.x 的差别只剩: 挥手是 {@code swing(InteractionHand)}, 26.x 换成了
 * {@code swingAndResetAttackStrength(hand, SwingAnimation, boolean)}。其余取值 API 已经一致。
 *
 * <p>创建走的是服务端自己的 {@code PlayerList#placeNewPlayer}：假人会正常出现在玩家列表、触发 join 事件、被其他插件认成玩家， 而不是一个半吊子实体。
 */
public final class Spigot12111Bridge implements BotBridge {

  private final MinecraftServer server;
  private final Scheduler scheduler;
  private final Logger log;
  private final Map<UUID, ServerPlayer> online = new ConcurrentHashMap<>();

  public Spigot12111Bridge(Scheduler scheduler, Logger log) {
    this.server = MinecraftServer.getServer();
    this.scheduler = scheduler;
    this.log = log;
  }

  /** 网关注入用: 平台层拿实体做别的判断时可以直接取。 */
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
      player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
      // Paper 的这个标记决定它被当成「真人」还是「假人」对待(统计、事件分支)
      // Spigot 没有 Paper 补的 isRealPlayer 字段, 这一支不需要也不允许写它
      player.setPos(x, y, z);
      player.setYRot(yaw);
      player.setXRot(pitch);
      player.setOldPosAndRot();

      Spigot12111Connection connection = new Spigot12111Connection();
      server
          .getPlayerList()
          .placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
      online.put(bot.id(), player);
      return true;
    } catch (RuntimeException e) {
      log.log(Level.WARNING, "创建假人 " + bot.name() + " 时异常", e);
      // placeNewPlayer 可能已经把假人塞进玩家列表, 失败时必须回收, 否则留下一个半死不活的幽灵玩家
      if (player != null) {
        try {
          if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
            removePlayer(player);
          }
        } catch (RuntimeException ignored) {
          log.warning("回收失败残留的假人实体: " + bot.name());
        }
      }
      return false;
    }
  }


  /**
   * 注销一个假人。
   *
   * <p>刻意不走 {@code PlayerList#remove}：Paper 给这个方法打补丁把手写返回值换成了 adventure 的 Component，
   * Spigot 上仍是 String，两边 JVM 描述符不同。源码同一份、编译对着 Paper 的 dev bundle，
   * 直接调用在真 Spigot 上就是 NoSuchMethodError（本轮实测撞到）。
   * 改走 Bukkit 的 kickPlayer：立刻下线且走服务端自己的清理流程，两边 API 同名同签。
   */
  private void removePlayer(ServerPlayer player) {
    org.bukkit.entity.Player bukkit = org.bukkit.Bukkit.getPlayer(player.getUUID());
    if (bukkit != null) {
      bukkit.kickPlayer("假人下线");
    }
  }

  @Override
  public void despawn(Bot bot, Runnable onDone) {
    Runnable cleanup =
        () -> {
          ServerPlayer player = online.remove(bot.id());
          try {
            if (player != null) {
              removePlayer(player);
            }
          } catch (RuntimeException e) {
            log.log(Level.WARNING, "注销假人 " + bot.name() + " 时异常", e);
          } finally {
            if (onDone != null) {
              onDone.run();
            }
          }
        };
    // retired 兜底: 区域化服务端上实体可能已被卸载, 实体调度器不会再执行任务,
    // 不兜底的话假人会永远卡在 DESPAWNING、注册表里删不掉。
    scheduler.atEntity(bot.id(), cleanup, () -> scheduler.global(cleanup));
  }

  @Override
  public void tick(Bot bot) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return;
    }
    // 实体本身由服务端 tick, 这里只把坐标回写给公共层, 让 list 看到的是真实位置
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
    boolean ok = player.gameMode.destroyBlock(new BlockPos(x, y, z));
    if (!ok) {
      // 服务端不会给假人回客户端确认, 挖失败只能靠自己记一笔, 否则排查起来完全没有线索
      log.fine(bot.name() + " 挖掘 " + x + " " + y + " " + z + " 未生效(方块可能已不存在)");
    }
    return ok;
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

  @Override
  public void swing(Bot bot, int hand) {
    ServerPlayer player = online.get(bot.id());
    if (player == null) {
      return;
    }
    InteractionHand which = hand == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    player.swing(which);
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
    BlockPos spawn = world.getLevelData().getRespawnData().globalPos().pos();
    return new SpawnRequest(
        "",
        actor.name(),
        world.dimension().identifier().toString(),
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
          ServerLevel level = (ServerLevel) player.level();
          try {
            removePlayer(player);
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
    Identifier id = Identifier.tryParse(WorldKey.normalize(world));
    if (id == null) {
      return server.overworld();
    }
    ResourceKey<net.minecraft.world.level.Level> key = ResourceKey.create(Registries.DIMENSION, id);
    ServerLevel level = server.getLevel(key);
    return level != null ? level : server.overworld();
  }
}
