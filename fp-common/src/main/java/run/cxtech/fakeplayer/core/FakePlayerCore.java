/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import run.cxtech.fakeplayer.action.Budget;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.BotExtras;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.BotRegistry;
import run.cxtech.fakeplayer.bot.BotState;
import run.cxtech.fakeplayer.bot.Grave;
import run.cxtech.fakeplayer.bot.NameRules;
import run.cxtech.fakeplayer.bot.SpawnRequest;
import run.cxtech.fakeplayer.command.CommandDispatcher;
import run.cxtech.fakeplayer.config.PermissionPolicy;
import run.cxtech.fakeplayer.config.Settings;
import run.cxtech.fakeplayer.i18n.Messages;
import run.cxtech.fakeplayer.store.BotStore;
import run.cxtech.fakeplayer.telemetry.Telemetry;

/**
 * 核心编排: 创建/注销的单一入口、每 tick 的预算调度、命令表。
 *
 * <p>平台模块只做三件事: 提供 Scheduler、提供 BotBridge、每 tick 调一次 {@link #tickAll()}。 其余逻辑全部在这里, 四个平台共用。
 */
public final class FakePlayerCore {

  /** reload 会换掉整份配置, 所以不是 final; 读多写极少, volatile 足够。 */
  private volatile Settings settings;

  private final Scheduler scheduler;
  private final BotBridge bridge;
  private final Messages messages;
  private final Logger log;
  private final BotRegistry registry = new BotRegistry();
  private final CommandDispatcher commands = new CommandDispatcher();
  private final Budget budget;
  private final Map<UUID, Budget> budgets = new ConcurrentHashMap<>();

  /** 下线假人的墓碑: 同名重建用, 只留最近一小批。 */
  private final Map<String, Grave> graves = new ConcurrentHashMap<>();

  /** 平台侧的玩家语义能力面(状态/击杀/传送/姿态/说话/命令); 未接线时为空实现。 */
  private volatile BotExtras extras = BotExtras.NONE;
  private final AtomicLong ticks = new AtomicLong();
  private final AtomicLong tickErrors = new AtomicLong();

  /** TPS 采样, 三个平台共用一份。 */
  private final Tps tps = new Tps();

  /** 自动睡醒的节流表: 每个假人最多每秒查一次世界时间。 */
  private final Map<UUID, Long> autoSleepChecks = new ConcurrentHashMap<>();

  /**
   * 伪造延迟的续期节流表: 每 500 毫秒往连接上写回一次。
   *
   * <p>服务端在收到 keep-alive 回应、玩家列表刷新、以及在部分分支上每次 tick 结束时都会重算延迟,
   * 写一次就撒手不管的话, 客户端看到的数字会跳回真实值(假人没有真实往返, 一般是 0 或 -1)。
   */
  private final Map<UUID, Long> pingChecks = new ConcurrentHashMap<>();

  /** 自动化的节流表: 无限饱食 / 自动补货 / 自动钓鱼 合计最多每秒跑一次。 */
  private final Map<UUID, Long> maintainChecks = new ConcurrentHashMap<>();

  /**
   * 热键栏上一次的快照(每格材质名, 空槽为 null)。
   *
   * <p>自动补货要用它: 物品用尽之后槽位是空的, 光看现在的背包不知道这一格原来放的是什么,
   * 也就不知道该补什么。
   */
  private final Map<UUID, java.util.List<String>> hotbarMemory = new ConcurrentHashMap<>();

  /** 自动钓鱼的每假人状态机。 */
  private final Map<UUID, FishState> fishStates = new ConcurrentHashMap<>();

  /** 自动钓鱼的等待时长随机源; 只用私有实例, 不碰全局随机。 */
  private final Random fishRandom = new Random();

  /**
   * 落盘入口。默认空实现: 没接线时插件照常跑, 只是关服不记得任何假人。
   */
  private volatile BotStore store = BotStore.NONE;

  /** 存档里的假人记录(键为规范化名字), 与 store 的内容保持一致。 */
  private final Map<String, Map<String, String>> storedBots = new ConcurrentHashMap<>();

  /** 存档里的每玩家默认配置(键为规范化玩家名)。 */
  private final Map<String, Map<String, String>> playerPrefs = new ConcurrentHashMap<>();

  /**
   * 开服还原的倒计时(tick)。<=0 表示不还原。
   *
   * <p>不用「目标 tick 号」是因为取不到: 区域化服务端在 onEnable 阶段还没有正在 tick 的区域,
   * Folia 上读当前 tick 会直接抛 No currently ticking region。倒计时只用 tickAll 自己数,
   * 不依赖任何平台时间源, 三个平台同一套。
   */
  private volatile int restoreCountdown = -1;

