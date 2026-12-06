/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

import java.util.UUID;

/**
 * 平台调度抽象。
 *
 * <p>三套实现: 传统服务端(主线程)、Paper(主线程 + 异步)、Folia/Lophine(区域线程)。公共层只允许通过本接口触碰线程模型。
 */
public interface Scheduler {

  /** 投递到全局线程(通常是主线程 / Folia 的 global region)。 */
  void global(Runnable task);

  /** 投递到某实体所属区域线程; 传统服务端等价于主线程。 */
  void atEntity(UUID entityId, Runnable task);

  /**
   * 投递到某实体所属区域线程, 实体已被移除时执行 retired。
   *
   * <p>区域化服务端上实体可能在本 tick 之前就被卸载, 此时任务永远不会执行; 注销流程必须靠 retired 兜底, 否则假人会卡在
   * DESPAWNING。传统服务端 retired 不会被调用。
   */
  default void atEntity(UUID entityId, Runnable task, Runnable retired) {
    atEntity(entityId, task);
  }

  /** 投递到某区块所属区域线程; 传统服务端等价于 global。 */
  void atChunk(String world, int chunkX, int chunkZ, Runnable task);

  /**
   * 以固定周期重复执行(单位 tick), 用于驱动核心层的每 tick 推理。
   *
   * <p>放在调度接口里而不是让平台层直接调各自的服务端 API: 1.18.2 没有 RegionScheduler,
   * 平台入口一旦直接写 {@code Bukkit#getGlobalRegionScheduler()} 就会在那里 NoSuchMethodError。
   */
  void repeating(long periodTicks, Runnable task);

  /** 异步线程池。 */
  void async(Runnable task);

  /** 当前线程是否持有该实体的区域。 */
  boolean ownsEntity(UUID entityId);

  /** 当前 tick 序号。 */
  long currentTick();
}
