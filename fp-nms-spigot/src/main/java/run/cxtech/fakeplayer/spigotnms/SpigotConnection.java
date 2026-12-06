/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.net.InetSocketAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/**
 * Spigot 侧的假人连接桩。
 *
 * <p>Spigot 没有 Paper 那套 Connection 便捷子类，只能自己继承。要点与 Paper 版一致：不碰真实 socket、不发真实包，
 * 但必须挂一个内嵌 channel，否则服务端走 flush 时 channel.eventLoop() 直接 NPE 崩服。
 *
 * <p>与 Paper 版的差别：Spigot 没有 isRealPlayer 标记，也不需要处理 Paper 的统计分流，所以这里只做纯粹的通道占位。
 */
public final class SpigotConnection extends Connection {

  public SpigotConnection() {
    super(PacketFlow.SERVERBOUND);
    this.channel = new EmbeddedChannel(new DiscardOutbound());
    this.address = new InetSocketAddress("127.0.0.1", 0);
  }

  @Override
  public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> info, T listener) {
    // 假人不收包: 登录、配置、游戏三阶段的下行协议注册都跳过
  }

  @Override
  public void setupOutboundProtocol(ProtocolInfo<?> info) {
    // 假人不发包
  }

  @Override
  public void send(Packet<?> packet) {
    // 丢弃: 假人没有客户端
  }

  @Override
  public void send(Packet<?> packet, ChannelFutureListener listener) {
    // 丢弃
  }

  @Override
  public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
    // 丢弃
  }

  @Override
  public boolean isConnected() {
    return true;
  }

  @Override
  public void tick() {
    // 不跑 keep-alive, 否则 15 秒后被服务端判定超时踢下线
  }

  @Override
  public void handleDisconnection() {
    // 注销时由 PlayerList 统一处理, 这里不做二次清理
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
    // 假人链路上的异常不刷屏
  }

  /** 写出即回收, 防止有代码绕过 send() 直接写 channel 造成引用堆积。 */
  private static final class DiscardOutbound extends ChannelOutboundHandlerAdapter {

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
      ReferenceCountUtil.release(msg);
      promise.setSuccess();
    }
  }
}
