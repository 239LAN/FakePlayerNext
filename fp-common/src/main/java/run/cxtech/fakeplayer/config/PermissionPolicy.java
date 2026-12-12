/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 每条命令的准入档位。
 *
 * <p>三档: all 表示所有人都能用; admin 表示按平台权限判定(Bukkit 看权限节点, Fabric 看 OP 等级); deny 表示彻底关掉,
 * 管理员也不能用。判定顺序固定为先 deny、再 all、最后才落到平台判定, 这样服主把某条命令写成 deny 就一定能关掉,
 * 不会被权限插件的通配节点或 OP 身份绕过去。
 *
 * <p>默认值按「普通玩家能做的事」划: 建假人、下线自己的假人、看列表与状态、看 TPS 与版本为 all; 其余含攻击、挖掘、
 * 背包、清空、代执行命令与全部脚本写操作都是 admin。
 */
public final class PermissionPolicy {

  /** 三档准入。 */
  public enum Level {
    ALL,
    ADMIN,
    DENY;

    public static Level parse(String raw, Level fallback) {
      if (raw == null) {
        return fallback;
      }
      switch (raw.trim().toLowerCase(Locale.ROOT)) {
        case "all":
        case "true":
        case "on":
          return ALL;
        case "admin":
        case "op":
          return ADMIN;
        case "deny":
        case "none":
        case "off":
          return DENY;
        default:
          return fallback;
      }
    }

    public String config() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  /** 默认全开(普通人可用)的命令。 */
  private static final String[] OPEN = {
    "spawn", "kick", "list", "status", "distance", "tps", "version"
  };

  /** 只读的脚本命令默认也全开: 看自己脚本怎么写, 不需要管理权限。 */
  private static final String[] OPEN_SCRIPT = {"get", "show", "list", "validate"};

  /** 其余一律 admin。这里只是给「查询默认档位」用的完整清单。 */
  private static final String[] ADMIN = {
    "kickall", "rename", "attack", "mine", "use", "look", "stop", "tp", "tphere", "respawn",
    "sneak", "sprint", "jump", "say", "cmd", "reload", "invsee", "enderchest", "drop",
    "dropstack", "dropinv", "swap", "hold", "turn", "sleep", "wakeup", "select", "tick",
    "autosleep", "lang", "move", "goto", "gotostop", "ride", "skin", "setping", "set", "menu",
    "telemetry", "config", "place", "run", "runurl", "runid", "script", "script new",
    "script create", "script add", "script insert", "script remove", "script set", "script delete",
    "script begin", "script end", "script reload", "script stop", "script saveurl", "script saveid"
  };

  /** 默认档位表。 */
  private static final Map<String, Level> DEFAULTS = buildDefaults();

  private final Map<String, Level> levels;

  public PermissionPolicy() {
    this(Collections.emptyMap());
  }

  /**
   * 用配置里的覆盖值建一份策略。键不区分大小写, 子命令用空格分隔(如 script add); 值不认识时保留默认档位,
   * 不把写错的配置当成 all 放行。
   */
  public PermissionPolicy(Map<String, String> overrides) {
    Map<String, Level> out = new LinkedHashMap<>(DEFAULTS);
    if (overrides != null) {
      for (Map.Entry<String, String> e : overrides.entrySet()) {
        String key = normalize(e.getKey());
        if (key.isEmpty()) {
          continue;
        }
        Level fallback = out.getOrDefault(key, Level.ADMIN);
        out.put(key, Level.parse(e.getValue(), fallback));
      }
    }
    this.levels = Collections.unmodifiableMap(out);
  }

  private static Map<String, Level> buildDefaults() {
    Map<String, Level> out = new LinkedHashMap<>();
    for (String name : OPEN) {
      out.put(name, Level.ALL);
    }
    for (String name : OPEN_SCRIPT) {
      out.put(name, Level.ALL);
    }
    for (String name : ADMIN) {
      out.put(name, Level.ADMIN);
    }
    // 踢别人的假人: 默认只给管理员, 自己的假人不受这条限制。
    out.put("kick-others", Level.ADMIN);
    return out;
  }

  private static String normalize(String key) {
    if (key == null) {
      return "";
    }
    return key.trim().toLowerCase(Locale.ROOT).replace('_', ' ').replace('.', ' ');
  }

  /** 配置与默认表里是否存在这个键(用于识别「script add」这类两级命令)。 */
  public boolean contains(String command) {
    return levels.containsKey(normalize(command));
  }

  public Level level(String command) {
    Level l = levels.get(normalize(command));
    return l == null ? Level.ADMIN : l;
  }

  /**
   * 判定是否放行。
   *
   * @param platformAllowed 平台自身的判定结果: Bukkit 是有没有权限节点, Fabric 是 OP 等级够不够
   */
  public boolean allowed(String command, boolean platformAllowed) {
    switch (level(command)) {
      case ALL:
        return true;
      case DENY:
        return false;
      default:
        return platformAllowed;
    }
  }

  /** 配置里被显式改成 deny 的命令, 帮助里可以据此标注「已关闭」。 */
  public boolean denied(String command) {
    return level(command) == Level.DENY;
  }

  public Map<String, Level> snapshot() {
    return levels;
  }
}
