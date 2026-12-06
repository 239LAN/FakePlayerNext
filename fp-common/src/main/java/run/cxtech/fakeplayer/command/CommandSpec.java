/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.command;

import run.cxtech.fakeplayer.api.Actor;

/** 一条子命令的声明。命令名、权限、参数范围、用法、执行体。 */
public final class CommandSpec {

  /** 执行体。 */
  public interface Handler {
    void run(Actor actor, String[] args);
  }

  private final String name;
  private final String permission;
  private final int minArgs;
  private final int maxArgs;
  private final String usage;
  private final Handler handler;

  public CommandSpec(
      String name, String permission, int minArgs, int maxArgs, String usage, Handler handler) {
    this.name = name;
    this.permission = permission;
    this.minArgs = minArgs;
    this.maxArgs = maxArgs;
    this.usage = usage;
    this.handler = handler;
  }

  public String name() {
    return name;
  }

  public String permission() {
    return permission;
  }

  public int minArgs() {
    return minArgs;
  }

  public int maxArgs() {
    return maxArgs;
  }

  public String usage() {
    return usage;
  }

  public Handler handler() {
    return handler;
  }
}
