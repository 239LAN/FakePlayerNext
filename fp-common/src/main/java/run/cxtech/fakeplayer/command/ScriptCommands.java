/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.BotState;
import run.cxtech.fakeplayer.core.FakePlayerCore;
import run.cxtech.fakeplayer.config.ScriptRemoteConfig;
import run.cxtech.fakeplayer.i18n.Messages;
import run.cxtech.fakeplayer.script.Json;
import run.cxtech.fakeplayer.script.JsonWrite;
import run.cxtech.fakeplayer.script.RemoteScripts;
import run.cxtech.fakeplayer.script.Script;
import run.cxtech.fakeplayer.script.ScriptError;
import run.cxtech.fakeplayer.script.ScriptParser;
import run.cxtech.fakeplayer.script.ScriptRunner;
import run.cxtech.fakeplayer.script.ScriptStore;
import run.cxtech.fakeplayer.script.Steps;

/**
 * 脚本相关命令: run 与 script 组。
 *
 * <p>写脚本有两条路: 逐条 add/insert/set 适合边看边改; create 一次灌一段短 JSON 适合两三个动作。
 * 两条路共用同一个校验与原子写入流程, 任何一条都不许绕过校验。
 *
 * <p>内容超过聊天框能放下的长度时, 只能直接改 scripts 目录里的文件再 reload —— 命令只是编辑器, 源头始终是磁盘上的 JSON。
 */
public final class ScriptCommands {

  /** 正在跑的脚本: 假人名 -> 执行器。一个假人同一时刻只允许一个。 */
  private static final Map<String, ScriptRunner> RUNNING = new ConcurrentHashMap<>();

  private ScriptCommands() {}

  public static void install(FakePlayerCore core) {
    CommandDispatcher d = core.commands();

    d.register(
        new CommandSpec(
            "run",
            "fakeplayer.command.run",
            2,
            2,
            "bot run <假人> <脚本名>",
            (actor, args) -> run(core, actor, args)));

    d.register(
        new CommandSpec(
            "script",
            "fakeplayer.command.script",
            1,
            16,
            "bot script <new|create|get|add|insert|set|remove|show|validate|delete|list|stop|saveurl|saveid> ...",
            (actor, args) -> group(core, actor, args)));

    // 从 URL / 脚本 ID 取脚本后直接执行。与 run 分开成两条命令, 是为了让权限能单独收紧:
    // 「能跑本地脚本」和「能让服务器去访问一个外部地址」不是一回事。
    d.register(
        new CommandSpec(
            "runurl",
            "fakeplayer.command.run",
            2,
            2,
            "bot runurl <假人> <URL>",
            (actor, args) -> runRemote(core, actor, args[0], args[1], false)));
    d.register(
        new CommandSpec(
            "runid",
            "fakeplayer.command.run",
            2,
            2,
            "bot runid <假人> <脚本ID>",
            (actor, args) -> runRemote(core, actor, args[0], args[1], true)));
  }

  /** 某个假人正在跑的脚本, 没有则返回 null。 */
  public static ScriptRunner running(String botName) {
    return botName == null ? null : RUNNING.get(botName.toLowerCase(Locale.ROOT));
  }

  private static void run(FakePlayerCore core, Actor actor, String[] args) {
    ScriptStore store = store(core, actor);
    if (store == null) {
      return;
    }
    Bot bot = core.registry().get(args[0]);
    if (bot == null || bot.state() != BotState.ONLINE) {
      say(core, actor, "attack.offline", args[0]);
      return;
    }
    if (RUNNING.containsKey(bot.name().toLowerCase(Locale.ROOT))) {
      say(core, actor, "script.busy", bot.name());
      return;
    }
    Script script;
    try {
      script = store.require(args[1]);
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
      return;
    }
    start(core, actor, bot, script);
  }

