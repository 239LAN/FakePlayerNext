/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import run.cxtech.fakeplayer.action.ActionReport;
import run.cxtech.fakeplayer.action.impl.AttackAction;
import run.cxtech.fakeplayer.action.impl.MineAction;
import run.cxtech.fakeplayer.action.impl.UseAction;
import run.cxtech.fakeplayer.action.impl.WalkAction;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.BotStatus;
import run.cxtech.fakeplayer.api.Locatable;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.BotState;
import run.cxtech.fakeplayer.bot.Grave;
import run.cxtech.fakeplayer.bot.NameRules;
import run.cxtech.fakeplayer.bot.WorldKey;
import run.cxtech.fakeplayer.bot.SpawnRequest;
import run.cxtech.fakeplayer.bot.WorldKey;
import run.cxtech.fakeplayer.core.FakePlayerCore;
import run.cxtech.fakeplayer.core.PathFinder;
import run.cxtech.fakeplayer.i18n.Messages;
import run.cxtech.fakeplayer.telemetry.Telemetry;
import run.cxtech.fakeplayer.i18n.Messages;

/**
 * 第一阶段命令集: spawn / kick / kickall / list / rename / attack / mine / use / look / stop。
 *
 * <p>命令名、参数顺序、权限节点与旧版一致; 未实现的旧命令在 P6 补齐前不注册。
 */
public final class Commands {

  /**
   * 每个命令执行者选中的假人。
   *
   * <p>键是执行者 UUID(控制台用固定 UUID), 值是登记表里的规范化名字。
   * 选中的意义只有一个: 后续命令可以用 -s 代替名字, 少打几个字。
   */
  private static final Map<UUID, String> SELECTED = new ConcurrentHashMap<>();

  private Commands() {}

