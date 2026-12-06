/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.folia;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import run.cxtech.fakeplayer.api.Scheduler;

/**
 * Folia / Lophine 调度实现。
 *
 * <p>与 Paper 版用的是同一套 API, 但语义完全不同: 这里真的有多条区域线程在并行跑, 任何实体状态都只能在自己所属的区域线程上碰。
 * 三个入口分别对应 global region、entity region、chunk region; 公共层只通过这些入口投递, 不允许自己判断线程。
 */
public final class FoliaScheduler implements Scheduler {

  private final Plugin plugin;

  public FoliaScheduler(Plugin plugin) {
    this.plugin = plugin;
  }

  @Override
  public void global(Runnable task) {
    // Folia 上 isPrimaryThread 就等于「当前是 global region 线程」
    if (Bukkit.isPrimaryThread()) {
      task.run();
      return;
    }
    Bukkit.getGlobalRegionScheduler().execute(plugin, task);
  }

  @Override
  public void atEntity(UUID entityId, Runnable task) {
    atEntity(entityId, task, null);
  }

  @Override
  public void atEntity(UUID entityId, Runnable task, Runnable retired) {
    Entity entity = Bukkit.getEntity(entityId);
    if (entity == null) {
      // 实体已经不在任何区域里了: 任务投到 global region, 保证一定会跑
      global(task);
      return;
    }
    entity
        .getScheduler()
        .run(
            plugin,
            scheduled -> task.run(),
            retired == null ? () -> global(task) : () -> global(retired));
  }

  @Override
  public void atChunk(String world, int chunkX, int chunkZ, Runnable task) {
    World w = resolveWorld(world);
    if (w == null) {
      global(task);
      return;
    }
    if (Bukkit.isOwnedByCurrentRegion(w, chunkX, chunkZ)) {
      task.run();
      return;
    }
    Bukkit.getRegionScheduler().execute(plugin, w, chunkX, chunkZ, task);
  }

  @Override
  public void repeating(long periodTicks, Runnable task) {
    long period = Math.max(1L, periodTicks);
    Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> task.run(), period, period);
  }

  @Override
  public void async(Runnable task) {
    Bukkit.getAsyncScheduler().runNow(plugin, scheduled -> task.run());
  }

  @Override
  public boolean ownsEntity(UUID entityId) {
    Entity entity = Bukkit.getEntity(entityId);
    return entity != null && Bukkit.isOwnedByCurrentRegion(entity);
  }

  @Override
  public long currentTick() {
    return Bukkit.getCurrentTick();
  }

  /**
   * 按世界名解析世界。
   *
   * <p>登记表与存档里存的是维度全键(minecraft:overworld), 而 Bukkit.getWorld 只认服务端口径的世界名
   * (world)。只按名字找不到时退回全局线程看起来「没报错」, 但在区域化服务端上等于在错误的线程里
   * 写世界, 创建假人会直接抛 NullPointerException —— 第十五轮的还原就是这么失败的。
   */
  private static World resolveWorld(String name) {
    World direct = Bukkit.getWorld(name);
    if (direct != null) {
      return direct;
    }
    String key = run.cxtech.fakeplayer.bot.WorldKey.normalize(name);
    for (World candidate : Bukkit.getWorlds()) {
      if (candidate.getKey().toString().equalsIgnoreCase(key)
          || candidate.getName().equalsIgnoreCase(name)
          || ("minecraft:" + candidate.getName()).equalsIgnoreCase(key)) {
        return candidate;
      }
    }
    return null;
  }
}