  /** 脚本目录, 由平台层给出数据目录后建好; 为空时脚本命令回「不可用」。 */
  private volatile run.cxtech.fakeplayer.script.ScriptStore scripts;

  /** 命令准入档位, 由平台层按 config.yml 建好后塞进来。 */
  private volatile PermissionPolicy policy = new PermissionPolicy();

  /** 远程脚本开关与限额, 由平台层按配置建好; 默认值即「URL 关、脚本 ID 开」。 */
  private volatile run.cxtech.fakeplayer.config.ScriptRemoteConfig remote =
      run.cxtech.fakeplayer.config.ScriptRemoteConfig.defaults();

  /** 还原重试次数。Folia 上开服头几秒目标区域可能还没开始 tick, 创建会失败, 隔几秒再试一次就好。 */
  private volatile int restoreAttempts;

  /** 上一轮还原里失败的个数, 由 restoreAll 填写。 */
  private volatile int restoreFailures;

  public FakePlayerCore(
      Settings settings, Scheduler scheduler, BotBridge bridge, Messages messages, Logger log) {
    this.settings = settings;
    this.scheduler = scheduler;
    this.bridge = bridge;
    this.messages = messages;
    this.log = log;
    this.budget = new Budget(settings.tickBudgetNanos());
    // 出站文本里的假人名要换成 P1/P2: 名字本身可能就是服主的朋友, 但不换成代号又对不上"谁触发的"。
    Telemetry.get()
        .names(
            () -> {
              java.util.List<String> names = new java.util.ArrayList<>();
              for (Bot bot : registry.all()) {
                names.add(bot.name());
              }
              return names;
            });
  }

  public Settings settings() { return settings; }

  public PermissionPolicy policy() { return policy; }

  public run.cxtech.fakeplayer.config.ScriptRemoteConfig remote() { return remote; }

  /** reload 用: 换一份远程脚本配置。 */
  public void remote(run.cxtech.fakeplayer.config.ScriptRemoteConfig value) {
    if (value != null) {
      this.remote = value;
    }
  }

  public run.cxtech.fakeplayer.script.ScriptStore scripts() { return scripts; }

  public void scripts(run.cxtech.fakeplayer.script.ScriptStore value) { this.scripts = value; }

  /** reload 用: 换一份档位, 同时同步到分发器。 */
  public void policy(PermissionPolicy value) {
    if (value != null) {
      this.policy = value;
      this.commands.policy(value);
    }
  }

  /** reload 用: 整份替换。 */
  public void settings(Settings value) {
    if (value != null) {
      this.settings = value;
    }
  }

  public BotExtras extras() { return extras; }

  public void extras(BotExtras value) {
    this.extras = value == null ? BotExtras.NONE : value;
  }

  /** 取同名墓碑(下线假人的位置记录); 没有则返回 null。 */
  public Grave grave(String name) {
    return name == null ? null : graves.get(NameRules.key(name));
  }

  /** 记一块墓碑; 超过 256 条时按时间清掉最旧的一批, 防止长期运行无限增长。 */
  private void markGrave(Bot bot) {
    graves.put(NameRules.key(bot.name()), new Grave(bot));
    if (graves.size() <= 256) {
      return;
    }
    Grave oldest = null;
    String oldestKey = null;
    for (Map.Entry<String, Grave> e : graves.entrySet()) {
      if (oldest == null || e.getValue().at() < oldest.at()) {
        oldest = e.getValue();
        oldestKey = e.getKey();
      }
    }
    if (oldestKey != null) {
      graves.remove(oldestKey);
    }
  }
  public Scheduler scheduler() { return scheduler; }
  public BotBridge bridge() { return bridge; }
  public Messages messages() { return messages; }
  public BotRegistry registry() { return registry; }
  public CommandDispatcher commands() { return commands; }
  public Logger log() { return log; }

  /**
   * 接线落盘后端, 并把存档读进内存。
   *
   * <p>重载配置时会再调一次: 只是重新读文件, 内存里正在跑的假人不受影响。
   */
  public void store(BotStore value) {
    this.store = value == null ? BotStore.NONE : value;
    storedBots.clear();
    storedBots.putAll(this.store.loadBots());
    playerPrefs.clear();
    playerPrefs.putAll(this.store.loadPrefs());
  }

  public BotStore store() { return store; }

  /** 存档里是否记得这个假人(下线重连、重启还原都靠它)。 */
  public boolean known(String name) {
    return name != null && storedBots.containsKey(NameRules.key(name));
  }

  /** 存档里的假人条数。 */
  public int storedCount() { return storedBots.size(); }

