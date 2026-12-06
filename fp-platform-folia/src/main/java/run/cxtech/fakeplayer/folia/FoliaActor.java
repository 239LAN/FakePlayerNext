/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.folia;

import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.Locatable;

/**
 * Folia 侧的执行者包装。
 *
 * <p>命令会在区域线程上执行, 而回话的对象(玩家)可能在另一条区域线程上, 所以发给玩家的消息一律回到玩家自己的区域线程再发。
 * 控制台没有这个问题, 直接写。
 */
public final class FoliaActor implements Actor, Locatable {

  private static final UUID NIL = new UUID(0L, 0L);

  private final Plugin plugin;
  private final CommandSender sender;
  private final Player player;

  public FoliaActor(Plugin plugin, CommandSender sender) {
    this.plugin = plugin;
    this.sender = sender;
    this.player = sender instanceof Player p ? p : null;
  }

  public Player player() {
    return player;
  }

  @Override
  public String name() {
    return player != null ? player.getName() : "CONSOLE";
  }

  @Override
  public UUID id() {
    return player != null ? player.getUniqueId() : NIL;
  }

  @Override
  public boolean isPlayer() {
    return player != null;
  }

  @Override
  public boolean hasPermission(String node) {
    return node == null || node.isEmpty() || sender.hasPermission(node);
  }

  @Override
  public void send(String message) {
    if (player == null) {
      sender.sendMessage(message);
      return;
    }
    player.getScheduler().run(plugin, scheduled -> sender.sendMessage(message), null);
  }

  @Override
  public String worldName() {
    return player != null ? player.getWorld().getName() : null;
  }

  @Override
  public double x() {
    return player != null ? player.getLocation().getX() : 0;
  }

  @Override
  public double y() {
    return player != null ? player.getLocation().getY() : 0;
  }

  @Override
  public double z() {
    return player != null ? player.getLocation().getZ() : 0;
  }

  @Override
  public float yaw() {
    return player != null ? player.getLocation().getYaw() : 0;
  }

  @Override
  public float pitch() {
    return player != null ? player.getLocation().getPitch() : 0;
  }
}
