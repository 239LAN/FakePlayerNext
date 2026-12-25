/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26.mixin;

import com.mojang.brigadier.CommandDispatcher;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import run.cxtech.fakeplayer.fabric26.FabricRuntime;

/**
 * 命令表钩子。
 *
 * <p>26.4 把 Commands 改成了「构造时收一个 Consumer, 由它把命令注册进 dispatcher」, 不再像 26.3 那样
 * 挂着 getDispatcher()。于是想在服务端装 /bot, 只能在 Commands 构造的一瞬间把 dispatcher 截下来:
 * 这里把构造里那次 Consumer#accept 改道, 先照原样喂给它, 再把 dispatcher 交给 FabricRuntime。
 *
 * <p>顺带覆盖 /reload —— 重载会重建 Commands 与 dispatcher, 截到新的那一份就再注册一次 /bot。
 */
@Mixin(net.minecraft.commands.Commands.class)
public abstract class CommandsMixin {

  @Redirect(
      method = "<init>",
      at =
          @At(
              value = "INVOKE",
              target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
  private void fakeplayer$captureDispatcher(
      Consumer<CommandDispatcher<CommandSourceStack>> consumer, Object dispatcher) {
    consumer.accept((CommandDispatcher<CommandSourceStack>) dispatcher);
    FabricRuntime.onDispatcher(this, (CommandDispatcher<CommandSourceStack>) dispatcher);
  }
}
