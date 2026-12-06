/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.ui;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.core.FakePlayerCore;

/**
 * 拾取开关的执行者。
 *
 * <p>为什么不用 {@code LivingEntity#setCanPickupItems}: 那个方法是给生物用的, 玩家走的是另一条拾取路径
 * (ItemEntity 直接往背包里塞), 设了也不拦。拾取事件是所有版本、三个平台都有的口径, 在这里取消最可靠,
 * 而且取消之后物品原地不动, 不会出现「捡起来又丢出去」的抖动。
 */
public final class PickupGuard implements Listener {

  private final FakePlayerCore core;

  public PickupGuard(FakePlayerCore core) {
    this.core = core;
  }

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  public void onPickup(EntityPickupItemEvent event) {
    if (!(event.getEntity() instanceof Player player)) {
      return;
    }
    Bot bot = core.registry().get(player.getName());
    if (bot == null) {
      return;
    }
    if (!bot.traits().pickup()) {
      event.setCancelled(true);
    }
  }
}