  /**
   * 从网络取一份脚本再执行。
   *
   * <p>取正文放在异步线程: 这是一次真实的网络请求, 在区域线程上做等于让一个外部站点的响应速度决定服务端的 tick。
   * 取回来之后的校验、落盘与启动都回到全局线程, 与本地脚本走同一条路。
   */
  private static void runRemote(
      FakePlayerCore core, Actor actor, String botName, String source, boolean byId) {
    ScriptStore store = store(core, actor);
    if (store == null) {
      return;
    }
    ScriptRemoteConfig config = core.remote();
    if (byId ? !config.idEnabled() : !config.urlEnabled()) {
      say(core, actor, byId ? "script.remote.id-off" : "script.remote.url-off");
      return;
    }
    Bot bot = core.registry().get(botName);
    if (bot == null || bot.state() != BotState.ONLINE) {
      say(core, actor, "attack.offline", botName);
      return;
    }
    if (RUNNING.containsKey(bot.name().toLowerCase(Locale.ROOT))) {
      say(core, actor, "script.busy", bot.name());
      return;
    }
    say(core, actor, "script.remote.fetching", byId ? "id " + source : source);
    core.scheduler()
        .async(
            () -> {
              core.log().info("远程脚本: 开始取 " + source);
              String body;
              try {
                body = byId ? RemoteScripts.fetchId(source, config) : RemoteScripts.fetchUrl(source, config);
              } catch (ScriptError e) {
                core.log().info("远程脚本: 取失败 " + source + " -> " + e.key() + " " + e.detail());
                reply(core, actor, e.key(), e.detail());
                return;
              } catch (RuntimeException e) {
                reply(core, actor, "script.remote.io", e.getMessage());
                return;
              }
              core.log().info("远程脚本: 已取到 " + source + " (" + body.length() + " 字符)");
              onGlobal(
                  core,
                  () -> {
                        Script script;
                        try {
                          String name = RemoteScripts.declaredName(body, byId ? "id-" + source : "url");
                          script =
                              new ScriptParser(store)
                                  .parse(name, RemoteScripts.prepareForRun(body, name));
                        } catch (ScriptError e) {
                          say(core, actor, e.key(), e.detail());
                          return;
                        }
                        core.log()
                            .info(
                                "从"
                                    + (byId ? "脚本 ID " + source : "URL " + source)
                                    + " 取到脚本 "
                                    + script.name()
                                    + ", 由 "
                                    + actor.name()
                                    + " 在 "
                                    + bot.name()
                                    + " 上执行");
                        start(core, actor, bot, script);
                      });
            });
  }

  /** 真正启动: 本地脚本与远程脚本在这里汇合, 权限门禁与「一个假人一个脚本」都在这一处判。 */
  private static void start(FakePlayerCore core, Actor actor, Bot bot, Script script) {
    if (RUNNING.containsKey(bot.name().toLowerCase(Locale.ROOT))) {
      say(core, actor, "script.busy", bot.name());
      return;
    }
    if (!script.permission().isEmpty() && !actor.hasPermission(script.permission())) {
      say(core, actor, "denied");
      return;
    }
    ScriptRunner runner =
        new ScriptRunner(
            core,
            store(core, actor),
            script,
            actor,
            (b, key, more) -> {
              RUNNING.remove(b.name().toLowerCase(Locale.ROOT));
              core.scheduler().global(() -> say(core, actor, key, more));
            });
    RUNNING.put(bot.name().toLowerCase(Locale.ROOT), runner);
    bot.actions().submit(runner);
    say(core, actor, "script.run", bot.name(), script.name(), script.size(), script.expanded());
  }

  /**
   * 从异步线程切回全局线程。
   *
   * <p>包一层 try/catch 不是为了吞故障, 而是因为异步任务里抛出的异常只会挂在日志里, 很难看出是哪个功能没了。
   * 这里至少把「切回主线程失败」连同堆栈记下来, 而不是让远程脚本静默失效。
   */
  private static void onGlobal(FakePlayerCore core, Runnable task) {
    try {
      core.scheduler().global(task);
    } catch (Throwable t) {
      core.log().log(java.util.logging.Level.WARNING, "远程脚本: 切回主线程失败", t);
    }
  }

  /** 异步线程里回话要走全局线程; RCON 与命令方块的发送者不在任一区域里。 */
  private static void reply(FakePlayerCore core, Actor actor, String key, Object... args) {
    onGlobal(core, () -> say(core, actor, key, args));
  }

