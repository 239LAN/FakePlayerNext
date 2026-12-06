/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms;

import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Host;
import run.cxtech.fakeplayer.api.NmsVariant;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.core.ServerVersion;

/**
 * Spigot 26.x 一档的变体入口。
 *
 * <p>26.x 起 Spigot 服务端内部已经是 Mojang 类名与成员名, 与 Paper 的 NMS 层同名同签, 所以这一档的实现就是
 * {@link SpigotBridge} 本身, 不需要再分叉。更老的档 (1.21.1 / 1.21.11) 有自己的模块, 见 variants.txt。
 */
public final class SpigotVariant implements NmsVariant {

  private static final String MIN = "26";

  @Override
  public String id() {
    return "spigot-26.x";
  }

  @Override
  public boolean accepts(String mcVersion) {
    return !mcVersion.isEmpty() && ServerVersion.compare(mcVersion, MIN) >= 0;
  }

  @Override
  public BotBridge newBridge(Host host, Scheduler scheduler) {
    return new SpigotBridge(scheduler, host.log());
  }
}
