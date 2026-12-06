/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms.mc12111;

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
 * 假人连接桩。
 *
 * <p>没有真实网卡：下行包直接丢弃，上行协议注册与断开回调都做成空实现。 但服务端有些路径(例如 flush)会直接摸 channel，所以这里挂一个内嵌 channel
 * 当占位， 保证 channel.eventLoop() / pipeline 这些调用不会 NPE，同时不产生任何真实流量。
 */
public final class Spigot12111Connection extends Connection {

  public Spigot12111Connection() {
    super(PacketFlow.SERVERBOUND);
    EmbeddedChannel channel = new EmbeddedChannel(new DiscardOutbound());
    this.channel = channel;
    this.address = new InetSocketAddress("127.0.0.1", 0);
  }

  @Override
  public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> info, T listener) {
    // 假人不收包
  }

  @Override
  public void setupOutboundProtocol(ProtocolInfo<?> info) {
    // 假人不发包
  }

  @Override
  public void send(Packet<?> packet) {
    // 丢弃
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

  /** 把写出去的东西就地回收, 防止有人绕过 send() 直接写 channel 造成内存堆积。 */
  private static final class DiscardOutbound extends ChannelOutboundHandlerAdapter {

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
      ReferenceCountUtil.release(msg);
      promise.setSuccess();
    }
  }
}