  /**
   * 把这个假人的当前状态写进存档。
   *
   * <p>只在假人在线时写: 已经下线的人再被写一次, 会把「最后一次在线」的坐标覆盖成下线后的残留。
   * 写完立即落盘 —— 这些操作都是人手一条命令, 频率低到不用攒批, 攒了反而怕进程被杀丢数据。
   */
  public void persist(Bot bot) {
    if (bot != null && bot.online()) {
      save(bot, true);
    }
  }

  private void save(Bot bot, boolean restore) {
    if (bot == null) {
      return;
    }
    Map<String, String> f = new java.util.LinkedHashMap<>();
    f.put("name", bot.name());
    f.put("creator", bot.creator());
    f.put("world", bot.world());
    f.put("x", String.valueOf(bot.x()));
    f.put("y", String.valueOf(bot.y()));
    f.put("z", String.valueOf(bot.z()));
    f.put("yaw", String.valueOf(bot.yaw()));
    f.put("pitch", String.valueOf(bot.pitch()));
    f.put("skin", bot.skinValue() == null ? "" : bot.skinValue());
    f.put("skin-signature", bot.skinSignature() == null ? "" : bot.skinSignature());
    f.put("ping", String.valueOf(bot.fakePing()));
    f.put("autosleep", bot.autoSleep() ? "1" : "0");
    f.put("paused", bot.paused() ? "1" : "0");
    // restore=1 表示「下次开服把这个人拉回来」: 正常开服时所有人都是 1, 手动踢出时写成 0。
    f.put("restore", restore ? "1" : "0");
    bot.traits().write(f);
    String key = NameRules.key(bot.name());
    storedBots.put(key, f);
    store.saveBot(key, f);
    store.flush();
  }

  /** 每玩家默认配置; 没有配置时返回空表, 不是 null, 省得调用方到处判空。 */
  public Map<String, String> prefs(String player) {
    Map<String, String> p = player == null ? null : playerPrefs.get(NameRules.key(player));
    return p == null ? new java.util.LinkedHashMap<String, String>() : new java.util.LinkedHashMap<>(p);
  }

  /** 改一项默认配置并落盘。 */
  public void pref(String player, String key, String value) {
    if (player == null || key == null) {
      return;
    }
    String name = NameRules.key(player);
    Map<String, String> p = playerPrefs.get(name);
    if (p == null) {
      p = new java.util.LinkedHashMap<>();
      playerPrefs.put(name, p);
    }
    if (value == null) {
      p.remove(key);
    } else {
      p.put(key, value);
    }
    store.savePrefs(name, p);
    store.flush();
  }

  /** 清空某个玩家的默认配置。 */
  public void clearPrefs(String player) {
    if (player == null) {
      return;
    }
    String name = NameRules.key(player);
    Map<String, String> p = playerPrefs.get(name);
    if (p != null) {
      p.clear();
      store.savePrefs(name, p);
      store.flush();
    }
  }


  /**
   * 创建假人。调用方必须保证当前线程可以写世界(主线程 / 目标区块所属区域线程)。
   *
   * @return null 表示成功, 否则返回消息键
   */
  public String spawn(SpawnRequest req) {
    if (!NameRules.valid(req.name())) {
      return "spawn.bad-name";
    }
    if (registry.get(req.name()) != null || bridge.exists(req.name())) {
      return "spawn.exists";
    }
    if (settings.maxBotsPerPlayer() > 0
        && registry.countByCreator(req.creator()) >= settings.maxBotsPerPlayer()) {
      return "spawn.limit";
    }

    Bot bot = new Bot(UUID.randomUUID(), req.name(), req.creator());
    bot.at(req.world(), req.x(), req.y(), req.z(), req.yaw(), req.pitch());
    // 顺序有讲究: 先套每玩家默认配置(新建假人的初始开关), 再用这个假人自己的存档覆盖 ——
    // 存档记的是「上次下线时的样子」, 比默认配置更具体。
    applyPrefs(bot);
    applyStored(bot);
    if (registry.add(bot) == null) {
      return "spawn.exists";
    }

    bot.state(BotState.SPAWNING);
    boolean ok;
    try {
      ok = bridge.spawn(bot);
    } catch (RuntimeException e) {
      log.log(Level.WARNING, "创建假人 " + req.name() + " 时异常", e);
      ok = false;
    }
    if (!ok) {
      registry.remove(req.name());
      bot.state(BotState.OFFLINE);
      return "spawn.failed";
    }

    bot.state(BotState.ONLINE);
    bot.onlineSince(scheduler.currentTick());
    applyTraits(bot);
    return null;
  }

