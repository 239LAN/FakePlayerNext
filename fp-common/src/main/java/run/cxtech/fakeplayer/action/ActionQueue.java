/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action;

import java.util.ArrayDeque;
import java.util.Deque;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.bot.Bot;

/** 单假人的行为队列。命令线程投递, tick 线程消费; 队列本身只做轻量同步。 */
public final class ActionQueue {

  private final Deque<Action> queue = new ArrayDeque<>(4);
  private volatile Action current;
  private volatile String currentName = "";

  public void submit(Action action) {
    synchronized (queue) {
      queue.addLast(action);
    }
  }

  public void clear() {
    synchronized (queue) {
      queue.clear();
      current = null;
      currentName = "";
    }
  }

  public boolean busy() {
    if (current != null) {
      return true;
    }
    synchronized (queue) {
      return !queue.isEmpty();
    }
  }

  public String currentName() {
    return currentName;
  }

  /**
   * 推进当前动作。
   *
   * @return 本 tick 是否有动作被执行
   */
  public boolean tick(Bot bot, BotBridge bridge) {
    Action action = current;
    if (action == null) {
      synchronized (queue) {
        action = queue.pollFirst();
        current = action;
        currentName = action == null ? "" : action.name();
      }
    }
    if (action == null) {
      return false;
    }
    boolean keep;
    try {
      keep = action.tick(bot, bridge);
    } catch (RuntimeException e) {
      keep = false;
    }
    if (!keep) {
      synchronized (queue) {
        current = null;
        currentName = "";
      }
    }
    return true;
  }
}
