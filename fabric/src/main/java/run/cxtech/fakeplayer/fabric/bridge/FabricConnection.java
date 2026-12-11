/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric.bridge;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;

import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;

/**
 * 1.21.1 的假人连接桩。
 *
 * <p>没有真实网卡: 下行包直接丢弃, 协议注册与断开回调都是空实现。 服务端有些路径(例如 flush)会直接摸 channel, 所以挂一个内嵌 channel 当占位, 保证
 * channel.eventLoop() / pipeline 不 NPE, 同时不产生任何真实流量。
 *
 * <p>与 26.x 的差别: 入站监听走 {@code setListenerForServerboundHandshake}, 发包回调是 PacketSendListener,
 * 而不是 26.x 的 ChannelFutureListener + ProtocolInfo。
 */
public final class FabricConnection extends Connection {

  private static final java.util.logging.Logger DEBUG =
      java.util.logging.Logger.getLogger("FakePlayerNext");

  public FabricConnection() {
    super(PacketFlow.SERVERBOUND);
    attach(this);
    // 原版 Connection 的 channel 是私有字段(Paper 的开发包里被放宽), 而 placeNewPlayer 会沿着
    // 「listener -> connection.channel」这条路直接 writeAndFlush。不把 channel 装上的话,
    // 建假人的第一步就是 NullPointerException。这里按类型反射把占位 channel 塞进去。
  }

  /**
   * 给一个 Connection 装上占位 channel。
   *
   * <p>反射按字段类型找, 不按名字: 运行期字段名是 intermediary 的 field_xxxxx, 写死名字换个版本就废。
   * 原版服务端没有模块强封装(类在 unnamed module 里), setAccessible 可以用。
   */
  static void attach(Connection connection) {
    if (connection == null) {
      return;
    }
    Channel channel = new EmbeddedChannel();
    for (Class<?> type = connection.getClass(); type != null; type = type.getSuperclass()) {
      for (java.lang.reflect.Field field : type.getDeclaredFields()) {
        if ("io.netty.channel.Channel".equals(field.getType().getName())) {
          try {
            field.setAccessible(true);
            field.set(connection, channel);
            DEBUG.info("attach channel ok on " + connection.getClass().getName());
          } catch (Throwable failed) {
            DEBUG.log(java.util.logging.Level.WARNING, "attach channel 失败: " + field, failed);
          }
        }
      }
    }
  }

  /**
   * 顺手把监听器里那个 Connection 也装上占位 channel。
   *
   * <p>监听器的 connection 字段是 protected, 这里按类型反射取, 不碰访问修饰符之外的假设。
   */
  static void attachListener(ServerPlayer player) {
    Object listener = player == null ? null : player.connection;
    if (listener == null) {
      return;
    }
    for (Class<?> type = listener.getClass(); type != null; type = type.getSuperclass()) {
      for (java.lang.reflect.Field field : type.getDeclaredFields()) {
        if (Connection.class.getName().equals(field.getType().getName())) {
          try {
            field.setAccessible(true);
            attach((Connection) field.get(listener));
            DEBUG.info("attach listener ok");
          } catch (Throwable failed) {
            DEBUG.log(java.util.logging.Level.WARNING, "attach listener 失败: " + field, failed);
          }
        }
      }
    }
  }

  @Override
  public void setListenerForServerboundHandshake(PacketListener listener) {
    // 假人不收包
  }

  @Override
  public void send(Packet<?> packet) {
    // 丢弃
  }

  @Override
  public void send(Packet<?> packet, PacketSendListener listener) {
    // 丢弃
  }

  @Override
  public void send(Packet<?> packet, PacketSendListener listener, boolean flush) {
    // 丢弃
  }

  @Override
  public boolean isConnected() {
    return true;
  }

  @Override
  public void tick() {
    // 不跑 keep-alive, 否则假人会被判超时踢出
  }

  @Override
  public void handleDisconnection() {
    // 主动注销时由 PlayerList 处理, 这里不做二次清理
  }

  @Override
  public void channelActive(ChannelHandlerContext ctx) {
    // 无真实连接
  }

  @Override
  public void channelInactive(ChannelHandlerContext ctx) {
    // 无真实连接
  }

  @Override
  public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
    // 假人链路上的异常不值得刷屏
  }

}
