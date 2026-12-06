/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bot;

import java.util.Objects;
import java.util.UUID;
import run.cxtech.fakeplayer.action.ActionQueue;

/** 一个假人的运行期状态。可变字段 volatile: 命令线程与 tick 线程会同时读。 */
public final class Bot {

  private final UUID id;
  private volatile String name;
  private final String creator;
  private final long createdAt = System.currentTimeMillis();
  private final ActionQueue actions = new ActionQueue();

  private volatile BotState state = BotState.REGISTERED;
  private volatile String world = "world";
  private volatile double x;
  private volatile double y;
  private volatile double z;
  private volatile float yaw;
  private volatile float pitch;
  private volatile long onlineSince;

  /**
   * 推理开关: 关掉后 tick 照常调度, 但这个假人不跑推理与动作队列。
   *
   * <p>和踢出不是一回事 —— 人还站在世界里, 只是不再思考。放 Bot 上而不是核心层的集合里,
   * 是因为它跟着假人走: 下线重建后不该继承, 也就不该存在别处。
   */
  private volatile boolean paused;

  /** 自动睡醒: 天黑睡、天亮起; 需要平台能读世界时间。 */
  private volatile boolean autoSleep;

  /**
   * 自定义皮肤的纹理值与其签名(Base64, 来自 GameProfile 的 textures 属性)。
   *
   * <p>放 Bot 上是因为它属于「这个人长什么样」, 与在线状态无关: 命令层要能读出来告诉服主当前用的是哪套皮肤,
   * 平台层要能在重建实体后重新贴回去。两个字段要么同时有值, 要么同时为 null。
   */
  private volatile String skinValue;

  private volatile String skinSignature;

  /**
   * 伪造延迟(毫秒), -1 表示不伪造、用真实值。
   *
   * <p>服务端每次收到 keep-alive 或玩家列表刷新都可能把延迟算回去, 所以这不是「设一次就完事」的字段,
   * 核心层会按固定间隔把它重新写回去。
   */
  private volatile int fakePing = -1;

  /**
   * 运行期属性(无敌 / 碰撞 / 发光 / 隐身 / 飞行 / 步行速度)。
   *
   * <p>单独一个对象: 这批字段要一起贴回实体、一起落盘, 摊在 Bot 上会让这两件事都得逐字段手写。
   */
  private final Traits traits = new Traits();

  public Bot(UUID id, String name, String creator) {
    this.id = Objects.requireNonNull(id, "id");
    this.name = Objects.requireNonNull(name, "name");
    this.creator = Objects.requireNonNull(creator, "creator");
  }

  public UUID id() { return id; }
  public String name() { return name; }

  /** 改名; 只允许登记表在持有锁时调用。 */
  public void rename(String newName) { this.name = newName; }
  public String creator() { return creator; }
  public long createdAt() { return createdAt; }
  public ActionQueue actions() { return actions; }

  public BotState state() { return state; }
  public void state(BotState value) { this.state = value; }
  public boolean online() { return state == BotState.ONLINE; }

  public String world() { return world; }
  public double x() { return x; }
  public double y() { return y; }
  public double z() { return z; }
  public float yaw() { return yaw; }
  public float pitch() { return pitch; }

  public void at(String world, double x, double y, double z, float yaw, float pitch) {
    this.world = world;
    this.x = x;
    this.y = y;
    this.z = z;
    this.yaw = yaw;
    this.pitch = pitch;
  }

  public boolean paused() { return paused; }
  public void paused(boolean value) { this.paused = value; }

  public boolean autoSleep() { return autoSleep; }
  public void autoSleep(boolean value) { this.autoSleep = value; }

  /** 自定义皮肤的纹理值; null 表示用离线默认皮肤。 */
  public String skinValue() { return skinValue; }

  public String skinSignature() { return skinSignature; }

  /** 记下皮肤; value 传 null 等于清空。两个字段一起改, 避免出现「有值没签名」的中间态。 */
  public void skin(String value, String signature) {
    this.skinValue = value;
    this.skinSignature = value == null ? null : signature;
  }

  public boolean hasSkin() { return skinValue != null; }

  /** 伪造延迟, -1 表示不伪造。 */
  public int fakePing() { return fakePing; }

  public void fakePing(int millis) { this.fakePing = millis; }

  /** 运行期属性; 永远是同一个对象, 只改其中的字段。 */
  public Traits traits() { return traits; }

  public long onlineSince() { return onlineSince; }
  public void onlineSince(long tick) { this.onlineSince = tick; }
  public long onlineTicks(long now) { return onlineSince == 0 ? 0 : now - onlineSince; }

  @Override
  public String toString() { return "Bot[" + name + ", " + state + "]"; }
}