  private static void group(FakePlayerCore core, Actor actor, String[] args) {
    ScriptStore store = store(core, actor);
    if (store == null) {
      return;
    }
    String sub = args[0].toLowerCase(Locale.ROOT);
    String[] rest = new String[args.length - 1];
    System.arraycopy(args, 1, rest, 0, rest.length);
    switch (sub) {
      case "new":
        doNew(core, actor, store, rest);
        break;
      case "create":
        doCreate(core, actor, store, rest);
        break;
      case "get":
        doGet(core, actor, store, rest);
        break;
      case "add":
        doAdd(core, actor, store, rest, false);
        break;
      case "insert":
        doAdd(core, actor, store, rest, true);
        break;
      case "set":
        doSet(core, actor, store, rest);
        break;
      case "remove":
        doRemove(core, actor, store, rest);
        break;
      case "show":
        doShow(core, actor, store, rest);
        break;
      case "validate":
        doValidate(core, actor, store, rest);
        break;
      case "delete":
        doDelete(core, actor, store, rest);
        break;
      case "list":
        doList(core, actor, store);
        break;
      case "stop":
        doStop(core, actor, rest);
        break;
      case "saveurl":
        doSaveRemote(core, actor, store, rest, false);
        break;
      case "saveid":
        doSaveRemote(core, actor, store, rest, true);
        break;
      case "reload":
        say(core, actor, "script.reloaded", store.list().size());
        break;
      default:
        say(core, actor, "script.unknown-sub", sub);
        break;
    }
  }

  private static void doNew(FakePlayerCore core, Actor actor, ScriptStore store, String[] rest) {
    if (rest.length != 1) {
      say(core, actor, "script.usage-new");
      return;
    }
    String name = rest[0];
    if (!ScriptStore.validName(name)) {
      say(core, actor, "script.error.bad-name", name);
      return;
    }
    if (store.exists(name)) {
      say(core, actor, "script.error.exists", name);
      return;
    }
    Map<String, Object> blank = Steps.blank(name);
    try {
      store.save(name, JsonWrite.pretty(blank), false);
      say(core, actor, "script.created", name);
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
    }
  }

  private static void doCreate(FakePlayerCore core, Actor actor, ScriptStore store, String[] rest) {
    if (rest.length < 2) {
      say(core, actor, "script.usage-create");
      return;
    }
    String name = rest[0];
    StringBuilder sb = new StringBuilder();
    for (int i = 1; i < rest.length; i++) {
      if (i > 1) {
        sb.append(' ');
      }
      sb.append(rest[i]);
    }
    String body = sb.toString().trim();
    boolean overwrite = body.endsWith(" confirm");
    if (overwrite) {
      body = body.substring(0, body.length() - " confirm".length()).trim();
    }
    if (body.startsWith("[")) {
      // 省略外层对象: 只写步骤数组, 版本号与名称由命令补上。
      body = "{\"schema\":1,\"name\":\"" + name + "\",\"steps\":" + body + "}";
    }
    if (store.exists(name) && !overwrite) {
      say(core, actor, "script.error.exists", name);
      return;
    }
    try {
      Script script = store.save(name, body, true);
      say(core, actor, "script.saved", name, script.size(), script.expanded());
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
    }
  }

  private static void doGet(FakePlayerCore core, Actor actor, ScriptStore store, String[] rest) {
    if (rest.length < 2) {
      say(core, actor, "script.usage-get");
      return;
    }
    try {
      Map<String, Object> root = root(store, rest[0]);
      Map<String, Object> step = Steps.step(Steps.of(root), rest[1]);
      boolean pretty = rest.length > 2 && "pretty".equalsIgnoreCase(rest[2]);
      actor.send(core.messages().raw("prefix") + (pretty ? JsonWrite.pretty(step) : JsonWrite.compact(step)));
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
    }
  }

  private static void doAdd(
      FakePlayerCore core, Actor actor, ScriptStore store, String[] rest, boolean insert) {
    int need = insert ? 3 : 2;
    if (rest.length < need) {
      say(core, actor, insert ? "script.usage-insert" : "script.usage-add");
      return;
    }
    String name = rest[0];
    String index = insert ? rest[1] : null;
    String op = rest[insert ? 2 : 1];
    String[] opArgs = new String[rest.length - (insert ? 3 : 2)];
    System.arraycopy(rest, insert ? 3 : 2, opArgs, 0, opArgs.length);
    try {
      Map<String, Object> root = root(store, name);
      List<Object> steps = Steps.of(root);
      Map<String, Object> step = Steps.build(op, opArgs);
      if (insert) {
        Steps.insert(steps, index, step);
      } else {
        steps.add(step);
      }
      Script saved = store.save(name, JsonWrite.pretty(root), true);
      say(core, actor, "script.appended", name, saved.size(), saved.expanded());
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
    }
  }

