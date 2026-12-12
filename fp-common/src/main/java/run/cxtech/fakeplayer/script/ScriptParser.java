/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 脚本的解析与静态校验。
 *
 * <p>校验在运行之前一次做完, 不通过就整份拒绝: 写进磁盘的脚本必须保证能跑, 否则服主只能靠试错找错在哪一步。
 * 未知字段按错误处理而不是忽略 —— 把 distance 拼成 distence 时, 静默忽略只会让动作悄悄不按预期执行。
 *
 * <p>校验范围: 版本号、步数、操作名、必填与未知字段、类型与取值范围、循环展开后的总步数、容器嵌套层数、
 * 调用目标是否存在、调用深度与环。
 */
public final class ScriptParser {

  /** 单个脚本最多多少步(按展开计)。 */
  public static final int MAX_EXPANDED = 5000;

  /** 循环容器最多嵌套几层。 */
  public static final int MAX_DEPTH = 3;

  /** 循环单层次数上限。 */
  public static final int MAX_COUNT = 100;

  /** 调用其他脚本的最大深度。 */
  public static final int MAX_CALL_DEPTH = 5;

  private static final Set<String> COMMON =
      new HashSet<>(Arrays.asList("op", "wait", "repeat", "onError", "note", "steps", "count"));

  /** 每个操作允许的参数。 */
  private static final Map<String, Set<String>> OPS = buildOps();

  private static final Set<String> DIRECTIONS =
      new HashSet<>(Arrays.asList("north", "south", "east", "west", "up", "down"));

  private static Map<String, Set<String>> buildOps() {
    Map<String, Set<String>> m = new HashMap<>();
    m.put("spawn", none());
    m.put("kick", none());
    m.put("use", none());
    m.put("jump", none());
    m.put("sleep", none());
    m.put("wakeup", none());
    m.put("move", set("direction", "distance"));
    m.put("goto", set("x", "y", "z"));
    m.put("tp", set("x", "y", "z", "target"));
    m.put("turn", set("yaw", "pitch"));
    m.put("look", set("target", "x", "y", "z"));
    m.put("attack", set("target"));
    m.put("mine", set("x", "y", "z"));
    m.put("place", set("x", "y", "z", "item"));
    m.put("hold", set("slot", "item"));
    m.put("sneak", set("state"));
    m.put("sprint", set("state"));
    m.put("say", set("text"));
    m.put("cmd", set("command"));
    m.put("wait", set("ticks"));
    m.put("call", set("script"));
    return m;
  }

  private static Set<String> none() {
    return new HashSet<>();
  }

  private static Set<String> set(String... names) {
    return new HashSet<>(Arrays.asList(names));
  }

  private final ScriptStore store;

  public ScriptParser(ScriptStore store) {
    this.store = store;
  }

  public Script parse(String name, String text) {
    Object root;
    try {
      root = Json.parse(text);
    } catch (Json.SyntaxError e) {
      boolean cut = e.truncated();
      throw new ScriptError(cut ? "script.error.truncated" : "script.error.syntax", e.getMessage(), cut);
    }
    if (!(root instanceof Map)) {
      throw new ScriptError("script.error.not-object", "根节点必须是对象");
    }
    Map<?, ?> obj = (Map<?, ?>) root;
    int schema = intOf(obj.get("schema"), 1);
    if (schema > 1) {
      throw new ScriptError("script.error.schema", "脚本版本 " + schema + " 高于本版支持的上限 1");
    }
    String declared = str(obj.get("name"));
    if (declared != null && !declared.equalsIgnoreCase(name)) {
      throw new ScriptError(
          "script.error.name-mismatch", "文件里写的是 " + declared + ", 与文件名 " + name + " 不一致");
    }
    String description = str(obj.get("description"));
    if (description != null && description.length() > 200) {
      throw new ScriptError("script.error.too-long", "description 超过 200 字符");
    }
    String permission = str(obj.get("permission"));
    Object stepsRaw = obj.get("steps");
    if (!(stepsRaw instanceof List)) {
      throw new ScriptError("script.error.no-steps", "缺少 steps 数组");
    }
    List<?> raw = (List<?>) stepsRaw;
    if (raw.isEmpty()) {
      throw new ScriptError("script.error.no-steps", "steps 为空");
    }
    if (raw.size() > MAX_EXPANDED) {
      throw new ScriptError("script.error.too-many", "步骤数 " + raw.size() + " 超过上限 " + MAX_EXPANDED);
    }
    List<ScriptNode> steps = new ArrayList<>();
    for (int i = 0; i < raw.size(); i++) {
      steps.add(step(raw.get(i), (i + 1) + "", 1));
    }
    int expanded = 0;
    for (ScriptNode node : steps) {
      expanded += node.expanded();
    }
    if (expanded > MAX_EXPANDED) {
      throw new ScriptError(
          "script.error.too-many", "展开后共 " + expanded + " 步, 超过上限 " + MAX_EXPANDED);
    }
    checkCalls(steps, name, new ArrayList<>(Arrays.asList(name)));
    return new Script(name, description, permission, steps, expanded);
  }

