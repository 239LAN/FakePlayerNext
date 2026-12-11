/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.telemetry;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 一份待发报告。字段是白名单, 不是黑名单 —— 这里没写的东西永远不会出门, 这样以后加日志、
 * 加异常消息也不用重新审计一遍「会不会把服主的东西带出去」。
 */
public final class Report {

  /** 报告的类别。取值固定, 接收端按这个分桶。 */
  public static final String KIND_EXCEPTION = "exception";
  public static final String KIND_CRASH = "crash";
  public static final String KIND_CAPABILITY = "capability";
  public static final String KIND_SLOW_TICK = "slow_tick";
  public static final String KIND_MANUAL = "manual";

  private final Map<String, Object> payload = Json.object();
  private final Sanitizer sanitizer;
  private final String kind;

  Report(String kind, Sanitizer sanitizer) {
    this.kind = kind;
    this.sanitizer = sanitizer;
    payload.put("schema", 1);
    payload.put("kind", kind);
  }

  public Report code(String code) {
    if (code != null) {
      payload.put("code", code);
    }
    return this;
  }

  public Report command(String command) {
    if (command != null && !command.isEmpty()) {
      payload.put("command", sanitizer.apply(command));
    }
    return this;
  }

  public Report bots(int count) {
    payload.put("bots", count);
    return this;
  }

  public Report tickMillis(long millis) {
    payload.put("tick_ms", millis);
    return this;
  }

  public Report note(String key, String value) {
    if (key != null && value != null) {
      payload.put(key, sanitizer.apply(value));
    }
    return this;
  }

  /** 异常消息也要脱敏: 它是全链路上最可能带出文件路径和玩家名的一处。 */
  public Report error(Throwable t) {
    if (t == null) {
      return this;
    }
    Throwable root = t;
    int guard = 0;
    while (root.getCause() != null && root.getCause() != root && guard++ < 8) {
      root = root.getCause();
    }
    payload.put("error_class", t.getClass().getName());
    payload.put("root_class", root.getClass().getName());
    String msg = root.getMessage();
    if (msg == null) {
      msg = t.getMessage();
    }
    if (msg != null) {
      payload.put("message", sanitizer.apply(msg));
    }
    payload.put("frames", frames(t));
    payload.put("root_frames", frames(root));
    return this;
  }

  public Report logTail(List<String> lines) {
    if (lines == null || lines.isEmpty()) {
      return this;
    }
    List<String> out = new ArrayList<>(lines.size());
    for (String line : lines) {
      out.add(sanitizer.apply(line));
    }
    payload.put("log_tail", out);
    return this;
  }

  /** 栈只留我们自己的帧: 服务端的帧对定位没帮助, 还会带出别的插件和服务端内部的路径。 */
  private static List<String> frames(Throwable t) {
    List<String> out = new ArrayList<>();
    StackTraceElement[] all = t.getStackTrace();
    for (int i = 0; i < all.length && out.size() < 10; i++) {
      StackTraceElement e = all[i];
      String cls = e.getClassName();
      if (!cls.startsWith("run.cxtech.fakeplayer")) {
        continue;
      }
      out.add(cls + "." + e.getMethodName() + "(" + e.getFileName() + ":" + e.getLineNumber() + ")");
    }
    return out;
  }

  Map<String, Object> payload() {
    return payload;
  }

  /** 去重指纹: 同一个异常在同一版本上的同一处重复出现, 只算一条。 */
  String fingerprint(String version, String platform) {
    StringBuilder sb = new StringBuilder();
    sb.append(kind).append('|').append(version).append('|').append(platform).append('|');
    sb.append(str("code")).append('|').append(str("error_class")).append('|');
    Object frames = payload.get("frames");
    if (frames instanceof List) {
      List<?> list = (List<?>) frames;
      for (int i = 0; i < list.size() && i < 3; i++) {
        sb.append(list.get(i)).append(';');
      }
    }
    return digest(sb.toString());
  }

  private String str(String key) {
    Object v = payload.get(key);
    return v == null ? "" : v.toString();
  }

  static String digest(String text) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      byte[] hash = md.digest(text.getBytes(Charset.forName("UTF-8")));
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < 8; i++) {
        sb.append(String.format("%02x", hash[i]));
      }
      return sb.toString();
    } catch (Exception e) {
      return Integer.toHexString(text.hashCode());
    }
  }

  /** 我们自己生成、结构固定且必须原样保留的字段, 不进自检(会话 UUID 会被 UUID 规则咬住)。 */
  private static final java.util.Set<String> OPAQUE = new java.util.HashSet<>(
      java.util.Arrays.asList("session", "incarnation", "fingerprint", "plugin", "schema", "kind"));

  /** 自检: 任何一个白名单字段里还看得到 IP/路径/邮箱, 这条就不发。 */
  boolean clean() {
    for (Map.Entry<String, Object> e : payload.entrySet()) {
      if (OPAQUE.contains(e.getKey())) {
        continue;
      }
      Object v = e.getValue();
      if (v instanceof String && !sanitizer.clean((String) v)) {
        return false;
      }
      if (v instanceof List) {
        for (Object item : (List<?>) v) {
          if (item instanceof String && !sanitizer.clean((String) item)) {
            return false;
          }
        }
      }
    }
    return true;
  }
}
