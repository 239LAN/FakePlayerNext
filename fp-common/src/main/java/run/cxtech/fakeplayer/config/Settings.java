/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.config;

/**
 * 运行期配置。字段名与旧版 config.yml 的键保持一致, 老配置文件可以直接沿用。
 *
 * <p>不用 record: 公共层要跟 1.12.2 同包发行, class 文件版本必须停在 52。
 */
public final class Settings {

  private final int maxBotsPerPlayer;
  private final int attackIntervalTicks;
  private final long tickBudgetNanos;
  private final int spawnProtectionTicks;
  private final String lang;
  private final double moveSpeed;
  private final int pathMaxNodes;
  private final int pathMaxDistance;

  public Settings(
      int maxBotsPerPlayer,
      int attackIntervalTicks,
      long tickBudgetNanos,
      int spawnProtectionTicks,
      String lang,
      double moveSpeed,
      int pathMaxNodes,
      int pathMaxDistance) {
    this.maxBotsPerPlayer = maxBotsPerPlayer;
    this.attackIntervalTicks = attackIntervalTicks < 1 ? 1 : attackIntervalTicks;
    this.tickBudgetNanos = tickBudgetNanos < 50_000L ? 50_000L : tickBudgetNanos;
    this.spawnProtectionTicks = spawnProtectionTicks < 0 ? 0 : spawnProtectionTicks;
    this.lang = lang == null || lang.isEmpty() ? "zh_CN" : lang;
    // 步行速度按「每 tick 走多少格」记。0.2 约等于原版步行 4 m/s, 上限 1.0 是防止配置写错把假人甩飞。
    this.moveSpeed = moveSpeed < 0.05d ? 0.05d : Math.min(moveSpeed, 1.0d);
    this.pathMaxNodes = pathMaxNodes < 64 ? 64 : pathMaxNodes;
    this.pathMaxDistance = pathMaxDistance < 4 ? 4 : pathMaxDistance;
  }

  public static Settings defaults() {
    return new Settings(10, 12, 2_000_000L, 20, "zh_CN", 0.2d, 4000, 48);
  }

  /** 每个玩家可创建的假人上限, <=0 表示不限。 */
  public int maxBotsPerPlayer() {
    return maxBotsPerPlayer;
  }

  /** 攻击动作的出拳间隔(tick)。 */
  public int attackIntervalTicks() {
    return attackIntervalTicks;
  }

  /** 所有假人每 tick 的总预算(纳秒)。 */
  public long tickBudgetNanos() {
    return tickBudgetNanos;
  }

  /** 出生保护 tick 数, 期间拒绝外部踢出。 */
  public int spawnProtectionTicks() {
    return spawnProtectionTicks;
  }

  /** 语言代码。 */
  public String lang() {
    return lang;
  }

  /** 位移速度, 单位「格/tick」。 */
  public double moveSpeed() {
    return moveSpeed;
  }

  /** 寻路搜索的节点上限; 超了就当找不到路, 免得一条命令卡住区域线程。 */
  public int pathMaxNodes() {
    return pathMaxNodes;
  }

  /** 寻路的水平搜索半径(格), 同时也是单次 goto 的最远直线距离。 */
  public int pathMaxDistance() {
    return pathMaxDistance;
  }

  public Settings withMaxBotsPerPlayer(int v) {
    return new Settings(
        v, attackIntervalTicks, tickBudgetNanos, spawnProtectionTicks, lang, moveSpeed,
        pathMaxNodes, pathMaxDistance);
  }

  public Settings withAttackIntervalTicks(int v) {
    return new Settings(
        maxBotsPerPlayer, v, tickBudgetNanos, spawnProtectionTicks, lang, moveSpeed,
        pathMaxNodes, pathMaxDistance);
  }

  public Settings withTickBudgetNanos(long v) {
    return new Settings(
        maxBotsPerPlayer, attackIntervalTicks, v, spawnProtectionTicks, lang, moveSpeed,
        pathMaxNodes, pathMaxDistance);
  }

  public Settings withSpawnProtectionTicks(int v) {
    return new Settings(
        maxBotsPerPlayer, attackIntervalTicks, tickBudgetNanos, v, lang, moveSpeed,
        pathMaxNodes, pathMaxDistance);
  }

  public Settings withLang(String v) {
    return new Settings(
        maxBotsPerPlayer, attackIntervalTicks, tickBudgetNanos, spawnProtectionTicks, v,
        moveSpeed, pathMaxNodes, pathMaxDistance);
  }

  public Settings withMoveSpeed(double v) {
    return new Settings(
        maxBotsPerPlayer, attackIntervalTicks, tickBudgetNanos, spawnProtectionTicks, lang, v,
        pathMaxNodes, pathMaxDistance);
  }

  public Settings withPathMaxNodes(int v) {
    return new Settings(
        maxBotsPerPlayer, attackIntervalTicks, tickBudgetNanos, spawnProtectionTicks, lang,
        moveSpeed, v, pathMaxDistance);
  }

  public Settings withPathMaxDistance(int v) {
    return new Settings(
        maxBotsPerPlayer, attackIntervalTicks, tickBudgetNanos, spawnProtectionTicks, lang,
        moveSpeed, pathMaxNodes, v);
  }
}
