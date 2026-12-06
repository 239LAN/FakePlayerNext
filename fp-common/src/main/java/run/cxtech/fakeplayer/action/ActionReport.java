/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action;

import run.cxtech.fakeplayer.bot.Bot;

/**
 * 动作的进度回话。
 *
 * <p>攻击、挖掘那类动作没人关心什么时候结束, 位移不一样: 走完了、被墙挡住了、平台不支持,
 * 都得让敲命令的人知道, 否则只能去 list 里看动作名还在不在。
 *
 * <p>实现方负责线程: 动作跑在 tick / 区域线程上, 而回话要投回执行者所在线程, 这层转换在命令层做。
 */
public interface ActionReport {

  ActionReport NONE =
      new ActionReport() {
        @Override
        public void report(Bot bot, String key, Object... args) {}
      };

  /** 报一句; key 是消息表的键, args 是占位符实参。 */
  void report(Bot bot, String key, Object... args);
}
