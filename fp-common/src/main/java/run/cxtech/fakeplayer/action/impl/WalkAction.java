/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.action.impl;

import run.cxtech.fakeplayer.action.Action;
import run.cxtech.fakeplayer.action.ActionReport;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.BotExtras;
import run.cxtech.fakeplayer.api.BotStatus;
import run.cxtech.fakeplayer.bot.Bot;

/**
 * 沿一串落脚点走。{@code move} 与 {@code goto} 共用这一份: 前者给一条直线上的点, 后者给寻路结果。
 *
 * <p>三件事必须写清楚:
 *
 * <ul>
 *   <li>位置不靠服务端物理推: 假人的连接是桩, 没有客户端移动包进来, 服务端不会自己把人往前挪,
 *       所以每 tick 由这里算好下一格再交给平台落位。
 *   <li>落位有节流: 每 tick 都发一次传送在几十个人同时走的时候开销太大, 攒够 0.35 格再发一次,
 *       走 0.2 格/tick 就是每两 tick 发一次, 视觉上仍然连续。
 *   <li>每一步都先探一下脚与头那两格: 路是算出来的, 但算完到走完之间别人可能在那儿放了一堵墙。
 */
public final class WalkAction implements Action {

  /** 每 tick 最多挪多少格, 超过这个数就当配置写错了。 */
  private static final double MAX_STEP = 1.0d;

  /** 攒够这么远才真正落一次位。 */
  private static final double SEND_DISTANCE = 0.35d;

  /** 到点的容差: 水平 0.1 格、竖直 0.15 格。 */
  private static final double ARRIVE = 0.1d;

  /** 连续这么多 tick 没有实际位移就判定卡住, 免得一个动作永久占着队列。 */
  private static final int MAX_STALL = 40;

  /** 真实位置与我们以为的位置差这么多格, 就认为上一步没落到地方。 */
  private static final double DRIFT_LIMIT = 1.2d;

  private final double[] points;
  private final int count;
  private final double speed;
  private final BotExtras extras;
  private final ActionReport report;

  private int index;
  private double px;
  private double py;
  private double pz;
  private double sentX;
  private double sentY;
  private double sentZ;
  private boolean started;
  private int stall;

  public WalkAction(double[] points, double speed, BotExtras extras, ActionReport report) {
    this.points = points;
    this.count = points == null ? 0 : points.length / 3;
    this.speed = speed < 0.05d ? 0.05d : Math.min(speed, MAX_STEP);
    this.extras = extras == null ? BotExtras.NONE : extras;
    this.report = report == null ? ActionReport.NONE : report;
  }

  @Override
  public String name() {
    return "walk";
  }

