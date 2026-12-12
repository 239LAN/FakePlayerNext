/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 脚本目录的读写。
 *
 * <p>写入一律先写临时文件再原子替换: 半截文件既跑不了, 也会让服主以为脚本坏了。覆盖已有脚本时保留一份 .bak,
 * 手滑 create 覆盖掉写了半天的脚本还能捞回来。
 */
public final class ScriptStore {

  /** 一个脚本的概要, 列表用。 */
  public static final class Entry {
    private final String name;
    private final int steps;
    private final long modified;
    private final String error;

    Entry(String name, int steps, long modified, String error) {
      this.name = name;
      this.steps = steps;
      this.modified = modified;
      this.error = error;
    }

    public String name() {
      return name;
    }

    public int steps() {
      return steps;
    }

    public long modified() {
      return modified;
    }

    /** 解析失败时的原因, 正常为 null。 */
    public String error() {
      return error;
    }
  }

  private final File dir;
  private final Logger log;

  public ScriptStore(File dir, Logger log) {
    this.dir = dir;
    this.log = log;
    if (!dir.exists() && !dir.mkdirs()) {
      log.warning("无法创建脚本目录: " + dir.getAbsolutePath());
    }
  }

  public File dir() {
    return dir;
  }

  /** 脚本名只允许字母、数字、下划线与短横, 且不超过 48 字符。 */
  public static boolean validName(String name) {
    if (name == null || name.isEmpty() || name.length() > 48) {
      return false;
    }
    for (int i = 0; i < name.length(); i++) {
      char c = name.charAt(i);
      boolean ok =
          (c >= 'a' && c <= 'z')
              || (c >= 'A' && c <= 'Z')
              || (c >= '0' && c <= '9')
              || c == '_'
              || c == '-';
      if (!ok) {
        return false;
      }
    }
    return true;
  }

  private File file(String name) {
    return new File(dir, name + ".json");
  }

  public boolean exists(String name) {
    return validName(name) && file(name).isFile();
  }

  /** 读原文; 不存在返回 null。 */
  public String text(String name) {
    if (!exists(name)) {
      return null;
    }
    try {
      return new String(Files.readAllBytes(file(name).toPath()), StandardCharsets.UTF_8);
    } catch (IOException e) {
      log.log(Level.WARNING, "读取脚本失败: " + name, e);
      return null;
    }
  }

  /** 解析并校验; 不存在或校验失败返回 null。 */
  public Script load(String name) {
    String raw = text(name);
    if (raw == null) {
      return null;
    }
    try {
      return new ScriptParser(this).parse(name, raw);
    } catch (ScriptError e) {
      log.fine("脚本 " + name + " 校验未通过: " + e.detail());
      return null;
    }
  }

  /** 解析并校验, 失败时把错误抛给调用方(用于命令回话)。 */
  public Script require(String name) {
    String raw = text(name);
    if (raw == null) {
      throw new ScriptError("script.error.missing", name);
    }
    return new ScriptParser(this).parse(name, raw);
  }

  /**
   * 原子写入。先校验再落盘, 校验不通过时磁盘上的原文件保持原样。
   *
   * @param overwrite 已存在时是否覆盖
   */
  public Script save(String name, String text, boolean overwrite) {
    if (!validName(name)) {
      throw new ScriptError("script.error.bad-name", name);
    }
    if (!overwrite && exists(name)) {
      throw new ScriptError("script.error.exists", name);
    }
    Script parsed = new ScriptParser(this).parse(name, text);
    Path target = file(name).toPath();
    Path temp = new File(dir, name + ".json.tmp").toPath();
    try {
      Files.write(temp, text.getBytes(StandardCharsets.UTF_8));
      if (target.toFile().isFile()) {
        Path backup = new File(dir, name + ".json.bak").toPath();
        Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
      }
      try {
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException atomicFailed) {
        // 有些文件系统(网络盘、部分 overlayfs)不支持原子移动, 退回普通替换。
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
      }
      return parsed;
    } catch (IOException e) {
      log.log(Level.WARNING, "写入脚本失败: " + name, e);
      throw new ScriptError("script.error.io", e.getMessage());
    } finally {
      try {
        Files.deleteIfExists(temp);
      } catch (IOException ignored) {
        // 临时文件删不掉不影响结果
      }
    }
  }

  public boolean delete(String name) {
    return validName(name) && file(name).delete();
  }

  /** 全部脚本, 按名字排序。解析失败的也列出来, 并把原因带上。 */
  public List<Entry> list() {
    List<Entry> out = new ArrayList<>();
    File[] files = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".json"));
    if (files == null) {
      return out;
    }
    for (File f : files) {
      String name = f.getName().substring(0, f.getName().length() - 5);
      String error = null;
      int steps = 0;
      try {
        Script script = new ScriptParser(this).parse(name, text(name));
        steps = script.size();
      } catch (ScriptError e) {
        error = e.detail();
      }
      out.add(new Entry(name, steps, f.lastModified(), error));
    }
    out.sort(Comparator.comparing(Entry::name));
    return out;
  }
}
