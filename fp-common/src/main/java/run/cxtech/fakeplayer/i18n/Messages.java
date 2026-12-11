/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.i18n;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 消息表: {} 占位符, 缺失键原样返回键名, 便于发现漏翻。
 *
 * <p>内置 zh_CN 与 en_US 两份; 配置文件里的覆盖项单独存一份, 切语言时不会被冲掉。
 * 不放进 enum / 资源包: 公共层要跟着 1.12.2 分发, 读 jar 里的文件会把简单事做复杂。
 */
public final class Messages {

  public static final String ZH_CN = "zh_CN";
  public static final String EN_US = "en_US";

  /** 内置语言表, 键是规范化后的语言代码。 */
  private static final Map<String, Map<String, String>> BUILTIN = new HashMap<>();

  static {
    BUILTIN.put(ZH_CN, zh());
    BUILTIN.put(EN_US, en());
  }

  /** 当前生效的整张表(内置 + 覆盖)。 */
  private final Map<String, String> table = new HashMap<>();

  /** 配置文件里的覆盖项, 切语言后重新贴回去。 */
  private final Map<String, String> overrides = new HashMap<>();

  private volatile String locale;

  public Messages() {
    this(ZH_CN);
  }

  public Messages(String locale) {
    setLocale(locale);
  }

  /** 当前语言代码。 */
  public String locale() {
    return locale;
  }

  /** 内置语言代码列表, 已排序。 */
  public static List<String> available() {
    List<String> out = new ArrayList<>(BUILTIN.keySet());
    Collections.sort(out);
    return out;
  }

  /**
   * 规范化语言代码: zh / zh-cn / ZH_CN / zh-Hans 都归到 zh_CN, en / en-us 归到 en_US。
   *
   * <p>返回 null 表示这个语言没有内置表 —— 调用方据此回一句「不支持」, 而不是悄悄退回中文,
   * 否则服主改半天配置还以为生效了。
   */
  public static String normalizeLocale(String code) {
    if (code == null || code.trim().isEmpty()) {
      return null;
    }
    String key = code.trim().replace('-', '_').toLowerCase(Locale.ROOT);
    if (key.startsWith("zh")) {
      return ZH_CN;
    }
    if (key.startsWith("en")) {
      return EN_US;
    }
    return null;
  }

  /** 切换语言; 不支持返回 false, 当前语言不变。 */
  public boolean setLocale(String code) {
    String norm = normalizeLocale(code);
    if (norm == null) {
      return false;
    }
    synchronized (table) {
      table.clear();
      Map<String, String> builtin = BUILTIN.get(norm);
      if (builtin != null) {
        table.putAll(builtin);
      }
      table.putAll(overrides);
      locale = norm;
    }
    return true;
  }

  /** 贴一层配置覆盖; 不影响当前语言的内置表。 */
  public Messages override(Map<String, String> overrides) {
    if (overrides != null && !overrides.isEmpty()) {
      synchronized (table) {
        this.overrides.putAll(overrides);
        table.putAll(overrides);
      }
    }
    return this;
  }

  public String raw(String key) {
    synchronized (table) {
      String value = table.get(key);
      return value != null ? value : key;
    }
  }

  public String get(String key, Object... args) {
    String raw = raw(key);
    if (args == null || args.length == 0) {
      return raw;
    }
    String out = raw;
    for (int i = 0; i < args.length; i++) {
      out = out.replace("{" + i + "}", String.valueOf(args[i]));
    }
    return out;
  }

