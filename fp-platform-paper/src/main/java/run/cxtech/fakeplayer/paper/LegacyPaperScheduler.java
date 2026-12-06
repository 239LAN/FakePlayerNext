/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.paper;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import run.cxtech.fakeplayer.api.Scheduler;

/**
 * 1.18.2 / 1.19.x 的调度实现。
 *
 * <p>这一代 Paper 还没有 RegionScheduler, 也没有 {@code Bukkit#getCurrentTick()}, 所以:
 *
 * <ul>
 *   <li>global / atEntity / atChunk 全部等价于主线程任务 —— 本来也只有一个主线程;
 *   <li>currentTick 靠一个 1 tick 周期的定时任务自己数, 首次用到时才启动, 插件卸载时随之取消。
 * </ul>
 *
 * <p>这里刻意不写任何 1.20+ 才有的符号: 类一旦被加载就会解析这些引用, 在 1.18.2 上会直接 NoSuchMethodError。
 */
final class LegacyPaperScheduler implements Scheduler {

  private final Plugin plugin;
  private final AtomicLong tick = new AtomicLong();
  private volatile boolean ticking;

  LegacyPaperScheduler(Plugin plugin) {
    this.plugin = plugin;
  }

  private void startTicking() {
    if (ticking) {
      return;
    }
    synchronized (this) {
      if (ticking) {
        return;
      }
      Bukkit.getScheduler()
          .runTaskTimer(plugin, () -> tick.incrementAndGet(), 1L, 1L);
      ticking = true;
    }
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
    // 传统服务端所有实体都在主线程, 实体找不到也照样投递: 注销流程要靠它收尾
    global(task);
  }

  @Override
  public void atChunk(String world, int chunkX, int chunkZ, Runnable task) {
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
    return Bukkit.isPrimaryThread();
  }

  @Override
  public long currentTick() {
    startTicking();
    return tick.get();
  }
}
