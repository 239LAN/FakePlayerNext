/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms.mc12111;

import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Host;
import run.cxtech.fakeplayer.api.NmsVariant;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.core.ServerVersion;

/**
 * 1.21.11 一档的变体入口。
 *
 * <p>这一代已经把 {@code ResourceLocation} 换成 {@code Identifier}、出生点换成 {@code LevelData#getRespawnData()},
 * 与 26.x 只剩挥手 API 等个别差别, 所以实现与 26.x 那一支几乎同构, 单独成模块只为贴住自己的 dev bundle。
 */
public final class Spigot12111Variant implements NmsVariant {

  /** 这一支的区间下限, 低于它的交给 1.21.1 变体。 */
  private static final String MIN = "1.21.11";

  /** 区间上限(不含), 到达这一代就交给 26.x 变体。 */
  private static final String MAX = "1.26";

  @Override
  public String id() {
    return "spigot-1.21.11";
  }

  @Override
  public boolean accepts(String mcVersion) {
    return !mcVersion.isEmpty()
        && ServerVersion.compare(mcVersion, MIN) >= 0
        && ServerVersion.compare(mcVersion, MAX) < 0;
  }

  @Override
  public BotBridge newBridge(Host host, Scheduler scheduler) {
    return new Spigot12111Bridge(scheduler, host.log());
  }
}
