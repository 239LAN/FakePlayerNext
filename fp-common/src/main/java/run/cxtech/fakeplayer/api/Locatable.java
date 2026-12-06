/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

/**
 * 带坐标的执行者。
 *
 * <p>平台层把「玩家站在哪」这个信息实现进 {@link Actor} 里，公共层与 NMS 层都只认这个接口， 不认任何平台类型。控制台、命令方块不实现它，
 * 由平台层决定落到世界出生点。
 */
public interface Locatable {

  String worldName();

  double x();

  double y();

  double z();

  float yaw();

  float pitch();
}
