/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

/**
 * 平台接线层的统一契约: 一个 jar 同时装着 Paper / Spigot / Folia 三套接线, 启动时按运行期平台挑一套。
 *
 * <p>参数一律用 Object: 这个接口要放在 fp-common 里 (Java 8, 且受平台符号守卫约束), 不能出现
 * org.bukkit 的符号。实现方自己转型 —— 与 {@link Host} 是同一个思路。
 *
 * <p>为什么不是「一个入口类 new 另一个 JavaPlugin」: 没被插件管理器注册过的 JavaPlugin 实例,
 * 调 getLogger / getConfig / getDataFolder 会直接抛 IllegalStateException, 只能把接线逻辑抽出来,
 * 由真正的入口把自身传给实现方。
 */
public interface PluginWire {

  /** 启用。参数是插件主类实例 (Bukkit 下即 JavaPlugin)。 */
  void enable(Object plugin);

  /** 停用。 */
  void disable();

  /** 命令分发。参数依次为 CommandSender / Command / label / args。 */
  boolean command(Object sender, Object command, String label, String[] args);

  /** 补全。参数依次为 CommandSender / Command / alias / args。 */
  java.util.List<String> tab(Object sender, Object command, String alias, String[] args);
}
