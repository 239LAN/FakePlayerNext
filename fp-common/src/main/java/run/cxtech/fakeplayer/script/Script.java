/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.util.Collections;
import java.util.List;

/** 一份解析好的脚本。 */
public final class Script {

  private final String name;
  private final String description;
  private final String permission;
  private final List<ScriptNode> steps;
  private final int expanded;

  public Script(
      String name, String description, String permission, List<ScriptNode> steps, int expanded) {
    this.name = name;
    this.description = description == null ? "" : description;
    this.permission = permission == null ? "" : permission;
    this.steps = Collections.unmodifiableList(steps);
    this.expanded = expanded;
  }

  public String name() {
    return name;
  }

  public String description() {
    return description;
  }

  /** 脚本自带的额外权限门禁, 空表示没有。 */
  public String permission() {
    return permission;
  }

  public List<ScriptNode> steps() {
    return steps;
  }

  /** 展开后的总动作次数(含循环与重复)。 */
  public int expanded() {
    return expanded;
  }

  public int size() {
    return steps.size();
  }
}
