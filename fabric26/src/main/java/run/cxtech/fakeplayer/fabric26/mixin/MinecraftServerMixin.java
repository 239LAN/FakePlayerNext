/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26.mixin;

import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import run.cxtech.fakeplayer.fabric26.FabricRuntime;

/**
 * 服务端生命周期钩子。
 *
 * <p>Fabric 没有 Bukkit 的 onEnable/onDisable, 也没有「插件被启用时世界已就绪」这回事: 入口跑得太早,
 * 那时候玩家列表、世界、命令表都还是空的。所以钩在 loadLevel 之后(世界与命令表齐了)起核心,
 * tickServer 开头驱动假人, stopServer 开头收尾。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

  @Inject(method = "loadLevel", at = @At("RETURN"))
  private void fakeplayer$afterLevelLoaded(CallbackInfo info) {
    FabricRuntime.start((MinecraftServer) (Object) this);
  }

  @Inject(method = "tickServer", at = @At("HEAD"))
  private void fakeplayer$tick(BooleanSupplier hasTimeLeft, CallbackInfo info) {
    FabricRuntime.tick();
  }

  @Inject(method = "stopServer", at = @At("HEAD"))
  private void fakeplayer$stop(CallbackInfo info) {
    FabricRuntime.stop();
  }
}
