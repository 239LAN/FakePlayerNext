/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.store;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 默认的文件后端: 一个假人一行, 一个玩家配置一行。
 *
 * <p>格式是 <code>键[TAB]k1=v1&amp;k2=v2</code>, 键与值都做 URL 编码, 于是名字里的中文、
 * 纹理值里的 Base64 加号斜杠都不会把分隔符吃掉。选这个格式而不是 YAML / JSON, 是因为公共层
 * 不带任何序列化依赖, 而要存的东西本来就只有「一堆短字符串」这一种形状。
 *
 * <p>写盘走「先写临时文件再原子替换」, 半途被杀不会留下半份文件 —— 假人被写坏比丢一条记录更糟。
 */
public final class FileBotStore implements BotStore {

  private static final String CHARSET = "UTF-8";

  private final File botsFile;
  private final File prefsFile;
  private final Logger log;

  private final Map<String, Map<String, String>> bots = new LinkedHashMap<>();
  private final Map<String, Map<String, String>> prefs = new LinkedHashMap<>();
  private boolean dirty;

  public FileBotStore(File dir, Logger log) {
    this.botsFile = new File(dir, "bots.dat");
    this.prefsFile = new File(dir, "prefs.dat");
    this.log = log;
    read(botsFile, bots);
    read(prefsFile, prefs);
  }

  @Override
  public Map<String, Map<String, String>> loadBots() {
    return copy(bots);
  }

  @Override
  public void saveBot(String key, Map<String, String> fields) {
    if (key == null) {
      return;
    }
    bots.put(key, new LinkedHashMap<>(fields));
    dirty = true;
  }

  @Override
  public void removeBot(String key) {
    if (key != null && bots.remove(key) != null) {
      dirty = true;
    }
  }

  @Override
  public Map<String, Map<String, String>> loadPrefs() {
    return copy(prefs);
  }

  @Override
  public void savePrefs(String key, Map<String, String> fields) {
    if (key == null) {
      return;
    }
    prefs.put(key, new LinkedHashMap<>(fields));
    dirty = true;
  }

  @Override
  public synchronized void flush() {
    if (!dirty) {
      return;
    }
    boolean ok = write(botsFile, bots);
    ok &= write(prefsFile, prefs);
    if (ok) {
      dirty = false;
    }
  }

  private static Map<String, Map<String, String>> copy(Map<String, Map<String, String>> src) {
    Map<String, Map<String, String>> out = new LinkedHashMap<>();
    for (Map.Entry<String, Map<String, String>> e : src.entrySet()) {
      out.put(e.getKey(), new LinkedHashMap<>(e.getValue()));
    }
    return out;
  }

  private void read(File file, Map<String, Map<String, String>> into) {
    if (!file.isFile()) {
      return;
    }
    BufferedReader reader = null;
    try {
      reader =
          new BufferedReader(new InputStreamReader(new FileInputStream(file), CHARSET));
      String line;
      while ((line = reader.readLine()) != null) {
        if (line.isEmpty() || line.charAt(0) == '#') {
          continue;
        }
        int tab = line.indexOf('\t');
        if (tab <= 0 || tab + 1 >= line.length()) {
          continue;
        }
        String key = URLDecoder.decode(line.substring(0, tab), CHARSET);
        into.put(key, parseFields(line.substring(tab + 1)));
      }
    } catch (IOException e) {
      log.log(Level.WARNING, "读取 " + file.getName() + " 失败, 按空表处理: " + e.getMessage());
    } catch (RuntimeException e) {
      // 编码坏了、行格式被手改坏了: 不能连累启动, 但也别悄悄吞掉。
      log.log(Level.WARNING, "解析 " + file.getName() + " 出错, 已跳过坏行", e);
    } finally {
      if (reader != null) {
        try {
          reader.close();
        } catch (IOException ignored) {
          // 读完了关不掉也无所谓
        }
      }
    }
  }

  private static Map<String, String> parseFields(String body) {
    Map<String, String> out = new LinkedHashMap<>();
    int start = 0;
    while (start < body.length()) {
      int amp = body.indexOf('&', start);
      int end = amp < 0 ? body.length() : amp;
      String pair = body.substring(start, end);
      int eq = pair.indexOf('=');
      if (eq > 0) {
        try {
          out.put(
              URLDecoder.decode(pair.substring(0, eq), CHARSET),
              URLDecoder.decode(pair.substring(eq + 1), CHARSET));
        } catch (IOException e) {
          // 单个键坏掉就跳过这一个, 别丢整行
        }
      }
      start = end + 1;
    }
    return out;
  }

  private boolean write(File file, Map<String, Map<String, String>> data) {
    File parent = file.getParentFile();
    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
      log.warning("创建目录失败: " + parent.getAbsolutePath());
      return false;
    }
    File tmp = new File(file.getAbsolutePath() + ".tmp");
    Writer writer = null;
    try {
      writer = new OutputStreamWriter(new FileOutputStream(tmp), CHARSET);
      writer.write("# FakePlayerNext 数据文件, 由插件维护; 手改前先备份\n");
      for (Map.Entry<String, Map<String, String>> e : data.entrySet()) {
        writer.write(URLEncoder.encode(e.getKey(), CHARSET));
        writer.write('\t');
        writer.write(encodeFields(e.getValue()));
        writer.write('\n');
      }
      writer.flush();
      writer.close();
      writer = null;
      Files.move(
          tmp.toPath(),
          file.toPath(),
          StandardCopyOption.REPLACE_EXISTING,
          StandardCopyOption.ATOMIC_MOVE);
      return true;
    } catch (IOException e) {
      log.log(Level.WARNING, "写入 " + file.getName() + " 失败: " + e.getMessage());
      if (tmp.isFile() && !tmp.delete()) {
        log.fine("临时文件删不掉: " + tmp.getAbsolutePath());
      }
      return false;
    } finally {
      if (writer != null) {
        try {
          writer.close();
        } catch (IOException ignored) {
          // 已经在写失败的分支里了
        }
      }
    }
  }

  private static String encodeFields(Map<String, String> fields) {
    StringBuilder sb = new StringBuilder();
    for (Map.Entry<String, String> e : fields.entrySet()) {
      if (e.getKey() == null || e.getValue() == null) {
        continue;
      }
      if (sb.length() > 0) {
        sb.append('&');
      }
      sb.append(encode(e.getKey()));
      sb.append('=');
      sb.append(encode(e.getValue()));
    }
    return sb.toString();
  }

  /** UTF-8 永远在, 编译期却要求处理 UnsupportedEncodingException; 兜底退回原文, 不让一行坏值毁掉整份存档。 */
  private static String encode(String raw) {
    try {
      return URLEncoder.encode(raw, CHARSET);
    } catch (IOException e) {
      return raw;
    }
  }
}
