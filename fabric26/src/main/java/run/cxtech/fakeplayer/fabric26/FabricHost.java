/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import java.io.File;
import java.util.logging.Logger;
import net.fabricmc.loader.api.FabricLoader;
import run.cxtech.fakeplayer.api.Config;
import run.cxtech.fakeplayer.api.Host;

/**
 * 把 Fabric 侧的能力收成一个 Host。
 *
 * <p>配置暂时只有默认值: Fabric 版还没有自己的配置文件格式, 桥接层目前也不读配置,
 * 先如实给出一份默认值, 不假装读到了文件。
 */
final class FabricHost implements Host {

  private final FabricMod mod;
  private final Logger log;
  private final String dataFolder;

  FabricHost(FabricMod mod, Logger log) {
    this.mod = mod;
    this.log = log;
    this.dataFolder =
        new File(FabricLoader.getInstance().getConfigDir().toFile(), "fakeplayernext").getAbsolutePath();
  }

  @Override
  public Object plugin() {
    return mod;
  }

  @Override
  public Logger log() {
    return log;
  }

  @Override
  public Config config() {
    return DEFAULTS;
  }

  @Override
  public String dataFolder() {
    return dataFolder;
  }

  private static final Config DEFAULTS =
      new Config() {
        @Override
        public String getString(String key, String def) {
          return def;
        }

        @Override
        public int getInt(String key, int def) {
          return def;
        }

        @Override
        public long getLong(String key, long def) {
          return def;
        }

        @Override
        public double getDouble(String key, double def) {
          return def;
        }

        @Override
        public boolean getBoolean(String key, boolean def) {
          return def;
        }
      };
}
