/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import net.fabricmc.api.ModInitializer;

/**
 * Fabric 入口。
 *
 * <p>这里只做一件事: 把自己登记成 Host。真正的接线发生在服务端世界加载完成之后 ——
 * Fabric 上没有一个「插件启用」的时刻, 那时候玩家列表、世界、命令表都还不存在,
 * 所以由 {@link run.cxtech.fakeplayer.fabric26.mixin.MinecraftServerMixin} 在 MinecraftServer#loadLevel
 * 结束时回调 {@link FabricRuntime#start}。
 */
public final class FabricMod implements ModInitializer {

  private static FabricMod instance;

  public static FabricMod get() {
    return instance;
  }

  @Override
  public void onInitialize() {
    instance = this;
  }
}
