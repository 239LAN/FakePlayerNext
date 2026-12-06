/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.mojmap;

import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Host;
import run.cxtech.fakeplayer.api.NmsVariant;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.core.ServerVersion;

/**
 * 当前主线版本 (26.x) 的变体入口。
 *
 * <p>Mojang 映射在 26.x 这一代是新命名 (Identifier / identifier()), 与 1.21.x 的 ResourceLocation 不是同一套,
 * 因此这一支独立成模块, 不跟老版本混写。
 */
public final class MojmapVariant implements NmsVariant {

  /** 这一支覆盖的最低版本, 低于它的交给 1.21.x 变体。 */
  private static final String MIN = "26";

  @Override
  public String id() {
    return "mojmap-26.x";
  }

  @Override
  public boolean accepts(String mcVersion) {
    return !mcVersion.isEmpty() && ServerVersion.compare(mcVersion, MIN) >= 0;
  }

  @Override
  public BotBridge newBridge(Host host, Scheduler scheduler) {
    return new MojmapBridge(scheduler, host.log());
  }
}
