/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms.mc1211;

import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Host;
import run.cxtech.fakeplayer.api.NmsVariant;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.core.ServerVersion;

/**
 * 1.21.1 一档的变体入口。
 *
 * <p>覆盖 1.21 到 1.21.10: 这一代已经是四参 ServerPlayer + CommonListenerCookie,
 * 但注册表 id 仍叫 ResourceLocation, 出生点仍走 getSharedSpawnPos()。
 */
public final class Spigot1211Variant implements NmsVariant {

  /** 这一支的区间下限, 低于它的交给 1.20.1 变体。 */
  private static final String MIN = "1.21";

  /** 区间上限(不含), 1.21.11 起换成 Identifier, 交给下一档。 */
  private static final String MAX = "1.21.11";

  @Override
  public String id() {
    return "spigot-1.21.1";
  }

  @Override
  public boolean accepts(String mcVersion) {
    return !mcVersion.isEmpty()
        && ServerVersion.compare(mcVersion, MIN) >= 0
        && ServerVersion.compare(mcVersion, MAX) < 0;
  }

  @Override
  public BotBridge newBridge(Host host, Scheduler scheduler) {
    return new Spigot1211Bridge(scheduler, host.log());
  }
}
