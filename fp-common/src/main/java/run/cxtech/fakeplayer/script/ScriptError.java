/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

/**
 * 脚本解析或校验失败。
 *
 * <p>带两样东西: 一个消息键(决定提示语气, 例如「不完整」与「格式错误」要说不同的话), 以及定位细节(第几步、哪个字段)。
 * 截断单独标记, 因为那是聊天框把命令砍了, 提示里要建议改用编辑器写文件, 而不是让服主去查语法。
 */
public final class ScriptError extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final String key;
  private final String detail;
  private final boolean truncated;

  public ScriptError(String key, String detail, boolean truncated) {
    super(key + ": " + detail);
    this.key = key;
    this.detail = detail == null ? "" : detail;
    this.truncated = truncated;
  }

  public ScriptError(String key, String detail) {
    this(key, detail, false);
  }

  /** 消息表里的键。 */
  public String key() {
    return key;
  }

  /** 定位细节, 直接拼在提示后面。 */
  public String detail() {
    return detail;
  }

  public boolean truncated() {
    return truncated;
  }
}
