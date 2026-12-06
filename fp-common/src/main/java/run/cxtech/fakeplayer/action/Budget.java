/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action;

/**
 * 每 tick 时间预算。
 *
 * <p>所有假人共享一个预算: 本轮用超了就停, 剩下的假人下一 tick 优先处理。 这是「大量假人不拖 MSPT」的关键, 也是相比旧版按假人
 * 无上限 tick 的主要性能差异。
 */
public final class Budget {

  private final long limitNanos;
  private long used;
  private int cursor;

  public Budget(long limitNanos) {
    this.limitNanos = Math.max(50_000L, limitNanos);
  }

  public void reset() {
    used = 0;
  }

  public long usedNanos() {
    return used;
  }

  public long limitNanos() {
    return limitNanos;
  }

  public boolean exhausted() {
    return used >= limitNanos;
  }

  /** 尝试预支; 剩余不足时返回 false。 */
  public boolean take(long nanos) {
    if (used + nanos > limitNanos) {
      return false;
    }
    used += nanos;
    return true;
  }

  /** 轮转游标: 保证长期公平, 不会总是前几个假人吃到预算。 */
  public int nextCursor(int size) {
    if (size <= 0) {
      cursor = 0;
      return 0;
    }
    int start = cursor % size;
    cursor = (start + 1) % size;
    return start;
  }
}
