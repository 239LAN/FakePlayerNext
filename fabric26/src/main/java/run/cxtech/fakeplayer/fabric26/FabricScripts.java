/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Properties;
import java.util.logging.Logger;
import run.cxtech.fakeplayer.config.ScriptRemoteConfig;

/**
 * Fabric 侧的远程脚本配置。
 *
 * <p>和遥测一样用 properties 而不是 YAML: Fabric 版没有配置体系, 公共层也不认 YAML。
 * 键名与 Bukkit 那边 config.yml 的 scripts 段一一对应, 两边看到的是同一套说法。
 *
 * <p>文件不存在时按默认值走(URL 关、脚本 ID 开), 并把这份文件写出来 —— 默认开启的功能必须让服主看得见、改得动。
 */
final class FabricScripts {

  private FabricScripts() {}

  static ScriptRemoteConfig load(File dataFolder, Logger log) {
    try {
      File file = new File(dataFolder, "scripts.properties");
      Properties props = new Properties();
      if (file.isFile()) {
        InputStream in = new FileInputStream(file);
        try {
          props.load(in);
        } finally {
          in.close();
        }
      } else {
        writeTemplate(file);
      }
      return ScriptRemoteConfig.from(
          new ScriptRemoteConfig.Reader() {
            @Override
            public String string(String key, String def) {
              return props.getProperty(strip(key), def);
            }

            @Override
            public int integer(String key, int def) {
              try {
                return Integer.parseInt(props.getProperty(strip(key), String.valueOf(def)).trim());
              } catch (RuntimeException e) {
                return def;
              }
            }

            @Override
            public boolean bool(String key, boolean def) {
              String raw = props.getProperty(strip(key));
              if (raw == null) {
                return def;
              }
              return "true".equalsIgnoreCase(raw.trim()) || "on".equalsIgnoreCase(raw.trim());
            }
          });
    } catch (Throwable t) {
      log.fine("读取远程脚本配置失败, 用默认值: " + t);
      return ScriptRemoteConfig.defaults();
    }
  }

  /** 公共层用 scripts.remote.xxx 这套键; properties 里省掉 scripts.remote. 前缀, 敲起来短一点。 */
  private static String strip(String key) {
    String prefix = "scripts.remote.";
    return key.startsWith(prefix) ? key.substring(prefix.length()) : key;
  }

  private static void writeTemplate(File file) {
    try {
      File dir = file.getParentFile();
      if (dir != null && !dir.exists() && !dir.mkdirs()) {
        return;
      }
      StringBuilder sb = new StringBuilder();
      sb.append("# FakePlayerNext (Fabric) 脚本配置\n");
      sb.append("# 从任意 URL 取脚本默认关闭: 打开后等于允许别人让服务器去访问任意地址。\n");
      sb.append("url-enabled=false\n");
      sb.append("# 按脚本 ID 从官方编辑器取脚本, 默认开启; 地址只能拼在这个前缀后面。\n");
      sb.append("id-enabled=true\n");
      sb.append("id-base=").append(ScriptRemoteConfig.DEFAULT_ID_BASE).append('\n');
      sb.append("# 取脚本的超时(毫秒)与单份体积上限(字节)\n");
      sb.append("timeout-ms=5000\n");
      sb.append("max-bytes=262144\n");
      sb.append("# 是否允许访问本机与内网地址; 打开前想清楚, 这等于把服务器当代理\n");
      sb.append("allow-private=false\n");
      FileOutputStream out = new FileOutputStream(file);
      try {
        out.write(sb.toString().getBytes("UTF-8"));
      } finally {
        out.close();
      }
    } catch (Throwable ignored) {
      // 写不出来就只用内存里的默认值
    }
  }
}
