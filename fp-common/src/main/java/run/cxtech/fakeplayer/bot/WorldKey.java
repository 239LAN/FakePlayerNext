/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bot;

/**
 * 世界标识。
 *
 * <p>内部统一存「维度全键」（如 minecraft:overworld），因为四个平台的维度体系都能映射到它； 对外展示时去掉 minecraft: 前缀，服主看到的仍是
 * overworld / the_nether / world 这类熟悉写法。
 */
public final class WorldKey {

  private static final String VANILLA = "minecraft:";

  private WorldKey() {}

  /** 展示名: minecraft:overworld -> overworld。 */
  public static String display(String key) {
    if (key == null || key.isEmpty()) {
      return "?";
    }
    return key.startsWith(VANILLA) ? key.substring(VANILLA.length()) : key;
  }

  /** 输入归一: world -> minecraft:world（非命名空间写法补默认命名空间）。 */
  public static String normalize(String raw) {
    if (raw == null || raw.isEmpty()) {
      return VANILLA + "overworld";
    }
    return raw.indexOf(':') < 0 ? VANILLA + raw : raw;
  }
}
