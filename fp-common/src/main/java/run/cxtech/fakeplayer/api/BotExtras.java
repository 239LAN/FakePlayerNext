/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

import run.cxtech.fakeplayer.bot.Bot;

/**
 * 平台侧的「玩家语义」能力面: 状态、生死、传送、姿态、说话、执行命令。
 *
 * <p>为什么不放进 {@link BotBridge}: BotBridge 是每个 NMS 版本一份(八份实现),
 * 而这些操作在 Bukkit 的 Player 上就能做, 放这里只需要平台层三份实现, 版本变体一行都不用改。
 *
 * <p>全部带默认实现: 老平台没有实现也不会编译失败, 命令会回一句「当前平台不支持」。
 */
public interface BotExtras {

  /** 空实现, 用于未接线的场合。 */
  BotExtras NONE = new BotExtras() {};

  /** 状态快照; 假人不在线返回 null。 */
  default BotStatus status(Bot bot) {
    return null;
  }

  /**
   * 立即杀死假人(走正常死亡流程)。
   *
   * <p>重生不在这里: 假人一死就按既有流程注销了, 重生由公共层用「墓碑」把同名假人原地重建,
   * 这样各平台不用碰服务端的重生逻辑, 八个 NMS 变体一行都不用改。
   */
  default boolean kill(Bot bot) {
    return false;
  }

  /** 传送到指定坐标与视角。 */
  default boolean teleport(
      Bot bot, String world, double x, double y, double z, float yaw, float pitch) {
    return false;
  }

  /** 潜行开关。 */
  default boolean sneak(Bot bot, boolean on) {
    return false;
  }

  /** 疾跑开关。 */
  default boolean sprint(Bot bot, boolean on) {
    return false;
  }

  /** 原地起跳。 */
  default boolean jump(Bot bot) {
    return false;
  }

  /** 方块探测: 读不到(跨区域、区块未加载、平台不支持)。 */
  int PROBE_UNKNOWN = -1;

  /** 方块探测: 可穿过(空气、草、花草一类)。 */
  int PROBE_OPEN = 0;

  /** 方块探测: 实心, 可以站上去。 */
  int PROBE_SOLID = 1;

  /** 方块探测: 液体。假人不会游泳, 寻路按不可走处理。 */
  int PROBE_LIQUID = 2;

  /** 方块探测: 危险方块(岩浆、火、仙人掌、岩浆块), 寻路绕开。 */
  int PROBE_HAZARD = 3;

  /**
   * 读一格方块的通行性, 返回值见本接口的 PROBE_* 常量。
   *
   * <p>寻路靠它判断脚下能不能站、前一格要不要抬腿。区域化服务端上跨区读取会拿到 UNKNOWN,
   * 寻路把 UNKNOWN 当不可走 —— 宁可绕路失败, 也不要把假人塞进墙里。
   */
  default int probe(Bot bot, int x, int y, int z) {
    return PROBE_UNKNOWN;
  }

  /**
   * 把假人挪到指定坐标(位移用, 与 {@link #teleport} 的区别是不做跨世界、不建闸门)。
   *
   * <p>返回 false 表示假人不在线或平台不支持; 走到墙里这类判断由调用方先做。
   */
  default boolean moveTo(Bot bot, double x, double y, double z, float yaw) {
    return false;
  }

  /**
   * 骑上目标实体。
   *
   * @return 1 = 已骑上, 0 = 目标不存在或拒绝, -1 = 假人不在线或平台不支持
   */
  default int mount(Bot bot, java.util.UUID vehicle) {
    return -1;
  }

  /** 从坐骑上下来; 没在骑乘时返回 false。 */
  default boolean dismount(Bot bot) {
    return false;
  }

  /** 假人当前是否骑在某个实体上。 */
  default boolean riding(Bot bot) {
    return false;
  }

  /**
   * 背包或末影箱的内容快照, 一行一件物品(形如 [3] diamond x64)。
   *
   * <p>返回 null 表示假人不在线或当前平台不支持; 空列表表示容器是空的。
   * 平台不直接回话, 因为公共层要知道件数好拼表头。
   */
  default java.util.List<String> inventory(Bot bot, boolean ender) {
    return null;
  }

  /**
   * 丢物品: 0 = 主手一个, 1 = 主手整叠, 2 = 整个背包。
   *
   * <p>返回实际丢出的件数, -1 表示假人不在线或平台不支持。
   */
  default int drop(Bot bot, int mode) {
    return -1;
  }

  /** 主手与副手互换。 */
  default boolean swapHands(Bot bot) {
    return false;
  }

  /**
   * 把指定物品切到手持位, 供放置方块使用。
   *
   * <p>快捷栏里有时直接切槽; 只在背包里时把它与手持槽互换, 不复制物品。物品 id 接受带或不带命名空间的写法。
   *
   * @return 切好之后的槽位(&gt;=0, 0 是快捷栏第一格); -1 假人不在线, -2 物品 id 不认识, -3 背包里没有
   */
  default int holdItem(Bot bot, String itemId) {
    return -1;
  }

  /**
   * 读某个坐标的方块 id, 用于放置之后复核结果。
   *
   * @return 形如 minecraft:stone 的 id; 读不到(未加载的区块、区域线程不允许跨区)返回 null
   */
  default String blockAt(Bot bot, int x, int y, int z) {
    return null;
  }