  /** 套用每玩家默认配置: 只影响新建与重生的假人, 不回头改已经在跑的。 */
  private void applyPrefs(Bot bot) {
    Map<String, String> p = playerPrefs.get(NameRules.key(bot.creator()));
    if (p == null || p.isEmpty()) {
      return;
    }
    // 值有两种写法: 命令层写的是 on/off, 存档文件里手改的可能写 1/0。两种都认。
    String auto = p.get("autosleep");
    if (auto != null) {
      bot.autoSleep(on(auto));
    }
    String tick = p.get("tick");
    if (tick != null) {
      bot.paused(!on(tick));
    }
    String invincible = p.get("invincible");
    if (invincible != null) {
      bot.traits().invulnerable(on(invincible));
    }
    String invisible = p.get("invisible");
    if (invisible != null) {
      bot.traits().invisible(on(invisible));
    }
    String speed = p.get("speed");
    if (speed != null) {
      try {
        bot.traits().walkSpeed(Float.parseFloat(speed));
      } catch (NumberFormatException ignored) {
        // 配置被手改成非数字: 用原版速度
      }
    }
  }

  /** 存档里的布尔: on / 1 / true 都算开, 其余算关。 */
  private static boolean on(String raw) {
    return "1".equals(raw) || "on".equalsIgnoreCase(raw) || "true".equalsIgnoreCase(raw);
  }

  /** 用存档覆盖这个假人的属性; 没有存档就什么都不做。 */
  private void applyStored(Bot bot) {
    Map<String, String> rec = storedBots.get(NameRules.key(bot.name()));
    if (rec == null) {
      return;
    }
    String skin = rec.get("skin");
    if (skin != null && !skin.isEmpty()) {
      bot.skin(skin, rec.get("skin-signature"));
    }
    String ping = rec.get("ping");
    if (ping != null) {
      try {
        int value = Integer.parseInt(ping);
        if (value >= 0 && value <= 3000) {
          bot.fakePing(value);
        }
      } catch (NumberFormatException ignored) {
        // 存档被手改成非数字: 保持不伪装
      }
    }
    String auto = rec.get("autosleep");
    if (auto != null) {
      bot.autoSleep(on(auto));
    }
    String paused = rec.get("paused");
    if (paused != null) {
      bot.paused(on(paused));
    }
    bot.traits().read(rec);
  }

  /**
   * 把属性贴到实体上。
   *
   * <p>只贴偏离默认值的那几项: 无敌、碰撞、发光之类的默认值本来就是服务端的默认值, 多写一次只是徒增一次包。
   * 平台不支持时静默跳过 —— 存下来的属性还在, 换到支持的平台上照样生效。
   */
  private void applyTraits(Bot bot) {
    try {
      if (bot.traits().invulnerable()) {
        extras.invulnerable(bot, true);
      }
      if (!bot.traits().collidable()) {
        extras.collidable(bot, false);
      }
      if (bot.traits().glowing()) {
        extras.glowing(bot, true);
      }
      if (bot.traits().invisible()) {
        extras.invisible(bot, true);
      }
      if (bot.traits().flying()) {
        extras.flying(bot, true);
      }
      if (bot.traits().walkSpeed() != run.cxtech.fakeplayer.bot.Traits.DEFAULT_WALK_SPEED) {
        extras.walkSpeed(bot, bot.traits().walkSpeed());
      }
    } catch (RuntimeException e) {
      log.log(Level.FINE, "还原假人 " + bot.name() + " 的属性时出错", e);
    }
  }

  /**
   * 安排开服还原: 在 delayTicks 之后把存档里标记要回来的假人拉起来。
   *
   * <p>不直接调用 spawn: 插件 enable 时世界往往还没加载完, 立刻建人会落在未加载的区块上。
   * 交给 tick 路径统一处理, 也就不用给 Scheduler 加一个「延迟一次」的接口。
   */
  public void scheduleRestore(long delayTicks) {
    this.restoreCountdown = (int) Math.max(1L, delayTicks);
  }

  /** 单次开服还原最多重试几轮。 */
  private static final int MAX_RESTORE_ATTEMPTS = 5;

  /** 重试间隔(tick), 5 秒: 给世界与目标区域留出真正开始 tick 的时间。 */
  private static final int RESTORE_RETRY_TICKS = 100;

