/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.folia;

import java.io.File;
import java.util.logging.Logger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;
import run.cxtech.fakeplayer.api.Config;
import run.cxtech.fakeplayer.api.Host;

/** 把 Folia 平台侧的能力收成一个 Host, 交给版本变体。与 Paper 版的 PaperHost 同构。 */
final class FoliaHost implements Host {

  private final Plugin plugin;
  private final Config config;

  FoliaHost(Plugin plugin) {
    this.plugin = plugin;
    final FileConfiguration c = plugin.getConfig();
    this.config =
        new Config() {
          @Override
          public String getString(String key, String def) {
            return c.getString(key, def);
          }

          @Override
          public int getInt(String key, int def) {
            return c.getInt(key, def);
          }

          @Override
          public long getLong(String key, long def) {
            return c.getLong(key, def);
          }

          @Override
          public double getDouble(String key, double def) {
            return c.getDouble(key, def);
          }

          @Override
          public boolean getBoolean(String key, boolean def) {
            return c.getBoolean(key, def);
          }
        };
  }

  @Override
  public Object plugin() {
    return plugin;
  }

  @Override
  public Logger log() {
    return plugin.getLogger();
  }

  @Override
  public Config config() {
    return config;
  }

  @Override
  public String dataFolder() {
    return new File(plugin.getDataFolder(), "").getAbsolutePath();
  }
}