  public static void install(FakePlayerCore core) {
    CommandDispatcher d = core.commands();
    d.messages(core.messages());

    d.register(
        new CommandSpec(
            "spawn",
            "fakeplayer.command.spawn",
            0,
            1,
            "bot spawn [名字]",
            (actor, args) -> {
              String name = args.length > 0 ? args[0] : suggestName(core, actor.name());
              SpawnRequest point = core.bridge().spawnPointOf(actor);
              SpawnRequest req =
                  new SpawnRequest(
                      name,
                      actor.name(),
                      point.world(),
                      point.x(),
                      point.y(),
                      point.z(),
                      point.yaw(),
                      point.pitch());
              String err = core.spawn(req);
              if (err != null) {
                say(core, actor, err, name, core.settings().maxBotsPerPlayer());
                return;
              }
              say(core, actor, "spawn.ok", name, num(req.x()), num(req.y()), num(req.z()));
            }));

    d.register(
        new CommandSpec(
            "kick",
            "fakeplayer.command.kick",
            1,
            1,
            "bot kick <名字>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null) {
                say(core, actor, "kick.none", args[0]);
                return;
              }
              if (!mayKick(core, actor, bot)) {
                say(core, actor, "kick.not-owner", bot.name());
                return;
              }
              say(core, actor, "kick.ok", bot.name());
              core.kick(
                  bot, () -> core.scheduler().global(() -> say(core, actor, "kick.done", bot.name())));
            }));

    d.register(
        new CommandSpec(
            "kickall",
            "fakeplayer.command.kickall",
            0,
            0,
            "bot kickall",
            (actor, args) -> {
              int size = core.registry().size();
              if (size == 0) {
                say(core, actor, "kickall.none");
                return;
              }
              say(core, actor, "kickall.ok", size);
              core.kickAll(() -> core.scheduler().global(() -> say(core, actor, "kickall.done", size)));
            }));

    d.register(
        new CommandSpec(
            "list",
            "fakeplayer.command.list",
            0,
            0,
            "bot list",
            (actor, args) -> {
              List<Bot> bots = new ArrayList<>(core.registry().all());
              say(core, actor, "list.header", bots.size());
              for (Bot bot : bots) {
                actor.send(
                    prefixed(
                        core.messages()
                            .get(
                                bot.paused() ? "list.paused" : "list.line",
                                bot.name(),
                                WorldKey.display(bot.world()),
                                num(bot.x()),
                                num(bot.y()),
                                num(bot.z()),
                                bot.actions().currentName().isEmpty()
                                    ? "-"
                                    : bot.actions().currentName())));
              }
            }));

    d.register(
        new CommandSpec(
            "rename",
            "fakeplayer.command.rename",
            2,
            2,
            "bot rename <旧名> <新名>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null) {
                say(core, actor, "kick.none", args[0]);
                return;
              }
              if (!NameRules.valid(args[1])) {
                say(core, actor, "spawn.bad-name");
                return;
              }
              if (core.registry().get(args[1]) != null || core.bridge().exists(args[1])) {
                say(core, actor, "rename.taken", args[1]);
                return;
              }
              String old = bot.name();
              if (!core.registry().rename(bot, args[1])) {
                say(core, actor, "rename.taken", args[1]);
                return;
              }
              core.bridge().rename(bot, old, args[1]);
              say(core, actor, "rename.ok", old, args[1]);
            }));

    d.register(
        new CommandSpec(
            "attack",
            "fakeplayer.command.attack",
            2,
            2,
            "bot attack <名字> <目标>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null || bot.state() != BotState.ONLINE) {
                say(core, actor, "attack.offline", args[0]);
                return;
              }
              java.util.UUID target = core.bridge().resolveEntity(args[1]);
              if (target == null) {
                say(core, actor, "attack.no-target", args[1]);
                return;
              }
              bot.actions().submit(new AttackAction(target, core.settings().attackIntervalTicks()));
              say(core, actor, "attack.ok", bot.name(), args[1]);
            }));

    d.register(
        new CommandSpec(
            "mine",
            "fakeplayer.command.mine",
            4,
            4,
            "bot mine <名字> <x> <y> <z>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null || bot.state() != BotState.ONLINE) {
                say(core, actor, "attack.offline", args[0]);
                return;
              }
              int x;
              int y;
              int z;
              try {
                x = Integer.parseInt(args[1]);
                y = Integer.parseInt(args[2]);
                z = Integer.parseInt(args[3]);
              } catch (NumberFormatException e) {
                say(core, actor, "usage", "bot mine <名字> <x> <y> <z>");
                return;
              }
              bot.actions().submit(new MineAction(x, y, z));
              say(core, actor, "mine.ok", bot.name(), x, y, z);
            }));

    d.register(
        new CommandSpec(
            "place",
            "fakeplayer.command.place",
            5,
            5,
            "bot place <名字> <x> <y> <z> <物品ID>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null || bot.state() != BotState.ONLINE) {
                say(core, actor, "attack.offline", args[0]);
                return;
              }
              int x;
              int y;
              int z;
              try {
                x = Integer.parseInt(args[1]);
                y = Integer.parseInt(args[2]);
                z = Integer.parseInt(args[3]);
              } catch (NumberFormatException e) {
                say(core, actor, "place.bad-coords", args[1], args[2], args[3]);
                return;
              }
              int slot = core.extras().holdItem(bot, args[4]);
              if (slot == -1) {
                say(core, actor, "attack.offline", bot.name());
                return;
              }
              if (slot == -2) {
                say(core, actor, "place.bad-item", args[4]);
                return;
              }
              if (slot < 0) {
                say(core, actor, "place.no-item", bot.name(), args[4]);
                return;
              }
              bot.actions()
                  .submit(
                      new run.cxtech.fakeplayer.action.impl.PlaceAction(
                          core.extras(),
                          x,
                          y,
                          z,
                          (placed, key, more) -> {
                            // 结果也写一行到控制台: 命令回话只到发起者那里, 服主复盘时看不到。
                            core.log().info("放置结果: " + key);
                            core.scheduler().global(() -> say(core, actor, key, more));
                          }));
            }));

    d.register(
        new CommandSpec(
            "use",
            "fakeplayer.command.use",
            1,
            1,
            "bot use <名字>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null || bot.state() != BotState.ONLINE) {
                say(core, actor, "attack.offline", args[0]);
                return;
              }
              bot.actions().submit(new UseAction(1));
              say(core, actor, "use.ok", bot.name());
            }));

    d.register(
        new CommandSpec(
            "look",
            "fakeplayer.command.look",
            3,
            3,
            "bot look <名字> <yaw> <pitch>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null || bot.state() != BotState.ONLINE) {
                say(core, actor, "attack.offline", args[0]);
                return;
              }
              try {
                float yaw = Float.parseFloat(args[1]);
                float pitch = Float.parseFloat(args[2]);
                bot.at(bot.world(), bot.x(), bot.y(), bot.z(), yaw, pitch);
                core.bridge().rotate(bot, yaw, pitch);
                say(core, actor, "look.ok", bot.name(), num(yaw), num(pitch));
              } catch (NumberFormatException e) {
                say(core, actor, "usage", "bot look <名字> <yaw> <pitch>");
              }
            }));

    d.register(
        new CommandSpec(
            "stop",
            "fakeplayer.command.stop",
            1,
            1,
            "bot stop <名字>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null) {
                say(core, actor, "kick.none", args[0]);
                return;
              }
              bot.actions().clear();
              say(core, actor, "stop.ok", bot.name());
            }));

    d.register(
        new CommandSpec(
            "move",
            "fakeplayer.command.move",
            3,
            3,
            "bot move <名字> <方向> <格数>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              refresh(core, bot);
              double[] dir = direction(args[1], bot.yaw());
              if (dir == null) {
                say(core, actor, "move.bad-direction", args[1]);
                return;
              }
              double distance;
              try {
                distance = Double.parseDouble(args[2]);
              } catch (NumberFormatException e) {
                say(core, actor, "usage", "bot move <名字> <方向> <格数>");
                return;
              }
              if (distance <= 0.0d || distance > 256.0d) {
                say(core, actor, "move.bad-distance");
                return;
              }
              // 直线走不寻路: 一格一段, 遇到墙由行走动作自己停下并回话。
              int segments = (int) Math.ceil(distance);
              if (segments < 1) {
                segments = 1;
              }
              double[] points = new double[segments * 3];
              for (int i = 1; i <= segments; i++) {
                double stepLength = distance * i / segments;
                points[(i - 1) * 3] = bot.x() + dir[0] * stepLength;
                points[(i - 1) * 3 + 1] = bot.y() + dir[1] * stepLength;
                points[(i - 1) * 3 + 2] = bot.z() + dir[2] * stepLength;
              }
              // 新的位移覆盖旧的: 排在后面只会让人以为「命令没生效」。
              bot.actions().clear();
              bot.actions()
                  .submit(
                      new WalkAction(
                          points,
                          core.settings().moveSpeed(),
                          core.extras(),
                          reporter(core, actor)));
              say(core, actor, "move.ok", bot.name(), args[1], num(distance));
            }));

    d.register(
        new CommandSpec(
            "goto",
            "fakeplayer.command.goto",
            4,
            4,
            "bot goto <名字> <x> <y> <z>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              int gx;
              int gy;
              int gz;
              try {
                gx = Integer.parseInt(args[1]);
                gy = Integer.parseInt(args[2]);
                gz = Integer.parseInt(args[3]);
              } catch (NumberFormatException e) {
                say(core, actor, "usage", "bot goto <名字> <x> <y> <z>");
                return;
              }
              double far = Math.sqrt(sq(bot, gx, gy, gz));
              if (far > core.settings().pathMaxDistance()) {
                say(core, actor, "goto.too-far", String.format(Locale.ROOT, "%.0f", far),
                    core.settings().pathMaxDistance());
                return;
              }
              // 寻路要读方块: 只能在假人所属的区域线程上做, 命令线程直接读会在 Folia 上抛。
              // 已经在场(传统服务端就是主线程)就直接算, 免得多绕一次调度、回执也跟着异步了。
              onBotThread(
                  core,
                  bot,
                  () -> {
                        refresh(core, bot);
                        long begin = System.nanoTime();
                        PathFinder.Result path =
                            PathFinder.find(
                                (x, y, z) -> core.extras().probe(bot, x, y, z),
                                floor(bot.x()),
                                floor(bot.y()),
                                floor(bot.z()),
                                gx,
                                gy,
                                gz,
                                core.settings().pathMaxNodes(),
                                core.settings().pathMaxDistance());
                        long costMs = (System.nanoTime() - begin) / 1_000_000L;
                        if (path == null) {
                          say(core, actor, "goto.none", bot.name(), costMs);
                          return;
                        }
                        if (path.length() == 0) {
                          say(core, actor, "goto.here", bot.name());
                          return;
                        }
                        bot.actions().clear();
                        bot.actions()
                            .submit(
                                new WalkAction(
                                    path.flatten(),
                                    core.settings().moveSpeed(),
                                    core.extras(),
                                    reporter(core, actor)));
                        say(
                            core,
                            actor,
                            "goto.ok",
                            bot.name(),
                            gx,
                            gy,
                            gz,
                            path.length(),
                            path.visited(),
                            costMs);
                      });
            }));

    d.register(
        new CommandSpec(
            "gotostop",
            "fakeplayer.command.gotostop",
            1,
            1,
            "bot gotostop <名字>",
            (actor, args) -> {
              Bot bot = find(core, actor, args[0]);
              if (bot == null) {
                say(core, actor, "kick.none", args[0]);
                return;
              }
              bot.actions().clear();
              say(core, actor, "gotostop.ok", bot.name());
            }));
    d.alias("gstop", "gotostop");

    d.register(
        new CommandSpec(
            "ride",
            "fakeplayer.command.ride",
            2,
            2,
            "bot ride <名字> <实体名|stop>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              String what = args[1];
              if ("stop".equalsIgnoreCase(what) || "off".equalsIgnoreCase(what)) {
                if (!core.extras().dismount(bot)) {
                  core.log().info("骑乘: 假人 " + bot.name() + " 下坐骑失败(本来就没骑)");
                  say(core, actor, "ride.none", bot.name());
                  return;
                }
                core.log().info("骑乘: 假人 " + bot.name() + " 已下坐骑");
                say(core, actor, "ride.off", bot.name());
                return;
              }
              UUID vehicle = core.bridge().resolveEntity(what);
              if (vehicle == null) {
                say(core, actor, "ride.no-target", what);
                return;
              }
              // 上车要同时碰假人和坐骑两个实体, 只能在假人所属区域线程上做。
              onBotThread(
                  core,
                  bot,
                  () -> {
                        int result = core.extras().mount(bot, vehicle);
                        core.log()
                            .info(
                                "骑乘: 假人 "
                                    + bot.name()
                                    + " 目标 "
                                    + what
                                    + " 结果 "
                                    + result
                                    + " (1 成功 / 0 拒绝 / -1 不支持)");
                        if (result < 0) {
                          say(core, actor, "extras.unsupported");
                          return;
                        }
                        if (result == 0) {
                          say(core, actor, "ride.failed", bot.name(), what);
                          return;
                        }
                        say(core, actor, "ride.ok", bot.name(), what);
                      });
            }));

    d.register(
        new CommandSpec(
            "kill",
            "fakeplayer.command.kill",
            1,
            1,
            "bot kill <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              core.scheduler()
                  .atEntity(
                      bot.id(),
                      () -> {
                        if (core.extras().kill(bot)) {
                          say(core, actor, "kill.ok", bot.name());
                        } else {
                          say(core, actor, "extras.unsupported");
                        }
                      });
            }));

    d.register(
        new CommandSpec(
            "killall",
            "fakeplayer.command.killall",
            0,
            0,
            "bot killall",
            (actor, args) -> {
              List<Bot> bots = new ArrayList<>(core.registry().all());
              if (bots.isEmpty()) {
                say(core, actor, "kickall.none");
                return;
              }
              say(core, actor, "killall.ok", bots.size());
              for (Bot bot : bots) {
                core.scheduler()
                    .atEntity(
                        bot.id(),
                        () -> {
                          if (bot.state() == BotState.ONLINE) {
                            core.extras().kill(bot);
                          }
                        });
              }
            }));

    d.register(
        new CommandSpec(
            "skin",
            "fakeplayer.command.skin",
            2,
            3,
            "bot skin <名字> <在线玩家|纹理值> [签名] | value <纹理值> [签名] | reset",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              String mode = args[1];
              if ("reset".equalsIgnoreCase(mode)
                  || "default".equalsIgnoreCase(mode)
                  || "off".equalsIgnoreCase(mode)) {
                onBotThread(
                    core,
                    bot,
                    () -> {
                      int result = core.bridge().clearSkin(bot);
                      if (result < 0) {
                        say(core, actor, "skin.unsupported");
                        return;
                      }
                      if (result == 0) {
                        say(core, actor, "skin.failed", bot.name());
                        return;
                      }
                      bot.skin(null, null);
                      core.persist(bot);
                      core.log().info("皮肤: 假人 " + bot.name() + " 已恢复默认");
                      say(core, actor, "skin.reset", bot.name());
                    });
                return;
              }
              String value;
              String signature = null;
              String source;
              if ("value".equalsIgnoreCase(mode)) {
                if (args.length < 3) {
                  say(core, actor, "usage", "bot skin <名字> value <纹理值> [签名]");
                  return;
                }
                value = args[2];
                signature = args.length > 3 ? args[3] : null;
                source = core.messages().get("skin.source-value");
              } else if (looksLikeName(mode)) {
                // 短、且长得像玩家名: 当作「照抄某个在线玩家的皮肤」, 不必让服主自己去抠 Base64。
                String[] pair = core.bridge().skinOf(mode);
                if (pair == null) {
                  say(core, actor, "skin.no-source", mode);
                  return;
                }
                value = pair[0];
                signature = pair[1];
                source = core.messages().get("skin.source-player", mode);
              } else {
                value = mode;
                signature = args.length > 2 ? args[2] : null;
                source = core.messages().get("skin.source-value");
              }
              if (value == null || value.length() < 32 || value.length() > 4096) {
                say(core, actor, "skin.bad-value");
                return;
              }
              final String textureValue = value;
              final String textureSignature = signature;
              final String from = source;
              onBotThread(
                  core,
                  bot,
                  () -> {
                    int result = core.bridge().setSkin(bot, textureValue, textureSignature);
                    if (result < 0) {
                      say(core, actor, "skin.unsupported");
                      return;
                    }
                    if (result == 0) {
                      say(core, actor, "skin.failed", bot.name());
                      return;
                    }
                    // 只有真正写进去了才记账: 记早了会让 status 显示一套客户端根本没看到的皮肤。
                    bot.skin(textureValue, textureSignature);
                    core.persist(bot);
                    core.log()
                        .info(
                            "皮肤: 假人 "
                                + bot.name()
                                + " 来源 "
                                + from
                                + " 纹理值 "
                                + textureValue.length()
                                + " 字符, 签名 "
                                + (textureSignature == null ? "无" : textureSignature.length() + " 字符"));
                    say(core, actor, "skin.ok", bot.name(), from, textureValue.length());
                  });
            }));

    d.register(
        new CommandSpec(
            "setping",
            "fakeplayer.command.setping",
            2,
            2,
            "bot setping <名字> <毫秒|off>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              String raw = args[1];
              if ("off".equalsIgnoreCase(raw)
                  || "reset".equalsIgnoreCase(raw)
                  || "-".equalsIgnoreCase(raw)) {
                onBotThread(
                    core,
                    bot,
                    () -> {
                      bot.fakePing(-1);
                      core.persist(bot);
                      // 假人没有真实往返, 恢复真值等于把它写回 0; 写不进去也不影响「不再伪造」这件事。
                      core.bridge().setPing(bot, 0);
                      core.log().info("延迟: 假人 " + bot.name() + " 恢复真实值");
                      say(core, actor, "setping.off", bot.name());
                    });
                return;
              }
              int millis;
              try {
                millis = Integer.parseInt(raw);
              } catch (NumberFormatException e) {
                say(core, actor, "setping.bad-value");
                return;
              }
              if (millis < 0 || millis > 3000) {
                say(core, actor, "setping.bad-value");
                return;
              }
              final int target = millis;
              onBotThread(
                  core,
                  bot,
                  () -> {
                    if (!core.bridge().setPing(bot, target)) {
                      say(core, actor, "setping.failed", bot.name());
                      return;
                    }
                    // 先写进连接再记账: 核心层按这个值续期, 记早了会对着一个没生效的字段反复刷。
                    bot.fakePing(target);
                    core.persist(bot);
                    core.log().info("延迟: 假人 " + bot.name() + " 伪装为 " + target + "ms");
                    say(core, actor, "setping.ok", bot.name(), target);
                  });
            }));

    d.register(
        new CommandSpec(
            "status",
            "fakeplayer.command.status",
            1,
            1,
            "bot status <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              BotStatus s = core.extras().status(bot);
              if (s == null) {
                say(core, actor, "extras.unsupported");
                return;
              }
              say(core, actor, "status.name", s.name, WorldKey.display(s.world), num(s.x), num(s.y), num(s.z));
              say(
                  core,
                  actor,
                  "status.vitals",
                  String.format(Locale.ROOT, "%.1f/%.1f", s.health, s.maxHealth),
                  s.food,
                  s.level);
              say(core, actor, "status.net", s.ping, s.gameMode);
              say(
                  core,
                  actor,
                  "status.pose",
                  s.sneaking ? "潜行" : "-",
                  s.sprinting ? "疾跑" : "-",
                  s.dead ? "死亡" : "存活",
                  s.onlineTicks / 20L,
                  String.format(Locale.ROOT, "%.0f", s.yaw),
                  String.format(Locale.ROOT, "%.0f", s.pitch));
              say(
                  core,
                  actor,
                  "status.tick",
                  core.messages().raw(bot.paused() ? "off" : "on"),
                  core.messages().raw(bot.autoSleep() ? "on" : "off"));
              say(
                  core,
                  actor,
                  "status.state",
                  core.messages().raw(core.extras().sleeping(bot) ? "yes" : "no"),
                  core.messages().raw(core.extras().riding(bot) ? "yes" : "no"));
              say(
                  core,
                  actor,
                  "status.skin",
                  core.messages().raw(bot.hasSkin() ? "skin.custom" : "skin.default"),
                  bot.fakePing() < 0
                      ? core.messages().raw("none")
                      : bot.fakePing() + "ms");
              say(
                  core,
                  actor,
                  "status.settings",
                  onOff(core, bot.traits().pickup()),
                  onOff(core, bot.traits().infiniteFood()),
                  onOff(core, bot.traits().autoRestock()),
                  onOff(core, bot.traits().autoFish()),
                  simDistance(core, bot));
              say(
                  core,
                  actor,
                  "status.traits",
                  onOff(core, bot.traits().invulnerable()),
                  onOff(core, bot.traits().collidable()),
                  onOff(core, bot.traits().glowing()),
                  onOff(core, bot.traits().invisible()),
                  onOff(core, bot.traits().flying()),
                  String.format(Locale.ROOT, "%.2f", bot.traits().walkSpeed()));
            }));

    d.register(
        new CommandSpec(
            "tp",
            "fakeplayer.command.tp",
            4,
            5,
            "bot tp <名字> <x> <y> <z> [世界]",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              double x;
              double y;
              double z;
              try {
                x = Double.parseDouble(args[1]);
                y = Double.parseDouble(args[2]);
                z = Double.parseDouble(args[3]);
              } catch (NumberFormatException e) {
                say(core, actor, "usage", "bot tp <名字> <x> <y> <z> [世界]");
                return;
              }
              String world = args.length > 4 ? args[4] : bot.world();
              boolean ok =
                  core.extras().teleport(bot, world, x, y, z, bot.yaw(), bot.pitch());
              if (!ok) {
                say(core, actor, "tp.failed", bot.name());
                return;
              }
              // 正在走的位移动作会把假人一路拉回去, 传送就得先把它停掉。
              bot.actions().clear();
              bot.at(world, x, y, z, bot.yaw(), bot.pitch());
              say(core, actor, "tp.ok", bot.name(), world, num(x), num(y), num(z));
            }));

    d.register(
        new CommandSpec(
            "tphere",
            "fakeplayer.command.tphere",
            1,
            1,
            "bot tphere <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              if (!(actor instanceof Locatable)) {
                say(core, actor, "tp.console");
                return;
              }
              Locatable here = (Locatable) actor;
              if (here.worldName() == null) {
                say(core, actor, "tp.console");
                return;
              }
              boolean ok =
                  core.extras()
                      .teleport(
                          bot,
                          here.worldName(),
                          here.x(),
                          here.y(),
                          here.z(),
                          here.yaw(),
                          here.pitch());
              if (!ok) {
                say(core, actor, "tp.failed", bot.name());
                return;
              }
              bot.actions().clear();
              bot.at(here.worldName(), here.x(), here.y(), here.z(), here.yaw(), here.pitch());
              say(core, actor, "tphere.ok", bot.name(), actor.name());
            }));

    d.register(
        new CommandSpec(
            "respawn",
            "fakeplayer.command.respawn",
            1,
            1,
            "bot respawn <名字>",
            (actor, args) -> {
              Bot onlineBot = core.registry().get(args[0]);
              if (onlineBot != null && onlineBot.state() == BotState.ONLINE) {
                say(core, actor, "respawn.alive", onlineBot.name());
                return;
              }
              Grave grave = core.grave(args[0]);
              if (grave == null) {
                say(core, actor, "respawn.none", args[0]);
                return;
              }
              int cx = (int) Math.floor(grave.x()) >> 4;
              int cz = (int) Math.floor(grave.z()) >> 4;
              core.scheduler()
                  .atChunk(
                      grave.world(),
                      cx,
                      cz,
                      () -> {
                        String err =
                            core.spawn(
                                new SpawnRequest(
                                    grave.name(),
                                    grave.creator(),
                                    grave.world(),
                                    grave.x(),
                                    grave.y(),
                                    grave.z(),
                                    grave.yaw(),
                                    grave.pitch()));
                        if (err != null) {
                          say(core, actor, err, grave.name(), core.settings().maxBotsPerPlayer());
                          return;
                        }
                        say(
                            core,
                            actor,
                            "respawn.ok",
                            grave.name(),
                            num(grave.x()),
                            num(grave.y()),
                            num(grave.z()));
                      });
            }));

    d.register(
        new CommandSpec(
            "sneak",
            "fakeplayer.command.sneak",
            2,
            2,
            "bot sneak <名字> <on|off>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              Boolean on = toggle(args[1]);
              if (on == null) {
                say(core, actor, "usage", "bot sneak <名字> <on|off>");
                return;
              }
              if (!core.extras().sneak(bot, on)) {
                say(core, actor, "extras.unsupported");
                return;
              }
              say(core, actor, on ? "sneak.on" : "sneak.off", bot.name());
            }));

    d.register(
        new CommandSpec(
            "sprint",
            "fakeplayer.command.sprint",
            2,
            2,
            "bot sprint <名字> <on|off>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              Boolean on = toggle(args[1]);
              if (on == null) {
                say(core, actor, "usage", "bot sprint <名字> <on|off>");
                return;
              }
              if (!core.extras().sprint(bot, on)) {
                say(core, actor, "extras.unsupported");
                return;
              }
              say(core, actor, on ? "sprint.on" : "sprint.off", bot.name());
            }));

    d.register(
        new CommandSpec(
            "jump",
            "fakeplayer.command.jump",
            1,
            1,
            "bot jump <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              if (!core.extras().jump(bot)) {
                say(core, actor, "extras.unsupported");
                return;
              }
              say(core, actor, "jump.ok", bot.name());
            }));

    d.register(
        new CommandSpec(
            "say",
            "fakeplayer.command.say",
            2,
            64,
            "bot say <名字> <内容>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              String text = join(args, 1);
              if (!core.extras().say(bot, text)) {
                say(core, actor, "extras.unsupported");
                return;
              }
              say(core, actor, "say.ok", bot.name(), text);
            }));

    d.register(
        new CommandSpec(
            "cmd",
            "fakeplayer.command.cmd",
            2,
            64,
            "bot cmd <名字> <命令>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              String line = join(args, 1);
              if (line.startsWith("/")) {
                line = line.substring(1);
              }
              if (!core.extras().command(bot, line)) {
                say(core, actor, "extras.unsupported");
                return;
              }
              say(core, actor, "cmd.ok", bot.name(), line);
            }));

    d.register(
        new CommandSpec(
            "distance",
            "fakeplayer.command.distance",
            0,
            0,
            "bot distance",
            (actor, args) -> {
              if (!(actor instanceof Locatable)) {
                say(core, actor, "tp.console");
                return;
              }
              Locatable here = (Locatable) actor;
              List<Bot> bots = new ArrayList<>(core.registry().all());
              if (bots.isEmpty()) {
                say(core, actor, "kickall.none");
                return;
              }
              final double ax = here.x();
              final double ay = here.y();
              final double az = here.z();
              bots.sort(
                  (a, b) -> Double.compare(sq(a, ax, ay, az), sq(b, ax, ay, az)));
              say(core, actor, "distance.header", bots.size());
              for (Bot bot : bots) {
                double dist = Math.sqrt(sq(bot, ax, ay, az));
                actor.send(
                    core.messages()
                        .raw("prefix")
                        + core.messages()
                            .get(
                                "distance.line",
                                bot.name(),
                                String.format(Locale.ROOT, "%.1f", dist),
                                num(bot.x()),
                                num(bot.y()),
                                num(bot.z())));
              }
            }));

    d.register(
        new CommandSpec(
            "reload",
            "fakeplayer.command.reload",
            0,
            0,
            "bot reload",
            (actor, args) -> {
              if (!core.extras().reload()) {
                say(core, actor, "reload.failed");
                return;
              }
              say(core, actor, "reload.ok");
            }));

    d.register(
        new CommandSpec(
            "version",
            "",
            0,
            0,
            "bot version",
            (actor, args) -> {
              say(core, actor, "version.info", core.extras().version(), core.registry().size());
            }));

    d.register(
        new CommandSpec(
            "select",
            "fakeplayer.command.select",
            0,
            1,
            "bot select [名字]",
            (actor, args) -> {
              if (args.length == 0) {
                String current = SELECTED.get(actor.id());
                if (current == null) {
                  say(core, actor, "select.empty");
                  return;
                }
                say(core, actor, "select.show", current);
                return;
              }
              Bot bot = core.registry().get(args[0]);
              if (bot == null) {
                say(core, actor, "select.none", args[0]);
                return;
              }
              SELECTED.put(actor.id(), bot.name());
              say(core, actor, "select.ok", bot.name());
            }));

    d.register(
        new CommandSpec(
            "invsee",
            "fakeplayer.command.invsee",
            1,
            1,
            "bot invsee <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot != null) {
                printInventory(core, actor, bot, false);
              }
            }));

    d.register(
        new CommandSpec(
            "enderchest",
            "fakeplayer.command.enderchest",
            1,
            1,
            "bot enderchest <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot != null) {
                printInventory(core, actor, bot, true);
              }
            }));

    d.register(
        new CommandSpec(
            "drop",
            "fakeplayer.command.drop",
            1,
            1,
            "bot drop <名字>",
            (actor, args) -> doDrop(core, actor, args[0], 0)));

    d.register(
        new CommandSpec(
            "dropstack",
            "fakeplayer.command.dropstack",
            1,
            1,
            "bot dropstack <名字>",
            (actor, args) -> doDrop(core, actor, args[0], 1)));

    d.register(
        new CommandSpec(
            "dropinv",
            "fakeplayer.command.dropinv",
            1,
            1,
            "bot dropinv <名字>",
            (actor, args) -> doDrop(core, actor, args[0], 2)));

    d.register(
        new CommandSpec(
            "swap",
            "fakeplayer.command.swap",
            1,
            1,
            "bot swap <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              if (!core.extras().swapHands(bot)) {
                say(core, actor, "extras.unsupported");
                return;
              }
              say(core, actor, "swap.ok", bot.name());
            }));

    d.register(
        new CommandSpec(
            "hold",
            "fakeplayer.command.hold",
            2,
            2,
            "bot hold <名字> <0-8>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              int slot;
              try {
                slot = Integer.parseInt(args[1]);
              } catch (NumberFormatException e) {
                say(core, actor, "hold.bad-slot");
                return;
              }
              if (slot < 0 || slot > 8) {
                say(core, actor, "hold.bad-slot");
                return;
              }
              int result = core.extras().hold(bot, slot);
              if (result < 0) {
                say(core, actor, "extras.unsupported");
                return;
              }
              if (result == 0) {
                say(core, actor, "hold.empty", slot);
                return;
              }
              say(core, actor, "hold.ok", bot.name(), slot);
            }));

    d.register(
        new CommandSpec(
            "turn",
            "fakeplayer.command.turn",
            2,
            3,
            "bot turn <名字> <yaw> [pitch]",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              float yaw;
              float pitch = bot.pitch();
              try {
                yaw = Float.parseFloat(args[1]);
                if (args.length > 2) {
                  pitch = Float.parseFloat(args[2]);
                }
              } catch (NumberFormatException e) {
                say(core, actor, "usage", "bot turn <名字> <yaw> [pitch]");
                return;
              }
              if (pitch > 90.0F) {
                pitch = 90.0F;
              }
              if (pitch < -90.0F) {
                pitch = -90.0F;
              }
              if (!core.extras().turn(bot, yaw, pitch)) {
                say(core, actor, "extras.unsupported");
                return;
              }
              say(
                  core,
                  actor,
                  "turn.ok",
                  bot.name(),
                  String.format(Locale.ROOT, "%.0f", yaw),
                  String.format(Locale.ROOT, "%.0f", pitch));
            }));

    d.register(
        new CommandSpec(
            "sleep",
            "fakeplayer.command.sleep",
            1,
            1,
            "bot sleep <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              if (!core.extras().sleep(bot)) {
                say(core, actor, "sleep.failed", bot.name());
                return;
              }
              say(core, actor, "sleep.ok", bot.name());
            }));

    d.register(
        new CommandSpec(
            "wakeup",
            "fakeplayer.command.wakeup",
            1,
            1,
            "bot wakeup <名字>",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              if (!core.extras().wakeup(bot)) {
                say(core, actor, "wakeup.none", bot.name());
                return;
              }
              say(core, actor, "wakeup.ok", bot.name());
            }));

    d.register(
        new CommandSpec(
            "tick",
            "fakeplayer.command.tick",
            1,
            2,
            "bot tick <on|off> [名字]",
            (actor, args) -> {
              Boolean on = toggle(args[0]);
              if (on == null) {
                say(core, actor, "usage", "bot tick <on|off> [名字]");
                return;
              }
              List<Bot> targets = targets(core, actor, args, 1);
              if (targets == null) {
                return;
              }
              if (targets.isEmpty()) {
                say(core, actor, "tick.none");
                return;
              }
              for (Bot bot : targets) {
                bot.paused(!on.booleanValue());
                core.persist(bot);
              }
              if (targets.size() == 1) {
                say(core, actor, on.booleanValue() ? "tick.on" : "tick.off", targets.get(0).name());
              } else {
                say(
                    core,
                    actor,
                    on.booleanValue() ? "tick.all.on" : "tick.all.off",
                    targets.size());
              }
            }));

    d.register(
        new CommandSpec(
            "autosleep",
            "fakeplayer.command.autosleep",
            1,
            2,
            "bot autosleep <on|off> [名字]",
            (actor, args) -> {
              Boolean on = toggle(args[0]);
              if (on == null) {
                say(core, actor, "usage", "bot autosleep <on|off> [名字]");
                return;
              }
              List<Bot> targets = targets(core, actor, args, 1);
              if (targets == null) {
                return;
              }
              if (targets.isEmpty()) {
                say(core, actor, "tick.none");
                return;
              }
              if (on.booleanValue() && core.extras().dayTime(targets.get(0)) < 0L) {
                say(core, actor, "autosleep.unsupported");
                return;
              }
              for (Bot bot : targets) {
                bot.autoSleep(on.booleanValue());
                core.persist(bot);
              }
              if (targets.size() == 1) {
                say(
                    core,
                    actor,
                    on.booleanValue() ? "autosleep.on" : "autosleep.off",
                    targets.get(0).name());
              } else {
                say(
                    core,
                    actor,
                    on.booleanValue() ? "autosleep.all.on" : "autosleep.all.off",
                    targets.size());
              }
            }));

    d.register(
        new CommandSpec(
            "tps",
            "fakeplayer.command.tps",
            0,
            0,
            "bot tps",
            (actor, args) -> {
              double[] values = core.tps();
              if (values[0] < 0.0d) {
                say(core, actor, "tps.cold");
                return;
              }
              say(
                  core,
                  actor,
                  "tps.info",
                  tpsNum(values[0]),
                  tpsNum(values[1]),
                  tpsNum(values[2]),
                  core.registry().size(),
                  core.tpsSamples());
            }));

    d.register(
        new CommandSpec(
            "lang",
            "fakeplayer.command.lang",
            0,
            1,
            "bot lang [语言]",
            (actor, args) -> {
              String available = String.join("/", Messages.available());
              if (args.length == 0) {
                say(core, actor, "lang.show", core.messages().locale(), available);
                return;
              }
              if (!core.messages().setLocale(args[0])) {
                say(core, actor, "lang.bad", args[0], available);
                return;
              }
              // 顺手写回运行期配置: reload 之前 status 之类的显示也和界面对得上。
              core.settings(core.settings().withLang(core.messages().locale()));
              say(core, actor, "lang.ok", core.messages().locale());
            }));

    d.register(
        new CommandSpec(
            "set",
            "fakeplayer.command.set",
            2,
            3,
            "bot set <名字> <属性> [值|list]",
            (actor, args) -> {
              Bot bot = online(core, actor, args[0]);
              if (bot == null) {
                return;
              }
              if ("list".equalsIgnoreCase(args[1])) {
                say(
                    core,
                    actor,
                    "set.list",
                    bot.name(),
                    onOff(core, bot.traits().invulnerable()),
                    onOff(core, bot.traits().collidable()),
                    onOff(core, bot.traits().glowing()),
                    onOff(core, bot.traits().invisible()),
                    onOff(core, bot.traits().flying()),
                    String.format(Locale.ROOT, "%.2f", bot.traits().walkSpeed()));
                say(
                    core,
                    actor,
                    "set.list2",
                    onOff(core, bot.traits().pickup()),
                    onOff(core, bot.traits().infiniteFood()),
                    onOff(core, bot.traits().autoRestock()),
                    onOff(core, bot.traits().autoFish()),
                    simDistance(core, bot));
                return;
              }
              if (args.length < 3) {
                say(core, actor, "usage", "bot set <名字> <属性> <值>");
                return;
              }
              if (!applyTrait(core, actor, bot, args[1].toLowerCase(Locale.ROOT), args[2])) {
                return;
              }
              // 成功才落盘: 平台不支持时属性没生效, 存下来只会在重启后骗人。
              core.persist(bot);
              say(
                  core,
                  actor,
                  "set.ok",
                  bot.name(),
                  args[1].toLowerCase(Locale.ROOT),
                  describe(core, bot, args[1].toLowerCase(Locale.ROOT)));
            }));

    d.register(
        new CommandSpec(
            "menu",
            "fakeplayer.command.menu",
            0,
            1,
            "bot menu [名字]",
            (actor, args) -> {
              Bot bot = online(core, actor, args.length > 0 ? args[0] : "-s");
              if (bot == null) {
                return;
              }
              // 玩家且平台支持图形界面: 直接开箱子菜单; 控制台或平台不支持时退回文字清单,
              // 免得「打开菜单」在控制台变成一句空话。
              if (core.extras().menu(bot, actor)) {
                say(core, actor, "menu.opened", bot.name());
                return;
              }
              say(core, actor, "menu.header", bot.name());
              say(core, actor, "menu.line", core.messages().raw("menu.item.collide"),
                  onOff(core, bot.traits().collidable()));
              say(core, actor, "menu.line", core.messages().raw("menu.item.pickup"),
                  onOff(core, bot.traits().pickup()));
              say(core, actor, "menu.line", core.messages().raw("menu.item.invincible"),
                  onOff(core, bot.traits().invulnerable()));
              say(core, actor, "menu.line", core.messages().raw("menu.item.food"),
                  onOff(core, bot.traits().infiniteFood()));
              say(core, actor, "menu.line", core.messages().raw("menu.item.restock"),
                  onOff(core, bot.traits().autoRestock()));
              say(core, actor, "menu.line", core.messages().raw("menu.item.fish"),
                  onOff(core, bot.traits().autoFish()));
              say(core, actor, "menu.line", core.messages().raw("menu.item.simdist"),
                  simDistance(core, bot));
              if (!actor.isPlayer()) {
                say(core, actor, "menu.console_hint");
              } else {
                say(core, actor, "menu.unsupported");
              }
            }));

    d.register(
        new CommandSpec(
            "config",
            "fakeplayer.command.config",
            0,
            4,
            "bot config [玩家] [show|set <键> <值>|reset]",
            (actor, args) -> {
              String player = args.length >= 1 ? args[0] : actor.name();
              String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "show";
              if ("show".equals(action)) {
                Map<String, String> prefs = core.prefs(player);
                if (prefs.isEmpty()) {
                  say(core, actor, "config.empty", player);
                  return;
                }
                say(core, actor, "config.header", player);
                for (String key : PREF_KEYS) {
                  String raw = prefs.get(key);
                  String shown =
                      raw == null
                          ? core.messages().raw("config.unset")
                          : ("on".equals(raw) || "off".equals(raw))
                              ? core.messages().raw("on".equals(raw) ? "on" : "off")
                              : raw;
                  say(core, actor, "config.line", key, shown);
                }
                say(core, actor, "config.note", core.registry().countByCreator(player));
                return;
              }
              if ("reset".equals(action)) {
                core.clearPrefs(player);
                say(core, actor, "config.reset", player);
                return;
              }
              if (!"set".equals(action) || args.length < 4) {
                say(core, actor, "usage", "bot config <玩家> set <键> <值>");
                return;
              }
              String key = args[2].toLowerCase(Locale.ROOT);
              boolean known = false;
              for (String candidate : PREF_KEYS) {
                if (candidate.equals(key)) {
                  known = true;
                  break;
                }
              }
              if (!known) {
                say(core, actor, "config.bad-key", String.join("/", PREF_KEYS));
                return;
              }
              String value = null;
              if ("speed".equals(key)) {
                double speed;
                try {
                  speed = Double.parseDouble(args[3]);
                } catch (NumberFormatException e) {
                  say(core, actor, "config.bad-value");
                  return;
                }
                if (speed < 0.05d || speed > 1.0d) {
                  say(core, actor, "config.bad-value");
                  return;
                }
                value = String.valueOf(speed);
              } else {
                Boolean on = toggle(args[3]);
                if (on == null) {
                  say(core, actor, "config.bad-value");
                  return;
                }
                value = on.booleanValue() ? "on" : "off";
              }
              core.pref(player, key, value);
              say(core, actor, "config.ok", player, key, value);
            }));

    // 遥测: 默认开启, 所以控制台那行警告里提到的「配置项」之外, 还必须有一条命令能在运行期关掉,
    // 否则服主得改文件重启才敢用。
    // 脚本命令: run 与 script 组, 与其它命令同一套分发与权限
    ScriptCommands.install(core);

    d.register(
        new CommandSpec(
            "telemetry",
            "fakeplayer.command.telemetry",
            0,
            1,
            "bot telemetry [status|on|off|preview|send|test]",
            (actor, args) -> {
              Telemetry t = Telemetry.get();
              String action = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "status";
              if ("on".equals(action) || "off".equals(action)) {
                if ("off".equals(action)) {
                  t.enabled(false);
                  actor.send("§7遥测已在本次运行中关闭, 重启后会回到配置文件的设置");
                  return;
                }
                if (!t.config().enabled()) {
                  actor.send("§e配置文件里 telemetry.enabled 为 false, 需要改配置后重启才能开启");
                  return;
                }
                t.enabled(true);
                actor.send("§7遥测已开启");
                return;
              }
              if ("preview".equals(action)) {
                actor.send("§7下面这条就是上报内容(预演, 不会发送):");
                actor.send(t.preview());
                return;
              }
              if ("send".equals(action)) {
                boolean ok = t.manual("服主手工上报");
                actor.send(ok ? "§7已提交一条手工报告" : "§e没有发出去: 遥测已关闭, 或这一小时内已达上限");
                return;
              }
              if ("test".equals(action)) {
                boolean ok = t.selfTest();
                actor.send(ok ? "§7已提交自检报告, 可在接收端确认是否收到" : "§e没有发出去: 遥测已关闭, 或触发限流");
                return;
              }
              // 一行说完: Bukkit 的 sendMessage 会自动换行, Fabric 的 sendSuccess 不会,
              // 分成两条在两个平台上会长得不一样。
              actor.send(
                  "§7遥测: "
                      + (t.enabled() ? "已开启" : "已关闭")
                      + " | 接收端 "
                      + t.config().endpoint()
                      + " | 已发 "
                      + t.sentCount()
                      + " 条, 去重/限流 "
                      + t.suppressedCount()
                      + " 条, 脱敏自检拦下 "
                      + t.rejectedCount()
                      + " 条, 缓冲日志 "
                      + t.bufferedLines()
                      + " 行");
            }));

    // 子命令别名: create / add 等价 spawn, delete / del / remove 等价 kick。
    d.alias("create", "spawn");
    d.alias("add", "spawn");
    d.alias("delete", "kick");
    d.alias("del", "kick");
    d.alias("remove", "kick");
    d.alias("selection", "select");
    d.alias("settings", "menu");
    d.alias("gui", "menu");
  }

  /** 取一个在线假人; 不在线时回提示并返回 null。 */
  private static Bot online(FakePlayerCore core, Actor actor, String raw) {
    String name = resolving(actor, raw);
    if (name == null) {
      say(core, actor, "select.empty");
      return null;
    }
    Bot bot = core.registry().get(name);
    if (bot == null || bot.state() != BotState.ONLINE) {
      say(core, actor, "attack.offline", name);
      return null;
    }
    return bot;
  }

  /**
   * 取某个执行者当前选中的假人名。
   *
   * <p>只给路由层用: 区域化服务端要按名字找到对应实体再投递到它所在的区域线程,
   * 而选中表在命令层内部, 所以留一个只读入口。
   */
  public static String selectedFor(UUID actorId) {
    return SELECTED.get(actorId);
  }

  /**
   * 把命令行里的名字解析成真正的假人名。
   *
   * <p>-s 或 @s 表示「我选中的那个」, 也接受空参数(命令本身允许缺省名字时)。
   * 解析不出来返回 null, 由调用方回一句「还没选中」。
   */
  private static String resolving(Actor actor, String raw) {
    if (raw == null || raw.isEmpty() || "-s".equalsIgnoreCase(raw) || "@s".equalsIgnoreCase(raw)) {
      return SELECTED.get(actor.id());
    }
    return raw;
  }

  /** 按名字取假人, 支持 -s 选中语法; 找不到返回 null。 */
  private static Bot find(FakePlayerCore core, Actor actor, String raw) {
    String name = resolving(actor, raw);
    return name == null ? null : core.registry().get(name);
  }

  /**
   * 判断一个参数像不像玩家名(3-16 位字母数字下划线)。
   *
   * <p>只为 skin 命令服务: 皮肤纹理值是一大段 Base64, 玩家名又短又规整, 两者不会撞。
   * 靠长度和字符集区分, 比要求服主写 "player <名字>" 少打几个字, 又不会把 1024 字符的纹理值当成人名。
   */
  private static boolean looksLikeName(String s) {
    if (s == null || s.length() < 3 || s.length() > 16) {
      return false;
    }
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      boolean ok =
          (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
      if (!ok) {
        return false;
      }
    }
    return true;
  }

  /** 打印背包或末影箱内容。 */
  private static void printInventory(FakePlayerCore core, Actor actor, Bot bot, boolean ender) {
    List<String> lines = core.extras().inventory(bot, ender);
    if (lines == null) {
      say(core, actor, "extras.unsupported");
      return;
    }
    String label = core.messages().raw(ender ? "invsee.ender" : "invsee.bag");
    if (lines.isEmpty()) {
      say(core, actor, "invsee.empty", bot.name(), label);
      return;
    }
    say(core, actor, "invsee.header", bot.name(), label, lines.size());
    String prefix = core.messages().raw("prefix");
    for (String line : lines) {
      actor.send(prefix + core.messages().get("invsee.line", line));
    }
  }

  /** 丢物品; mode 与 BotExtras#drop 一致。 */
  private static void doDrop(FakePlayerCore core, Actor actor, String raw, int mode) {
    Bot bot = online(core, actor, raw);
    if (bot == null) {
      return;
    }
    int dropped = core.extras().drop(bot, mode);
    if (dropped < 0) {
      say(core, actor, "extras.unsupported");
      return;
    }
    if (dropped == 0) {
      say(core, actor, "drop.nothing", bot.name());
      return;
    }
    say(core, actor, "drop.ok", bot.name(), dropped, core.messages().raw("drop.item"));
  }

  /**
   * 命令作用的对象: 带名字(或 -s)就只针对那一个, 不带就是全部在线假人。
   *
   * <p>找不到名字时回一句提示并返回 null, 让调用方直接结束; 返回空列表表示「一个在线的都没有」。
   */
  private static List<Bot> targets(FakePlayerCore core, Actor actor, String[] args, int index) {
    if (args.length > index) {
      Bot bot = find(core, actor, args[index]);
      if (bot == null) {
        say(core, actor, "kick.none", args[index]);
        return null;
      }
      List<Bot> one = new ArrayList<>(1);
      one.add(bot);
      return one;
    }
    List<Bot> online = new ArrayList<>();
    for (Bot bot : core.registry().all()) {
      if (bot.state() == BotState.ONLINE) {
        online.add(bot);
      }
    }
    return online;
  }

  /**
   * 方向词转单位向量。
   *
   * <p>罗盘方向(n / s / e / w)跟世界坐标对齐: 北是 -Z, 南是 +Z, 东是 +X, 西是 -X。
   * forward / back / left / right 按假人当前朝向算, 这样「往前走三格」不用先换算成坐标。
   */
  private static double[] direction(String raw, float yaw) {
    String s = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
    double dx = 0.0d;
    double dy = 0.0d;
    double dz = 0.0d;
    if ("north".equals(s) || "n".equals(s)) {
      dz = -1.0d;
    } else if ("south".equals(s) || "s".equals(s)) {
      dz = 1.0d;
    } else if ("east".equals(s) || "e".equals(s)) {
      dx = 1.0d;
    } else if ("west".equals(s) || "w".equals(s)) {
      dx = -1.0d;
    } else if ("up".equals(s) || "u".equals(s)) {
      dy = 1.0d;
    } else if ("down".equals(s) || "dn".equals(s)) {
      dy = -1.0d;
    } else if ("ne".equals(s)) {
      dx = 1.0d;
      dz = -1.0d;
    } else if ("nw".equals(s)) {
      dx = -1.0d;
      dz = -1.0d;
    } else if ("se".equals(s)) {
      dx = 1.0d;
      dz = 1.0d;
    } else if ("sw".equals(s)) {
      dx = -1.0d;
      dz = 1.0d;
    } else if ("forward".equals(s) || "f".equals(s)) {
      dx = -Math.sin(Math.toRadians(yaw));
      dz = Math.cos(Math.toRadians(yaw));
    } else if ("back".equals(s) || "b".equals(s)) {
      dx = Math.sin(Math.toRadians(yaw));
      dz = -Math.cos(Math.toRadians(yaw));
    } else if ("left".equals(s) || "l".equals(s)) {
      dx = Math.cos(Math.toRadians(yaw));
      dz = Math.sin(Math.toRadians(yaw));
    } else if ("right".equals(s) || "r".equals(s)) {
      dx = -Math.cos(Math.toRadians(yaw));
      dz = -Math.sin(Math.toRadians(yaw));
    } else {
      return null;
    }
    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
    if (len < 1.0e-6d) {
      return null;
    }
    return new double[] {dx / len, dy / len, dz / len};
  }

  /**
   * 把 Bot 里记的坐标与平台侧的真实坐标对齐。
   *
   * <p>假人的位置不只有我们自己在改: 掉下去、被别的插件挪走、坐骑把人带着走, 都会让记账落后。
   * 走直线与寻路都以这个坐标当起点, 差一格就可能算出「脚下是墙」的路。
   */
  private static void refresh(FakePlayerCore core, Bot bot) {
    BotStatus live = core.extras().status(bot);
    if (live == null) {
      return;
    }
    bot.at(live.world, live.x, live.y, live.z, live.yaw, live.pitch);
  }

  /** 在假人所属的区域线程上执行; 当前线程已经持有那个区域就直接跑, 不再绕一次调度。 */
  private static void onBotThread(FakePlayerCore core, Bot bot, Runnable task) {
    if (core.scheduler().ownsEntity(bot.id())) {
      task.run();
      return;
    }
    core.scheduler().atEntity(bot.id(), task);
  }

  /** 动作的进度回话: 动作跑在 tick / 区域线程上, 消息投回全局线程再发。 */
  private static ActionReport reporter(FakePlayerCore core, Actor actor) {
    return new ActionReport() {
      @Override
      public void report(Bot bot, String key, Object... args) {
        // 控制台也留一条: 位移是被墙挡了还是走完了, 光看游戏里刷过去的消息不好复盘。
        core.log().info("位移结束: 假人 " + bot.name() + " 原因 " + key);
        core.scheduler().global(() -> say(core, actor, key, args));
      }
    };
  }

  private static int floor(double value) {
    int i = (int) value;
    return value < i ? i - 1 : i;
  }

  /** TPS 显示: 没攒够的窗口显示成 -, 不显示 -1.0 这种吓人的数。 */
  private static String tpsNum(double value) {
    return value < 0.0d ? "-" : String.format(Locale.ROOT, "%.1f", value);
  }

  private static String join(String[] args, int from) {
    StringBuilder sb = new StringBuilder();
    for (int i = from; i < args.length; i++) {
      if (sb.length() > 0) {
        sb.append(' ');
      }
      sb.append(args[i]);
    }
    return sb.toString();
  }

  private static Boolean toggle(String value) {
    if ("on".equalsIgnoreCase(value) || "true".equalsIgnoreCase(value)) {
      return Boolean.TRUE;
    }
    if ("off".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
      return Boolean.FALSE;
    }
    return null;
  }

  private static double sq(Bot bot, double x, double y, double z) {
    double dx = bot.x() - x;
    double dy = bot.y() - y;
    double dz = bot.z() - z;
    return dx * dx + dy * dy + dz * dz;
  }

  private static String suggestName(FakePlayerCore core, String creator) {
    String base = creator.length() > 12 ? creator.substring(0, 12) : creator;
    for (int i = 1; i < 1000; i++) {
      String candidate = base + i;
      if (core.registry().get(candidate) == null && !core.bridge().exists(candidate)) {
        return candidate;
      }
    }
    return base + System.currentTimeMillis() % 1000;
  }

  private static String prefixed(String message) {
    return message;
  }

  /** 每玩家默认配置支持的键; 顺序固定, 列表与报错都按这个顺序。 */
  private static final String[] PREF_KEYS = {
    "autosleep", "tick", "invincible", "invisible", "speed"
  };

  /** 模拟距离的展示值: 跟随服务器时显示「跟随服务器」, 否则「N 区块」。 */
  private static String simDistance(FakePlayerCore core, Bot bot) {
    int chunks = bot.traits().simulationDistance();
    return chunks <= 0
        ? core.messages().raw("menu.follow")
        : chunks + " " + core.messages().raw("menu.chunks");
  }

  /** 布尔转「开 / 关」, 按当前语言。 */
  private static String onOff(FakePlayerCore core, boolean value) {
    return core.messages().raw(value ? "on" : "off");
  }

  /**
   * 应用一条 fp set 属性。
   *
   * <p>先问平台肯不肯改, 肯改才写进 Bot: 平台回 false 说明假人已经下线或这个服务端版本做不到,
   * 那时改了 Bot 只会让 status 显示一个并不存在的状态。
   *
   * @return false 表示没改成, 已经给执行者回过原因
   */
  private static boolean applyTrait(
      FakePlayerCore core, Actor actor, Bot bot, String key, String raw) {
    Boolean on = toggle(raw);
    String attr = key;
    if ("god".equals(attr)) {
      attr = "invincible";
    } else if ("collision".equals(attr)) {
      attr = "collide";
    } else if ("flying".equals(attr)) {
      attr = "fly";
    }
    // 模拟距离不是开关, 先单独处理: 它要的是区块数或 off。
    if ("simdistance".equals(attr) || "sim-dist".equals(attr) || "sim".equals(attr)) {
      int chunks;
      if ("off".equalsIgnoreCase(raw) || "auto".equalsIgnoreCase(raw)) {
        chunks = 0;
      } else {
        try {
          chunks = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
          say(core, actor, "simdist.bad");
          return false;
        }
        if (chunks < 2 || chunks > 32) {
          say(core, actor, "simdist.bad");
          return false;
        }
      }
      if (!core.extras().simulationDistance(bot, chunks)) {
        say(core, actor, "simdist.failed");
        return false;
      }
      bot.traits().simulationDistance(chunks);
      core.log().info("属性: 假人 " + bot.name() + " simdistance=" + describe(core, bot, "simdistance"));
      return true;
    }
    if ("speed".equals(attr)) {
      float speed;
      try {
        speed = Float.parseFloat(raw);
      } catch (NumberFormatException e) {
        say(core, actor, "set.bad-value");
        return false;
      }
      if (speed < 0.05f || speed > 1.0f) {
        say(core, actor, "set.bad-value");
        return false;
      }
      if (!core.extras().walkSpeed(bot, speed)) {
        say(core, actor, "set.failed");
        return false;
      }
      bot.traits().walkSpeed(speed);
      core.log().info("属性: 假人 " + bot.name() + " speed=" + describe(core, bot, "speed"));
      return true;
    }
    if (on == null) {
      say(core, actor, "set.bad-value");
      return false;
    }
    boolean value = on.booleanValue();
    // 这三项不碰实体, 由核心层自己按开关执行: 拾取靠平台层拦拾取事件, 补货与钓鱼靠核心层的后台维护。
    if ("pickup".equals(attr)) {
      bot.traits().pickup(value);
      core.log().info("属性: 假人 " + bot.name() + " pickup=" + describe(core, bot, "pickup"));
      return true;
    }
    if ("restock".equals(attr) || "autorestock".equals(attr)) {
      bot.traits().autoRestock(value);
      core.log().info("属性: 假人 " + bot.name() + " restock=" + describe(core, bot, "restock"));
      return true;
    }
    if ("fish".equals(attr) || "autofish".equals(attr)) {
      bot.traits().autoFish(value);
      core.log().info("属性: 假人 " + bot.name() + " fish=" + describe(core, bot, "fish"));
      return true;
    }
    if ("food".equals(attr) || "feed".equals(attr) || "satiety".equals(attr)) {
      if (value && !core.extras().feed(bot)) {
        say(core, actor, "set.failed");
        return false;
      }
      bot.traits().infiniteFood(value);
      core.log().info("属性: 假人 " + bot.name() + " food=" + describe(core, bot, "food"));
      return true;
    }
    boolean ok;
    if ("invincible".equals(attr)) {
      ok = core.extras().invulnerable(bot, value);
    } else if ("collide".equals(attr)) {
      ok = core.extras().collidable(bot, value);
    } else if ("glow".equals(attr)) {
      ok = core.extras().glowing(bot, value);
    } else if ("invisible".equals(attr)) {
      ok = core.extras().invisible(bot, value);
    } else if ("fly".equals(attr)) {
      ok = core.extras().flying(bot, value);
    } else {
      say(core, actor, "set.bad-key", attr);
      return false;
    }
    if (!ok) {
      say(core, actor, "set.failed");
      return false;
    }
    if ("invincible".equals(attr)) {
      bot.traits().invulnerable(value);
    } else if ("collide".equals(attr)) {
      bot.traits().collidable(value);
    } else if ("glow".equals(attr)) {
      bot.traits().glowing(value);
    } else if ("invisible".equals(attr)) {
      bot.traits().invisible(value);
    } else {
      bot.traits().flying(value);
    }
    core.log().info("属性: 假人 " + bot.name() + " " + attr + "=" + describe(core, bot, attr));
    return true;
  }

  /** fp set 成功回执里显示的值: 开关类按语言显示, 速度显示两位小数。 */
  private static String describe(FakePlayerCore core, Bot bot, String key) {
    if ("simdistance".equals(key) || "sim-dist".equals(key) || "sim".equals(key)) {
      return simDistance(core, bot);
    }
    if ("pickup".equals(key)) {
      return onOff(core, bot.traits().pickup());
    }
    if ("restock".equals(key) || "autorestock".equals(key)) {
      return onOff(core, bot.traits().autoRestock());
    }
    if ("fish".equals(key) || "autofish".equals(key)) {
      return onOff(core, bot.traits().autoFish());
    }
    if ("food".equals(key) || "feed".equals(key) || "satiety".equals(key)) {
      return onOff(core, bot.traits().infiniteFood());
    }
    if ("speed".equals(key)) {
      return String.format(Locale.ROOT, "%.2f", bot.traits().walkSpeed());
    }
    if ("invincible".equals(key) || "god".equals(key)) {
      return onOff(core, bot.traits().invulnerable());
    }
    if ("collide".equals(key) || "collision".equals(key)) {
      return onOff(core, bot.traits().collidable());
    }
    if ("glow".equals(key)) {
      return onOff(core, bot.traits().glowing());
    }
    if ("invisible".equals(key)) {
      return onOff(core, bot.traits().invisible());
    }
    return onOff(core, bot.traits().flying());
  }

  /**
   * 踢假人的归属判定: 自己建的可以直接踢; 别人的要看 kick-others 档位(默认 admin), 或者持有
   * fakeplayer.command.kick.others 节点。控制台与命令方块没有「自己」的概念, 一律放行。
   */
  private static boolean mayKick(FakePlayerCore core, Actor actor, Bot bot) {
    if (!actor.isPlayer()) {
      return true;
    }
    String creator = bot.creator();
    if (creator != null && creator.equalsIgnoreCase(actor.name())) {
      return true;
    }
    return core.policy()
        .allowed("kick-others", actor.hasPermission("fakeplayer.command.kick.others"));
  }

  private static void say(FakePlayerCore core, Actor actor, String key, Object... args) {    Messages m = core.messages();
    actor.send(m.raw("prefix") + m.get(key, args));
  }

  private static String num(double value) {
    return String.format(Locale.ROOT, "%.1f", value);
  }
}
