/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.util.Locale;

/**
 * 把一步脚本翻译成命令参数。
 *
 * <p>脚本能做的事和命令能做的事是同一套, 所以执行时直接走命令分发器: 参数校验、权限、提示文案都只有一份。
 * 唯一的差别是假人在命令行里总是第一个参数, 而脚本里不写它 —— 由执行命令时传入。
 */
final class Arguments {

  private Arguments() {}

  /** 返回 null 表示这一步不该交给分发器(异步动作, 由执行器自己推)。 */
  static String[] of(ScriptNode node, String bot) {
    String op = node.op();
    switch (op) {
      case "spawn":
      case "kick":
      case "use":
      case "jump":
      case "sleep":
      case "wakeup":
        return new String[] {bot};
      case "move":
        return new String[] {bot, node.string("direction"), num(node.number("distance"))};
      case "goto":
      case "mine":
        return new String[] {bot, one(node.integer("x")), one(node.integer("y")), one(node.integer("z"))};
      case "place":
        return new String[] {
          bot,
          one(node.integer("x")),
          one(node.integer("y")),
          one(node.integer("z")),
          node.string("item")
        };
      case "tp":
        if (node.string("target") != null) {
          return new String[] {bot, node.string("target")};
        }
        return new String[] {bot, one(node.integer("x")), one(node.integer("y")), one(node.integer("z"))};
      case "turn":
        return new String[] {bot, num(node.number("yaw")), num(node.number("pitch"))};
      case "hold":
        if (node.integer("slot") != null) {
          return new String[] {bot, one(node.integer("slot"))};
        }
        return new String[] {bot, node.string("item")};
      case "sneak":
      case "sprint":
        Boolean state = node.bool("state");
        return new String[] {bot, Boolean.TRUE.equals(state) ? "on" : "off"};
      case "say":
        return new String[] {bot, node.string("text")};
      case "cmd":
        return new String[] {bot, node.string("command")};
      default:
        return null;
    }
  }

  private static String one(Integer value) {
    return value == null ? "0" : Integer.toString(value);
  }

  private static String num(Double value) {
    if (value == null) {
      return "0";
    }
    double d = value;
    if (d == Math.rint(d) && Math.abs(d) < 1e9) {
      return Long.toString((long) d);
    }
    return String.format(Locale.ROOT, "%.3f", d);
  }
}
