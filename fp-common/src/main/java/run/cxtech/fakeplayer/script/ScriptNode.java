/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 解析完成的一步动作。参数保持原始 JSON 形态, 取值在解析阶段就已校验过范围与类型。 */
public final class ScriptNode {

  private final String op;
  private final Map<String, Object> args;
  private final int wait;
  private final int repeat;
  private final String onError;
  private final String note;

  /** 循环容器的子步骤; 非容器为空表。 */
  private final List<ScriptNode> body;

  /** 循环容器的重复轮数; 非容器为 1。 */
  private final int count;

  public ScriptNode(
      String op,
      Map<String, Object> args,
      int wait,
      int repeat,
      String onError,
      String note,
      List<ScriptNode> body,
      int count) {
    this.op = op;
    this.args = Collections.unmodifiableMap(new LinkedHashMap<>(args));
    this.wait = wait;
    this.repeat = repeat;
    this.onError = onError;
    this.note = note;
    this.body = body == null ? Collections.emptyList() : Collections.unmodifiableList(body);
    this.count = count;
  }

  public String op() {
    return op;
  }

  public boolean container() {
    return !body.isEmpty();
  }

  public List<ScriptNode> body() {
    return body;
  }

  public int count() {
    return count;
  }

  public int waitTicks() {
    return wait;
  }

  public int repeat() {
    return repeat;
  }

  public String onError() {
    return onError;
  }

  public String note() {
    return note;
  }

  public Map<String, Object> args() {
    return args;
  }

  public String string(String key) {
    Object v = args.get(key);
    return v == null ? null : String.valueOf(v);
  }

  public Integer integer(String key) {
    Object v = args.get(key);
    if (v instanceof Number) {
      return ((Number) v).intValue();
    }
    return null;
  }

  public Double number(String key) {
    Object v = args.get(key);
    if (v instanceof Number) {
      return ((Number) v).doubleValue();
    }
    return null;
  }

  public Boolean bool(String key) {
    Object v = args.get(key);
    return v instanceof Boolean ? (Boolean) v : null;
  }

  /** 展开后的动作次数, 容器的子步骤按轮数相乘。 */
  public int expanded() {
    if (!container()) {
      return Math.max(1, repeat);
    }
    int inner = 0;
    for (ScriptNode child : body) {
      inner += child.expanded();
    }
    return inner * Math.max(1, count) * Math.max(1, repeat);
  }
}
