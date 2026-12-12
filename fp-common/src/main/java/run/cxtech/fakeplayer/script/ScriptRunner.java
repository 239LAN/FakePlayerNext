/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import run.cxtech.fakeplayer.action.Action;
import run.cxtech.fakeplayer.action.ActionReport;
import run.cxtech.fakeplayer.action.impl.PlaceAction;
import run.cxtech.fakeplayer.action.impl.WalkAction;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.core.FakePlayerCore;
import run.cxtech.fakeplayer.core.PathFinder;

/**
 * 按顺序执行一份脚本。
 *
 * <p>做成一个 {@link Action} 而不是自己开线程: 脚本要能做假人能做的所有事, 而那些事本来就排在假人的行为队列里。
 * 放进队列后, tick 预算、暂停、下线回收、Folia 的区域线程语义全都自动继承, 不必另写一套调度。
 *
 * <p>要点: 队列同一时刻只跑一个动作, 所以「走一段」这类异步动作不能靠再往队列里塞一条来实现 ——
 * 那样要等脚本自己结束才会轮到它。这里改成在内部持有一条子动作, 每 tick 推它一次, 推完再进下一步。
 */
public final class ScriptRunner implements Action {

  /** 执行结果怎么回话。 */
  public interface Sink {
    void done(Bot bot, String key, Object... args);
  }

  /** 单次运行的时间上限(tick), 约十分钟。 */
  private static final int MAX_TICKS = 12_000;

  /** 一层执行栈: 一段步骤 + 走到哪儿 + 还要重复几轮。 */
  private static final class Frame {
    final List<ScriptNode> steps;
    final String script;
    int index;
    int repeatLeft;

    Frame(List<ScriptNode> steps, int repeatLeft, String script) {
      this.steps = steps;
      this.repeatLeft = repeatLeft;
      this.script = script;
    }
  }

  private final FakePlayerCore core;
  private final ScriptStore store;
  private final Script script;
  private final Actor actor;
  private final Sink sink;
  private final Deque<Frame> stack = new ArrayDeque<>();

  private volatile boolean stopped;
  private volatile String phase = "";
  private volatile String stopReason = "";
  private int waitTicks;
  private int elapsed;
  private int doneSteps;
  private Action inner;
  private boolean innerOk = true;
  private String pendingPolicy = "abort";

  public ScriptRunner(
      FakePlayerCore core, ScriptStore store, Script script, Actor actor, Sink sink) {
    this.core = core;
    this.store = store;
    this.script = script;
    this.actor = actor;
    this.sink = sink;
    stack.push(new Frame(script.steps(), 1, script.name()));
  }

  public String scriptName() {
    return script.name();
  }

  /** 当前在做什么, 供 status 与 list 显示。 */
  public String phase() {
    return phase;
  }

  /** 请求停止; 下一次 tick 生效。 */
  public void stop(String reason) {
    this.stopReason = reason == null ? "" : reason;
    this.stopped = true;
  }

  @Override
  public String name() {
    return "script:" + script.name();
  }

  @Override
  public boolean tick(Bot bot, BotBridge bridge) {
    if (stopped) {
      sink.done(bot, "script.stopped", script.name(), stopReason, doneSteps);
      return false;
    }
    if (!bot.online()) {
      sink.done(bot, "script.abort-offline", script.name());
      return false;
    }
    elapsed++;
    if (elapsed > MAX_TICKS) {
      sink.done(bot, "script.abort-timeout", script.name());
      return false;
    }
    if (waitTicks > 0) {
      waitTicks--;
      return true;
    }
    if (inner != null) {
      if (inner.tick(bot, bridge)) {
        return true;
      }
      inner = null;
      if (!innerOk) {
        innerOk = true;
        return handleError(bot, phase);
      }
      return true;
    }
    while (!stack.isEmpty()) {
      Frame frame = stack.peek();
      if (frame.index >= frame.steps.size()) {
        frame.repeatLeft--;
        if (frame.repeatLeft > 0) {
          frame.index = 0;
          continue;
        }
        stack.pop();
        continue;
      }
      ScriptNode node = frame.steps.get(frame.index++);
      if (node.container()) {
        if (node.waitTicks() > 0) {
          waitTicks = node.waitTicks();
        }
        stack.push(new Frame(node.body(), Math.max(1, node.count()), frame.script));
        return true;
      }
      boolean ok = exec(node, bot, bridge);
      doneSteps++;
      if (node.waitTicks() > 0) {
        waitTicks = node.waitTicks();
      }
      if (!ok) {
        return handleError(bot, node.op());
      }
      return true;
    }
    sink.done(bot, "script.done", script.name(), doneSteps);
    return false;
  }

  private boolean handleError(Bot bot, String what) {
    String policy = pendingPolicy;
    pendingPolicy = "abort";
    if ("abort".equals(policy)) {
      sink.done(bot, "script.abort-step", script.name(), what);
      return false;
    }
    // skip 与 continue 在这一版语义相同: 都跳过失败这一步继续往下。
    return true;
  }

