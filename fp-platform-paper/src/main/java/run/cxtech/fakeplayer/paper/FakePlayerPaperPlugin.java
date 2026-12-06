/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.paper;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.command.CommandSpec;
import run.cxtech.fakeplayer.command.Commands;
import run.cxtech.fakeplayer.config.Settings;
import run.cxtech.fakeplayer.store.FileBotStore;
import run.cxtech.fakeplayer.core.FakePlayerCore;
import run.cxtech.fakeplayer.core.ServerVersion;
import run.cxtech.fakeplayer.core.VariantLoader;
import run.cxtech.fakeplayer.i18n.Messages;

/**
 * Paper 入口。
 *
 * <p>这里只做接线: 读配置、造 Scheduler 与 BotBridge、注册命令、每 tick 驱动核心。 所有业务逻辑都在 fp-common, 平台层不允许自己再写一套。
 */
public final class FakePlayerPaperPlugin extends JavaPlugin implements TabCompleter {

  private FakePlayerCore core;
  private Messages messages;

  @Override
  public void onEnable() {
    saveDefaultConfig();
    Settings settings = PaperConfig.settings(getConfig());
    messages = new Messages(settings.lang()).override(PaperConfig.messages(getConfig()));

    // 版本变体选择: 发行包里带着多个版本的 NMS 实现, 这里只加载命中的那一个。
    // 版本不受支持时明确拒绝, 让服主看到原因, 而不是抛一堆 NoSuchMethodError。
    String mcVersion = ServerVersion.normalize(Bukkit.getBukkitVersion());
    Scheduler scheduler = PaperSchedulers.create(this, mcVersion);
    StringBuilder report = new StringBuilder();
    BotBridge bridge;
    try {
      bridge = VariantLoader.bridge(mcVersion, new PaperHost(this), scheduler, report);
    } catch (RuntimeException e) {
      getLogger().severe("本服务端版本不受支持, FakePlayer 不会加载: " + e.getMessage());
      getLogger().severe("支持范围见插件发布页; 当前服务端 " + Bukkit.getVersion());
      getServer().getPluginManager().disablePlugin(this);
      return;
    }
    getLogger().info(report.toString());

    core = new FakePlayerCore(settings, scheduler, bridge, messages, getLogger());
    PaperExtras extras = new PaperExtras(this, core);
    core.extras(extras);
    // 落盘: 假人的属性(皮肤、延迟、set 的开关)与每玩家默认配置都存到 data/ 下,
    // 开服时按存档把上次在线的假人拉回来。关掉 restore-on-start 就只保留属性、不自动上线。
    core.store(new FileBotStore(new File(getDataFolder(), "data"), getLogger()));
    if (getConfig().getBoolean("restore-on-start", true) && core.storedCount() > 0) {
      core.scheduleRestore(100L);
    }

    Commands.install(core);

    // 每假人设置菜单(箱子界面)与拾取拦截: 三个 Bukkit 系平台共用同一份界面层。
    getServer().getPluginManager().registerEvents(extras.menuComponent(), this);
    getServer().getPluginManager().registerEvents(
        new run.cxtech.fakeplayer.ui.PickupGuard(core), this);

    PluginCommand command = getCommand("fakeplayer");
    if (command != null) {
      command.setExecutor(this);
      command.setTabCompleter(this);
    } else {
      getLogger().severe("plugin.yml 里缺少 fakeplayer 命令声明, 命令不可用");
    }

    // 固定 1 tick 一次; 人数再多也不会拉长 tick, 因为核心层有全局预算。
    // 走调度抽象而不是直接调服务端 API: 1.18.2 上根本没有 GlobalRegionScheduler。
    scheduler.repeating(1L, core::tickAll);

    watchLifecycle();
  }

  /**
   * 假人也会死(被怪打死、被别的插件 kill), 连接也可能掉。世界侧一旦发生这些, 登记表必须跟着清,
   * 否则 list 里会留下永远在线的幽灵条目, 同名再也建不出来。
   *
   * <p>只做记账, 不去世界侧回收实体 —— 实体已经被服务端拿走了。
   */
  private void watchLifecycle() {
    getServer()
        .getPluginManager()
        .registerEvents(
            new Listener() {
              @EventHandler
              public void onDeath(PlayerDeathEvent event) {
                if (core != null && core.registry().get(event.getEntity().getName()) != null) {
                  core.onBotDeath(event.getEntity().getName());
                }
              }

              @EventHandler
              public void onQuit(PlayerQuitEvent event) {
                gone(event.getPlayer().getName(), "下线");
              }

              private void gone(String name, String reason) {
                if (core != null && core.registry().get(name) != null) {
                  core.onBotGone(name, reason);
                }
              }
            },
            this);
  }

  @Override
  public void onDisable() {
    if (core != null) {
      core.shutdown();
    }
  }

  @Override
  public boolean onCommand(
      CommandSender sender, Command command, String label, String[] args) {
    if (core == null) {
      sender.sendMessage("§c插件尚未初始化完成");
      return true;
    }
    Actor actor = new PaperActor(sender);
    if (args.length == 0) {
      help(actor, label);
      return true;
    }
    String sub = args[0];
    String[] rest = Arrays.copyOfRange(args, 1, args.length);
    CommandSpec spec = core.commands().get(sub);
    boolean handled =
        core.commands()
            .dispatch(
                actor,
                sub,
                rest,
                () -> actor.send(messages.get("usage", "/" + label + " " + spec.usage())));
    if (!handled) {
      help(actor, label);
    }
    return true;
  }

  private void help(Actor actor, String label) {
    actor.send(messages.get("help.header"));
    for (String name : core.commands().names()) {
      CommandSpec spec = core.commands().get(name);
      if (spec == null) {
        continue;
      }
      if (!spec.permission().isEmpty() && !actor.hasPermission(spec.permission())) {
        continue;
      }
      actor.send("§7/" + label + " " + spec.usage().replaceFirst("^fp\\s*", ""));
    }
  }

  @Override
  public List<String> onTabComplete(
      CommandSender sender, Command command, String alias, String[] args) {
    List<String> out = new ArrayList<>();
    if (core == null) {
      return out;
    }
    Actor actor = new PaperActor(sender);
    if (args.length <= 1) {
      String prefix = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
      for (String name : core.commands().completions()) {
        CommandSpec spec = core.commands().get(name);
        if (spec == null) {
          continue;
        }
        if (!spec.permission().isEmpty() && !actor.hasPermission(spec.permission())) {
          continue;
        }
        if (name.startsWith(prefix)) {
          out.add(name);
        }
      }
      return out;
    }
    String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
    for (Bot bot : core.registry().all()) {
      if (bot.name().toLowerCase(Locale.ROOT).startsWith(prefix)) {
        out.add(bot.name());
      }
    }
    return out;
  }
}