  private static Map<String, String> zh() {
    Map<String, String> t = new HashMap<>();
    t.put("prefix", "§7[§b假人§7] §r");
    t.put("spawn.ok", "已创建假人 §b{0}§r, 位置 {1} {2} {3}");
    t.put("spawn.exists", "§c已存在同名玩家: {0}");
    t.put("spawn.bad-name", "§c名字不合法: 3-16 位字母数字下划线");
    t.put("spawn.failed", "§c创建失败, 详见控制台日志");
    t.put("spawn.limit", "§c已达到假人上限 {0}");
    t.put("kick.ok", "§7已踢出假人 §b{0}§7, 正在下线…");
    t.put("kick.done", "§7假人 §b{0}§7 已下线");
    t.put("kick.none", "§c找不到假人: {0}");
    t.put("kickall.none", "§7当前没有在线假人");
    t.put("kickall.ok", "§7正在踢出 {0} 个假人…");
    t.put("kickall.done", "§7已踢出 {0} 个假人");
    t.put("list.header", "§7在线假人 §b{0}§7 个:");
    t.put("list.line", "§7- §b{0} §7世界 {1} §7坐标 {2} {3} {4} §7动作 {5}");
    t.put("list.paused", "§7- §b{0} §7世界 {1} §7坐标 {2} {3} {4} §7动作 {5} §8(推理已暂停)");
    t.put("rename.ok", "§7已改名: §b{0} §7→ §b{1}");
    t.put("rename.taken", "§c名字已被占用: {0}");
    t.put("attack.ok", "§7假人 §b{0} §7开始攻击 §b{1}");
    t.put("attack.offline", "§c该假人不在线: {0}");
    t.put("attack.no-target", "§c找不到目标实体: {0}");
    t.put("mine.ok", "§7假人 §b{0} §7开始挖掘 {1} {2} {3}");
    t.put("mine.bad-block", "§c该位置没有可挖掘的方块");
    t.put("use.ok", "§7假人 §b{0} §7执行使用动作");
    t.put("stop.ok", "§7已停止假人 §b{0}§7 的动作");
    t.put("look.ok", "§7假人 §b{0} §7视角设为 {1} / {2}");
    t.put("kill.ok", "§7已击杀假人 §b{0}");
    t.put("killall.ok", "§7正在击杀 §b{0}§7 个假人…");
    t.put("status.name", "§7假人 §b{0} §7世界 §b{1} §7坐标 {2} {3} {4}");
    t.put("status.vitals", "§7血量 §b{0} §7饥饿 §b{1} §7等级 §b{2}");
    t.put("status.net", "§7延迟 §b{0}ms §7模式 §b{1}");
    t.put("status.pose", "§7潜行 {0} §7疾跑 {1} §7状态 §b{2} §7在线 §b{3}§7 秒 §7朝向 {4} / {5}");
    t.put("status.tick", "§7推理 §b{0} §7自动睡醒 §b{1}");
    t.put("tick.on", "§7假人 §b{0} §7已恢复推理");
    t.put("tick.off", "§7假人 §b{0} §7已暂停推理");
    t.put("tick.all.on", "§7已恢复 §b{0}§7 个假人的推理");
    t.put("tick.all.off", "§7已暂停 §b{0}§7 个假人的推理");
    t.put("tick.none", "§7当前没有在线假人");
    t.put("autosleep.on", "§7假人 §b{0} §7开启自动睡醒");
    t.put("autosleep.off", "§7假人 §b{0} §7关闭自动睡醒");
    t.put("autosleep.all.on", "§7已为 §b{0}§7 个假人开启自动睡醒");
    t.put("autosleep.all.off", "§7已为 §b{0}§7 个假人关闭自动睡醒");
    t.put("autosleep.unsupported", "§c当前平台读不到世界时间, 自动睡醒不可用");
    t.put("tps.info", "§7TPS §b{0}§7 / §b{1}§7 / §b{2} §8(1m/5m/15m) §7| 假人 §b{3} §7| 采样 §b{4} §7tick");
    t.put("tps.cold", "§7TPS 还在采样, 攒够 1 秒再看");
    t.put("lang.ok", "§7界面语言已切换为 §b{0}");
    t.put("lang.show", "§7当前语言 §b{0}§7, 可用: {1}");
    t.put("lang.bad", "§c没有这个语言: {0}§c, 可用: {1}");
    t.put("tp.ok", "§7已传送假人 §b{0} §7到 §b{1} §7{2} {3} {4}");
    t.put("tp.failed", "§c传送失败: {0}");
    t.put("tp.console", "§c该命令需要玩家位置, 控制台无法执行");
    t.put("tphere.ok", "§7已把假人 §b{0} §7传送到 §b{1} §7身边");
    t.put("respawn.alive", "§c假人 §b{0} §c还在线, 不需要重生");
    t.put("respawn.none", "§c没有 §b{0} §c的下线记录");
    t.put("respawn.ok", "§7假人 §b{0} §7已在 {1} {2} {3} 重生");
    t.put("sneak.on", "§7假人 §b{0} §7开始潜行");
    t.put("sneak.off", "§7假人 §b{0} §7取消潜行");
    t.put("sprint.on", "§7假人 §b{0} §7开始疾跑");
    t.put("sprint.off", "§7假人 §b{0} §7停止疾跑");
    t.put("jump.ok", "§7假人 §b{0} §7跳了一下");
    t.put("say.ok", "§7假人 §b{0}§7: §f{1}");
    t.put("cmd.ok", "§7已让假人 §b{0} §7执行: §f{1}");
    t.put("distance.header", "§7在线假人 §b{0}§7 个(按距离排序):");
    t.put("distance.line", "§7- §b{0} §7距离 §b{1} §7坐标 {2} {3} {4}");
    t.put("invsee.header", "§7假人 §b{0}§7 的{1} §b{2}§7 件:");
    t.put("invsee.line", "§7- §f{0}");
    t.put("invsee.empty", "§7假人 §b{0}§7 的{1}是空的");
    t.put("invsee.ender", "末影箱");
    t.put("invsee.bag", "背包");
    t.put("drop.ok", "§7假人 §b{0} §7丢掉 §b{1}§7 件{2}");
    t.put("drop.nothing", "§c假人 §b{0} §c主手没有物品");
    t.put("drop.item", "物品");
    t.put("swap.ok", "§7假人 §b{0} §7已交换主副手");
    t.put("hold.ok", "§7假人 §b{0} §7主手换成第 §b{1}§7 格");
    t.put("hold.empty", "§c第 §b{0} §c格是空的");
    t.put("hold.bad-slot", "§c槽位必须是 0-8");
    t.put("turn.ok", "§7假人 §b{0} §7转向 {1} / {2}");
    t.put("sleep.ok", "§7假人 §b{0} §7睡下了");
    t.put("sleep.failed", "§c假人 §b{0} §c附近没有可用的床, 或无法入睡");
    t.put("wakeup.ok", "§7假人 §b{0} §7起来了");
    t.put("wakeup.none", "§c假人 §b{0} §c不在睡觉");
    t.put("select.ok", "§7已选中假人 §b{0}§7, 后续命令可用 §b-s §7代替名字");
    t.put("select.none", "§c找不到假人: {0}");
    t.put("select.show", "§7当前选中的假人: §b{0}");
    t.put("select.empty", "§7还没有选中假人, 用 §b/fp select <名字> §7选一个");
    t.put("move.ok", "§7假人 §b{0} §7开始向 §b{1} §7走 §b{2} §7格");
    t.put("move.bad-direction", "§c不认识的方向: {0}§c, 可用 n/s/e/w/ne/nw/se/sw/up/down/forward/back/left/right");
    t.put("move.bad-distance", "§c距离必须在 0 到 256 格之间");
    t.put("move.done", "§7假人 §b{0} §7已走到终点");
    t.put("move.blocked", "§c假人 §b{0} §c被方块挡住, 停下来了");
    t.put("move.stalled", "§c假人 §b{0} §c走不动了, 已停下");
    t.put("move.unsupported", "§c当前平台不支持位移");
    t.put("goto.ok", "§7假人 §b{0} §7前往 {1} {2} {3}: 路径 §b{4} §7步, 搜索 §b{5} §7个节点, 耗时 §b{6}§7ms");
    t.put("goto.none", "§c假人 §b{0} §c找不到通往目标的路径(搜索耗时 {1}ms)");
    t.put("goto.here", "§7假人 §b{0} §7已经在目标位置上");
    t.put("goto.too-far", "§c距离 {0} 格, 超过单次寻路上限 {1} 格");
    t.put("gotostop.ok", "§7已让假人 §b{0} §7停下");
    t.put("ride.ok", "§7假人 §b{0} §7骑上了 §b{1}");
    t.put("ride.off", "§7假人 §b{0} §7已从坐骑上下来");
    t.put("ride.none", "§c假人 §b{0} §c没有骑任何东西");
    t.put("ride.no-target", "§c找不到目标实体: {0}");
    t.put("ride.failed", "§c假人 §b{0} §c上不了 §b{1}");
    t.put("skin.ok", "§7假人 §b{0} §7已换皮肤, 来源 §b{1} §8(纹理值 {2} 字符)");
    t.put("skin.reset", "§7假人 §b{0} §7已恢复默认皮肤");
    t.put("skin.no-source", "§c找不到在线玩家 {0}§c, 读不到他的皮肤; 可以改用 value <纹理值> [签名]");
    t.put("skin.bad-value", "§c纹理值必须是 Base64 字符串, 长度 32 到 4096 字符");
    t.put("skin.failed", "§c换皮肤失败: 假人可能已经下线");
    t.put("skin.unsupported", "§c当前服务端版本不支持换皮肤(该 NMS 变体未实现)");
    t.put("skin.source-player", "在线玩家 {0}");
    t.put("skin.source-value", "手工纹理值");
    t.put("skin.custom", "自定义");
    t.put("skin.default", "默认");
    t.put("setping.ok", "§7假人 §b{0} §7延迟伪装为 §b{1}§7ms");
    t.put("setping.off", "§7假人 §b{0} §7延迟恢复真实值");
    t.put("setping.bad-value", "§c延迟必须是 0 到 3000 之间的整数毫秒");
    t.put("setping.failed", "§c写入延迟失败: 假人已下线, 或该服务端版本不支持");
    t.put("status.skin", "§7皮肤 §b{0} §7伪装延迟 §b{1}");
    t.put("none", "-");
    t.put("status.state", "§7睡觉 §b{0} §7骑乘 §b{1}");

    // 第十六轮: 每假人设置菜单与六项自动化
    t.put("status.settings", "§7拾取 {0} §7饱食∞ {1} §7补货 {2} §7钓鱼 {3} §7模拟距离 {4}");
    t.put("set.list2", "§7拾取 {0} §7| 饱食∞ {1} §7| 补货 {2} §7| 钓鱼 {3} §7| 模拟距离 {4}");
    t.put("menu.title", "§8假人设置 · {0}");
    t.put("menu.header", "§7假人 §b{0} §7的设置:");
    t.put("menu.line", "§7- §b{0} §8= §7{1}");
    t.put("menu.opened", "§7已打开假人 §b{0} §7的设置菜单");
    t.put("menu.close", "§c关闭菜单");
    t.put("menu.item.collide", "实体碰撞");
    t.put("menu.item.pickup", "拾取物品");
    t.put("menu.item.invincible", "无敌状态");
    t.put("menu.item.food", "无限饱食");
    t.put("menu.item.restock", "自动补货");
    t.put("menu.item.fish", "自动钓鱼");
    t.put("menu.item.simdist", "模拟距离");
    t.put("menu.lore.state", "§7当前: §b{0}");
    t.put("menu.lore.toggle", "§8点击切换");
    t.put("menu.lore.simdist", "§8点击切换 2/4/6/8/10/12/16/32, 再点回到跟随服务器");
    t.put("menu.follow", "跟随服务器");
    t.put("menu.chunks", "区块");
    t.put("menu.gone", "§c假人已下线, 菜单已关闭");
    t.put("menu.unsupported", "§c当前平台不支持图形菜单, 请用 /bot set 逐项设置");
    t.put("menu.console_hint", "§8控制台改设置: /bot set <名字> <键> <值>");
    t.put("menu.failed", "§c设置失败: 假人已下线, 或该服务端版本不支持");
    t.put("simdist.ok", "§7假人 §b{0} §7模拟距离设为 §b{1} §7区块");
    t.put("simdist.follow", "§7假人 §b{0} §7模拟距离恢复为跟随服务器");
    t.put("simdist.bad", "§c模拟距离必须是 2 到 32 之间的整数, 或 off");
    t.put("simdist.failed", "§c这个服务端没有可用的 per-player 模拟距离(Spigot 与 1.18.2 Paper 都不支持)");
    t.put("yes", "是");
    t.put("no", "否");
    t.put("reload.ok", "§7配置已重新加载");
    t.put("set.list", "§7假人 §b{0} §7属性: 无敌 {1} §7| 碰撞 {2} §7| 发光 {3} §7| 隐身 {4} §7| 飞行 {5} §7| 速度 {6}");
    t.put("set.ok", "§7假人 §b{0} §7的属性 §b{1} §7已设为 §b{2}");
    t.put("set.bad-key", "§c未知属性 {0}, 可用: invincible / collide / glow / invisible / fly / pickup / food / restock / fish / simdistance / speed");
    t.put("set.bad-value", "§c属性值不合法: 开关类用 on/off, 速度用 0.05 到 1.0");
    t.put("set.failed", "§c设置失败: 假人已下线, 或该服务端版本不支持");
    t.put("status.traits", "§7无敌 {0} §7碰撞 {1} §7发光 {2} §7隐身 {3} §7飞行 {4} §7速度 {5}");
    t.put("config.header", "§7玩家 §b{0} §7的假人默认配置:");
    t.put("config.line", "§7- §b{0} §8= §7{1}");
    t.put("config.empty", "§7玩家 §b{0} §7没有默认配置, 新建的假人一律用全局默认");
    t.put("config.note", "§8该玩家当前在线假人 {0} 个; 改动只影响之后新建或重生的假人");
    t.put("config.ok", "§7已设置 §b{0} §7的默认 §b{1} §8= §7{2}");
    t.put("config.reset", "§7已清空 §b{0} §7的假人默认配置");
    t.put("config.bad-key", "§c未知配置项, 可用: {0}");
    t.put("config.bad-value", "§c配置值不合法: 开关类用 on/off, 速度用 0.05 到 1.0");
    t.put("config.unset", "全局默认");
    t.put("reload.failed", "§c重新加载失败, 详见控制台日志");
    t.put("version.info", "§7FakePlayerNext §b{0} §7| 在线假人 §b{1}");
    t.put("extras.unsupported", "§c当前平台不支持该功能");
    t.put("usage", "§7用法: {0}");
    t.put("denied", "§c你没有权限执行该命令");
    t.put("on", "开");
    t.put("off", "关");
    t.put("help.header", "§7=== §b假人命令 §7===");
    return t;
  }