  /**
   * 把存档里标记为「开服要回来」的假人逐个拉起来。
   *
   * <p>每个假人按存档坐标投递到所在区块的调度线程 —— 区域化服务端上必须这样, 否则写世界的那一步
   * 会从错误的线程发生。单个失败只记日志, 不中断其余。
   *
   * @return 计划还原的个数(不等于成功数, 成功与否看日志)
   */
  public int restoreAll() {
    List<Map<String, String>> pending = new ArrayList<>();
    for (Map<String, String> rec : storedBots.values()) {
      if (rec != null && "1".equals(rec.get("restore"))) {
        pending.add(rec);
      }
    }
    int planned = 0;
    restoreFailures = 0;
    for (final Map<String, String> rec : pending) {
      final SpawnRequest req = requestOf(rec);
      if (req == null) {
        log.warning("存档里的记录不完整, 跳过: " + rec.get("name"));
        continue;
      }
      planned++;
      scheduler.atChunk(
          req.world(),
          (int) Math.floor(req.x()) >> 4,
          (int) Math.floor(req.z()) >> 4,
          new Runnable() {
            @Override
            public void run() {
              String err = spawn(req);
              if (err != null) {
                restoreFailures++;
                log.warning("按存档还原假人 " + req.name() + " 失败: " + messages.get(err, req.name()));
              } else {
                log.info("已按存档还原假人 " + req.name() + " 于 " + req.world() + " "
                    + (int) req.x() + " " + (int) req.y() + " " + (int) req.z());
              }
            }
          });
    }
    return planned;
  }

  /** 存档记录转 SpawnRequest; 缺关键字段返回 null。 */
  private static SpawnRequest requestOf(Map<String, String> rec) {
    try {
      String name = rec.get("name");
      String world = rec.get("world");
      if (name == null || world == null || !NameRules.valid(name)) {
        return null;
      }
      String creator = rec.get("creator");
      return new SpawnRequest(
          name,
          creator == null || creator.isEmpty() ? name : creator,
          world,
          Double.parseDouble(rec.get("x")),
          Double.parseDouble(rec.get("y")),
          Double.parseDouble(rec.get("z")),
          Float.parseFloat(rec.get("yaw")),
          Float.parseFloat(rec.get("pitch")));
    } catch (RuntimeException e) {
      return null;
    }
  }

  /** 注销假人; onDone 在真正下线后执行(可能在区域线程上)。 */
  public void kick(Bot bot, Runnable onDone) {
    if (bot.state() == BotState.DESPAWNING || bot.state() == BotState.OFFLINE) {
      return;
    }
    // 先留墓碑再下线: 下线后 Bot 对象会被移出登记表, 位置就只剩这份记录。
    markGrave(bot);
    // 手动踢出的人不该在下次开服时自己回来: restore 写 0, 但属性(皮肤、延迟、属性开关)照样留着,
    // 同名重建时能接着用。
    save(bot, false);
    bot.state(BotState.DESPAWNING);
    bot.actions().clear();
    bridge.despawn(
        bot,
        () -> {
          bot.state(BotState.OFFLINE);
          registry.remove(bot.name());
          budgets.remove(bot.id());
          autoSleepChecks.remove(bot.id());
          pingChecks.remove(bot.id());
          maintainChecks.remove(bot.id());
          hotbarMemory.remove(bot.id());
          fishStates.remove(bot.id());
          if (onDone != null) {
            onDone.run();
          }
        });
  }

  public void kickAll(Runnable onDone) {
    List<Bot> bots = new ArrayList<>(registry.all());
    if (bots.isEmpty()) {
      if (onDone != null) {
        onDone.run();
      }
      return;
    }
    AtomicLong left = new AtomicLong(bots.size());
    Runnable dec =
        () -> {
          if (left.decrementAndGet() == 0 && onDone != null) {
            onDone.run();
          }
        };
    bots.forEach(b -> kick(b, dec));
  }

  /**
   * 心跳: 目前只负责开服还原的倒计时。
   *
   * <p>为什么单独一个方法: 传统服务端每 tick 调一次 {@link #tickAll()}, Folia 则是在全局任务里扫登记表、
   * 按实体投递 {@link #tickOne(Bot)}。倒计时若只写在 tickAll 里, Folia 上永远走不到, 开服还原等于没做
   * (第十五轮实测踩到)。两边都调这一个入口即可。
   */
  public void heartbeat() {
    int countdown = restoreCountdown;
    if (countdown <= 0) {
      return;
    }
    countdown--;
    restoreCountdown = countdown;
    if (countdown == 0) {
      restoreCountdown = -1;
      int planned = restoreAll();
      if (planned > 0) {
        log.info("开服还原: " + planned + " 个假人按存档恢复");
      }
      if (restoreFailures > 0 && restoreAttempts < MAX_RESTORE_ATTEMPTS) {
        restoreAttempts++;
        restoreCountdown = RESTORE_RETRY_TICKS;
        log.info(
            "还原有 " + restoreFailures + " 个失败, " + (RESTORE_RETRY_TICKS / 20) + " 秒后重试(第 "
                + restoreAttempts + " 次)");
      }
    }
  }

