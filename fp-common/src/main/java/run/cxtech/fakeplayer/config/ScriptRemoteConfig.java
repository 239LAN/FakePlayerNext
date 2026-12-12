/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.config;

/**
 * 远程脚本的开关与限额。
 *
 * <p>两类来源分开控制: 任意 URL(默认关闭)和官方编辑器脚本 ID(默认开启)。分成两个开关是因为风险不同 ——
 * URL 由调用者给出, 等于让服务器去访问任意地址; 脚本 ID 只能拼到固定的官方域名后面, 地址形状是受控的。
 *
 * <p>限额统一在这里收口, 而不是散在取脚本的代码里: 超时、体积、能不能访问内网地址都是「一次配置, 处处生效」。
 */
public final class ScriptRemoteConfig {

  /** 官方图形化脚本编辑器的取脚本地址前缀。那个站点还没上线, 这里先按约定形状固定下来。 */
  public static final String DEFAULT_ID_BASE = "https://fpscript.cxmc.net/id/";

  private final boolean urlEnabled;
  private final boolean idEnabled;
  private final String idBase;
  private final int timeoutMs;
  private final int maxBytes;
  private final boolean allowPrivate;

  public ScriptRemoteConfig(
      boolean urlEnabled,
      boolean idEnabled,
      String idBase,
      int timeoutMs,
      int maxBytes,
      boolean allowPrivate) {
    this.urlEnabled = urlEnabled;
    this.idEnabled = idEnabled;
    this.idBase = normalizeBase(idBase);
    // 1 秒以下等于必然失败, 15 秒以上会把开服用的一条命令拖成"卡住了"
    this.timeoutMs = timeoutMs < 1000 ? 1000 : Math.min(timeoutMs, 15000);
    // 4 KB 装不下正经脚本, 1 MB 以上对一份 JSON 来说已经过分了
    this.maxBytes = maxBytes < 4096 ? 4096 : Math.min(maxBytes, 1_048_576);
    this.allowPrivate = allowPrivate;
  }

  /** 默认值: URL 关闭, 脚本 ID 开启, 其余按保守值。 */
  public static ScriptRemoteConfig defaults() {
    return new ScriptRemoteConfig(false, true, DEFAULT_ID_BASE, 5000, 262_144, false);
  }

  private static String normalizeBase(String raw) {
    String base = raw == null || raw.trim().isEmpty() ? DEFAULT_ID_BASE : raw.trim();
    return base.endsWith("/") ? base : base + "/";
  }

  /** 从任意键值读取器建一份; 键名与 config.yml 里的一致。 */
  public static ScriptRemoteConfig from(Reader reader) {
    ScriptRemoteConfig def = defaults();
    return new ScriptRemoteConfig(
        reader.bool("scripts.remote.url-enabled", def.urlEnabled),
        reader.bool("scripts.remote.id-enabled", def.idEnabled),
        reader.string("scripts.remote.id-base", def.idBase),
        reader.integer("scripts.remote.timeout-ms", def.timeoutMs),
        reader.integer("scripts.remote.max-bytes", def.maxBytes),
        reader.bool("scripts.remote.allow-private", def.allowPrivate));
  }

  /** 键值读取器: Bukkit 那边是 FileConfiguration, Fabric 那边是 Properties。 */
  public interface Reader {
    String string(String key, String def);

    int integer(String key, int def);

    boolean bool(String key, boolean def);
  }

  /** 是否允许从任意 URL 取脚本。 */
  public boolean urlEnabled() {
    return urlEnabled;
  }

  /** 是否允许按脚本 ID 从官方编辑器取脚本。 */
  public boolean idEnabled() {
    return idEnabled;
  }

  /** 脚本 ID 的地址前缀, 保证以 / 结尾。 */
  public String idBase() {
    return idBase;
  }

  /** 连接与读取超时(毫秒)。 */
  public int timeoutMs() {
    return timeoutMs;
  }

  /** 单份脚本体上限(字节)。 */
  public int maxBytes() {
    return maxBytes;
  }

  /**
   * 是否允许访问回环、内网与链路本地地址。
   *
   * <p>默认禁止: 这条开关一开, 服务器就成了别人手里的代理, 能探内网端口、能读本机服务。
   */
  public boolean allowPrivate() {
    return allowPrivate;
  }
}
