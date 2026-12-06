/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

/**
 * 平台宿主向 NMS 变体暴露的最小能力面。
 *
 * <p>全部是 JDK 类型: 变体只拿到一个 Object 形态的平台实例 (需要时自己转型), 公共层因此永远看不到 Bukkit / Fabric 的符号。
 * 这是「同一个 jar 里塞多个版本变体」的前提。
 */
public interface Host {

  /** 平台插件实例 (Bukkit 下是 JavaPlugin, Fabric 下是模组入口)。由变体自己转型。 */
  Object plugin();

  /** 日志。 */
  java.util.logging.Logger log();

  /** 配置。 */
  Config config();

  /** 插件数据目录的绝对路径。 */
  String dataFolder();
}
