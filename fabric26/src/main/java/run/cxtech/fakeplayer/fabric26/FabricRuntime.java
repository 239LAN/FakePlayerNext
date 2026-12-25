/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.io.File;
import java.util.Arrays;
import java.util.logging.Logger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.server.MinecraftServer;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.command.CommandSpec;
import run.cxtech.fakeplayer.config.Settings;
import run.cxtech.fakeplayer.core.FakePlayerCore;
import run.cxtech.fakeplayer.fabric26.bridge.FabricBridge;
import run.cxtech.fakeplayer.i18n.Messages;
import run.cxtech.fakeplayer.store.FileBotStore;

/**
 * 服务端侧接线: 世界加载完成后建核心、注册命令, 之后每 tick 驱动一次。
 *
 * <p>Fabric 没有「插件启用」这一步, 所以这里的方法都由 MinecraftServer 的 Mixin 调用,
 * 而且全部跑在服务端主线程上。
 */
public final class FabricRuntime {

  private static final Logger LOG = Logger.getLogger("FakePlayerNext");
  private static FakePlayerCore core;

  /**
   * Commands 实例 → 它的 dispatcher。26.4 起 Commands 不再保存 dispatcher, 只能由
   * {@code CommandsMixin} 在构造时截下来, 按实例记在这里。
   */
  private static final java.util.Map<Object, CommandDispatcher<CommandSourceStack>> DISPATCHERS =
      new java.util.IdentityHashMap<>();

  private static FabricScheduler scheduler;
  private static Messages messages;

  private FabricRuntime() {}

  public static synchronized void start(MinecraftServer server) {
    if (core != null) {
      return;
    }
    if (server == null) {
      return;
    }
    try {
      // 遥测先装: 初始化本身失败(比如变体缺方法)是外面唯一能看到的信息。
      String dataFolder = new FabricHost(FabricMod.get(), LOG).dataFolder();
      FabricTelemetry.install(
          new File(dataFolder),
          LOG,
          net.fabricmc.loader.api.FabricLoader.getInstance()
              .getModContainer("fakeplayernext")
              .map(c -> c.getMetadata().getVersion().getFriendlyString())
              .orElse("unknown"));
      Settings settings = Settings.defaults();
      messages = new Messages(settings.lang());
      scheduler = new FabricScheduler(server);
      FabricHost host = new FabricHost(FabricMod.get(), LOG);
      FabricBridge bridge = new FabricBridge(server, scheduler, LOG);

      // 在线玩家名要打码(假人名由核心层自己登记)。
      run.cxtech.fakeplayer.telemetry.Telemetry.get()
          .names(
              () -> {
                java.util.List<String> names = new java.util.ArrayList<>();
                for (net.minecraft.server.level.ServerPlayer player :
                    server.getPlayerList().getPlayers()) {
                  names.add(player.getGameProfile().name());
                }
                return names;
              });
      core = new FakePlayerCore(settings, scheduler, bridge, messages, LOG);
      core.policy(new run.cxtech.fakeplayer.config.PermissionPolicy());
      core.extras(new FabricExtras(server, core));
      core.store(new FileBotStore(new File(host.dataFolder(), "data"), LOG));
      core.scripts(
          new run.cxtech.fakeplayer.script.ScriptStore(new java.io.File(host.dataFolder(), "scripts"), LOG));
      core.remote(FabricScripts.load(new java.io.File(host.dataFolder()), LOG));
      run.cxtech.fakeplayer.command.Commands.install(core);

      if (core.storedCount() > 0) {
        core.scheduleRestore(100L);
      }
      CommandDispatcher<CommandSourceStack> dispatcher;
      synchronized (DISPATCHERS) {
        dispatcher = DISPATCHERS.get(server.getCommands());
      }
      if (dispatcher == null || dispatcher.getRoot().getChild("bot") == null) {
        LOG.warning("FakePlayerNext 没能把 /bot 挂进服务端命令表, 该命令将不可用");
      }
      LOG.info("FakePlayerNext 已挂到 Fabric 服务端 (26.4.1), 命令 /bot");
    } catch (Throwable broken) {
      LOG.log(java.util.logging.Level.SEVERE, "FakePlayerNext 初始化失败, 不会启用", broken);
      run.cxtech.fakeplayer.telemetry.Telemetry.get().capture("fabric-start", null, broken);
      core = null;
    }
  }