  /**
   * 把主手换成指定快捷栏槽位(0-8)上的物品。
   *
   * <p>返回 1 = 已换手, 0 = 该槽位是空的, -1 = 假人不在线或平台不支持。三态而不是布尔,
   * 是为了让命令回话能区分「换好了」和「那格是空的」。
   */
  default int hold(Bot bot, int slot) {
    return -1;
  }

  /** 原地转向到指定 yaw / pitch, 不改变位置。 */
  default boolean turn(Bot bot, float yaw, float pitch) {
    return false;
  }

  /** 就近睡下(身边没有床会失败)。 */
  default boolean sleep(Bot bot) {
    return false;
  }

  /** 从床上起来。 */
  default boolean wakeup(Bot bot) {
    return false;
  }

  /**
   * 世界时间(0-24000), 自动睡醒靠它判断白天黑夜。
   *
   * <p>返回 -1 表示平台读不到(或假人不在线), 核心层据此关掉自动睡醒并回一句「不支持」。
   */
  default long dayTime(Bot bot) {
    return -1L;
  }

  /** 假人是否躺在床上。 */
  default boolean sleeping(Bot bot) {
    return false;
  }

  /**
   * 无敌开关。
   *
   * <p>六个属性方法放在这里而不是 BotBridge: Bukkit 的 Player 上就有对应 API, 三份平台实现足够,
   * 八个 NMS 变体一行都不用改。返回 false 表示假人不在线或平台不支持, 命令层据此回一句实话。
   */
  default boolean invulnerable(Bot bot, boolean on) {
    return false;
  }

  /** 是否与其它实体碰撞(关掉之后别人能穿过假人)。 */
  default boolean collidable(Bot bot, boolean on) {
    return false;
  }

  /** 发光描边。 */
  default boolean glowing(Bot bot, boolean on) {
    return false;
  }

  /** 隐身。 */
  default boolean invisible(Bot bot, boolean on) {
    return false;
  }

  /** 飞行(允许飞行并切到飞行状态)。 */
  default boolean flying(Bot bot, boolean on) {
    return false;
  }

  /** 步行速度, 单位与原版一致(0.05 到 1.0); 假人的连接是桩, 这个值只影响服务端侧的移动速度属性。 */
  default boolean walkSpeed(Bot bot, float value) {
    return false;
  }

  /**
   * 热键栏九个格子每格的物品材质名(形如 minecraft:diamond_pickaxe), 空槽为 null。
   *
   * <p>自动补货要知道「这一格原来放的是什么」: 物品用尽后槽位直接变成空栈, 不记着原样就无从补起。
   * 返回 null 表示假人不在线或平台不支持。
   */
  default java.util.List<String> hotbar(Bot bot) {
    return null;
  }

  /**
   * 自动补货一次: 按上一次的热键栏快照, 把磨坏或用尽的那一格从背包补上同类物品。
   *
   * <p>磨坏指耐久只剩最后一点(原版下一次使用就会碎), 用尽指整栈已经空了。
   * 补货只动背包第 9 到 35 格, 不碰护甲与副手, 也不凭空生成物品。
   *
   * @return 本次补上的格数; -1 表示假人不在线或平台不支持
   */
  default int restock(Bot bot, java.util.List<String> lastHotbar) {
    return -1;
  }

  /**
   * 收一次身边的掉落物。
   *
   * <p>为什么不让原版自己捡: 假人的连接是桩, 服务端不会给它派发玩家 tick, 原版拾取路径跑不起来
   * (第二十六轮实测: 物品就在脚下、Age 正常增长, 就是不进背包)。所以这里按玩家的实际效果补一份:
   * 扫身边 radius 格内的掉落物, 塞得下就收进背包, 塞不下留在原地。
   *
   * @return 收进来的件数; -1 表示假人不在线
   */
  default int pickupNearby(Bot bot, double radius) {
    return -1;
  }

  /** 无限饱食: 把饥饿值、饱和度回满, 并把消耗(疲劳度)清零。 */
  default boolean feed(Bot bot) {
    return false;
  }

  /**
   * 往假人背包里塞物品(自动钓鱼的战利品用); 塞不下的部分掉在脚下。
   *
   * @return 实际放进去的数量; -1 表示假人不在线
   */
  default int give(Bot bot, String material, int amount) {
    return -1;
  }

  /** 假人半径 radius 格内是否有水; 自动钓鱼抛竿前问一次, 没水就不白抛。 */
  default boolean nearWater(Bot bot, int radius) {
    return false;
  }

  /**
   * per-player 模拟距离, chunks 取 2 到 32。
   *
   * <p>Paper 与 Folia 有这个 API(Player#setSimulationDistance); Spigot 侧原版没有 per-player 模拟距离的概念,
   * 这里回 false, 命令层据此回一句「当前服务端不支持」而不是假装设上了。
   */
  default boolean simulationDistance(Bot bot, int chunks) {
    return false;
  }

  /**
   * 给执行者打开该假人的设置菜单。
   *
   * <p>控制台、命令方块没有图形界面, 返回 false, 命令层退回文字清单。
   */
  default boolean menu(Bot bot, Actor actor) {
    return false;
  }

  /** 以假人身份发言。 */
  default boolean say(Bot bot, String text) {
    return false;
  }

  /** 以假人身份执行一条命令。 */
  default boolean command(Bot bot, String command) {
    return false;
  }

  /** 重新读取配置文件; 失败返回 false。 */
  default boolean reload() {
    return false;
  }

  /** 插件版本号。 */
  default String version() {
    return "";
  }
}
