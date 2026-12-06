/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.core;

/**
 * TPS 采样: 自己记 tick 时间戳, 不查服务端 API。
 *
 * <p>为什么不直接读 Bukkit#getTPS: 那只有 Paper 系有, Spigot 上根本没有这个方法,
 * 平台层一旦写了就得按端分叉。改成核心层自己记 —— 反正每 tick 都会经过 {@link FakePlayerCore},
 * 记一个 nanoTime 不花钱, 三个平台也就天然一致。
 *
 * <p>容量按 15 分钟 @20tps 算, 18000 个 long 约 144KB, 常驻没有压力。
 */
final class Tps {

  private static final int CAPACITY = 18_000;

  /** 各统计窗口(秒), 与 Bukkit 的 1m / 5m / 15m 对齐。 */
  private static final int[] WINDOWS = {60, 300, 900};

  private final long[] stamps = new long[CAPACITY];

  /** 下一次写入位置。 */
  private int cursor;

  /** 已采样点数, 上限 CAPACITY。 */
  private int count;

  /** 累计采样次数, 只增不减, 用于判断「攒够没有」。 */
  private long total;

  /** 记一个 tick。任意线程可调, 但都是同一把锁, 开销是几十纳秒。 */
  synchronized void sample() {
    stamps[cursor] = System.nanoTime();
    cursor = (cursor + 1) % CAPACITY;
    if (count < CAPACITY) {
      count++;
    }
    total++;
  }

  synchronized long total() {
    return total;
  }

  /**
   * 三个窗口的 TPS; 数据不够的窗口返回 -1。
   *
   * <p>算法是「窗口内 tick 数除以窗口内实际耗时」, 不是「除以 60」: 服务器卡顿时 tick 间隔变长,
   * 用固定分母会把卡顿算成满帧。窗口里的样本不足 20 个(不到 1 秒)时返回 -1, 免得刚开服就报个离谱数字。
   */
  synchronized double[] averages() {
    double[] out = {-1.0d, -1.0d, -1.0d};
    if (count < 20) {
      return out;
    }
    int newestSlot = (cursor - 1 + CAPACITY) % CAPACITY;
    long newest = stamps[newestSlot];
    for (int w = 0; w < WINDOWS.length; w++) {
      long floor = newest - WINDOWS[w] * 1_000_000_000L;
      int samples = 0;
      long oldest = newest;
      for (int i = 1; i <= count; i++) {
        long stamp = stamps[(newestSlot - i + CAPACITY) % CAPACITY];
        if (stamp < floor) {
          break;
        }
        oldest = stamp;
        samples++;
      }
      long span = newest - oldest;
      if (samples >= 20 && span > 0L) {
        out[w] = (samples * 1_000_000_000.0d) / span;
      }
    }
    return out;
  }
}