  @Override
  public boolean tick(Bot bot, BotBridge bridge) {
    if (!bot.online()) {
      return false;
    }
    if (index >= count) {
      report.report(bot, "move.done", bot.name());
      return false;
    }
    if (!started) {
      px = bot.x();
      py = bot.y();
      pz = bot.z();
      sentX = px;
      sentY = py;
      sentZ = pz;
      started = true;
    }
    if (!checkDrift(bot)) {
      report.report(bot, "move.stalled", bot.name());
      return false;
    }

    double tx = points[index * 3];
    double ty = points[index * 3 + 1];
    double tz = points[index * 3 + 2];
    double dx = tx - px;
    double dz = tz - pz;
    double horizontal = Math.sqrt(dx * dx + dz * dz);

    if (horizontal <= ARRIVE && Math.abs(ty - py) <= ARRIVE + 0.05d) {
      px = tx;
      py = ty;
      pz = tz;
      index++;
      if (index >= count) {
        sentX = px;
        sentY = py;
        sentZ = pz;
        push(bot, yawOf(dx, dz, bot));
        report.report(bot, "move.done", bot.name());
        return false;
      }
      stall = 0;
      return true;
    }

    double step = Math.min(speed, horizontal);
    double nx = horizontal < 1.0e-6d ? tx : px + dx / horizontal * step;
    double nz = horizontal < 1.0e-6d ? tz : pz + dz / horizontal * step;
    // 竖直方向直接贴到路点高度: 每个路点都是「能站住」的格子, 中间那段台阶没有停留的意义。
    double ny = ty;

    if (!clear(bot, nx, ny, nz)) {
      // 停在最后一个能站的位置上: 不补这一次落位, 服务端那边的坐标会落后小半格。
      push(bot, yawOf(dx, dz, bot));
      report.report(bot, "move.blocked", bot.name());
      return false;
    }

    double moved = Math.abs(nx - px) + Math.abs(nz - pz);
    stall = moved < speed * 0.3d ? stall + 1 : 0;
    if (stall > MAX_STALL) {
      push(bot, yawOf(dx, dz, bot));
      report.report(bot, "move.stalled", bot.name());
      return false;
    }

    px = nx;
    py = ny;
    pz = nz;
    float yaw = yawOf(dx, dz, bot);
    double since = Math.abs(px - sentX) + Math.abs(py - sentY) + Math.abs(pz - sentZ);
    if (since >= SEND_DISTANCE || index == count - 1) {
      if (!push(bot, yaw)) {
        report.report(bot, "move.unsupported", bot.name());
        return false;
      }
    } else {
      bot.at(bot.world(), px, py, pz, yaw, bot.pitch());
    }
    return true;
  }

  /**
   * 校对一次真实位置。
   *
   * <p>落位是异步的, 服务端也可能把「挪进方块里」的那一步直接拒掉: 这时候我们记的 px 会一路往前跑,
   * 人却停在原地, 看起来就是「走不动还占着队列」。所以定期拿平台侧的真实坐标对一次, 偏差太大就以真实位置为准,
   * 并记一次停滞 —— 连续停滞到上限就停下并回话, 而不是永远假装在走。
   *
   * @return false 表示已经卡死, 该结束了
   */
  private boolean checkDrift(Bot bot) {
    BotStatus live = extras.status(bot);
    if (live == null) {
      return true;
    }
    double drift = Math.abs(live.x - sentX) + Math.abs(live.y - sentY) + Math.abs(live.z - sentZ);
    if (drift <= DRIFT_LIMIT) {
      return true;
    }
    px = live.x;
    py = live.y;
    pz = live.z;
    sentX = live.x;
    sentY = live.y;
    sentZ = live.z;
    stall++;
    return stall <= MAX_STALL;
  }

  private boolean push(Bot bot, float yaw) {
    if (!extras.moveTo(bot, px, py, pz, yaw)) {
      return false;
    }
    sentX = px;
    sentY = py;
    sentZ = pz;
    bot.at(bot.world(), px, py, pz, yaw, bot.pitch());
    return true;
  }

  /** 脚与头那两格必须能穿过, 否则这一步会把假人塞进方块里。 */
  private boolean clear(Bot bot, double x, double y, double z) {
    int bx = floor(x);
    int by = floor(y);
    int bz = floor(z);
    return passable(extras.probe(bot, bx, by, bz))
        && passable(extras.probe(bot, bx, by + 1, bz));
  }

  /** 读不到(区域外 / 未加载)按可通行处理: 路是寻路算好的, 不该因为读不到就把人钉在原地。 */
  private static boolean passable(int code) {
    return code == BotExtras.PROBE_OPEN || code == BotExtras.PROBE_UNKNOWN;
  }

  private static float yawOf(double dx, double dz, Bot bot) {
    if (Math.abs(dx) < 1.0e-6d && Math.abs(dz) < 1.0e-6d) {
      return bot.yaw();
    }
    return (float) Math.toDegrees(Math.atan2(-dx, dz));
  }

  private static int floor(double value) {
    int i = (int) value;
    return value < i ? i - 1 : i;
  }
}
