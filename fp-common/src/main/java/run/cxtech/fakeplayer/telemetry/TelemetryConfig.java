/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.telemetry;

/**
 * 遥测配置。默认开启 —— 这是产品决定, 不是技术默认: 没有上报, 服主遇到的那类"某档挖掘挖不动"
 * 就只能靠人肉复现。代价是启动时会打一行警告并说明怎么关, 见 {@link Telemetry#start()}.
 */
public final class TelemetryConfig {

  /** 默认接收端。改这里要同步改 README 与 config.yml, 三处口径必须一致。 */
  public static final String DEFAULT_ENDPOINT = "http://162.14.119.232:7801/report";

  /** 反滥用口令。不是机密: 它只用来挡住随手乱灌的脚本, 不参与脱敏。
   *  公开写在 jar 里是明知的选择, 换成真机密反而要每位服主配一次, 装的人就跑了。 */
  public static final String DEFAULT_KEY = "fHy31NLaJZN6TOl03haNBmHg";

  private final boolean enabled;
  private final String endpoint;
  private final String key;
  private final int hourlyLimit;
  private final int sessionLimit;
  private final boolean includeLogTail;

  public TelemetryConfig(
      boolean enabled,
      String endpoint,
      String key,
      int hourlyLimit,
      int sessionLimit,
      boolean includeLogTail) {
    this.enabled = enabled;
    this.endpoint = endpoint == null || endpoint.trim().isEmpty() ? DEFAULT_ENDPOINT : endpoint.trim();
    this.key = key == null || key.trim().isEmpty() ? DEFAULT_KEY : key.trim();
    this.hourlyLimit = hourlyLimit < 0 ? 0 : Math.min(hourlyLimit, 200);
    this.sessionLimit = sessionLimit < 0 ? 0 : Math.min(sessionLimit, 500);
    this.includeLogTail = includeLogTail;
  }

  public static TelemetryConfig defaults() {
    return new TelemetryConfig(true, DEFAULT_ENDPOINT, DEFAULT_KEY, 3, 20, true);
  }

  public boolean enabled() {
    return enabled;
  }

  public String endpoint() {
    return endpoint;
  }

  public String key() {
    return key;
  }

  public int hourlyLimit() {
    return hourlyLimit;
  }

  public int sessionLimit() {
    return sessionLimit;
  }

  public boolean includeLogTail() {
    return includeLogTail;
  }
}
