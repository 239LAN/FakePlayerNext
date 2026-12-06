/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms.mc1211;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.net.InetSocketAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/**
 * 1.21.1 的假人连接桩。
 *
 * <p>没有真实网卡: 下行包直接丢弃, 协议注册与断开回调都是空实现。 服务端有些路径(例如 flush)会直接摸 channel, 所以挂一个内嵌 channel 当占位, 保证
 * channel.eventLoop() / pipeline 不 NPE, 同时不产生任何真实流量。
 *
 * <p>与 26.x 的差别: 入站监听走 {@code setListenerForServerboundHandshake}, 发包回调是 PacketSendListener,
 * 而不是 26.x 的 ChannelFutureListener + ProtocolInfo。
 */
public final class Spigot1211Connection extends Connection {

  public Spigot1211Connection() {
    super(PacketFlow.SERVERBOUND);
    this.channel = new EmbeddedChannel(new DiscardOutbound());
    this.address = new InetSocketAddress("127.0.0.1", 0);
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

  /** 把写出去的东西就地回收, 防止有人绕过 send() 直接写 channel 造成内存堆积。 */
  private static final class DiscardOutbound extends ChannelOutboundHandlerAdapter {

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
      ReferenceCountUtil.release(msg);
      promise.setSuccess();
    }
  }
}
