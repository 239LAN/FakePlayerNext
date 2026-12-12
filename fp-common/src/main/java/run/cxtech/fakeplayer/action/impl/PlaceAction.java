/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action.impl;

import run.cxtech.fakeplayer.action.Action;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.BotExtras;
import run.cxtech.fakeplayer.bot.Bot;

/**
 * 放置一个方块, 并在下一 tick 复核结果。
 *
 * <p>为什么要复核: 原版的放置调用不会给假人回推成败。保护插件取消了事件、或者方块本身需要依托面而放不稳时,
 * 调用照样返回, 方块却还在原样。这里先记下放置前的方块 id, 下一 tick 再读一次, 变了才算成功 —— 少了这一步,
 * 命令在任何失败情况下都会报「已放置」。
 */
public final class PlaceAction implements Action {

  /** 复核结果怎么回话。 */
  public interface Sink {
    void done(Bot bot, String key, Object... args);
  }

  private final BotExtras extras;
  private final Sink sink;
  private final int x;
  private final int y;
  private final int z;

  private int phase;
  private String before;

  public PlaceAction(BotExtras extras, int x, int y, int z, Sink sink) {
    this.extras = extras;
    this.sink = sink;
    this.x = x;
    this.y = y;
    this.z = z;
  }

  @Override
  public String name() {
    return "place";
  }

  @Override
  public boolean tick(Bot bot, BotBridge bridge) {
    if (!bot.online()) {
      sink.done(bot, "place.offline");
      return false;
    }
    if (phase == 0) {
      before = extras.blockAt(bot, x, y, z);
      int result = bridge.place(bot, x, y, z);
      if (result < 0) {
        sink.done(bot, "extras.unsupported");
        return false;
      }
      if (result == 0) {
        sink.done(bot, "place.rejected", x, y, z);
        return false;
      }
      phase = 1;
      return true;
    }
    String after = extras.blockAt(bot, x, y, z);
    if (after == null) {
      // 读不回来(区块没加载 / 区域线程不允许跨区)时不下结论, 如实说没核对上。
      sink.done(bot, "place.unverified", x, y, z);
      return false;
    }
    if (before != null && before.equals(after)) {
      sink.done(bot, "place.failed", x, y, z);
      return false;
    }
    sink.done(bot, "place.ok", bot.name(), x, y, z, after);
    return false;
  }
}
