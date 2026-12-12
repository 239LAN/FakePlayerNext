/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 命令编辑脚本时用的小工具: 定位某一步、插入、删除, 以及把「add mine 1 2 3」翻成一步 JSON。
 *
 * <p>序号是位置而不是标识: 从 1 开始, 只按步骤出现顺序数。容器内部用两级写法 3.2, 与显示一致。
 */
public final class Steps {

  private Steps() {}

  /** 取根对象里的 steps 列表。 */
  @SuppressWarnings("unchecked")
  public static List<Object> of(Map<String, Object> root) {
    Object steps = root.get("steps");
    if (!(steps instanceof List)) {
      throw new ScriptError("script.error.no-steps", "缺少 steps 数组");
    }
    return (List<Object>) steps;
  }

  /**
   * 按 1 基序号(可两级)找到那一步所在的列表与下标。
   *
   * @return 长度为 2 的数组: {列表, 下标}
   */
  @SuppressWarnings("unchecked")
  public static Object[] locate(List<Object> steps, String index) {
    String[] parts = index.split("\\.");
    if (parts.length > 2) {
      throw new ScriptError("script.error.bad-index", "序号最多两级: " + index);
    }
    List<Object> level = steps;
    Object node = null;
    for (int i = 0; i < parts.length; i++) {
      int pos;
      try {
        pos = Integer.parseInt(parts[i]);
      } catch (NumberFormatException e) {
        throw new ScriptError("script.error.bad-index", "序号不是整数: " + index);
      }
      if (pos < 1 || pos > level.size()) {
        throw new ScriptError(
            "script.error.bad-index-range", "当前共 " + level.size() + " 步, 可用序号 1 到 " + level.size());
      }
      node = level.get(pos - 1);
      if (i < parts.length - 1) {
        if (!(node instanceof Map)) {
          throw new ScriptError("script.error.bad-index", "第 " + parts[i] + " 步不是容器");
        }
        Object inner = ((Map<String, Object>) node).get("steps");
        if (!(inner instanceof List)) {
          throw new ScriptError("script.error.bad-index", "第 " + parts[i] + " 步不是容器");
        }
        level = (List<Object>) inner;
      }
    }
    int last;
    try {
      last = Integer.parseInt(parts[parts.length - 1]);
    } catch (NumberFormatException e) {
      throw new ScriptError("script.error.bad-index", "序号不是整数: " + index);
    }
    return new Object[] {level, last - 1};
  }

  /** 插入到指定位置(1 基); 位置等于当前步数加一时追加到末尾。 */
  public static void insert(List<Object> steps, String index, Map<String, Object> step) {
    int pos;
    try {
      pos = Integer.parseInt(index.trim());
    } catch (NumberFormatException e) {
      throw new ScriptError("script.error.bad-index", "序号不是整数: " + index);
    }
    if (pos < 1 || pos > steps.size() + 1) {
      throw new ScriptError(
          "script.error.bad-index-range",
          "当前共 " + steps.size() + " 步, 可用序号 1 到 " + (steps.size() + 1));
    }
    steps.add(pos - 1, step);
  }

  public static Map<String, Object> take(List<Object> steps, String index) {
    Object[] slot = locate(steps, index);
    @SuppressWarnings("unchecked")
    List<Object> level = (List<Object>) slot[0];
    int pos = (Integer) slot[1];
    Object removed = level.remove(pos);
    if (removed instanceof Map) {
      @SuppressWarnings("unchecked")
      Map<String, Object> map = (Map<String, Object>) removed;
      return map;
    }
    return new LinkedHashMap<>();
  }

  @SuppressWarnings("unchecked")
  public static Map<String, Object> step(List<Object> steps, String index) {
    Object[] slot = locate(steps, index);
    List<Object> level = (List<Object>) slot[0];
    int pos = (Integer) slot[1];
    Object node = level.get(pos);
    if (!(node instanceof Map)) {
      throw new ScriptError("script.error.bad-index", "第 " + index + " 步不是对象");
    }
    return (Map<String, Object>) node;
  }

