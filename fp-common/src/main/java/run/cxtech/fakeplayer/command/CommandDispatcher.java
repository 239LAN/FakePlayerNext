/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.config.PermissionPolicy;
import run.cxtech.fakeplayer.i18n.Messages;
import run.cxtech.fakeplayer.telemetry.Telemetry;

/**
 * 自研命令分发器。
 *
 * <p>不再依赖 CommandAPI: 四个平台各自把原生命令入口接进来(Bukkit 的 plugin.yml、Fabric 的 Brigadier), 分发与参数校验只有这一份。
 *
 * <p>子命令别名也在这里解决: 别名只影响「怎么敲」, 权限、帮助、补全都仍以主名为准,
 * 这样 create / add 不会各自长出一套权限节点。
 */
public final class CommandDispatcher {

  private final Map<String, CommandSpec> specs = new ConcurrentHashMap<>();

  /** 别名 -> 主名。 */
  private final Map<String, String> aliases = new ConcurrentHashMap<>();

  /** 消息表: 分发器自己也要回话(无权限), 不能把中文写死在这里。 */
  private volatile Messages messages = new Messages();

  /** 准入档位。配置里写了 all 就不再问平台, 写了 deny 则一律拒绝。 */
  private volatile PermissionPolicy policy = new PermissionPolicy();

  public void messages(Messages value) {
    if (value != null) {
      this.messages = value;
    }
  }

  public void policy(PermissionPolicy value) {
    if (value != null) {
      this.policy = value;
    }
  }

  public PermissionPolicy policy() {
    return policy;
  }

  public void register(CommandSpec spec) {
    specs.put(spec.name().toLowerCase(Locale.ROOT), spec);
  }

  /** 给已有子命令挂一个别名。 */
  public void alias(String alias, String target) {
    if (alias == null || target == null || alias.isEmpty()) {
      return;
    }
    aliases.put(alias.toLowerCase(Locale.ROOT), target.toLowerCase(Locale.ROOT));
  }

  public CommandSpec get(String name) {
    if (name == null) {
      return null;
    }
    String key = name.toLowerCase(Locale.ROOT);
    String target = aliases.get(key);
    return specs.get(target != null ? target : key);
  }

  public boolean known(String name) {
    return get(name) != null;
  }

  /** 主名列表, 帮助里用。 */
  public List<String> names() {
    return specs.values().stream()
        .map(CommandSpec::name)
        .sorted()
        .collect(java.util.stream.Collectors.toList());
  }

  /** 主名 + 别名, 用于补全: 敲 create 也能被补全出来。 */
  public List<String> completions() {
    List<String> out = new ArrayList<>(names());
    out.addAll(aliases.keySet());
    out.sort(String::compareTo);
    return out;
  }

  /**
   * 执行一条子命令。
   *
   * @return false 表示命令不存在(调用方据此输出帮助)
   */
  public boolean dispatch(Actor actor, String name, String[] args, Runnable usageSink) {
    CommandSpec spec = get(name);
    if (spec == null) {
      return false;
    }
    // 两级命令(script add)按「命令 子命令」查档位; 没登记的组合退回命令本身。
    String key = spec.name();
    if (args.length > 0 && policy.contains(key + " " + args[0])) {
      key = key + " " + args[0];
    }
    boolean platform = spec.permission().isEmpty() || actor.hasPermission(spec.permission());
    if (!policy.allowed(key, platform)) {
      actor.send(messages.raw("prefix") + messages.raw("denied"));
      return true;
    }
    if (args.length < spec.minArgs() || args.length > spec.maxArgs()) {
      usageSink.run();
      return true;
    }
    try {
      spec.handler().run(actor, args);
    } catch (RuntimeException e) {
      // 命令抛异常时服务端只会把栈打到控制台, 服主不知道要不要报; 这里顺手记一条遥测。
      // 异常照旧往上抛: 吞掉会掩掉真实故障, 也会让服务端的行为和我们文档写的不一致。
      Telemetry.get().capture("command-" + spec.name(), spec.name(), e);
      throw e;
    }
    return true;
  }
}
