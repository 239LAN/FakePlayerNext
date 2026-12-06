/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

import java.util.UUID;

/** 命令执行者抽象: 玩家、控制台、命令方块、Fabric 命令源都实现它。 */
public interface Actor {

  String name();

  UUID id();

  boolean isPlayer();

  boolean hasPermission(String node);

  void send(String message);
}