  /**
   * 每 tick 调度。所有假人共享一个时间预算, 用超了就顺延, 保证人数多时 MSPT 不炸。
   */
  public void tickAll() {
    long started = System.nanoTime();
    try {
      tickOnce();
    } catch (RuntimeException e) {
      // 单假人的异常在 tickOnce 里已经兜住了, 能漏到这里的都是编排层的故障(登记表、预算、存档)。
      Telemetry.get().capture("tick", "tickAll", e, registry.size());
      throw e;
    } finally {
      // 每 tick 的耗时只在这个入口量: Folia 的 tickOne 是按人分的, 量它没有意义。
      Telemetry telemetry = Telemetry.get();
      // 前 200 tick 不报: 开服时的区块加载和存档还原本来就会拖长 tick, 那不是故障,
      // 拿它当"性能异常"上报只会让接收端被每台机器的每次重启各刷一条。
      if (telemetry.enabled() && ticks.get() > 200L) {
        telemetry.slowTick((System.nanoTime() - started) / 1_000_000L, registry.size());
      }
    }
  }

  /** tickAll 的实际内容, 抽出来只为让耗时统计能把整个方法包住。 */
  private void tickOnce() {
    ticks.incrementAndGet();
    tps.sample();
    heartbeat();
    Collection<Bot> snapshot = registry.all();
    int size = snapshot.size();
    if (size == 0) {
      return;
    }
    budget.reset();
    Bot[] bots = snapshot.toArray(new Bot[0]);
    int start = budget.nextCursor(size);
    for (int i = 0; i < size; i++) {
      Bot bot = bots[(start + i) % size];
      if (bot.state() != BotState.ONLINE) {
        continue;
      }
      if (bot.paused()) {
        // 推理暂停的假人不占预算: 它这 tick 什么都不做, 没有理由挤掉别人的时间片。
        // 自动化(饱食/补货/钓鱼)与自动睡醒同属「后台维护」, 暂停推理也照常跑。
        autoSleep(bot);
        keepPing(bot);
        maintain(bot);
        continue;
      }
      if (budget.exhausted()) {
        break;
      }
      autoSleep(bot);
      keepPing(bot);
      maintain(bot);
      long begin = System.nanoTime();
      try {
        bridge.tick(bot);
        bot.actions().tick(bot, bridge);
      } catch (RuntimeException e) {
        long count = tickErrors.incrementAndGet();
        if (count <= 3 || count % 600 == 0) {
          log.log(Level.WARNING, "假人 " + bot.name() + " tick 异常(累计 " + count + " 次)", e);
        }
      }
      budget.take(System.nanoTime() - begin);
    }
  }

  /**
   * 自动睡醒: 天黑就近躺下, 天亮自己起来。
   *
   * <p>每个假人最多每秒查一次: 世界时间变化是分钟级的, 每 tick 查一遍纯属浪费,
   * 而且 extras 那边要摸实体, 频率低一点对区域线程也友好。
   *
   * <p>只在 tick 路径里调用 —— 那时候手上正好是能碰这个实体的线程; 命令线程不能直接调。
   */
  private void autoSleep(Bot bot) {
    if (!bot.autoSleep()) {
      return;
    }
    long now = System.currentTimeMillis();
    Long last = autoSleepChecks.get(bot.id());
    if (last != null && now - last < 1000L) {
      return;
    }
    autoSleepChecks.put(bot.id(), now);

    long time = extras.dayTime(bot);
    if (time < 0L) {
      // 平台读不到时间: 关掉开关, 免得每秒白问一次。
      bot.autoSleep(false);
      return;
    }
    boolean night = time >= 13000L && time < 23000L;
    boolean sleeping = extras.sleeping(bot);
    if (night && !sleeping) {
      extras.sleep(bot);
    } else if (!night && sleeping) {
      extras.wakeup(bot);
    }
  }

  /**
   * 伪造延迟的续期。
   *
   * <p>只在 tick 路径里调用 —— 写延迟要碰连接对象, 那是实体线程的东西。
   * 间隔 500 毫秒是折中: 再密纯属浪费, 再疏客户端 tab 上会看到数字偶尔跳一下。
   */
  private void keepPing(Bot bot) {
    int fake = bot.fakePing();
    if (fake < 0) {
      return;
    }
    long now = System.currentTimeMillis();
    Long last = pingChecks.get(bot.id());
    if (last != null && now - last < 500L) {
      return;
    }
    pingChecks.put(bot.id(), now);
    bridge.setPing(bot, fake);
  }

  /** 供区域化服务端在全局任务里单独驱动 TPS 采样(Folia 上 tickOne 是按人分的, 没有全局 tick 入口)。 */  public void sampleTick() {
    tps.sample();
  }

  /** 三个窗口的 TPS(1m/5m/15m), 数据不够的窗口为 -1。 */
  public double[] tps() {
    return tps.averages();
  }

