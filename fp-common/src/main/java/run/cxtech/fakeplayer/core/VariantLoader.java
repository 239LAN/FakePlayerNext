/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import run.cxtech.fakeplayer.api.BotBridge;
import run.cxtech.fakeplayer.api.Host;
import run.cxtech.fakeplayer.api.NmsVariant;
import run.cxtech.fakeplayer.api.Scheduler;

/**
 * 版本变体选择。
 *
 * <p>发行包里带一份 {@code /fakeplayer/variants.txt}, 每行 {@code 标识=实现类全名}。启动时按声明顺序依次尝试,
 * 第一个 accepted 的变体胜出; 未被选中的变体类不会被链接, 因此多版本并存于同一 jar 是安全的。
 *
 * <p>这里只用一次 Class.forName 做装配, 之后整条链路都是静态类型调用 —— 不是旧版那种「每次调用都反射」。
 */
public final class VariantLoader {

  /** 变体清单资源路径。 */
  public static final String RESOURCE = "/fakeplayer/variants.txt";

  private VariantLoader() {}

  /** 选择一个变体 (不限平台)。 */
  public static NmsVariant select(String mcVersion, StringBuilder report) {
    return select(mcVersion, null, report);
  }

  /**
   * 按平台选择变体。
   *
   * <p>{@code platform} 为 null 时不过滤 (老的单平台发行包就是这种情形); 清单条目带 {@code 平台:标识}
   * 前缀时只在该平台上参与竞争。合并包必须靠这个前缀隔离 —— 否则 Spigot 1.21.1 会先命中纸端的
   * 1.21.1 变体 (它的字节码是 Mojang 映射), 装配看着成功, 一调用就 NoSuchMethodError。
   */
  public static NmsVariant select(String mcVersion, String platform, StringBuilder report) {
    List<String[]> entries = readEntries();
    List<String> tried = new ArrayList<>();
    List<String> failures = new ArrayList<>();

    for (String[] entry : entries) {
      String tag = entry[0];
      String id = entry[1];
      String className = entry[2];
      if (platform != null && !"any".equals(tag) && !platform.equals(tag)) {
        continue;
      }
      tried.add(id);
      NmsVariant variant;
      try {
        Class<?> type = load(className);
        Object instance = type.getDeclaredConstructor().newInstance();
        if (!(instance instanceof NmsVariant)) {
          failures.add(id + ": 类未实现 NmsVariant");
          continue;
        }
        variant = (NmsVariant) instance;
      } catch (Throwable t) {
        // 版本不匹配时这里也会炸 (符号对不上), 属于预期路径, 不让它中断启动
        failures.add(id + ": " + brief(t));
        continue;
      }
      if (variant.accepts(mcVersion)) {
        if (report != null) {
          report.append("命中变体 ").append(id).append(" (服务端 ").append(mcVersion).append(")");
        }
        return variant;
      }
    }

    StringBuilder sb = new StringBuilder();
    sb.append("没有适配服务端 ").append(mcVersion).append(" 的变体; 已尝试: ").append(tried);
    if (!failures.isEmpty()) {
      sb.append("; 加载失败: ").append(failures);
    }
    throw new IllegalStateException(sb.toString());
  }

  /** 选择变体并直接造桥接层 (不限平台)。 */
  public static BotBridge bridge(String mcVersion, Host host, Scheduler scheduler, StringBuilder report) {
    return bridge(mcVersion, null, host, scheduler, report);
  }

  /** 按平台选择变体并造桥接层。 */
  public static BotBridge bridge(
      String mcVersion, String platform, Host host, Scheduler scheduler, StringBuilder report) {
    NmsVariant variant = select(mcVersion, platform, report);
    BotBridge bridge = variant.newBridge(host, scheduler);
    if (bridge == null) {
      throw new IllegalStateException("变体 " + variant.id() + " 返回了空桥接层");
    }
    return bridge;
  }

