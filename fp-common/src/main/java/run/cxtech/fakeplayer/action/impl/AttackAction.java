/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action.impl;

import java.util.UUID;
import run.cxtech.fakeplayer.action.Action;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.bot.Bot;

/** 持续攻击同一目标。按 attackIntervalTicks 出拳, 目标失效即结束。 */
public final class AttackAction implements Action {

  private final UUID target;
  private final int interval;
  private int elapsed;

  public AttackAction(UUID target, int interval) {
    this.target = target;
    this.interval = Math.max(1, interval);
  }

  @Override
  public String name() {
    return "attack";
  }

  @Override
  public boolean tick(Bot bot, BotBridge bridge) {
    if (!bot.online()) {
      return false;
    }
    if (elapsed++ % interval != 0) {
      return true;
    }
    return bridge.attack(bot, target);
  }
}