  private ScriptNode step(Object raw, String where, int depth) {
    if (!(raw instanceof Map)) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步不是对象");
    }
    Map<?, ?> obj = (Map<?, ?>) raw;
    int wait = intOf(obj.get("wait"), 0);
    if (wait < 0 || wait > 1200) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 wait 超出 0-1200");
    }
    int repeat = intOf(obj.get("repeat"), 1);
    if (repeat < 1 || repeat > 1000) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 repeat 超出 1-1000");
    }
    String onError = str(obj.get("onError"));
    if (onError == null) {
      onError = "abort";
    }
    onError = onError.toLowerCase(Locale.ROOT);
    if (!onError.equals("abort") && !onError.equals("skip") && !onError.equals("continue")) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 onError 只能是 abort/skip/continue");
    }
    String note = str(obj.get("note"));
    if (note != null && note.length() > 200) {
      throw new ScriptError("script.error.too-long", "第 " + where + " 步的 note 超过 200 字符");
    }

    // 容器: 带 steps 子数组且没有 op。
    if (obj.containsKey("steps")) {
      if (obj.containsKey("op")) {
        throw new ScriptError("script.error.bad-step", "第 " + where + " 步既是容器又写了 op");
      }
      if (depth > MAX_DEPTH) {
        throw new ScriptError("script.error.too-deep", "第 " + where + " 步的容器超过 " + MAX_DEPTH + " 层");
      }
      int count = intOf(obj.get("count"), 0);
      if (count < 1 || count > MAX_COUNT) {
        throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 count 超出 1-" + MAX_COUNT);
      }
      Set<String> allowed = new HashSet<>(COMMON);
      for (Object key : obj.keySet()) {
        if (!allowed.contains(String.valueOf(key))) {
          throw new ScriptError("script.error.unknown-field", "第 " + where + " 步的 " + key);
        }
      }
      Object children = obj.get("steps");
      if (!(children instanceof List) || ((List<?>) children).isEmpty()) {
        throw new ScriptError("script.error.bad-step", "第 " + where + " 步的容器是空的");
      }
      List<ScriptNode> body = new ArrayList<>();
      List<?> list = (List<?>) children;
      for (int i = 0; i < list.size(); i++) {
        body.add(step(list.get(i), where + "." + (i + 1), depth + 1));
      }
      return new ScriptNode("", new LinkedHashMap<String, Object>(), wait, repeat, onError, note, body, count);
    }

    String op = str(obj.get("op"));
    if (op == null) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步缺少 op");
    }
    op = op.toLowerCase(Locale.ROOT);
    Set<String> allowed = OPS.get(op);
    if (allowed == null) {
      throw new ScriptError("script.error.unknown-op", "第 " + where + " 步的 " + op);
    }
    for (Object key : obj.keySet()) {
      String k = String.valueOf(key);
      if (!COMMON.contains(k) && !allowed.contains(k)) {
        throw new ScriptError("script.error.unknown-field", "第 " + where + " 步的 " + k);
      }
    }
    Map<String, Object> args = new LinkedHashMap<>();
    for (String key : allowed) {
      if (obj.containsKey(key)) {
        args.put(key, obj.get(key));
      }
    }
    validate(op, args, where);
    return new ScriptNode(op, args, wait, repeat, onError, note, null, 1);
  }

  private void validate(String op, Map<String, Object> args, String where) {
    switch (op) {
      case "move":
        requireString(args, "direction", where);
        String dir = String.valueOf(args.get("direction")).toLowerCase(Locale.ROOT);
        if (!DIRECTIONS.contains(dir)) {
          throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 direction 只能是 north/south/east/west/up/down");
        }
        args.put("direction", dir);
        double distance = requireNumber(args, "distance", where);
        if (distance < 0 || distance > 256) {
          throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 distance 超出 0-256");
        }
        break;
      case "goto":
      case "mine":
        requireInt(args, "x", where);
        requireInt(args, "y", where);
        requireInt(args, "z", where);
        break;
      case "place":
        requireInt(args, "x", where);
        requireInt(args, "y", where);
        requireInt(args, "z", where);
        requireString(args, "item", where);
        break;
      case "tp":
      case "look":
        if (args.containsKey("target")) {
          requireString(args, "target", where);
        } else {
          requireInt(args, "x", where);
          requireInt(args, "y", where);
          requireInt(args, "z", where);
        }
        break;
      case "turn":
        double yaw = requireNumber(args, "yaw", where);
        double pitch = requireNumber(args, "pitch", where);
        if (yaw < -360 || yaw > 360) {
          throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 yaw 超出 -360~360");
        }
        if (pitch < -90 || pitch > 90) {
          throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 pitch 超出 -90~90");
        }
        break;
      case "attack":
      case "call":
        requireString(args, op.equals("call") ? "script" : "target", where);
        break;
      case "hold":
        if (args.containsKey("slot")) {
          int slot = requireInt(args, "slot", where);
          if (slot < 0 || slot > 8) {
            throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 slot 超出 0-8");
          }
        } else {
          requireString(args, "item", where);
        }
        break;
      case "sneak":
      case "sprint":
        if (!(args.get("state") instanceof Boolean)) {
          throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 state 必须是 true/false");
        }
        break;
      case "say":
      case "cmd":
        String text = requireString(args, op.equals("say") ? "text" : "command", where);
        if (text.length() > 256) {
          throw new ScriptError("script.error.too-long", "第 " + where + " 步的文本超过 256 字符");
        }
        if (op.equals("cmd") && text.indexOf('\n') >= 0) {
          throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 command 不能含换行");
        }
        break;
      case "wait":
        int ticks = requireInt(args, "ticks", where);
        if (ticks < 1 || ticks > 1200) {
          throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 ticks 超出 1-1200");
        }
        break;
      default:
        break;
    }
  }

  private String requireString(Map<String, Object> args, String key, String where) {
    Object value = args.get(key);
    if (!(value instanceof String)) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步缺少字符串字段 " + key);
    }
    return (String) value;
  }

  private double requireNumber(Map<String, Object> args, String key, String where) {
    Object v = args.get(key);
    if (!(v instanceof Number)) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步缺少数字字段 " + key);
    }
    return ((Number) v).doubleValue();
  }

  private int requireInt(Map<String, Object> args, String key, String where) {
    Object v = args.get(key);
    if (!(v instanceof Number)) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步缺少整数字段 " + key);
    }
    double d = ((Number) v).doubleValue();
    if (d != Math.rint(d)) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 " + key + " 必须是整数");
    }
    if (d < -30_000_000 || d > 30_000_000) {
      throw new ScriptError("script.error.bad-step", "第 " + where + " 步的 " + key + " 超出世界坐标范围");
    }
    return (int) d;
  }

  /** 调用目标必须存在, 且不能成环、不能太深。 */
  private void checkCalls(List<ScriptNode> steps, String name, List<String> path) {
    for (ScriptNode node : steps) {
      if (node.container()) {
        checkCalls(node.body(), name, path);
        continue;
      }
      if (!"call".equals(node.op())) {
        continue;
      }
      String target = node.string("script");
      if (target == null) {
        continue;
      }
      if (path.contains(target)) {
        throw new ScriptError("script.error.cycle", String.join(" -> ", path) + " -> " + target);
      }
      if (path.size() > MAX_CALL_DEPTH) {
        throw new ScriptError("script.error.too-deep", "调用层数超过 " + MAX_CALL_DEPTH);
      }
      Script called = store == null ? null : store.load(target);
      if (called == null) {
        throw new ScriptError("script.error.no-target", "找不到被调用的脚本 " + target);
      }
      path.add(target);
      checkCalls(called.steps(), name, path);
      path.remove(path.size() - 1);
    }
  }

  private static int intOf(Object v, int fallback) {
    if (v instanceof Number) {
      return ((Number) v).intValue();
    }
    return fallback;
  }

  private static String str(Object v) {
    return v instanceof String ? (String) v : null;
  }
}
