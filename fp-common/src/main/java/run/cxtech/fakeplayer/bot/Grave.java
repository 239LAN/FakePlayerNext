/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bot;

/** 假人下线时的墓碑: 记住位置与创建者, 供 /bot respawn 原地重建。 */
public final class Grave {

  private final String name;
  private final String creator;
  private final String world;
  private final double x;
  private final double y;
  private final double z;
  private final float yaw;
  private final float pitch;
  private final long at = System.currentTimeMillis();

  public Grave(Bot bot) {
    this.name = bot.name();
    this.creator = bot.creator();
    this.world = bot.world();
    this.x = bot.x();
    this.y = bot.y();
    this.z = bot.z();
    this.yaw = bot.yaw();
    this.pitch = bot.pitch();
  }

  public String name() {
    return name;
  }

  public String creator() {
    return creator;
  }

  public String world() {
    return world;
  }

  public double x() {
    return x;
  }

  public double y() {
    return y;
  }

  public double z() {
    return z;
  }

  public float yaw() {
    return yaw;
  }

  public float pitch() {
    return pitch;
  }

  public long at() {
    return at;
  }
}
