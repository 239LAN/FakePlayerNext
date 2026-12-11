/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;
import java.util.logging.Logger;
import run.cxtech.fakeplayer.telemetry.Telemetry;
import run.cxtech.fakeplayer.telemetry.TelemetryConfig;

/**
 * Fabric 侧的遥测接线。
 *
 * <p>Fabric 版没有 YAML 配置体系(公共层也不认 YAML), 所以用一份 {@code telemetry.properties}:
 * 键名和 Bukkit 那边 config.yml 里的 telemetry 段完全对应, 服主在两边看到的是同一套说法。
 *
 * <p>文件不存在时按默认值(开启)走, 并且把这份文件写出来 —— 默认开启的东西必须让服主看得见、
 * 改得动, 否则那行警告就只是在通知"你没办法"。
 */
final class FabricTelemetry {

  private FabricTelemetry() {}

  static Telemetry install(File dataFolder, Logger log, String version) {
    try {
      File file = new File(dataFolder, "telemetry.properties");
      Properties props = new Properties();
      if (file.isFile()) {
        InputStream in = new FileInputStream(file);
        try {
          props.load(in);
        } finally {
          in.close();
        }
      } else {
        writeTemplate(file);
      }
      TelemetryConfig config =
          new TelemetryConfig(
              bool(props, "enabled", true),
              props.getProperty("endpoint", TelemetryConfig.DEFAULT_ENDPOINT),
              props.getProperty("key", TelemetryConfig.DEFAULT_KEY),
              integer(props, "hourly-limit", 3),
              integer(props, "session-limit", 20),
              bool(props, "include-log-tail", true));
      Telemetry telemetry = Telemetry.create(config, log, dataFolder);
      telemetry.platform("fabric", modVersion("minecraft"), "fabric26", version);
      Telemetry.install(telemetry);
      telemetry.start();
      return telemetry;
    } catch (Throwable t) {
      log.fine("遥测安装失败, 本次不上报: " + t);
      return Telemetry.get();
    }
  }

  private static void writeTemplate(File file) {
    try {
      File dir = file.getParentFile();
      if (dir != null && !dir.exists() && !dir.mkdirs()) {
        return;
      }
      StringBuilder sb = new StringBuilder();
      sb.append("# FakePlayerNext (Fabric) 遥测配置\n");
      sb.append("# 默认开启: 插件报错时把脱敏后的错误报告发到下面这个接收端。\n");
      sb.append("# 不采集玩家名/UUID/IP/服务器地址/世界名/文件路径; 玩家名会打码成 P1、P2。\n");
      sb.append("# 关掉: enabled=false, 或运行中执行 /bot telemetry off\n");
      sb.append("enabled=true\n");
      sb.append("endpoint=").append(TelemetryConfig.DEFAULT_ENDPOINT).append('\n');
      sb.append("key=").append(TelemetryConfig.DEFAULT_KEY).append('\n');
      sb.append("hourly-limit=3\n");
      sb.append("session-limit=20\n");
      sb.append("include-log-tail=true\n");
      java.io.FileOutputStream out = new java.io.FileOutputStream(file);
      try {
        out.write(sb.toString().getBytes("UTF-8"));
      } finally {
        out.close();
      }
    } catch (Throwable ignored) {
      // 写不出来就只用内存里的默认值
    }
  }

  /** 从模组元数据里取版本号, 拿不到就写 unknown: 报告里宁可缺一项, 也不要瞎猜。 */
  private static String modVersion(String id) {
    try {
      return net.fabricmc.loader.api.FabricLoader.getInstance()
          .getModContainer(id)
          .map(c -> c.getMetadata().getVersion().getFriendlyString())
          .orElse("unknown");
    } catch (Throwable t) {
      return "unknown";
    }
  }

  private static boolean bool(Properties p, String key, boolean def) {
    String raw = p.getProperty(key);
    if (raw == null) {
      return def;
    }
    return "true".equalsIgnoreCase(raw.trim()) || "on".equalsIgnoreCase(raw.trim());
  }

  private static int integer(Properties p, String key, int def) {
    try {
      return Integer.parseInt(p.getProperty(key, String.valueOf(def)).trim());
    } catch (Throwable t) {
      return def;
    }
  }
}
