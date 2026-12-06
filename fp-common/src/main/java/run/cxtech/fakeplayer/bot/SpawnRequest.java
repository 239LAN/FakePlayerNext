/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bot;

/**
 * 创建请求。坐标与视角由调用方决定, 平台层不再二次猜测。
 *
 * <p>刻意不用 record: 公共层要跟 1.12.2 同包发行 (class 文件版本 52), record 在 Java 8 上直接
 * UnsupportedClassVersionError。
 */
public final class SpawnRequest {

  private final String name;
  private final String creator;
  private final String world;
  private final double x;
  private final double y;
  private final double z;
  private final float yaw;
  private final float pitch;

  public SpawnRequest(
      String name,
      String creator,
      String world,
      double x,
      double y,
      double z,
      float yaw,
      float pitch) {
    this.name = name;
    this.creator = creator;
    this.world = world;
    this.x = x;
    this.y = y;
    this.z = z;
    this.yaw = yaw;
    this.pitch = pitch;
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

  public SpawnRequest withPosition(double nx, double ny, double nz) {
    return new SpawnRequest(name, creator, world, nx, ny, nz, yaw, pitch);
  }

  @Override
  public String toString() {
    return "SpawnRequest{" + name + "@" + world + " " + x + "," + y + "," + z + "}";
  }
}
