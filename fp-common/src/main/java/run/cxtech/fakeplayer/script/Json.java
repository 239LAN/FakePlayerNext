/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 脚本用的极简 JSON 解析器。
 *
 * <p>只做一件事: 把一段文本读成 Map / List / String / Double / Boolean / null。不引第三方库, 理由和插件其它部分一致。
 *
 * <p>截断与语法错误分别报: 前者多半是聊天框把命令砍了一半, 后者是内容本身写错, 两者给服主的建议完全不同。
 */
public final class Json {

  /** 解析失败, 带出错位置。 */
  public static final class SyntaxError extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final boolean truncated;

    SyntaxError(String message, boolean truncated) {
      super(message);
      this.truncated = truncated;
    }

    /** true 表示文本还没读完就结束了(括号或引号没闭合), 通常是输入被截断。 */
    public boolean truncated() {
      return truncated;
    }
  }

  private final String text;
  private int pos;

  private Json(String text) {
    this.text = text;
  }

  public static Object parse(String text) {
    Json json = new Json(text == null ? "" : text);
    json.skip();
    if (json.pos >= json.text.length()) {
      throw new SyntaxError("空内容", true);
    }
    Object value = json.value();
    json.skip();
    if (json.pos < json.text.length()) {
      throw new SyntaxError("结尾有多余字符, 位置 " + json.pos, false);
    }
    return value;
  }

  private Object value() {
    char c = peek();
    switch (c) {
      case '{':
        return object();
      case '[':
        return array();
      case '"':
        return string();
      case 't':
        literal("true");
        return Boolean.TRUE;
      case 'f':
        literal("false");
        return Boolean.FALSE;
      case 'n':
        literal("null");
        return null;
      default:
        return number();
    }
  }

  private Map<String, Object> object() {
    Map<String, Object> out = new LinkedHashMap<>();
    pos++;
    skip();
    if (peekOrEnd() == '}') {
      pos++;
      return out;
    }
    while (true) {
      skip();
      if (peekOrEnd() != '"') {
        throw new SyntaxError("对象的键必须是字符串, 位置 " + pos, false);
      }
      String key = string();
      skip();
      if (peekOrEnd() != ':') {
        throw new SyntaxError("缺少冒号, 位置 " + pos, false);
      }
      pos++;
      skip();
      out.put(key, value());
      skip();
      char c = peekOrEnd();
      if (c == ',') {
        pos++;
        continue;
      }
      if (c == '}') {
        pos++;
        return out;
      }
      throw new SyntaxError("对象缺少右花括号, 位置 " + pos, c == 0);
    }
  }

  private List<Object> array() {
    List<Object> out = new ArrayList<>();
    pos++;
    skip();
    if (peekOrEnd() == ']') {
      pos++;
      return out;
    }
    while (true) {
      skip();
      out.add(value());
      skip();
      char c = peekOrEnd();
      if (c == ',') {
        pos++;
        continue;
      }
      if (c == ']') {
        pos++;
        return out;
      }
      throw new SyntaxError("数组缺少右方括号, 位置 " + pos, c == 0);
    }
  }

  private String string() {
    StringBuilder sb = new StringBuilder();
    pos++;
    while (true) {
      if (pos >= text.length()) {
        throw new SyntaxError("字符串没有闭合, 位置 " + pos, true);
      }
      char c = text.charAt(pos++);
      if (c == '"') {
        return sb.toString();
      }
      if (c != '\\') {
        sb.append(c);
        continue;
      }
      if (pos >= text.length()) {
        throw new SyntaxError("转义符后面没有内容, 位置 " + pos, true);
      }
      char e = text.charAt(pos++);
      switch (e) {
        case '"':
          sb.append('"');
          break;
        case '\\':
          sb.append('\\');
          break;
        case '/':
          sb.append('/');
          break;
        case 'b':
          sb.append('\b');
          break;
        case 'f':
          sb.append('\f');
          break;
        case 'n':
          sb.append('\n');
          break;
        case 'r':
          sb.append('\r');
          break;
        case 't':
          sb.append('\t');
          break;
        case 'u':
          if (pos + 4 > text.length()) {
            throw new SyntaxError("\\u 转义不完整, 位置 " + pos, true);
          }
          sb.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
          pos += 4;
          break;
        default:
          throw new SyntaxError("不认识的转义 \\" + e, false);
      }
    }
  }

  private Object number() {
    int start = pos;
    while (pos < text.length() && "+-0123456789.eE".indexOf(text.charAt(pos)) >= 0) {
      pos++;
    }
    if (start == pos) {
      throw new SyntaxError("位置 " + pos + " 处不是合法的值", pos >= text.length());
    }
    String raw = text.substring(start, pos);
    try {
      // 整数按整数读: 否则 65 会变成 65.0, 再写回文件时平白多出小数点。
      if (raw.indexOf('.') < 0 && raw.indexOf('e') < 0 && raw.indexOf('E') < 0) {
        return Long.valueOf(Long.parseLong(raw));
      }
      return Double.valueOf(raw);
    } catch (NumberFormatException e) {
      throw new SyntaxError("数字格式错误: " + text.substring(start, pos), false);
    }
  }

  private void literal(String word) {
    if (!text.startsWith(word, pos)) {
      throw new SyntaxError("位置 " + pos + " 处应为 " + word, false);
    }
    pos += word.length();
  }

  private void skip() {
    while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
      pos++;
    }
  }

  private char peek() {
    if (pos >= text.length()) {
      throw new SyntaxError("内容提前结束, 位置 " + pos, true);
    }
    return text.charAt(pos);
  }

  private char peekOrEnd() {
    return pos >= text.length() ? 0 : text.charAt(pos);
  }
}
