/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.MinecraftServer;
import run.cxtech.fakeplayer.api.Scheduler;

/**
 * Fabric 调度实现。
 *
 * <p>原版服务端只有一条主线程, 没有 Paper 的区域调度器, 也没有 Folia 的区域线程。除 async 之外
 * 全部回到 server 线程执行; 固定周期任务由 tick 钩子驱动(见 {@link #tickRepeating()})。
 */
public final class FabricScheduler implements Scheduler {

  private final MinecraftServer server;
  private final List<Task> tasks = new CopyOnWriteArrayList<>();

  public FabricScheduler(MinecraftServer server) {
    this.server = server;
  }

  @Override
  public void global(Runnable task) {
    if (server.isSameThread()) {
      run(task);
      return;
    }
    server.execute(() -> run(task));
  }

  @Override
  public void atEntity(UUID entityId, Runnable task) {
    global(task);
  }

  @Override
  public void atChunk(String world, int chunkX, int chunkZ, Runnable task) {
    global(task);
  }

  @Override
  public void repeating(long periodTicks, Runnable task) {
    long period = Math.max(1L, periodTicks);
    tasks.add(new Task(period, task));
  }

  /** 由 tick 钩子每个 tick 调一次。 */
  public void tickRepeating() {
    for (Task task : tasks) {
      if (++task.elapsed >= task.period) {
        task.elapsed = 0L;
        run(task.body);
      }
    }
  }

  @Override
  public void async(Runnable task) {
    CompletableFuture.runAsync(() -> run(task));
  }

  @Override
  public boolean ownsEntity(UUID entityId) {
    return server.isSameThread();
  }

  @Override
  public long currentTick() {
    return server.getTickCount();
  }

  /** 单个任务出错不能把整圈 tick 带崩: 业务层的异常在核心层已经记过, 这里只兜底。 */
  private static void run(Runnable task) {
    try {
      task.run();
    } catch (RuntimeException ignored) {
      // 交给核心层的统计与日志, 调度层不重复刷屏
    }
  }

  private static final class Task {
    private final long period;
    private final Runnable body;
    private long elapsed;

    private Task(long period, Runnable body) {
      this.period = period;
      this.body = body;
    }
  }
}