  /**
   * 把一条 add 命令翻成一步 JSON。
   *
   * @param args 命令里 op 之后的全部参数, 自由文本(台词、命令)约定为整行剩余部分
   */
  public static Map<String, Object> build(String op, String[] args) {
    String name = op.toLowerCase(Locale.ROOT);
    Map<String, Object> step = new LinkedHashMap<>();
    step.put("op", name);
    switch (name) {
      case "spawn":
      case "kick":
      case "use":
      case "jump":
      case "sleep":
      case "wakeup":
        need(name, args, 0, 0);
        break;
      case "move":
        need(name, args, 2, 2);
        step.put("direction", args[0].toLowerCase(Locale.ROOT));
        step.put("distance", number(args[1]));
        break;
      case "goto":
      case "mine":
        need(name, args, 3, 3);
        step.put("x", integer(args[0]));
        step.put("y", integer(args[1]));
        step.put("z", integer(args[2]));
        break;
      case "place":
        need(name, args, 4, 4);
        step.put("x", integer(args[0]));
        step.put("y", integer(args[1]));
        step.put("z", integer(args[2]));
        step.put("item", args[3]);
        break;
      case "attack":
      case "call":
        need(name, args, 1, 1);
        step.put("call".equals(name) ? "script" : "target", args[0]);
        break;
      case "turn":
        need(name, args, 1, 2);
        step.put("yaw", number(args[0]));
        step.put("pitch", args.length > 1 ? number(args[1]) : Double.valueOf(0));
        break;
      case "look":
        need(name, args, 3, 3);
        step.put("x", integer(args[0]));
        step.put("y", integer(args[1]));
        step.put("z", integer(args[2]));
        break;
      case "tp":
        need(name, args, 1, 3);
        if (args.length == 3) {
          step.put("x", integer(args[0]));
          step.put("y", integer(args[1]));
          step.put("z", integer(args[2]));
        } else {
          step.put("target", args[0]);
        }
        break;
      case "hold":
        need(name, args, 1, 1);
        try {
          step.put("slot", Integer.valueOf(Integer.parseInt(args[0])));
        } catch (NumberFormatException e) {
          step.put("item", args[0]);
        }
        break;
      case "sneak":
      case "sprint":
        need(name, args, 1, 1);
        step.put("state", Boolean.valueOf("on".equalsIgnoreCase(args[0]) || "true".equalsIgnoreCase(args[0])));
        break;
      case "say":
        need(name, args, 1, 64);
        step.put("text", join(args));
        break;
      case "cmd":
        need(name, args, 1, 64);
        step.put("command", join(args));
        break;
      case "wait":
        need(name, args, 1, 1);
        step.put("ticks", integer(args[0]));
        break;
      default:
        throw new ScriptError("script.error.unknown-op", op);
    }
    return step;
  }

  public static String describe(Map<String, Object> step) {
    Object op = step.get("op");
    if (op == null) {
      Object count = step.get("count");
      return "loop x" + (count == null ? "?" : count);
    }
    return String.valueOf(op);
  }

  private static void need(String op, String[] args, int min, int max) {
    if (args.length < min || args.length > max) {
      throw new ScriptError("script.error.bad-args", op + " 需要 " + min + (min == max ? "" : "-" + max) + " 个参数");
    }
  }

  private static Integer integer(String raw) {
    try {
      return Integer.valueOf(Integer.parseInt(raw));
    } catch (NumberFormatException e) {
      throw new ScriptError("script.error.bad-args", "不是整数: " + raw);
    }
  }

  private static Double number(String raw) {
    try {
      return Double.valueOf(Double.parseDouble(raw));
    } catch (NumberFormatException e) {
      throw new ScriptError("script.error.bad-args", "不是数字: " + raw);
    }
  }

  private static String join(String[] args) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < args.length; i++) {
      if (i > 0) {
        sb.append(' ');
      }
      sb.append(args[i]);
    }
    return sb.toString();
  }

  /** 空脚本的骨架。 */
  public static Map<String, Object> blank(String name) {
    Map<String, Object> root = new LinkedHashMap<>();
    root.put("schema", Integer.valueOf(1));
    root.put("name", name);
    root.put("steps", new ArrayList<Object>());
    return root;
  }
}
