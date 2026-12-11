/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import java.io.File;
import java.util.Arrays;
import java.util.logging.Logger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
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
      core.extras(new FabricExtras(server, core));
      core.store(new FileBotStore(new File(host.dataFolder(), "data"), LOG));
      run.cxtech.fakeplayer.command.Commands.install(core);
      register(server);

      if (core.storedCount() > 0) {
        core.scheduleRestore(100L);
      }
      LOG.info("FakePlayerNext 已挂到 Fabric 服务端 (26.3), 命令 /bot");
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
   * 注册 /bot 与 /fakeplayer。
   *
   * <p>只挂一个贪婪字符串参数: 分发、别名、权限、用法提示全在公共层的 CommandDispatcher 里,
   * 这里再拆一遍等于把同一套规则写两份。1 级权限(管理员)才能用。
   */
  private static void register(MinecraftServer server) {
    CommandNode<CommandSourceStack> root =
        server
            .getCommands()
            .getDispatcher()
            .register(
                LiteralArgumentBuilder.<CommandSourceStack>literal("bot")
                    .requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                    .then(
                        RequiredArgumentBuilder.<CommandSourceStack, String>argument(
                                "args", StringArgumentType.greedyString())
                            .executes(
                                ctx ->
                                    execute(
                                        ctx.getSource(),
                                        StringArgumentType.getString(ctx, "args")))));
    server
        .getCommands()
        .getDispatcher()
        .register(
            LiteralArgumentBuilder.<CommandSourceStack>literal("fakeplayer")
                .requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                .redirect(root));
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
