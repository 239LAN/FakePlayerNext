/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action.impl;

import run.cxtech.fakeplayer.action.Action;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.bot.Bot;

/** 单次使用(右键)。 */
public final class UseAction implements Action {

  private final int times;
  private int done;

  public UseAction(int times) {
    this.times = Math.max(1, times);
  }

  @Override
  public String name() {
    return "use";
  }

  @Override
  public boolean tick(Bot bot, BotBridge bridge) {
    if (!bot.online()) {
      return false;
    }
    bridge.use(bot);
    return ++done < times;
  }
}
