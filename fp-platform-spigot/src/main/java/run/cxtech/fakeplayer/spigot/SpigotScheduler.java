/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigot;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import run.cxtech.fakeplayer.api.Scheduler;

/**
 * Spigot 调度实现。
 *
 * <p>Spigot 只有一条主线程，没有区域调度，所以 atEntity 等价于 global；真正需要区分线程模型的只有 Folia 那一套。
 * tick 序号自己维护：Bukkit 没给当前 tick，用一条固定 1 tick 的同步任务递增，成本可以忽略。
 */
public final class SpigotScheduler implements Scheduler {

  private final Plugin plugin;
  private final AtomicLong ticks = new AtomicLong();

  public SpigotScheduler(Plugin plugin) {
    this.plugin = plugin;
    Bukkit.getScheduler().runTaskTimer(plugin, ticks::incrementAndGet, 1L, 1L);
  }

  @Override
  public void global(Runnable task) {
    if (Bukkit.isPrimaryThread()) {
      task.run();
      return;
    }
    Bukkit.getScheduler().runTask(plugin, task);
  }

  @Override
  public void atEntity(UUID entityId, Runnable task) {
    // 单线程服务端: 实体归属没有意义, 统一回主线程
    global(task);
  }

  @Override
  public void atChunk(String world, int chunkX, int chunkZ, Runnable task) {
    // 单线程服务端: 区块归属没有意义, 统一回主线程
    global(task);
  }

  @Override
  public void repeating(long periodTicks, Runnable task) {
    long period = Math.max(1L, periodTicks);
    Bukkit.getScheduler().runTaskTimer(plugin, task, period, period);
  }

  @Override
  public void async(Runnable task) {
    Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
  }

  @Override
  public boolean ownsEntity(UUID entityId) {
    Entity entity = Bukkit.getEntity(entityId);
    return entity != null && Bukkit.isPrimaryThread();
  }

  @Override
  public long currentTick() {
    return ticks.get();
  }
}
