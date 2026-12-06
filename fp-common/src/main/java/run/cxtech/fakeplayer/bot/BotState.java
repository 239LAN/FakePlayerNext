/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bot;

/** 假人状态机。迁移只由 Bot 自己或核心层在锁内进行。 */
public enum BotState {
  /** 已登记, 尚未投入世界 */
  REGISTERED,
  /** 正在创建实体 */
  SPAWNING,
  /** 在线且被 tick */
  ONLINE,
  /** 正在注销 */
  DESPAWNING,
  /** 已下线, 记录保留 */
  OFFLINE
}