  /**
   * 加载变体类。
   *
   * <p>清单里的类名有两种写法:
   *
   * <ul>
   *   <li>普通全限定名: 直接从插件自己的类加载器取;
   *   <li>{@code 内嵌jar路径#全限定名}: 从插件内嵌的 jar 里取。26.x 变体走这条 ——
   *       它的字节码是 Java 25, Paper 1.20.5~1.21.x 启动时的 PluginRemapper 会用旧版 ASM
   *       扫整包, 读到这种类文件会直接把整个插件判为 remap 失败, 插件根本起不来。
   *       把它藏进内嵌 jar, 扫描就碰不到, 需要用的时候再由我们自己的类加载器取。
   * </ul>
   */
  private static Class<?> load(String spec) throws Exception {
    int hash = spec.indexOf('#');
    if (hash < 0) {
      return Class.forName(spec, true, VariantLoader.class.getClassLoader());
    }
    String jarPath = spec.substring(0, hash);
    String className = spec.substring(hash + 1);
    java.net.URL url = VariantLoader.class.getResource("/" + jarPath);
    if (url == null) {
      throw new IllegalStateException("内嵌变体包缺失: " + jarPath);
    }
    // 内嵌 jar 是「jar 里的 jar」, URLClassLoader 不认识这种嵌套 URL,
    // 所以把它的 class 全部读进内存, 交给一个最小的类加载器按需 defineClass。
    return new EmbeddedJarLoader(url).loadClass(className);
  }

  /** 只认 .class 的最小类加载器, 父加载器是插件自己的加载器。 */
  private static final class EmbeddedJarLoader extends ClassLoader {

    private final java.util.Map<String, byte[]> classes = new java.util.HashMap<String, byte[]>();

    EmbeddedJarLoader(java.net.URL jarUrl) throws java.io.IOException {
      super(VariantLoader.class.getClassLoader());
      java.io.InputStream in = jarUrl.openStream();
      try {
        java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(in);
        try {
          java.util.zip.ZipEntry entry;
          while ((entry = zip.getNextEntry()) != null) {
            if (!entry.getName().endsWith(".class")) {
              continue;
            }
            String name = entry.getName();
            name = name.substring(0, name.length() - 6).replace('/', '.');
            classes.put(name, readAll(zip));
          }
        } finally {
          zip.close();
        }
      } finally {
        in.close();
      }
    }

    private static byte[] readAll(java.io.InputStream in) throws java.io.IOException {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(4096);
      byte[] buf = new byte[4096];
      int n;
      while ((n = in.read(buf)) > 0) {
        out.write(buf, 0, n);
      }
      return out.toByteArray();
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
      byte[] bytes = classes.get(name);
      if (bytes == null) {
        throw new ClassNotFoundException(name);
      }
      return defineClass(name, bytes, 0, bytes.length);
    }
  }

  private static List<String[]> readEntries() {
    InputStream in = VariantLoader.class.getResourceAsStream(RESOURCE);
    if (in == null) {
      throw new IllegalStateException("发行包缺少 " + RESOURCE + ", 无法选择版本变体");
    }
    List<String[]> out = new ArrayList<>();
    BufferedReader reader = new BufferedReader(new InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
    try {
      String line;
      while ((line = reader.readLine()) != null) {
        String s = line.trim();
        if (s.isEmpty() || s.startsWith("#")) {
          continue;
        }
        int eq = s.indexOf('=');
        if (eq <= 0 || eq == s.length() - 1) {
          continue;
        }
        String key = s.substring(0, eq).trim();
        String tag = "any";
        int colon = key.indexOf(':');
        if (colon > 0) {
          tag = key.substring(0, colon).trim();
          key = key.substring(colon + 1).trim();
        }
        out.add(new String[] {tag, key, s.substring(eq + 1).trim()});
      }
    } catch (IOException e) {
      throw new IllegalStateException("读取 " + RESOURCE + " 失败", e);
    } finally {
      try {
        reader.close();
      } catch (IOException ignored) {
        // 关闭失败无需处理
      }
    }
    if (out.isEmpty()) {
      throw new IllegalStateException(RESOURCE + " 里没有任何变体条目");
    }
    return out;
  }

  private static String brief(Throwable t) {
    String msg = t.getMessage();
    return t.getClass().getSimpleName() + (msg == null ? "" : "(" + msg + ")");
  }
}