  /** 累计采样 tick 数。 */
  public long tpsSamples() {
    return tps.total();
  }

  public long ticks() { return ticks.get(); }

  /**
   * 单个假人的 tick, 供区域化服务端使用。
   *
   * <p>Folia / Lophine 上没有「一条主线程 tick 全部假人」这回事: 每个假人的实体状态只能在自己所属的区域线程上碰。
   * 因此改成一人一任务, 由平台层把任务投递到各自的区域线程; 预算也随之从「全局共享」改成「每人一份」,
   * 这样某个区域上的假人再慢也只吃自己那份, 不会拖累别的区域。
   */
  public void tickOne(Bot bot) {
    if (bot.state() != BotState.ONLINE) {
      return;
    }
    autoSleep(bot);
    keepPing(bot);
    maintain(bot);
    if (bot.paused()) {
      return;
    }
    Budget slice = budgets.computeIfAbsent(bot.id(), id -> new Budget(settings.tickBudgetNanos()));
    slice.reset();
    long begin = System.nanoTime();
    try {
      bridge.tick(bot);
      bot.actions().tick(bot, bridge);
    } catch (RuntimeException e) {
      long count = tickErrors.incrementAndGet();
      if (count <= 3 || count % 600 == 0) {
        log.log(Level.WARNING, "假人 " + bot.name() + " tick 异常(累计 " + count + " 次)", e);
      }
    } finally {
      slice.take(System.nanoTime() - begin);
    }
  }

  /**
   * 后台自动化: 无限饱食、自动补货、自动钓鱼。
   *
   * <p>每个假人每秒最多跑一次 —— 三件事都要摸实体, 每秒一次对区域线程足够友好, 而它们的效果
   * (饥饿值、耐久、鱼)本来也不是按 tick 计的。
   *
   * <p>只在 tick 路径里调用: 那时手上正好是能碰这个实体的线程。
   */
  private void maintain(Bot bot) {
    long now = System.currentTimeMillis();
    Long last = maintainChecks.get(bot.id());
    if (last != null && now - last < 1000L) {
      return;
    }
    maintainChecks.put(bot.id(), now);
    if (bot.traits().pickup()) {
      int taken = extras.pickupNearby(bot, 1.5D);
      if (taken > 0) {
        log.info("拾取: 假人 " + bot.name() + " 捡到 " + taken + " 件");
      }
    }
    if (bot.traits().infiniteFood() && !extras.feed(bot)) {
      // 平台做不到就关掉, 免得每秒白问一次。
      bot.traits().infiniteFood(false);
      log.info("无限饱食: 假人 " + bot.name() + " 设置失败, 已关闭");
    }
    if (bot.traits().autoRestock()) {
      restock(bot);
    }
    autoFish(bot, now);
  }

  /**
   * 自动补货一次。
   *
   * <p>先拿上一次的快照问平台: 「这几格里原来有东西, 现在没了或快碎了, 从背包补一份同类的」。
   * 补完再重新记账, 下一次比较的是补货之后的背包。
   */
  private void restock(Bot bot) {
    java.util.List<String> current = extras.hotbar(bot);
    if (current == null) {
      hotbarMemory.remove(bot.id());
      return;
    }
    java.util.List<String> last = hotbarMemory.get(bot.id());
    if (last != null) {
      int moved = extras.restock(bot, last);
      if (moved > 0) {
        log.info("自动补货: 假人 " + bot.name() + " 补上 " + moved + " 格");
        current = extras.hotbar(bot);
      }
    }
    if (current != null) {
      hotbarMemory.put(bot.id(), current);
    }
  }

  /** 自动钓鱼的状态机: 0 = 待抛竿, 1 = 已抛竿等咬钩。 */
  private static final class FishState {
    int phase;
    long due;
    boolean warned;
  }

