/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

/**
 * 只读配置访问。键名沿用旧版 config.yml, 取值失败一律回落到默认值。
 *
 * <p>公共层不认 YAML 也不认 JSON, 平台层自己实现。
 */
public interface Config {

  String getString(String key, String def);

  int getInt(String key, int def);

  long getLong(String key, long def);

  double getDouble(String key, double def);

  boolean getBoolean(String key, boolean def);
}
