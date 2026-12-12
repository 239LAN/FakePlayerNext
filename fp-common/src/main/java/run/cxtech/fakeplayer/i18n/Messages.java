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
    t.put("kick.not-owner", "§c假人 {0} 不是你创建的, 只有管理员能踢别人的假人");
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
    t.put("place.ok", "§7假人 §b{0} §7已放置方块于 {1} {2} {3}, 现在该处是 §b{4}");
    t.put("place.rejected", "§c放不下: 目标 {0} {1} {2} 不是可替换方块, 四周也没有可依附的面, 或者超出手臂距离");
    t.put("place.failed", "§c放置没有生效: {0} {1} {2} 仍是原来的方块, 可能被保护插件拦下或缺少支撑");
    t.put("place.unverified", "§7已发起放置 {0} {1} {2}, 但读不回该处的方块, 无法确认结果");
    t.put("place.no-item", "§c假人 {0} 的背包里没有 {1}");
    t.put("place.bad-item", "§c不认识的方块物品: {0}");
    t.put("place.bad-coords", "§c坐标必须是整数: {0} {1} {2}");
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
    t.put("select.empty", "§7还没有选中假人, 用 §b/bot select <名字> §7选一个");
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
    t.put("script.run", "§7假人 §b{0} §7开始执行脚本 §b{1}§7: {2} 步, 展开 {3} 次");
    t.put("script.busy", "§c假人 {0} 正在执行别的脚本, 先 stop 或等它跑完");
    t.put("script.done", "§a脚本 {0} 执行完毕, 共 {1} 步");
    t.put("script.stopped", "§7脚本 {0} 已停止({1}), 停在第 {2} 步之后");
    t.put("script.abort-offline", "§c脚本 {0} 中止: 假人已下线");
    t.put("script.abort-timeout", "§c脚本 {0} 中止: 超过单次运行时长的上限(约十分钟)");
    t.put("script.abort-step", "§c脚本 {0} 中止在第 {1} 步");
    t.put("script.created", "§7已新建空脚本 §b{0}§7, 用 add 往里加步骤");
    t.put("script.saved", "§7脚本 §b{0} §7已保存: {1} 步, 展开 {2} 次");
    t.put("script.appended", "§7脚本 §b{0} §7现在共 {1} 步, 展开 {2} 次");
    t.put("script.removed", "§7已删除第 {0} 步, 当前共 {1} 步");
    t.put("script.valid", "§a脚本 {0} 校验通过: {1} 步, 展开 {2} 次");
    t.put("script.deleted", "§7已删除脚本 {0}");
    t.put("script.need-confirm", "§c删除脚本 {0} 需要二次确认: 在命令末尾加 confirm");
    t.put("script.list", "§7共 {0} 个脚本: {1}");
    t.put("script.list-empty", "§7还没有任何脚本, 用 script new 新建一个");
    t.put("script.reloaded", "§7已重读脚本目录, 当前 {0} 个脚本");
    t.put("script.unknown-sub", "§c不认识的子命令: {0}");
    t.put("script.unavailable", "§c脚本功能不可用: 数据目录没有初始化成功, 详见控制台日志");
    t.put("script.show-header", "§7脚本 §b{0}§7, 共 {1} 步:");
    t.put("script.show-line", "§8{0}. §f{1} §8{2}");
    t.put("script.not-running", "§7假人 {0} 当前没有在执行脚本");
    t.put("script.stopping", "§7正在停止假人 {0} 的脚本");
    t.put("script.usage-new", "§c用法: bot script new <脚本名>");
    t.put("script.usage-create", "§c用法: bot script create <脚本名> <单行 JSON>");
    t.put("script.usage-get", "§c用法: bot script get <脚本名> <序号> [pretty]");
    t.put("script.usage-add", "§c用法: bot script add <脚本名> <操作> [参数...]");
    t.put("script.usage-insert", "§c用法: bot script insert <脚本名> <序号> <操作> [参数...]");
    t.put("script.usage-set", "§c用法: bot script set <脚本名> <序号> <字段> <值>");
    t.put("script.usage-remove", "§c用法: bot script remove <脚本名> <序号>");
    t.put("script.usage-show", "§c用法: bot script show <脚本名> [raw]");
    t.put("script.usage-validate", "§c用法: bot script validate <脚本名>");
    t.put("script.usage-delete", "§c用法: bot script delete <脚本名> confirm");
    t.put("script.usage-stop", "§c用法: bot script stop <假人>");
    t.put("script.usage-saveurl", "§c用法: bot script saveurl <脚本名> <URL> [confirm]");
    t.put("script.usage-saveid", "§c用法: bot script saveid <脚本名> <脚本ID> [confirm]");
    t.put("script.remote.url-off", "§c从 URL 取脚本默认关闭; 打开方式: 把 scripts.remote.url-enabled 设为 true 再 reload(Bukkit 改 config.yml, Fabric 改 scripts.properties)");
    t.put("script.remote.id-off", "§c按脚本 ID 取脚本已被关闭; 打开方式: 把 scripts.remote.id-enabled 设为 true 再 reload(Bukkit 改 config.yml, Fabric 改 scripts.properties)");
    t.put("script.remote.fetching", "§7正在从 §b{0} §7取脚本…");
    t.put("script.remote.saved", "§a已从远端保存为脚本 §b{0}§a: {1} 步, 展开 {2} 次");
    t.put("script.remote.bad-url", "§c地址不合法, 只支持 http 与 https: {0}");
    t.put("script.remote.bad-id", "§c脚本 ID 不合法, 只允许字母、数字、下划线与短横, 最长 64 字符: {0}");
    t.put("script.remote.blocked", "§c拒绝访问本机或内网地址: {0} (确需访问请在配置里打开 scripts.remote.allow-private)");
    t.put("script.remote.too-big", "§c脚本超过体积上限, 已中断下载: {0} 字节");
    t.put("script.remote.http", "§c远端返回了非 200 状态码: {0}");
    t.put("script.remote.redirect", "§c跳转次数过多(上限 {0} 次), 已放弃");
    t.put("script.remote.timeout", "§c取脚本超时(含域名解析), 已放弃: {0} 毫秒");
    t.put("script.remote.io", "§c取脚本失败: {0}");
    t.put("script.remote.empty", "§c远端返回的内容是空的");
    t.put("script.error.truncated", "§cJSON 不完整, 可能被聊天框截断 —— 改用编辑器写文件再 reload; 细节: {0}");
    t.put("script.error.syntax", "§cJSON 格式错误: {0}");
    t.put("script.error.not-object", "§c脚本根节点必须是对象: {0}");
    t.put("script.error.schema", "§c{0}");
    t.put("script.error.name-mismatch", "§c{0}");
    t.put("script.error.too-long", "§c{0}");
    t.put("script.error.no-steps", "§c{0}");
    t.put("script.error.too-many", "§c{0}");
    t.put("script.error.bad-step", "§c{0}");
    t.put("script.error.unknown-field", "§c不认识的字段: {0}");
    t.put("script.error.unknown-op", "§c不认识的操作: {0}");
    t.put("script.error.bad-index", "§c{0}");
    t.put("script.error.bad-index-range", "§c{0}");
    t.put("script.error.bad-args", "§c{0}");
    t.put("script.error.missing", "§c找不到脚本: {0}");
    t.put("script.error.exists", "§c脚本已存在: {0}(覆盖请加 confirm)");
    t.put("script.error.bad-name", "§c脚本名只能用字母、数字、下划线与短横: {0}");
    t.put("script.error.io", "§c写入脚本失败: {0}");
    t.put("script.error.cycle", "§c脚本互相调用成环: {0}");
    t.put("script.error.no-target", "§c{0}");
    t.put("script.error.too-deep", "§c{0}");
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
    t.put("kick.not-owner", "§cBot {0} does not belong to you; only administrators may kick it");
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
    t.put("place.ok", "§7Bot §b{0} §7placed a block at {1} {2} {3}; that spot is now §b{4}");
    t.put("place.rejected", "§cCannot place at {0} {1} {2}: not replaceable, no adjacent face to click, or out of reach");
    t.put("place.failed", "§cThe placement did not take effect: {0} {1} {2} still holds the old block, possibly cancelled by a protection plugin or missing support");
    t.put("place.unverified", "§7Placement at {0} {1} {2} was issued, but the block could not be read back for confirmation");
    t.put("place.no-item", "§cBot {0} has no {1} in its inventory");
    t.put("place.bad-item", "§cUnknown block item: {0}");
    t.put("place.bad-coords", "§cCoordinates must be integers: {0} {1} {2}");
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
    t.put("select.empty", "§7Nothing selected, use §b/bot select <name>");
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
    t.put("script.run", "§7Bot §b{0} §7starts script §b{1}§7: {2} steps, {3} actions after expansion");
    t.put("script.busy", "§cBot {0} is already running a script; stop it or wait for it to finish");
    t.put("script.done", "§aScript {0} finished after {1} steps");
    t.put("script.stopped", "§7Script {0} stopped ({1}) after step {2}");
    t.put("script.abort-offline", "§cScript {0} aborted: the bot went offline");
    t.put("script.abort-timeout", "§cScript {0} aborted: exceeded the per-run time limit (about ten minutes)");
    t.put("script.abort-step", "§cScript {0} aborted at step {1}");
    t.put("script.created", "§7Created empty script §b{0}§7; use add to append steps");
    t.put("script.saved", "§7Script §b{0} §7saved: {1} steps, {2} actions after expansion");
    t.put("script.appended", "§7Script §b{0} §7now has {1} steps, {2} actions after expansion");
    t.put("script.removed", "§7Removed step {0}; {1} steps remain");
    t.put("script.valid", "§aScript {0} validated: {1} steps, {2} actions after expansion");
    t.put("script.deleted", "§7Deleted script {0}");
    t.put("script.need-confirm", "§cDeleting script {0} needs confirmation: append confirm");
    t.put("script.list", "§7{0} script(s): {1}");
    t.put("script.list-empty", "§7No scripts yet; create one with script new");
    t.put("script.reloaded", "§7Script directory re-read; {0} script(s)");
    t.put("script.unknown-sub", "§cUnknown subcommand: {0}");
    t.put("script.unavailable", "§cScript support is unavailable: the data folder was not initialised; see the console log");
    t.put("script.show-header", "§7Script §b{0}§7, {1} steps:");
    t.put("script.show-line", "§8{0}. §f{1} §8{2}");
    t.put("script.not-running", "§7Bot {0} is not running a script");
    t.put("script.stopping", "§7Stopping the script of bot {0}");
    t.put("script.usage-new", "§cUsage: bot script new <name>");
    t.put("script.usage-create", "§cUsage: bot script create <name> <single-line JSON>");
    t.put("script.usage-get", "§cUsage: bot script get <name> <index> [pretty]");
    t.put("script.usage-add", "§cUsage: bot script add <name> <op> [args...]");
    t.put("script.usage-insert", "§cUsage: bot script insert <name> <index> <op> [args...]");
    t.put("script.usage-set", "§cUsage: bot script set <name> <index> <field> <value>");
    t.put("script.usage-remove", "§cUsage: bot script remove <name> <index>");
    t.put("script.usage-show", "§cUsage: bot script show <name> [raw]");
    t.put("script.usage-validate", "§cUsage: bot script validate <name>");
    t.put("script.usage-delete", "§cUsage: bot script delete <name> confirm");
    t.put("script.usage-stop", "§cUsage: bot script stop <bot>");
    t.put("script.usage-saveurl", "§cUsage: bot script saveurl <name> <url> [confirm]");
    t.put("script.usage-saveid", "§cUsage: bot script saveid <name> <id> [confirm]");
    t.put("script.remote.url-off", "§cFetching scripts from a URL is off by default; set scripts.remote.url-enabled to true and run reload (config.yml on Bukkit, scripts.properties on Fabric)");
    t.put("script.remote.id-off", "§cFetching scripts by script ID is disabled; set scripts.remote.id-enabled to true and run reload (config.yml on Bukkit, scripts.properties on Fabric)");
    t.put("script.remote.fetching", "§7Fetching script from §b{0}§7…");
    t.put("script.remote.saved", "§aSaved as script §b{0}§a: {1} steps, {2} actions after expansion");
    t.put("script.remote.bad-url", "§cInvalid address; only http and https are supported: {0}");
    t.put("script.remote.bad-id", "§cInvalid script ID; letters, digits, underscore and dash only, up to 64 characters: {0}");
    t.put("script.remote.blocked", "§cRefusing to reach a loopback or private address: {0} (set scripts.remote.allow-private if you really need it)");
    t.put("script.remote.too-big", "§cThe script exceeds the size limit; download aborted at {0} bytes");
    t.put("script.remote.http", "§cRemote returned a non-200 status: {0}");
    t.put("script.remote.redirect", "§cToo many redirects (limit {0}); giving up");
    t.put("script.remote.timeout", "§cTimed out fetching the script (DNS included); gave up after {0} ms");
    t.put("script.remote.io", "§cFailed to fetch the script: {0}");
    t.put("script.remote.empty", "§cRemote returned an empty body");
    t.put("script.error.truncated", "§cThe JSON is incomplete, most likely truncated by the chat box; write the file in an editor and run reload. Detail: {0}");
    t.put("script.error.syntax", "§cMalformed JSON: {0}");
    t.put("script.error.not-object", "§cThe script root must be an object: {0}");
    t.put("script.error.schema", "§c{0}");
    t.put("script.error.name-mismatch", "§c{0}");
    t.put("script.error.too-long", "§c{0}");
    t.put("script.error.no-steps", "§c{0}");
    t.put("script.error.too-many", "§c{0}");
    t.put("script.error.bad-step", "§c{0}");
    t.put("script.error.unknown-field", "§cUnknown field: {0}");
    t.put("script.error.unknown-op", "§cUnknown operation: {0}");
    t.put("script.error.bad-index", "§c{0}");
    t.put("script.error.bad-index-range", "§c{0}");
    t.put("script.error.bad-args", "§c{0}");
    t.put("script.error.missing", "§cNo such script: {0}");
    t.put("script.error.exists", "§cScript already exists: {0} (append confirm to overwrite)");
    t.put("script.error.bad-name", "§cScript names may contain letters, digits, underscore and dash only: {0}");
    t.put("script.error.io", "§cFailed to write the script: {0}");
    t.put("script.error.cycle", "§cScripts call each other in a cycle: {0}");
    t.put("script.error.no-target", "§c{0}");
    t.put("script.error.too-deep", "§c{0}");
    return t;
  }
}