  /**
   * 自动钓鱼: 抛竿 → 等一段随机时间 → 收竿 → 结算战利品。
   *
   * <p>咬钩与否在原版是客户端判定的(客户端看到浮标下沉才收竿, 服务端只做粗校验), 假人没有客户端,
   * 所以这里按原版等待区间自己计时, 收竿后按原版战利品权重结算。抛竿与收竿都是真的:
   * 走物品使用逻辑, 服务器里会真的出现浮标实体。
   */
  private void autoFish(Bot bot, long now) {
    if (!bot.traits().autoFish()) {
      fishStates.remove(bot.id());
      return;
    }
    FishState st = fishStates.computeIfAbsent(bot.id(), id -> new FishState());
    if (st.phase == 0) {
      if (now < st.due) {
        return;
      }
      java.util.List<String> bar = extras.hotbar(bot);
      if (bar == null) {
        return;
      }
      int rod = -1;
      for (int i = 0; i < bar.size() && i < 9; i++) {
        String name = bar.get(i);
        if (name != null && name.endsWith("fishing_rod")) {
          rod = i;
          break;
        }
      }
      if (rod < 0) {
        warnFish(bot, st, "手上没有鱼竿");
        return;
      }
      if (!extras.nearWater(bot, 6)) {
        warnFish(bot, st, "附近没有水");
        return;
      }
      st.warned = false;
      extras.hold(bot, rod);
      if (bridge.useItem(bot) != 1) {
        // 26.x 之前的档位没有物品使用入口: 直接关掉, 免得每秒重试一次。
        bot.traits().autoFish(false);
        fishStates.remove(bot.id());
        log.info("自动钓鱼: 假人 " + bot.name() + " 所在服务端版本不支持, 已关闭");
        return;
      }
      st.phase = 1;
      st.due = now + 4000L + fishRandom.nextInt(16000);
      return;
    }
    if (now < st.due) {
      return;
    }
    bridge.useItem(bot);
    String loot = rollLoot();
    if (extras.give(bot, loot, 1) < 0) {
      fishStates.remove(bot.id());
      return;
    }
    log.info("自动钓鱼: 假人 " + bot.name() + " 钓到 " + loot);
    st.phase = 0;
    st.due = now + 1500L + fishRandom.nextInt(2500);
  }

  /** 同一类提示只说一次: 没鱼竿/没水会持续成立, 每秒刷一行日志没有意义。 */
  private void warnFish(Bot bot, FishState st, String reason) {
    if (!st.warned) {
      st.warned = true;
      log.info("自动钓鱼: 假人 " + bot.name() + " " + reason + ", 暂时挂起");
    }
  }

  /** 原版钓鱼战利品的近似权重: 鳕鱼 55、鲑鱼 25、河豚 12、热带鱼 8, 另有 10% 杂物。 */
  private String rollLoot() {
    int roll = fishRandom.nextInt(110);
    if (roll < 55) {
      return "minecraft:cod";
    }
    if (roll < 80) {
      return "minecraft:salmon";
    }
    if (roll < 92) {
      return "minecraft:pufferfish";
    }
    if (roll < 100) {
      return "minecraft:tropical_fish";
    }
    String[] junk = {"minecraft:leather", "minecraft:bone", "minecraft:string", "minecraft:bowl"};
    return junk[fishRandom.nextInt(junk.length)];
  }

  /** 供平台层按名字前缀补全用。 */
  public Collection<Bot> bots() {
    return registry.all();
  }

  /**
   * 假人死了。死亡时服务端只是把实体从世界里拿掉, ServerPlayer 还留在玩家列表里(等客户端点重生),
   * 所以不能只清登记表: 必须走一遍正常注销把那个 ServerPlayer 摘掉, 否则同名再也建不出来,
   * 列表里也会一直挂着一个点不动的死号。
   */
  public void onBotDeath(String name) {
    Bot bot = registry.get(name);
    if (bot == null) {
      return;
    }
    log.info("假人 " + bot.name() + " 死亡, 正在注销");
    kick(bot, null);
  }

  /**
   * 假人的连接已经没了(掉线、被其它插件移走)。此时世界侧实体也不在了, 只清登记表就够了。
   *
   * <p>Folia 系上这个回调来自实体所属区域线程, 登记表与预算表本身并发安全, 可以直接改。
   */
  public void onBotGone(String name, String reason) {
    Bot bot = registry.get(name);
    if (bot == null) {
      return;
    }
    markGrave(bot);
    // 掉线/被别的插件移走的假人, 下次开服该回来; 但「我们正在主动下线」(DESPAWNING) 的不算 ——
    // 那是踢出或死亡, 人已经被有意撤掉了, 再拉回来就是诈尸。这个分支一定会被走到:
    // 平台侧 despawn 会触发玩家退出事件, 事件里回头调 onBotGone。
    save(bot, bot.state() != BotState.DESPAWNING);
    bot.actions().clear();
    bot.state(BotState.OFFLINE);
    registry.remove(bot.name());
    budgets.remove(bot.id());
    log.info("假人 " + bot.name() + " " + reason + ", 已从登记表移除");
  }

  /** 关服: 记账清理 + 写盘点, 世界侧回收由平台层在各自允许的时机处理。 */
  public void shutdown() {
    for (Bot bot : registry.all()) {
      // 关服时还在线的假人, 下次开服要按原样回来, 所以这里必须写 restore=1 并落盘。
      save(bot, true);
      bot.actions().clear();
      bot.state(BotState.OFFLINE);
    }
    store.flush();
  }
}