  /** 每个 tick 一次: 先跑固定周期任务, 再驱动全部假人。 */
  public static void tick() {
    if (core == null) {
      return;
    }
    scheduler.tickRepeating();
    core.tickAll();
  }

  public static void stop() {
    FakePlayerCore current = core;
    core = null;
    // 关服收尾: 删心跳(否则下次开局会被当成崩溃), 并把重复指纹的汇总发掉。
    run.cxtech.fakeplayer.telemetry.Telemetry.get().shutdown();
    if (current != null) {
      try {
        current.shutdown();
      } catch (RuntimeException e) {
        LOG.log(java.util.logging.Level.WARNING, "关服时停止假人出错", e);
      }
    }
  }

  /**
   * Commands 构造时被 {@code CommandsMixin} 回调: 记下这一份 dispatcher, 并立刻把 /bot 挂进去。
   *
   * <p>必须在这里挂, 不能等服务端起来再挂: 26.4 起 Commands 构造完就用当时的命令树
   * 建好 ParseBox / SuggestionBox, 之后再往 dispatcher 里加的节点不会出现在解析树里 ——
   * 命令"注册成功了"却永远匹配不上。所以挂载时机只能是构造里 Consumer 跑完之后、ParseBox 建好之前。
   *
   * <p>顺带覆盖 /reload —— 重载会重建 Commands 与 dispatcher, 截到新的那一份就再挂一次 /bot。
   */
  public static void onDispatcher(Object commands, CommandDispatcher<CommandSourceStack> dispatcher) {
    synchronized (DISPATCHERS) {
      DISPATCHERS.put(commands, dispatcher);
    }
    registerInto(dispatcher);
  }

  /**
   * 只挂一个贪婪字符串参数: 分发、别名、权限、用法提示全在公共层的 CommandDispatcher 里,
   * 这里再拆一遍等于把同一套规则写两份。1 级权限(管理员)才能用。
   */
  private static void registerInto(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        LiteralArgumentBuilder.<CommandSourceStack>literal("bot")
            // 26.4 起节点上的权限谓词必须是 PermissionProviderCheck —— 命令树要按它重建解析树,
            // 随手写的 lambda 会在 SuggestionBox 建树时被拒 (Unsupported predicate)。
            .requires(
                new net.minecraft.server.permissions.PermissionProviderCheck<CommandSourceStack>(
                    new net.minecraft.server.permissions.PermissionCheck.Require(
                        net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
            .then(
                RequiredArgumentBuilder.<CommandSourceStack, String>argument(
                        "args", StringArgument.greedyString())
                    .executes(
                        ctx ->
                            execute(
                                ctx.getSource(),
                                StringArgument.getString(ctx, "args")))));
  }

  private static int execute(CommandSourceStack source, String line) {
    FakePlayerCore current = core;
    if (current == null) {
      source.sendSystemMessage(net.minecraft.network.chat.Component.literal("§cFakePlayer 尚未初始化"));
      return 0;
    }
    Actor actor = new FabricActor(source);
    String[] parts = line.trim().split("\\s+");
    if (parts.length == 0 || parts[0].isEmpty()) {
      help(actor, "bot");
      return 1;
    }
    String sub = parts[0];
    String[] rest = Arrays.copyOfRange(parts, 1, parts.length);
    CommandSpec spec = current.commands().get(sub);
    boolean handled =
        current
            .commands()
            .dispatch(
                actor,
                sub,
                rest,
                () -> actor.send(messages.get("usage", "/bot " + (spec == null ? "" : spec.usage()))));
    if (!handled) {
      help(actor, "bot");
    }
    return 1;
  }

  private static void help(Actor actor, String label) {
    actor.send(messages.get("help.header"));
    for (String name : core.commands().names()) {
      CommandSpec spec = core.commands().get(name);
      if (spec == null) {
        continue;
      }
      if (!spec.permission().isEmpty() && !actor.hasPermission(spec.permission())) {
        continue;
      }
      actor.send("§7/" + label + " " + spec.usage());
    }
  }
}
