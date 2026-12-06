/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigot;

import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.Locatable;

/**
 * Spigot 侧的执行者包装。
 *
 * <p>与 Paper 用同一套 Bukkit 接口，但这是 Spigot 的独立实现: Spigot 没有 Paper 的 CommandSender 扩展，
 * 也不保证有 Adventure 的 Component 通道，所以直接走经典 sendMessage。
 */
public final class SpigotActor implements Actor, Locatable {

  private static final UUID NIL = new UUID(0L, 0L);

  private final CommandSender sender;
  private final Player player;

  public SpigotActor(CommandSender sender) {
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
    sender.sendMessage(message);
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
