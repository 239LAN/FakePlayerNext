/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

/**
 * 假人的只读状态快照。
 *
 * <p>纯数据 + JDK 类型: 平台层填, 公共层读, 不出现任何平台符号。
 * 用普通类而不是 record, 因为公共层要停在 Java 8 字节码。
 */
public final class BotStatus {

  public final String name;
  public final String world;
  public final double x;
  public final double y;
  public final double z;
  public final float yaw;
  public final float pitch;
  public final double health;
  public final double maxHealth;
  public final int food;
  public final int level;
  public final int ping;
  public final String gameMode;
  public final boolean dead;
  public final boolean sneaking;
  public final boolean sprinting;
  public final long onlineTicks;

  public BotStatus(
      String name,
      String world,
      double x,
      double y,
      double z,
      float yaw,
      float pitch,
      double health,
      double maxHealth,
      int food,
      int level,
      int ping,
      String gameMode,
      boolean dead,
      boolean sneaking,
      boolean sprinting,
      long onlineTicks) {
    this.name = name;
    this.world = world;
    this.x = x;
    this.y = y;
    this.z = z;
    this.yaw = yaw;
    this.pitch = pitch;
    this.health = health;
    this.maxHealth = maxHealth;
    this.food = food;
    this.level = level;
    this.ping = ping;
    this.gameMode = gameMode;
    this.dead = dead;
    this.sneaking = sneaking;
    this.sprinting = sprinting;
    this.onlineTicks = onlineTicks;
  }
}
