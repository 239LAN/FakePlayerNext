/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

/**
 * 一个服务端版本对应的 NMS 实现。
 *
 * <p>每个变体是一个独立模块、独立包名 (例如 {@code nms.mc1211})、独立 dev bundle 编译出来的, 打进同一个发行 jar。
 * 启动时只加载命中的那一个, 其余类根本不会被链接, 所以同一 jar 里并存多个版本不会互相污染。
 *
 * <p>实现类必须是 public 且有无参构造。
 */
public interface NmsVariant {

  /** 变体标识, 例如 {@code paper-1.21.1}。用于日志与诊断。 */
  String id();

  /**
   * 该变体是否适配当前服务端。
   *
   * @param mcVersion 归一化后的版本号, 例如 {@code 1.21.1} / {@code 26.3}
   */
  boolean accepts(String mcVersion);

  /** 造出干活的那一层。 */
  BotBridge newBridge(Host host, Scheduler scheduler);
}
