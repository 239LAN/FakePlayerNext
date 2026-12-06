/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.ui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * 设置菜单的容器标记。
 *
 * <p>只放一个假人名字: 点击事件靠 {@code instanceof MenuHolder} 认出「这是我们自己的界面」,
 * 再去登记表里取那个假人。不用标题字符串判断 —— 标题是给玩家看的, 会被语言和配置改动。
 */
public final class MenuHolder implements InventoryHolder {

  private final String botName;
  private Inventory inventory;

  public MenuHolder(String botName) {
    this.botName = botName;
  }

  public String botName() {
    return botName;
  }

  /** 由 SettingsMenu 在 createInventory 之后回填。 */
  void inventory(Inventory inventory) {
    this.inventory = inventory;
  }

  @Override
  public Inventory getInventory() {
    return inventory;
  }
}
