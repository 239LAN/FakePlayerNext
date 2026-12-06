/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.folia;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import run.cxtech.fakeplayer.config.Settings;

/** config.yml 到 Settings 的映射, 键名与 Paper / Spigot 版完全一致。 */
final class FoliaConfig {

  private FoliaConfig() {}

  static Settings settings(FileConfiguration c) {
    int perPlayer = c.getInt("player-limit", 10);
    int attackInterval = c.getInt("attack-interval", 12);
    long budgetMs = Math.max(1L, c.getLong("tick-budget-ms", 2L));
    int protection = c.getInt("spawn-protection-ticks", 20);
    String lang = c.getString("i18n.locale", "zh_CN");
    double moveSpeed = c.getDouble("move-speed", 0.2d);
    int pathNodes = c.getInt("path-max-nodes", 4000);
    int pathDistance = c.getInt("path-max-distance", 48);
    return new Settings(
        perPlayer,
        attackInterval,
        budgetMs * 1_000_000L,
        protection,
        lang,
        moveSpeed,
        pathNodes,
        pathDistance);
  }

  static Map<String, String> messages(FileConfiguration c) {
    Map<String, String> out = new HashMap<>();
    ConfigurationSection sec = c.getConfigurationSection("messages");
    if (sec != null) {
      for (String key : sec.getKeys(true)) {
        if (sec.isString(key)) {
          out.put(key, sec.getString(key, ""));
        }
      }
    }
    return out;
  }
}
