/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.util.List;
import java.util.Map;

/** 把脚本模型写回 JSON 文本。命令改完一步之后要整份落盘, 所以需要一个与 {@link Json} 对称的写出器。 */
public final class JsonWrite {

  private JsonWrite() {}

  /** 单行紧凑形式。 */
  public static String compact(Object value) {
    StringBuilder sb = new StringBuilder(128);
    write(sb, value, false, 0);
    return sb.toString();
  }

  /** 带缩进的形式, 给 show 用。 */
  public static String pretty(Object value) {
    StringBuilder sb = new StringBuilder(512);
    write(sb, value, true, 0);
    return sb.toString();
  }

  private static void write(StringBuilder sb, Object value, boolean pretty, int depth) {
    if (value == null) {
      sb.append("null");
      return;
    }
    if (value instanceof String) {
      string(sb, (String) value);
      return;
    }
    if (value instanceof Number || value instanceof Boolean) {
      sb.append(value);
      return;
    }
    if (value instanceof Map) {
      Map<?, ?> map = (Map<?, ?>) value;
      if (map.isEmpty()) {
        sb.append("{}");
        return;
      }
      sb.append('{');
      boolean first = true;
      for (Map.Entry<?, ?> e : map.entrySet()) {
        if (!first) {
          sb.append(',');
        }
        first = false;
        if (pretty) {
          newline(sb, depth + 1);
        }
        string(sb, String.valueOf(e.getKey()));
        sb.append(pretty ? ": " : ":");
        write(sb, e.getValue(), pretty, depth + 1);
      }
      if (pretty) {
        newline(sb, depth);
      }
      sb.append('}');
      return;
    }
    if (value instanceof List) {
      List<?> list = (List<?>) value;
      if (list.isEmpty()) {
        sb.append("[]");
        return;
      }
      sb.append('[');
      boolean first = true;
      for (Object item : list) {
        if (!first) {
          sb.append(',');
        }
        first = false;
        if (pretty) {
          newline(sb, depth + 1);
        }
        write(sb, item, pretty, depth + 1);
      }
      if (pretty) {
        newline(sb, depth);
      }
      sb.append(']');
      return;
    }
    string(sb, String.valueOf(value));
  }

  private static void newline(StringBuilder sb, int depth) {
    sb.append('\n');
    for (int i = 0; i < depth; i++) {
      sb.append("  ");
    }
  }

  private static void string(StringBuilder sb, String s) {
    sb.append('"');
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"':
          sb.append("\\\"");
          break;
        case '\\':
          sb.append("\\\\");
          break;
        case '\n':
          sb.append("\\n");
          break;
        case '\r':
          sb.append("\\r");
          break;
        case '\t':
          sb.append("\\t");
          break;
        default:
          if (c < 0x20) {
            sb.append(String.format("\\u%04x", (int) c));
          } else {
            sb.append(c);
          }
      }
    }
    sb.append('"');
  }
}
