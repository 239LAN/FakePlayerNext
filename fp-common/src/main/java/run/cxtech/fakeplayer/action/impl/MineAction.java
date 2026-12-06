/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action.impl;

import run.cxtech.fakeplayer.action.Action;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.bot.Bot;

/** 单次挖掘: 面向目标方块并开始破坏, 破坏过程由服务端原版逻辑推进。 */
public final class MineAction implements Action {

  private final int x;
  private final int y;
  private final int z;

  public MineAction(int x, int y, int z) {
    this.x = x;
    this.y = y;
    this.z = z;
  }

  @Override
  public String name() {
    return "mine";
  }

  @Override
  public boolean tick(Bot bot, BotBridge bridge) {
    if (!bot.online()) {
      return false;
    }
    bridge.mine(bot, x, y, z);
    return false;
  }
}
