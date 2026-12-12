/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.folia;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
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
import run.cxtech.fakeplayer.bot.BotState;
import run.cxtech.fakeplayer.bot.Grave;
import run.cxtech.fakeplayer.command.CommandSpec;
import run.cxtech.fakeplayer.command.Commands;
import run.cxtech.fakeplayer.config.Settings;
import run.cxtech.fakeplayer.store.FileBotStore;
import run.cxtech.fakeplayer.core.FakePlayerCore;
import run.cxtech.fakeplayer.core.ServerVersion;
import run.cxtech.fakeplayer.core.VariantLoader;
import run.cxtech.fakeplayer.i18n.Messages;

/**
 * Folia / Lophine 接线层。
 *
 * <p>与 Paper 版的差别只有两处, 但都是要命的:
 *
 * <ol>
 *   <li>没有「主线程 tick 所有假人」这回事, 每个假人由自己的区域线程 tick, 所以 tick 入口换成 {@link
 *       FakePlayerCore#tickOne(Bot)}。
 *   <li>命令必须在能写目标世界的那条区域线程上执行 —— 就地创造假人、就地读写实体, 否则轻则数据错乱, 重则服务端直接把线程判违规。
 * </ol>
 */
public final class FoliaWire implements PluginWire {

  private final JavaPlugin plugin;

  public FoliaWire(Object plugin) {
    this.plugin = (JavaPlugin) plugin;
  }

  private FakePlayerCore core;
  private Messages messages;
  private FoliaScheduler scheduler;

  @Override
  public void enable(Object pluginRef) {
    plugin.saveDefaultConfig();
    Settings settings = FoliaConfig.settings(plugin.getConfig());
    messages = new Messages(settings.lang()).override(FoliaConfig.messages(plugin.getConfig()));

    scheduler = new FoliaScheduler(plugin);

    // 版本变体选择: 与 Paper / Spigot 包走同一套机制。Folia 目前只支持 26.x,
    // 清单里只有一条; 以后要支持更老的 Folia, 加一个变体模块和一行清单即可, 平台层不用动。
    // 版本不受支持时明确拒绝, 让服主看到原因, 而不是抛一堆 NoSuchMethodError。
    String mcVersion = ServerVersion.normalize(Bukkit.getBukkitVersion());
    StringBuilder report = new StringBuilder();
    BotBridge bridge;
    try {
      bridge = VariantLoader.bridge(mcVersion, "folia", new FoliaHost(plugin), scheduler, report);
    } catch (RuntimeException e) {
      plugin.getLogger().severe("本服务端版本不受支持, FakePlayer 不会加载: " + e.getMessage());
      plugin.getLogger().severe("支持范围见插件发布页; 当前服务端 " + Bukkit.getVersion());
      plugin.getServer().getPluginManager().disablePlugin(plugin);
      return;
    }
    plugin.getLogger().info(report.toString());

    core = new FakePlayerCore(settings, scheduler, bridge, messages, plugin.getLogger());
    core.policy(
        new run.cxtech.fakeplayer.config.PermissionPolicy(FoliaConfig.permissions(plugin.getConfig())));
    core.remote(FoliaConfig.scripts(plugin.getConfig()));
    FoliaExtras extras = new FoliaExtras(plugin, core, scheduler);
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

    // 每 tick 从 global region 扫一遍登记表, 把每个人的 tick 投到他自己的区域线程上去。
    // 投递本身只是一次任务入队, 50 个假人也就 50 次入队, 不构成开销。
    Bukkit.getGlobalRegionScheduler()
        .runAtFixedRate(
            plugin,
            task -> {
              // Folia 上没有「全局 tick 驱动所有假人」, TPS 采样与心跳(开服还原倒计时)
              // 都只能在这个全局任务里记一笔 —— tickAll 在 Folia 上根本不会被调用。
              core.heartbeat();
              core.sampleTick();
              for (Bot bot : core.bots()) {
                if (bot.state() != BotState.ONLINE) {
                  continue;
                }
                Bot target = bot;
                scheduler.atEntity(target.id(), () -> core.tickOne(target));
              }
            },
            1L,
            1L);

    watchLifecycle();

    plugin.getLogger()
        .info(
            "运行于区域化调度 ("
                + Bukkit.getName()
                + " / "
                + Bukkit.getVersion()
                + "), 假人 tick 与命令均按区域线程投递");
  }

