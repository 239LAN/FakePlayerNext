/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bukkit;

import java.io.File;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import run.cxtech.fakeplayer.telemetry.Telemetry;
import run.cxtech.fakeplayer.telemetry.TelemetryConfig;

/**
 * Bukkit 侧的遥测接线。
 *
 * <p>位置很关键: 它在 {@code wire.enable()} 之前就装好, 所以「接线层装配失败」「变体不受支持」
 * 这类最需要上报的启动故障也在采集范围内 —— 那些故障恰恰发生在插件还没跑起来的时刻。
 *
 * <p>只做配置映射和平台信息填充, 规则全在公共层。
 */
public final class TelemetryHook {

  private final JavaPlugin plugin;
  private Telemetry telemetry;
  private String platform = "unknown";

  public TelemetryHook(JavaPlugin plugin) {
    this.plugin = plugin;
  }

  /** 安装并启动。失败绝不影响插件加载。 */
  public Telemetry install() {
    try {
      plugin.saveDefaultConfig();
      FileConfiguration c = plugin.getConfig();
      TelemetryConfig config =
          new TelemetryConfig(
              c.getBoolean("telemetry.enabled", true),
              c.getString("telemetry.endpoint", TelemetryConfig.DEFAULT_ENDPOINT),
              c.getString("telemetry.key", TelemetryConfig.DEFAULT_KEY),
              c.getInt("telemetry.hourly-limit", 3),
              c.getInt("telemetry.session-limit", 20),
              c.getBoolean("telemetry.include-log-tail", true));

      telemetry = Telemetry.create(config, plugin.getLogger(), new File(plugin.getDataFolder().getPath()));
      platform = Platform.detect();
      telemetry.platform(
          platform,
          Bukkit.getBukkitVersion(),
          "pending",
          plugin.getDescription().getVersion());
      // 在线玩家名也要打码: 异常消息里最常见的隐私就是"玩家 X 触发了这个命令"。
      telemetry.names(
          () -> {
            java.util.List<String> names = new java.util.ArrayList<>();
            for (org.bukkit.entity.Player player : Bukkit.getOnlinePlayers()) {
              names.add(player.getName());
            }
            return names;
          });
      Telemetry.install(telemetry);
      telemetry.start();
      return telemetry;
    } catch (Throwable t) {
      plugin.getLogger().fine("遥测安装失败, 本次不上报: " + t);
      return Telemetry.get();
    }
  }

  /** 变体选定之后补上真实实现名, 让报告能区分"哪一档实现出的问题"。 */
  public void variant(String variant) {
    if (telemetry != null && variant != null) {
      telemetry.platform(
          platform,
          Bukkit.getBukkitVersion(),
          variant,
          plugin.getDescription().getVersion());
    }
  }

  public void capture(String code, Throwable t) {
    Telemetry.get().capture(code, null, t);
  }
}
