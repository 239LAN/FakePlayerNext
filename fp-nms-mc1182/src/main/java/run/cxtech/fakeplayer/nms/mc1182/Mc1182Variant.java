/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.nms.mc1182;

import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Host;
import run.cxtech.fakeplayer.api.NmsVariant;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.core.ServerVersion;

/** Minecraft 1.18.2 一档的变体入口。 */
public final class Mc1182Variant implements NmsVariant {

  @Override
  public String id() {
    return "paper-1.18.2";
  }

  @Override
  public boolean accepts(String mcVersion) {
    return !mcVersion.isEmpty()
        && ServerVersion.compare(mcVersion, "1.18") >= 0
        && ServerVersion.compare(mcVersion, "1.20") < 0;
  }

  @Override
  public BotBridge newBridge(Host host, Scheduler scheduler) {
    return new Mc1182Bridge(scheduler, host.log());
  }
}
