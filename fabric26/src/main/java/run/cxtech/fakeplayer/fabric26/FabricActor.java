/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.Locatable;

/**
 * Fabric 侧的执行者包装: 玩家 / 控制台 / 命令方块统一成一个 Actor。
 *
 * <p>权限沿用原版等级: 2 级(管理员)才放行。Fabric 没有 Bukkit 的权限系统, 另立一套就得自己实现,
 * 这一版没有那个必要。
 */
public final class FabricActor implements Actor, Locatable {

  private static final UUID NIL = new UUID(0L, 0L);
  private static final int ADMIN_LEVEL = 2;

  private final CommandSourceStack source;
  private final ServerPlayer player;

  public FabricActor(CommandSourceStack source) {
    this.source = source;
    this.player = source.getEntity() instanceof ServerPlayer p ? p : null;
  }

  @Override
  public String name() {
    return player != null ? player.getGameProfile().name() : "CONSOLE";
  }

  @Override
  public UUID id() {
    return player != null ? player.getUUID() : NIL;
  }

  @Override
  public boolean isPlayer() {
    return player != null;
  }

  @Override
  public boolean hasPermission(String node) {
    return source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
  }

  @Override
  public void send(String message) {
    if (message == null || message.isEmpty()) {
      return;
    }
    source.sendSystemMessage(render(message));
  }

  @Override
  public String worldName() {
    return player != null ? player.level().dimension().identifier().toString() : "minecraft:overworld";
  }

  @Override
  public double x() {
    return player != null ? player.getX() : 0;
  }

  @Override
  public double y() {
    return player != null ? player.getY() : 0;
  }

  @Override
  public double z() {
    return player != null ? player.getZ() : 0;
  }

  @Override
  public float yaw() {
    return player != null ? player.getYRot() : 0f;
  }

  @Override
  public float pitch() {
    return player != null ? player.getXRot() : 0f;
  }

  /**
   * 消息表里带 § 色码(整个项目的消息都用这套写法), 这里翻成组件再发。
   *
   * <p>不引 adventure 的 legacy 序列化器: 那是服务端自带的库, 编译期不在类路径上, 为了一个翻译函数
   * 去加一条依赖不划算, 就地按 ChatFormatting 解一遍足够。
   */
  @SuppressWarnings("deprecation")
  private static Component render(String message) {
    MutableComponent out = Component.empty();
    Style style = Style.EMPTY;
    StringBuilder buffer = new StringBuilder();
    for (int i = 0; i < message.length(); i++) {
      char c = message.charAt(i);
      if (c == '§' && i + 1 < message.length()) {
        if (buffer.length() > 0) {
          out.append(Component.literal(buffer.toString()).setStyle(style));
          buffer.setLength(0);
        }
        ChatFormatting format = ChatFormatting.getByCode(Character.toLowerCase(message.charAt(++i)));
        if (format != null) {
          boolean isColor = format.ordinal() <= ChatFormatting.WHITE.ordinal();
          style = isColor ? Style.EMPTY.applyFormat(format) : style.applyFormat(format);
        }
        continue;
      }
      buffer.append(c);
    }
    if (buffer.length() > 0) {
      out.append(Component.literal(buffer.toString()).setStyle(style));
    }
    return out;
  }
}
