/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bot;

import java.util.Locale;
import java.util.regex.Pattern;

/** 名字合法性: 与 Minecraft 用户名一致, 3-16 位字母数字下划线。 */
public final class NameRules {

  private static final Pattern VALID = Pattern.compile("^[A-Za-z0-9_]{3,16}$");

  private NameRules() {}

  public static boolean valid(String name) {
    return name != null && VALID.matcher(name).matches();
  }

  /** 比较名字一律忽略大小写。 */
  public static String key(String name) {
    return name.toLowerCase(Locale.ROOT);
  }
}
