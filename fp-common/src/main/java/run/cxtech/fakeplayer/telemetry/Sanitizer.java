/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.telemetry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 出站前的脱敏。白名单在 {@link Report} 里, 这里是第二道: 所有字符串都过一遍黑名单替换。
 *
 * <p>顺序有讲究, 不能随便调: 先掐 URL (里面含 IP 和主机名), 再掐 IP, 再掐路径 (路径里可能含用户名和
 * 主机名), 最后才是 UUID / 邮箱 / 长数字 / 玩家名。调换顺序会漏, 比如先掐 IP 再掐路径,
 * {@code /home/admin/1.2.3.4/} 里的 IP 已经变了形状就又漏回去了。
 *
 * <p>替换一律用占位符而不是删除: 报告的可读性得留一点, "{@code <path>/config.yml}" 比空字符串有用。
 */
public final class Sanitizer {

  private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?|ftp|ws|wss)://[^\\s\"'<>]+");

  /** 带账号密码的 URL 单独先掐, 否则主机名被替换后账号密码还留在原地。 */
  private static final Pattern URL_CREDS =
      Pattern.compile("(?i)\\b(?:https?|ftp)://[^\\s/@\"']+:[^\\s/@\"']+@");

  private static final Pattern IPV4 =
      Pattern.compile("\\b(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d{1,5})?\\b");

  /** 只掐「像 IPv6」的串: 至少两组十六进制, 避免把版本号或坐标误伤。 */
  private static final Pattern IPV6 =
      Pattern.compile("(?i)\\b(?:[0-9a-f]{1,4}:){2,7}[0-9a-f]{1,4}\\b");

  private static final Pattern UUID =
      Pattern.compile("(?i)\\b[0-9a-f]{8}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{12}\\b");

  /** 世界名坐标写法 {@code world, 12.5, 64.0, -30.2} 里的坐标单独掐。 */
  private static final Pattern COORDS =
      Pattern.compile("\\b(-?\\d{1,3}\\.\\d{1,6})[,\\s]+(-?\\d{1,3}\\.\\d{1,6})[,\\s]+(-?\\d{1,3}\\.\\d{1,6})\\b");

  private static final Pattern EMAIL =
      Pattern.compile("(?i)\\b[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+\\b");

  /** Unix 路径: 前面必须不是冒号(否则会把 URL 里刚替换掉的部分再咬一口)。 */
  private static final Pattern UNIX_PATH =
      Pattern.compile("(?:[A-Za-z]:)?(?:/[\\w.@+-]+){2,}/?");

  private static final Pattern WIN_PATH =
      Pattern.compile("(?i)\\b[A-Z]:\\\\(?:[^\\\\\\s\"']+\\\\)*[^\\\\\\s\"']*");

  /** 长数字串: 端口、QQ 号、订单号之类, 12 位以上基本不可能是业务里有意义的常量。 */
  private static final Pattern LONG_DIGITS = Pattern.compile("\\b\\d{12,}\\b");

  /** 十六进制指纹 / 哈希, 24 位以上。 */
  private static final Pattern LONG_HEX = Pattern.compile("(?i)\\b[0-9a-f]{24,}\\b");

  /** 单个字符串的硬上限, 防止一条超长的消息把报告撑爆。 */
  private static final int MAX_LEN = 4000;

  private final Set<String> names = new LinkedHashSet<>();
  private final java.util.Map<String, String> alias = new java.util.HashMap<>();

  /** 登记一个要在出站文本里被打码的名字(假人名、玩家名)。 */
  public synchronized void remember(String name) {
    if (name == null || name.length() < 3 || names.size() > 512) {
      return;
    }
    if (names.add(name)) {
      alias.put(name.toLowerCase(Locale.ROOT), "P" + names.size());
    }
  }

  public synchronized void rememberAll(Collection<String> more) {
    if (more == null) {
      return;
    }
    for (String n : more) {
      remember(n);
    }
  }

  public String apply(String raw) {
    if (raw == null || raw.isEmpty()) {
      return raw;
    }
    String s = raw;
    s = URL_CREDS.matcher(s).replaceAll("<url>@");
    s = URL.matcher(s).replaceAll("<url>");
    s = IPV4.matcher(s).replaceAll("<ip>");
    s = IPV6.matcher(s).replaceAll("<ip6>");
    s = EMAIL.matcher(s).replaceAll("<mail>");
    s = UUID.matcher(s).replaceAll("<uuid>");
    s = WIN_PATH.matcher(s).replaceAll("<path>");
    s = unixPath(s);
    s = COORDS.matcher(s).replaceAll("<xyz>");
    s = LONG_HEX.matcher(s).replaceAll("<hex>");
    s = LONG_DIGITS.matcher(s).replaceAll("<num>");
    s = names(s);
    if (s.length() > MAX_LEN) {
      s = s.substring(0, MAX_LEN) + "…";
    }
    return s;
  }

  /** 路径只留最后一段文件名: 目录结构能看出服主的用户名和业务布局, 文件名本身对定位问题有用。 */
  private static String unixPath(String s) {
    Matcher m = UNIX_PATH.matcher(s);
    StringBuffer out = new StringBuffer(s.length());
    while (m.find()) {
      String hit = m.group();
      int cut = hit.lastIndexOf('/');
      String tail = cut >= 0 ? hit.substring(cut + 1) : "";
      m.appendReplacement(out, Matcher.quoteReplacement("<path>/" + tail));
    }
    m.appendTail(out);
    return out.toString();
  }

  /** 玩家名按词边界替换, 大小写不敏感; 换成 P1/P2 而不删, 是为了让"谁触发的"还能对上。 */
  private String names(String s) {
    List<java.util.Map.Entry<String, String>> snapshot;
    synchronized (this) {
      if (alias.isEmpty()) {
        return s;
      }
      snapshot = new ArrayList<>(alias.entrySet());
    }
    for (java.util.Map.Entry<String, String> e : snapshot) {
      s = Pattern.compile("(?i)(?<![\\w])" + Pattern.quote(e.getKey()) + "(?![\\w])")
          .matcher(s)
          .replaceAll(e.getValue());
    }
    return s;
  }

  /** 自检: 清洗后的文本不允许再出现这些形状, 出现就说明上面的规则漏了, 宁可整条丢掉。 */
  public boolean clean(String s) {
    if (s == null) {
      return true;
    }
    return !IPV4.matcher(s).find()
        && !URL.matcher(s).find()
        && !EMAIL.matcher(s).find()
        && !UUID.matcher(s).find()
        && !WIN_PATH.matcher(s).find()
        && !Pattern.compile("(?:/[\\w.@+-]+){3,}").matcher(s).find();
  }
}