  private static Map<String, String> en() {
    Map<String, String> t = new HashMap<>();
    t.put("prefix", "§7[§bBots§7] §r");
    t.put("spawn.ok", "Spawned bot §b{0}§r at {1} {2} {3}");
    t.put("spawn.exists", "§cA player with that name already exists: {0}");
    t.put("spawn.bad-name", "§cInvalid name: 3-16 letters, digits or underscore");
    t.put("spawn.failed", "§cSpawn failed, see the console log");
    t.put("spawn.limit", "§cBot limit reached ({0})");
    t.put("kick.ok", "§7Kicking bot §b{0}§7…");
    t.put("kick.done", "§7Bot §b{0}§7 is offline");
    t.put("kick.none", "§cNo such bot: {0}");
    t.put("kickall.none", "§7No bots online");
    t.put("kickall.ok", "§7Kicking {0} bots…");
    t.put("kickall.done", "§7Kicked {0} bots");
    t.put("list.header", "§7Bots online: §b{0}");
    t.put("list.line", "§7- §b{0} §7world {1} §7at {2} {3} {4} §7action {5}");
    t.put("list.paused", "§7- §b{0} §7world {1} §7at {2} {3} {4} §7action {5} §8(ai paused)");
    t.put("rename.ok", "§7Renamed: §b{0} §7→ §b{1}");
    t.put("rename.taken", "§cThat name is taken: {0}");
    t.put("attack.ok", "§7Bot §b{0} §7attacks §b{1}");
    t.put("attack.offline", "§cBot is not online: {0}");
    t.put("attack.no-target", "§cNo such entity: {0}");
    t.put("mine.ok", "§7Bot §b{0} §7starts mining {1} {2} {3}");
    t.put("mine.bad-block", "§cNothing to mine there");
    t.put("use.ok", "§7Bot §b{0} §7used its hand");
    t.put("stop.ok", "§7Stopped the action of §b{0}");
    t.put("look.ok", "§7Bot §b{0} §7looks at {1} / {2}");
    t.put("kill.ok", "§7Killed bot §b{0}");
    t.put("killall.ok", "§7Killing §b{0}§7 bots…");
    t.put("status.name", "§7Bot §b{0} §7world §b{1} §7at {2} {3} {4}");
    t.put("status.vitals", "§7Health §b{0} §7food §b{1} §7level §b{2}");
    t.put("status.net", "§7Ping §b{0}ms §7mode §b{1}");
    t.put("status.pose", "§7Sneak {0} §7sprint {1} §7state §b{2} §7online §b{3}§7s §7facing {4} / {5}");
    t.put("status.tick", "§7AI §b{0} §7autosleep §b{1}");
    t.put("tick.on", "§7AI resumed for §b{0}");
    t.put("tick.off", "§7AI paused for §b{0}");
    t.put("tick.all.on", "§7AI resumed for §b{0}§7 bots");
    t.put("tick.all.off", "§7AI paused for §b{0}§7 bots");
    t.put("tick.none", "§7No bots online");
    t.put("autosleep.on", "§7Autosleep enabled for §b{0}");
    t.put("autosleep.off", "§7Autosleep disabled for §b{0}");
    t.put("autosleep.all.on", "§7Autosleep enabled for §b{0}§7 bots");
    t.put("autosleep.all.off", "§7Autosleep disabled for §b{0}§7 bots");
    t.put("autosleep.unsupported", "§cThis platform cannot read world time, autosleep unavailable");
    t.put("tps.info", "§7TPS §b{0}§7 / §b{1}§7 / §b{2} §8(1m/5m/15m) §7| bots §b{3} §7| samples §b{4} §7ticks");
    t.put("tps.cold", "§7TPS still warming up, give it one second");
    t.put("lang.ok", "§7Language set to §b{0}");
    t.put("lang.show", "§7Language §b{0}§7, available: {1}");
    t.put("lang.bad", "§cUnknown language: {0}§c, available: {1}");
    t.put("tp.ok", "§7Teleported §b{0} §7to §b{1} §7{2} {3} {4}");
    t.put("tp.failed", "§cTeleport failed: {0}");
    t.put("tp.console", "§cThis command needs a player position");
    t.put("tphere.ok", "§7Moved §b{0} §7to §b{1}");
    t.put("respawn.alive", "§cBot §b{0} §cis still online");
    t.put("respawn.none", "§cNo offline record for §b{0}");
    t.put("respawn.ok", "§7Bot §b{0} §7respawned at {1} {2} {3}");
    t.put("sneak.on", "§7Bot §b{0} §7sneaks");
    t.put("sneak.off", "§7Bot §b{0} §7stops sneaking");
    t.put("sprint.on", "§7Bot §b{0} §7sprints");
    t.put("sprint.off", "§7Bot §b{0} §7stops sprinting");
    t.put("jump.ok", "§7Bot §b{0} §7jumped");
    t.put("say.ok", "§7Bot §b{0}§7: §f{1}");
    t.put("cmd.ok", "§7Bot §b{0} §7runs: §f{1}");
    t.put("distance.header", "§7Bots online §b{0}§7 (by distance):");
    t.put("distance.line", "§7- §b{0} §7distance §b{1} §7at {2} {3} {4}");
    t.put("invsee.header", "§7{1} of §b{0}§7, §b{2}§7 item(s):");
    t.put("invsee.line", "§7- §f{0}");
    t.put("invsee.empty", "§7The {1} of §b{0}§7 is empty");
    t.put("invsee.ender", "ender chest");
    t.put("invsee.bag", "inventory");
    t.put("drop.ok", "§7Bot §b{0} §7dropped §b{1}§7 item(s)");
    t.put("drop.nothing", "§cBot §b{0} §cis not holding anything");
    t.put("drop.item", "item");
    t.put("swap.ok", "§7Swapped hands of §b{0}");
    t.put("hold.ok", "§7Bot §b{0} §7now holds slot §b{1}");
    t.put("hold.empty", "§cSlot §b{0} §cis empty");
    t.put("hold.bad-slot", "§cSlot must be 0-8");
    t.put("turn.ok", "§7Bot §b{0} §7turned to {1} / {2}");
    t.put("sleep.ok", "§7Bot §b{0} §7went to sleep");
    t.put("sleep.failed", "§cNo usable bed near §b{0}");
    t.put("wakeup.ok", "§7Bot §b{0} §7woke up");
    t.put("wakeup.none", "§cBot §b{0} §cis not sleeping");
    t.put("select.ok", "§7Selected §b{0}§7, use §b-s §7instead of the name");
    t.put("select.none", "§cNo such bot: {0}");
    t.put("select.show", "§7Selected bot: §b{0}");
    t.put("select.empty", "§7Nothing selected, use §b/fp select <name>");
    t.put("move.ok", "§7Bot §b{0} §7starts walking §b{1} §7for §b{2} §7blocks");
    t.put("move.bad-direction", "§cUnknown direction: {0}§c, use n/s/e/w/ne/nw/se/sw/up/down/forward/back/left/right");
    t.put("move.bad-distance", "§cDistance must be between 0 and 256 blocks");
    t.put("move.done", "§7Bot §b{0} §7reached the end of its walk");
    t.put("move.blocked", "§cBot §b{0} §cis blocked by a block and stopped");
    t.put("move.stalled", "§cBot §b{0} §cis stuck and stopped");
    t.put("move.unsupported", "§cThis platform does not support movement");
    t.put("goto.ok", "§7Bot §b{0} §7heading to {1} {2} {3}: §b{4} §7steps, §b{5} §7nodes searched, §b{6}§7ms");
    t.put("goto.none", "§cBot §b{0} §ccould not find a path (searched {1}ms)");
    t.put("goto.here", "§7Bot §b{0} §7is already at the target");
    t.put("goto.too-far", "§cDistance {0} blocks exceeds the per-path limit of {1} blocks");
    t.put("gotostop.ok", "§7Bot §b{0} §7stopped");
    t.put("ride.ok", "§7Bot §b{0} §7mounted §b{1}");
    t.put("ride.off", "§7Bot §b{0} §7dismounted");
    t.put("ride.none", "§cBot §b{0} §cis not riding anything");
    t.put("ride.no-target", "§cNo such entity: {0}");
    t.put("ride.failed", "§cBot §b{0} §ccould not mount §b{1}");
    t.put("skin.ok", "§7Bot §b{0} §7now uses the skin from §b{1} §8(texture value: {2} chars)");
    t.put("skin.reset", "§7Bot §b{0} §7is back on the default skin");
    t.put("skin.no-source", "§cNo online player named {0}§c, so there is no skin to copy; use value <texture> [signature] instead");
    t.put("skin.bad-value", "§cThe texture value must be a Base64 string of 32 to 4096 characters");
    t.put("skin.failed", "§cSkin change failed: the bot may have gone offline");
    t.put("skin.unsupported", "§cThis server version cannot change skins (the NMS variant does not implement it)");
    t.put("skin.source-player", "online player {0}");
    t.put("skin.source-value", "manual texture value");
    t.put("skin.custom", "custom");
    t.put("skin.default", "default");
    t.put("setping.ok", "§7Bot §b{0} §7now reports a faked §b{1}§7ms of latency");
    t.put("setping.off", "§7Bot §b{0} §7reports its real latency again");
    t.put("setping.bad-value", "§cLatency must be an integer between 0 and 3000 ms");
    t.put("setping.failed", "§cCould not write the latency: the bot is offline or this server version is unsupported");
    t.put("status.skin", "§7Skin §b{0} §7faked ping §b{1}");
    t.put("none", "-");
    t.put("status.state", "§7Sleeping §b{0} §7Riding §b{1}");

    // Round 16: per-bot settings menu and the six automation switches
    t.put("status.settings", "§7Pickup {0} §7food∞ {1} §7restock {2} §7fish {3} §7sim-distance {4}");
    t.put("set.list2", "§7Pickup {0} §7| food∞ {1} §7| restock {2} §7| fish {3} §7| sim-distance {4}");
    t.put("menu.title", "§8Bot settings · {0}");
    t.put("menu.header", "§7Settings of §b{0}§7:");
    t.put("menu.line", "§7- §b{0} §8= §7{1}");
    t.put("menu.opened", "§7Opened the settings menu of §b{0}");
    t.put("menu.close", "§cClose");
    t.put("menu.item.collide", "Entity collision");
    t.put("menu.item.pickup", "Item pickup");
    t.put("menu.item.invincible", "Invulnerable");
    t.put("menu.item.food", "Endless food");
    t.put("menu.item.restock", "Auto restock");
    t.put("menu.item.fish", "Auto fishing");
    t.put("menu.item.simdist", "Simulation distance");
    t.put("menu.lore.state", "§7Current: §b{0}");
    t.put("menu.lore.toggle", "§8Click to toggle");
    t.put("menu.lore.simdist", "§8Click to cycle 2/4/6/8/10/12/16/32, one more click follows the server");
    t.put("menu.follow", "Follow server");
    t.put("menu.chunks", "chunks");
    t.put("menu.gone", "§cThe bot went offline, menu closed");
    t.put("menu.unsupported", "§cThis platform has no GUI menu; use /bot set instead");
    t.put("menu.console_hint", "§8From console: /bot set <name> <key> <value>");
    t.put("menu.failed", "§cNot applied: the bot is offline, or this server version is unsupported");
    t.put("simdist.ok", "§7Simulation distance of §b{0} §7set to §b{1} §7chunks");
    t.put("simdist.follow", "§7Simulation distance of §b{0} §7follows the server again");
    t.put("simdist.bad", "§cSimulation distance must be an integer between 2 and 32, or off");
    t.put("simdist.failed", "§cThis server has no per-player simulation distance (Spigot family)");
    t.put("yes", "yes");
    t.put("no", "no");
    t.put("reload.ok", "§7Configuration reloaded");
    t.put("set.list", "§7Traits of §b{0}§7: invincible {1} §7| collide {2} §7| glow {3} §7| invisible {4} §7| fly {5} §7| speed {6}");
    t.put("set.ok", "§7Trait §b{1} §7of §b{0} §7is now §b{2}");
    t.put("set.bad-key", "§cUnknown trait {0}; available: invincible / collide / glow / invisible / fly / pickup / food / restock / fish / simdistance / speed");
    t.put("set.bad-value", "§cInvalid value: toggles take on/off, speed takes 0.05 to 1.0");
    t.put("set.failed", "§cTrait not applied: the bot is offline, or this server version does not support it");
    t.put("status.traits", "§7Invincible {0} §7collide {1} §7glow {2} §7invisible {3} §7fly {4} §7speed {5}");
    t.put("config.header", "§7Default bot settings for §b{0}§7:");
    t.put("config.line", "§7- §b{0} §8= §7{1}");
    t.put("config.empty", "§7Player §b{0} §7has no defaults; new bots use the global defaults");
    t.put("config.note", "§8Bots currently online for this player: {0}; changes apply to bots spawned or respawned later");
    t.put("config.ok", "§7Default §b{1} §7for §b{0} §7set to §b{2}");
    t.put("config.reset", "§7Cleared the default bot settings of §b{0}");
    t.put("config.bad-key", "§cUnknown setting; available: {0}");
    t.put("config.bad-value", "§cInvalid value: toggles take on/off, speed takes 0.05 to 1.0");
    t.put("config.unset", "global default");
    t.put("reload.failed", "§cReload failed, see the console log");
    t.put("version.info", "§7FakePlayerNext §b{0} §7| bots online §b{1}");
    t.put("extras.unsupported", "§cThis platform does not support that");
    t.put("usage", "§7Usage: {0}");
    t.put("denied", "§cYou do not have permission to run that");
    t.put("on", "on");
    t.put("off", "off");
    t.put("help.header", "§7=== §bBot commands §7===");
    return t;
  }
}