  private boolean exec(ScriptNode node, Bot bot, BotBridge bridge) {
    String op = node.op();
    phase = op;
    pendingPolicy = node.onError();
    switch (op) {
      case "wait":
        Integer ticks = node.integer("ticks");
        waitTicks = ticks == null ? 1 : ticks;
        return true;
      case "call":
        Script called = store.load(node.string("script"));
        if (called == null) {
          return false;
        }
        stack.push(new Frame(called.steps(), 1, called.name()));
        return true;
      case "attack":
        UUID target = bridge.resolveEntity(node.string("target"));
        return target != null && bridge.attack(bot, target);
      case "mine":
        bridge.mine(bot, node.integer("x"), node.integer("y"), node.integer("z"));
        waitTicks = 2;
        return true;
      case "use":
        return bridge.use(bot);
      case "place":
        return startPlace(node, bot);
      case "look":
        return doLook(node, bot);
      case "move":
        return startWalk(node, bot, false);
      case "goto":
        return startWalk(node, bot, true);
      default:
        return dispatch(node, bot);
    }
  }

  /**
   * 看向一个坐标: 换算成 yaw/pitch 再交给 turn。
   *
   * <p>脚本里只写坐标, 不写角度 —— 让写脚本的人自己算 atan2 没有意义。
   */
  private boolean doLook(ScriptNode node, Bot bot) {
    Integer x = node.integer("x");
    Integer y = node.integer("y");
    Integer z = node.integer("z");
    if (x == null || y == null || z == null) {
      return false;
    }
    double dx = x + 0.5d - bot.x();
    double dy = y + 0.5d - (bot.y() + 1.62d);
    double dz = z + 0.5d - bot.z();
    double flat = Math.sqrt(dx * dx + dz * dz);
    double yaw = Math.toDegrees(Math.atan2(-dx, dz));
    double pitch = -Math.toDegrees(Math.atan2(dy, flat));
    try {
      return core.commands()
          .dispatch(
              actor,
              "turn",
              new String[] {
                bot.name(),
                String.format(java.util.Locale.ROOT, "%.2f", yaw),
                String.format(java.util.Locale.ROOT, "%.2f", pitch)
              },
              () -> {});
    } catch (RuntimeException e) {
      core.log().fine("脚本 look 失败: " + e);
      return false;
    }
  }

  private boolean startPlace(ScriptNode node, Bot bot) {
    int slot = core.extras().holdItem(bot, node.string("item"));
    if (slot < 0) {
      // -1 不在线, -2 物品名不认识, -3 背包里没有
      return false;
    }
    inner = new PlaceAction(
        core.extras(),
        node.integer("x"),
        node.integer("y"),
        node.integer("z"),
        (b, key, args) -> {
          innerOk = key.startsWith("place.ok") || key.startsWith("place.unverified");
          phase = key;
        });
    innerOk = false;
    return true;
  }

  private boolean startWalk(ScriptNode node, Bot bot, boolean path) {
    if (path) {
      PathFinder.Result result =
          PathFinder.find(
              (x, y, z) -> core.extras().probe(bot, x, y, z),
              (int) Math.floor(bot.x()),
              (int) Math.floor(bot.y()),
              (int) Math.floor(bot.z()),
              node.integer("x"),
              node.integer("y"),
              node.integer("z"),
              core.settings().pathMaxNodes(),
              core.settings().pathMaxDistance());
      if (result == null || result.length() == 0) {
        return result != null;
      }
      inner = new WalkAction(result.flatten(), core.settings().moveSpeed(), core.extras(), ActionReport.NONE);
      innerOk = true;
      return true;
    }
    double distance = node.number("distance") == null ? 1 : node.number("distance");
    String direction = node.string("direction");
    double dx = 0;
    double dy = 0;
    double dz = 0;
    if ("north".equals(direction)) {
      dz = -1;
    } else if ("south".equals(direction)) {
      dz = 1;
    } else if ("east".equals(direction)) {
      dx = 1;
    } else if ("west".equals(direction)) {
      dx = -1;
    } else if ("up".equals(direction)) {
      dy = 1;
    } else {
      dy = -1;
    }
    double[] points = {bot.x() + dx * distance, bot.y() + dy * distance, bot.z() + dz * distance};
    inner = new WalkAction(points, core.settings().moveSpeed(), core.extras(), ActionReport.NONE);
    innerOk = true;
    return true;
  }

  /** 不碰行为队列的动作直接交给分发器: 权限、参数校验、文案都复用同一套。 */
  private boolean dispatch(ScriptNode node, Bot bot) {
    String[] args = Arguments.of(node, bot.name());
    if (args == null) {
      return false;
    }
    try {
      return core.commands().dispatch(actor, node.op(), args, () -> {});
    } catch (RuntimeException e) {
      core.log().fine("脚本步骤失败: " + node.op() + " - " + e);
      return false;
    }
  }
}