  private static void doSet(FakePlayerCore core, Actor actor, ScriptStore store, String[] rest) {
    if (rest.length < 4) {
      say(core, actor, "script.usage-set");
      return;
    }
    try {
      Map<String, Object> root = root(store, rest[0]);
      Map<String, Object> step = Steps.step(Steps.of(root), rest[1]);
      String field = rest[2];
      StringBuilder value = new StringBuilder();
      for (int i = 3; i < rest.length; i++) {
        if (i > 3) {
          value.append(' ');
        }
        value.append(rest[i]);
      }
      step.put(field, coerce(field, value.toString()));
      Script saved = store.save(rest[0], JsonWrite.pretty(root), true);
      say(core, actor, "script.saved", saved.name(), saved.size(), saved.expanded());
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
    }
  }

  /** 数字字段写数字, 布尔字段写布尔, 其余按字符串; 写成别的类型会在接下来的校验里被拦住。 */
  private static Object coerce(String field, String value) {
    if ("x".equals(field) || "y".equals(field) || "z".equals(field) || "slot".equals(field)
        || "ticks".equals(field) || "count".equals(field) || "wait".equals(field)
        || "repeat".equals(field)) {
      try {
        return Integer.valueOf(Integer.parseInt(value));
      } catch (NumberFormatException e) {
        return value;
      }
    }
    if ("distance".equals(field) || "yaw".equals(field) || "pitch".equals(field)) {
      try {
        return Double.valueOf(Double.parseDouble(value));
      } catch (NumberFormatException e) {
        return value;
      }
    }
    if ("state".equals(field)) {
      return Boolean.valueOf("true".equalsIgnoreCase(value) || "on".equalsIgnoreCase(value));
    }
    return value;
  }

  private static void doRemove(FakePlayerCore core, Actor actor, ScriptStore store, String[] rest) {
    if (rest.length != 2) {
      say(core, actor, "script.usage-remove");
      return;
    }
    try {
      Map<String, Object> root = root(store, rest[0]);
      Steps.take(Steps.of(root), rest[1]);
      Script saved = store.save(rest[0], JsonWrite.pretty(root), true);
      say(core, actor, "script.removed", rest[1], saved.size());
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
    }
  }

