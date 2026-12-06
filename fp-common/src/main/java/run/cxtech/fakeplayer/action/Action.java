/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action;

import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.bot.Bot;

/** 一个 tick 驱动的行为单元。实现在 tick 线程被调用, 不允许阻塞。 */
public interface Action {

  String name();

  /**
   * 推进一 tick。
   *
   * @return false 表示该动作已完成, 队列会切到下一个
   */
  boolean tick(Bot bot, BotBridge bridge);
}
