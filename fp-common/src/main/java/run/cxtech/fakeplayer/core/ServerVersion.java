/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.core;

/** 服务端版本号归一与比较。 */
public final class ServerVersion {

  private ServerVersion() {}

  /**
   * 把服务端自己报的版本串归一成 {@code 1.21.1} / {@code 26.3} 这种形态。
   *
   * <p>输入样例: {@code 1.21.1-R0.1-SNAPSHOT}、{@code 26.3-R0.1-SNAPSHOT}、{@code 1.20.1}。
   */
  public static String normalize(String raw) {
    if (raw == null) {
      return "";
    }
    String s = raw.trim();
    int i = 0;
    while (i < s.length()) {
      char c = s.charAt(i);
      if ((c >= '0' && c <= '9') || c == '.') {
        i++;
      } else {
        break;
      }
    }
    while (i > 0 && s.charAt(i - 1) == '.') {
      i--;
    }
    return s.substring(0, i);
  }

  /**
   * 版本号比较。段数不同按缺位补零处理: 26.3 与 26.3.0 相等。
   *
   * @return 负数表示 a 低于 b
   */
  public static int compare(String a, String b) {
    String[] x = a.split("\\.");
    String[] y = b.split("\\.");
    int n = Math.max(x.length, y.length);
    for (int i = 0; i < n; i++) {
      int left = i < x.length ? parseInt(x[i]) : 0;
      int right = i < y.length ? parseInt(y[i]) : 0;
      if (left != right) {
        return left < right ? -1 : 1;
      }
    }
    return 0;
  }

  private static int parseInt(String s) {
    try {
      return Integer.parseInt(s);
    } catch (NumberFormatException e) {
      return 0;
    }
  }
}