  private static void doShow(FakePlayerCore core, Actor actor, ScriptStore store, String[] rest) {
    if (rest.length < 1) {
      say(core, actor, "script.usage-show");
      return;
    }
    String raw = store.text(rest[0]);
    if (raw == null) {
      say(core, actor, "script.error.missing", rest[0]);
      return;
    }
    if (rest.length > 1 && "raw".equalsIgnoreCase(rest[1])) {
      for (String line : raw.split("\n")) {
        actor.send(line);
      }
      return;
    }
    try {
      Map<String, Object> root = root(store, rest[0]);
      List<Object> steps = Steps.of(root);
      say(core, actor, "script.show-header", rest[0], steps.size());
      for (int i = 0; i < steps.size(); i++) {
        Object node = steps.get(i);
        if (!(node instanceof Map)) {
          continue;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> step = (Map<String, Object>) node;
        actor.send(
            core.messages().get(
                "script.show-line",
                Integer.toString(i + 1),
                JsonWrite.compact(step),
                step.get("note") == null ? "" : step.get("note")));
      }
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
    }
  }

  private static void doValidate(FakePlayerCore core, Actor actor, ScriptStore store, String[] rest) {
    if (rest.length != 1) {
      say(core, actor, "script.usage-validate");
      return;
    }
    try {
      Script script = store.require(rest[0]);
      say(core, actor, "script.valid", script.name(), script.size(), script.expanded());
    } catch (ScriptError e) {
      say(core, actor, e.key(), e.detail());
    }
  }

  private static void doDelete(FakePlayerCore core, Actor actor, ScriptStore store, String[] rest) {
    if (rest.length < 1) {
      say(core, actor, "script.usage-delete");
      return;
    }
    if (rest.length < 2 || !"confirm".equalsIgnoreCase(rest[1])) {
      say(core, actor, "script.need-confirm", rest[0]);
      return;
    }
    if (store.delete(rest[0])) {
      say(core, actor, "script.deleted", rest[0]);
    } else {
      say(core, actor, "script.error.missing", rest[0]);
    }
  }

  private static void doList(FakePlayerCore core, Actor actor, ScriptStore store) {
    List<ScriptStore.Entry> entries = store.list();
    if (entries.isEmpty()) {
      say(core, actor, "script.list-empty");
      return;
    }
    List<String> names = new ArrayList<>();
    for (ScriptStore.Entry e : entries) {
      names.add(e.name() + (e.error() == null ? "(" + e.steps() + ")" : "(坏: " + e.error() + ")"));
    }
    say(core, actor, "script.list", entries.size(), String.join(", ", names));
  }

  /**
   * 从 URL 或脚本 ID 取一份脚本, 存成脚本目录里的文件。
   *
   * <p>取回来的内容和本地写的一样要过完整校验, 不过就整份拒绝, 磁盘上不留半截文件 —— 远程内容不享受任何豁免。
   */
  private static void doSaveRemote(
      FakePlayerCore core, Actor actor, ScriptStore store, String[] rest, boolean byId) {
    if (rest.length < 2) {
      say(core, actor, byId ? "script.usage-saveid" : "script.usage-saveurl");
      return;
    }
    String name = rest[0];
    String source = rest[1];
    boolean overwrite = rest.length > 2 && "confirm".equalsIgnoreCase(rest[2]);
    if (!ScriptStore.validName(name)) {
      say(core, actor, "script.error.bad-name", name);
      return;
    }
    ScriptRemoteConfig config = core.remote();
    if (byId ? !config.idEnabled() : !config.urlEnabled()) {
      say(core, actor, byId ? "script.remote.id-off" : "script.remote.url-off");
      return;
    }
    if (store.exists(name) && !overwrite) {
      say(core, actor, "script.error.exists", name);
      return;
    }
    say(core, actor, "script.remote.fetching", byId ? "id " + source : source);
    core.scheduler()
        .async(
            () -> {
              core.log().info("远程脚本: 开始取 " + source);
              String body;
              try {
                body = byId ? RemoteScripts.fetchId(source, config) : RemoteScripts.fetchUrl(source, config);
              } catch (ScriptError e) {
                core.log().info("远程脚本: 取失败 " + source + " -> " + e.key() + " " + e.detail());
                reply(core, actor, e.key(), e.detail());
                return;
              } catch (RuntimeException e) {
                core.log().info("远程脚本: 取失败 " + source + " -> " + e);
                reply(core, actor, "script.remote.io", e.getMessage());
                return;
              }
              core.log().info("远程脚本: 已取到 " + source + " (" + body.length() + " 字符)");
              onGlobal(
                  core,
                  () -> {
                        try {
                          Script saved = store.save(name, RemoteScripts.prepareForSave(body, name), true);
                          core.log().info("远程脚本: 已保存为 " + name + " (" + saved.size() + " 步)");
                          say(core, actor, "script.remote.saved", name, saved.size(), saved.expanded());
                        } catch (ScriptError e) {
                          core.log().info("远程脚本: 校验未通过 " + e.key() + " " + e.detail());
                          say(core, actor, e.key(), e.detail());
                        }
                  });
            });
  }

  private static void doStop(FakePlayerCore core, Actor actor, String[] rest) {
    if (rest.length != 1) {
      say(core, actor, "script.usage-stop");
      return;
    }
    Bot bot = core.registry().get(rest[0]);
    if (bot == null) {
      say(core, actor, "attack.offline", rest[0]);
      return;
    }
    ScriptRunner runner = RUNNING.get(bot.name().toLowerCase(Locale.ROOT));
    if (runner == null) {
      say(core, actor, "script.not-running", bot.name());
      return;
    }
    runner.stop("stop");
    say(core, actor, "script.stopping", bot.name());
  }

  private static ScriptStore store(FakePlayerCore core, Actor actor) {
    ScriptStore store = core.scripts();
    if (store == null) {
      say(core, actor, "script.unavailable");
    }
    return store;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> root(ScriptStore store, String name) {
    String raw = store.text(name);
    if (raw == null) {
      throw new ScriptError("script.error.missing", name);
    }
    Object parsed;
    try {
      parsed = Json.parse(raw);
    } catch (Json.SyntaxError e) {
      throw new ScriptError(
          e.truncated() ? "script.error.truncated" : "script.error.syntax", e.getMessage());
    }
    if (!(parsed instanceof Map)) {
      throw new ScriptError("script.error.not-object", name);
    }
    return (Map<String, Object>) parsed;
  }

  private static void say(FakePlayerCore core, Actor actor, String key, Object... args) {
    Messages m = core.messages();
    actor.send(m.raw("prefix") + m.get(key, args));
  }
}
