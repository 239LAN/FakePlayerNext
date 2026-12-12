/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigot;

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
import run.cxtech.fakeplayer.api.PluginWire;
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
 * Spigot 接线层。
 *
 * <p>只做接线: 读配置、造调度器与桥、注册命令、每 tick 驱动核心。业务逻辑一律在 fp-common，
 * 这样 Spigot/Paper/Folia 三个包的行为天然一致，改动不用三处同步。
 */
public final class SpigotWire implements PluginWire {

  private final JavaPlugin plugin;

  public SpigotWire(Object plugin) {
    this.plugin = (JavaPlugin) plugin;
  }

  private FakePlayerCore core;
  private Messages messages;

  @Override
  public void enable(Object pluginRef) {
    plugin.saveDefaultConfig();
    Settings settings = SpigotConfig.settings(plugin.getConfig());
    messages = new Messages(settings.lang()).override(SpigotConfig.messages(plugin.getConfig()));

    // 版本变体选择: Spigot 三档 (1.21.1 / 1.21.11 / 26.x) 各有自己的 NMS 实现,
    // 发行包里并存, 这里只加载命中的那一个。版本不在支持范围时明确拒绝, 不抛一堆 NoSuchMethodError。
    String mcVersion = ServerVersion.normalize(Bukkit.getBukkitVersion());
    Scheduler scheduler = new SpigotScheduler(plugin);
    StringBuilder report = new StringBuilder();
    BotBridge bridge;
    try {
      bridge = VariantLoader.bridge(mcVersion, "spigot", new SpigotHost(plugin), scheduler, report);
    } catch (RuntimeException e) {
      plugin.getLogger().severe("本服务端版本不受支持, FakePlayer 不会加载: " + e.getMessage());
      plugin.getLogger().severe("支持范围见插件发布页; 当前服务端 " + Bukkit.getVersion());
      plugin.getServer().getPluginManager().disablePlugin(plugin);
      return;
    }
    plugin.getLogger().info(report.toString());

    core = new FakePlayerCore(settings, scheduler, bridge, messages, plugin.getLogger());
    core.policy(
        new run.cxtech.fakeplayer.config.PermissionPolicy(SpigotConfig.permissions(plugin.getConfig())));
    core.remote(SpigotConfig.scripts(plugin.getConfig()));
    SpigotExtras extras = new SpigotExtras(plugin, core);
    core.extras(extras);
    // 落盘: 假人的属性(皮肤、延迟、set 的开关)与每玩家默认配置都存到 data/ 下,
    // 开服时按存档把上次在线的假人拉回来。关掉 restore-on-start 就只保留属性、不自动上线。
    core.store(new FileBotStore(new File(plugin.getDataFolder(), "data"), plugin.getLogger()));
    if (plugin.getConfig().getBoolean("restore-on-start", true) && core.storedCount() > 0) {
      core.scheduleRestore(100L);
    }

    // 脚本目录: 命令只是编辑器, 源头始终是这里的 JSON 文件
    core.scripts(new run.cxtech.fakeplayer.script.ScriptStore(new File(plugin.getDataFolder(), "scripts"), plugin.getLogger()));
    Commands.install(core);

    // 每假人设置菜单(箱子界面)与拾取拦截: 三个 Bukkit 系平台共用同一份界面层。
    plugin.getServer().getPluginManager().registerEvents(extras.menuComponent(), plugin);
    plugin.getServer().getPluginManager().registerEvents(
        new run.cxtech.fakeplayer.ui.PickupGuard(core), plugin);

    PluginCommand command = plugin.getCommand("bot");
    if (command != null) {
      command.setExecutor((cmdSender, cmd, cmdLabel, cmdArgs) -> command(cmdSender, cmd, cmdLabel, cmdArgs));
      command.setTabCompleter((cmdSender, cmd, cmdAlias, cmdArgs) -> tab(cmdSender, cmd, cmdAlias, cmdArgs));
    } else {
      plugin.getLogger().severe("plugin.yml 里缺少 bot 命令声明, 命令不可用");
    }

    // Spigot 只有主线程调度器; 频率固定 1 tick, 人数多时由核心层的全局预算顺延, 不会拉高 MSPT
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
    plugin.getServer()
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
            plugin);
  }

  @Override
  public void disable() {
    if (core != null) {
      core.shutdown();
    }
  }

  @Override
  public boolean command(Object senderRef, Object commandRef, String label, String[] args) {
    CommandSender sender = (CommandSender) senderRef;
    if (core == null) {
      sender.sendMessage("§c插件尚未初始化完成");
      return true;
    }
    Actor actor = new SpigotActor(sender);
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
  public List<String> tab(Object senderRef, Object commandRef, String alias, String[] args) {
    CommandSender sender = (CommandSender) senderRef;
    List<String> out = new ArrayList<>();
    if (core == null) {
      return out;
    }
    Actor actor = new SpigotActor(sender);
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
