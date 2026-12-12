/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.telemetry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 我们自己的日志尾巴。
 *
 * <p>两个用途: 一是崩溃报告里带上最后两百行(服务端崩溃时程序已经跑不了了, 只能靠事先攒下的);
 * 二是让 {@code /bot telemetry preview} 能把"如果现在出错会发什么"完整打出来。
 *
 * <p>只收人给的 Logger 的记录, 别的插件的日志一概不进 —— 那些内容我们没法负责脱敏。
 */
public final class LogRing {

  private static final int MAX_LINES = 200;

  private final ArrayList<String> lines = new ArrayList<>(MAX_LINES);

  /** 攒一行。超过上限从头挤掉。 */
  public synchronized void add(String line) {
    if (line == null || line.isEmpty()) {
      return;
    }
    if (lines.size() >= MAX_LINES) {
      lines.remove(0);
    }
    lines.add(line.length() > 500 ? line.substring(0, 500) : line);
  }

  public synchronized List<String> snapshot() {
    return Collections.unmodifiableList(new ArrayList<>(lines));
  }

  public synchronized int size() {
    return lines.size();
  }

  public synchronized void clear() {
    lines.clear();
  }
}
