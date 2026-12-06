/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.nms.mc1201;

import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Host;
import run.cxtech.fakeplayer.api.NmsVariant;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.core.ServerVersion;

/**
 * 1.20.1 一档的变体入口。
 *
 * <p>覆盖 1.20.x 全线: 这一代的 NMS 签名(三参 ServerPlayer、两参 placeNewPlayer、swing(hand))在 1.20 系内部没有再变。
 */
public final class Mc1201Variant implements NmsVariant {

  /** 这一支的区间下限, 低于它的交给 1.18.2 变体。 */
  private static final String MIN = "1.20";

  /** 区间上限(不含), 到达 1.21 就交给下一档。 */
  private static final String MAX = "1.21";

  @Override
  public String id() {
    return "paper-1.20.1";
  }

  @Override
  public boolean accepts(String mcVersion) {
    return !mcVersion.isEmpty()
        && ServerVersion.compare(mcVersion, MIN) >= 0
        && ServerVersion.compare(mcVersion, MAX) < 0;
  }

  @Override
  public BotBridge newBridge(Host host, Scheduler scheduler) {
    return new Mc1201Bridge(scheduler, host.log());
  }
}