  /**
   * 假人也会死(被怪打死、被别的插件 kill), 连接也可能掉。世界侧一旦发生这些, 登记表必须跟着清,
   * 否则 list 里会留下永远在线的幽灵条目, 同名再也建不出来。
   *
   * <p>区域化服务端上这两个事件都在该实体所属的区域线程上触发, 而登记表与预算表是并发安全的,
   * 所以这里直接改, 不用再往别处投递。只做记账, 不去世界侧回收实体。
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
    Actor actor = new FoliaActor(plugin, sender);
    if (args.length == 0) {
      help(actor, label);
      return true;
    }
    String sub = args[0];
    String[] rest = Arrays.copyOfRange(args, 1, args.length);
    CommandSpec spec = core.commands().get(sub);
    if (spec == null) {
      help(actor, label);
      return true;
    }
    route(
        actor,
        spec.name().toLowerCase(java.util.Locale.ROOT),
        rest,
        () -> {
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
        });
    return true;
  }

  /**
   * 把命令投到正确的区域线程上。
   *
   * <p>规则很简单, 但每条都有原因: spawn 要写目标位置的区块, 投到该区块所属区域; 涉及某个假人的命令投到该假人的区域;
   * 只读登记表的命令(list / kickall / help)就地执行。
   */
  private void route(Actor actor, String sub, String[] rest, Runnable dispatch) {
    // 这里收到的必须是主名: create / add / delete 这些别名如果不归一化, 就会落到 default 分支,
    // 在全局线程上直接 spawn, Folia 的 placeNewPlayer 会因为拿不到 RegionizedWorldData 而 NPE。
    switch (sub) {
      case "spawn" -> scheduler.atChunk(spawnWorldName(actor), spawnChunkX(actor), spawnChunkZ(actor), dispatch);
      case "respawn" -> {
        // 重生要写墓碑所在的区块, 投到那块区域去, 而不是投到执行者脚下。
        Grave grave = rest.length > 0 ? core.grave(rest[0]) : null;
        if (grave == null) {
          dispatch.run();
          return;
        }
        int cx = (int) Math.floor(grave.x()) >> 4;
        int cz = (int) Math.floor(grave.z()) >> 4;
        scheduler.atChunk(grave.world(), cx, cz, dispatch);
      }
      case "list", "kickall", "killall", "distance", "reload", "version" -> dispatch.run();
      default -> {
        String target = rest.length > 0 ? rest[0] : null;
        if ("-s".equalsIgnoreCase(target) || "@s".equalsIgnoreCase(target)) {
          target = Commands.selectedFor(actor.id());
        }
        Bot bot = target == null ? null : core.registry().get(target);
        if (bot == null) {
          // 名字写错或者压根没给: 就地执行, 让公共层回「假人不在线」这种正常提示
          dispatch.run();
          return;
        }
        scheduler.atEntity(bot.id(), dispatch, dispatch);
      }
    }
  }

  private String spawnWorldName(Actor actor) {
    if (actor instanceof FoliaActor fa && fa.player() != null) {
      return fa.player().getWorld().getName();
    }
    return Bukkit.getWorlds().get(0).getName();
  }

  private double spawnX(Actor actor) {
    if (actor instanceof FoliaActor fa && fa.player() != null) {
      return fa.player().getLocation().getX();
    }
    World world = Bukkit.getWorlds().get(0);
    Location spawn = world.getSpawnLocation();
    return spawn.getX();
  }

  private double spawnZ(Actor actor) {
    if (actor instanceof FoliaActor fa && fa.player() != null) {
      return fa.player().getLocation().getZ();
    }
    World world = Bukkit.getWorlds().get(0);
    Location spawn = world.getSpawnLocation();
    return spawn.getZ();
  }

  private int spawnChunkX(Actor actor) {
    return (int) Math.floor(spawnX(actor)) >> 4;
  }

  private int spawnChunkZ(Actor actor) {
    return (int) Math.floor(spawnZ(actor)) >> 4;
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
    Actor actor = new FoliaActor(plugin, sender);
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
    for (Bot bot : core.bots()) {
      if (bot.name().toLowerCase(Locale.ROOT).startsWith(prefix)) {
        out.add(bot.name());
      }
    }
    return out;
  }
}
