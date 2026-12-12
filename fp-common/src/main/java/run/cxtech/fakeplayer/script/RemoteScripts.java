/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.script;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import run.cxtech.fakeplayer.config.ScriptRemoteConfig;

/**
 * 从网络取脚本正文。
 *
 * <p>两条来源: 任意 URL(默认关闭)与官方编辑器的脚本 ID(默认开启)。取回来只是一段文本, 仍然要走
 * {@link ScriptParser} 的同一套校验才会落盘或执行 —— 远程内容不比本地内容更可信。
 *
 * <p>调用方负责把它放到异步线程: 这里会阻塞到超时为止, 放到主线程就等于拿一次网络抖动去卡整个服务端。
 */
public final class RemoteScripts {

  /** 最多跟三层跳转; 再多基本是循环或有人在耍花招。 */
  private static final int MAX_REDIRECTS = 3;

  /** 脚本 ID 的字符集: 只留字母数字与下划线短横, 拼进路径就不会越界。 */
  private static final String ID_PATTERN = "[A-Za-z0-9_-]{1,64}";

  private static final String USER_AGENT =
      "FakePlayerNext (+https://github.com/239LAN/FakePlayerNext)";

  private RemoteScripts() {}

  /** 按脚本 ID 从官方编辑器取。 */
  public static String fetchId(String id, ScriptRemoteConfig config) {
    if (id == null || !id.matches(ID_PATTERN)) {
      throw new ScriptError("script.remote.bad-id", String.valueOf(id));
    }
    return fetch(config.idBase() + id, config);
  }

  /** 按 URL 取。 */
  public static String fetchUrl(String rawUrl, ScriptRemoteConfig config) {
    String url = rawUrl == null ? "" : rawUrl.trim();
    if (url.isEmpty()) {
      throw new ScriptError("script.remote.bad-url", "");
    }
    return fetch(url, config);
  }

  /**
   * 取正文, 并给整次取脚本(含域名解析)一个硬期限。
   *
   * <p>为什么要另起一个线程再 join: {@code HttpURLConnection} 的超时只覆盖连接与读取, 不覆盖域名解析。DNS 卡住时
   * 那个线程会一直挂着, 命令虽然回了「正在取脚本」, 结果永远不来。这里把工作丢进守护线程, 到点就放弃并如实回话。
   * 守护线程不会拖住关服; 它最多活到系统自己的 DNS 超时。
   */
  private static String fetch(String rawUrl, ScriptRemoteConfig config) {
    final Object[] slot = new Object[2];
    long deadline = (long) config.timeoutMs() * 2L + 500L;
    Thread worker =
        new Thread(
            () -> {
              try {
                slot[0] = fetchNow(rawUrl, config);
              } catch (Throwable t) {
                slot[1] = t;
              }
            },
            "FakePlayerNext-script-fetch");
    worker.setDaemon(true);
    worker.start();
    try {
      worker.join(deadline);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    if (worker.isAlive()) {
      throw new ScriptError("script.remote.timeout", Long.toString(deadline));
    }
    if (slot[1] instanceof ScriptError) {
      throw (ScriptError) slot[1];
    }
    if (slot[1] instanceof Throwable) {
      Throwable t = (Throwable) slot[1];
      throw new ScriptError("script.remote.io", t.getMessage() == null ? t.toString() : t.getMessage());
    }
    return (String) slot[0];
  }

  /** 真正的网络往来; 由 {@link #fetch} 放进守护线程里跑。 */
  private static String fetchNow(String rawUrl, ScriptRemoteConfig config) {
    URL url = parse(rawUrl, config);
    for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
      HttpURLConnection conn = null;
      try {
        conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(config.timeoutMs());
        conn.setReadTimeout(config.timeoutMs());
        conn.setInstanceFollowRedirects(false);
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setRequestProperty("Accept", "application/json, text/plain;q=0.9, */*;q=0.5");
        int code = conn.getResponseCode();
        if (code >= 300 && code < 400) {
          String location = conn.getHeaderField("Location");
          if (location == null || location.isEmpty()) {
            throw new ScriptError("script.remote.http", Integer.toString(code));
          }
          // 跳转目标同样要过一遍协议与地址检查, 否则一个外网地址就能把我们带去 127.0.0.1
          url = parse(new URL(url, location).toString(), config);
          continue;
        }
        if (code != 200) {
          throw new ScriptError("script.remote.http", Integer.toString(code));
        }
        String body = read(conn, config, charsetOf(conn.getContentType()));
        return normalize(body);
      } catch (MalformedURLException e) {
        throw new ScriptError("script.remote.bad-url", rawUrl);
      } catch (IOException e) {
        throw new ScriptError("script.remote.io", e.getMessage() == null ? e.toString() : e.getMessage());
      } finally {
        if (conn != null) {
          conn.disconnect();
        }
      }
    }
    throw new ScriptError("script.remote.redirect", Integer.toString(MAX_REDIRECTS));
  }

  /** 协议只认 http/https, 并拦掉回环与内网地址(除非显式放行)。 */
  private static URL parse(String raw, ScriptRemoteConfig config) {
    URL url;
    try {
      url = new URL(raw);
    } catch (MalformedURLException e) {
      throw new ScriptError("script.remote.bad-url", raw);
    }
    String protocol = url.getProtocol() == null ? "" : url.getProtocol().toLowerCase(java.util.Locale.ROOT);
    if (!"http".equals(protocol) && !"https".equals(protocol)) {
      throw new ScriptError("script.remote.bad-url", raw);
    }
    String host = url.getHost();
    if (host == null || host.isEmpty()) {
      throw new ScriptError("script.remote.bad-url", raw);
    }
    if (!config.allowPrivate() && isPrivate(host)) {
      throw new ScriptError("script.remote.blocked", host);
    }
    return url;
  }

  /**
   * 主机是否指向本机或内网。
   *
   * <p>按解析出来的每个地址判断, 而不是只看字面: {@code 127.0.0.1} 可以直接写, 也可以挂在任何一个域名后面。
   * 解析不出来时不拦(交给连接自己失败), 否则 DNS 慢一步就会被误判成恶意。
   */
  private static boolean isPrivate(String host) {
    if ("localhost".equalsIgnoreCase(host)) {
      return true;
    }
    try {
      for (InetAddress address : InetAddress.getAllByName(host)) {
        if (address.isAnyLocalAddress()
            || address.isLoopbackAddress()
            || address.isLinkLocalAddress()
            || address.isSiteLocalAddress()
            || address.isMulticastAddress()
            || isUniqueLocal(address)) {
          return true;
        }
      }
      return false;
    } catch (UnknownHostException e) {
      return false;
    }
  }

  /** IPv6 的 fc00::/7(唯一本地地址), Java 的 isSiteLocalAddress 不覆盖这一段。 */
  private static boolean isUniqueLocal(InetAddress address) {
    byte[] raw = address.getAddress();
    return raw.length == 16 && (raw[0] & 0xfe) == 0xfc;
  }

  private static Charset charsetOf(String contentType) {
    if (contentType == null) {
      return StandardCharsets.UTF_8;
    }
    for (String part : contentType.split(";")) {
      String trimmed = part.trim();
      if (trimmed.toLowerCase(java.util.Locale.ROOT).startsWith("charset=")) {
        String name = trimmed.substring("charset=".length()).trim().replace("\"", "");
        try {
          return Charset.forName(name);
        } catch (RuntimeException ignored) {
          return StandardCharsets.UTF_8;
        }
      }
    }
    return StandardCharsets.UTF_8;
  }

  /** 读正文, 超过上限立刻停: 不能先把整段读进内存再判断大小。 */
  private static String read(HttpURLConnection conn, ScriptRemoteConfig config, Charset charset)
      throws IOException {
    int declared = conn.getContentLength();
    if (declared > config.maxBytes()) {
      throw new ScriptError("script.remote.too-big", Integer.toString(declared));
    }
    ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, declared));
    try (InputStream in = conn.getInputStream()) {
      byte[] buffer = new byte[8192];
      int total = 0;
      int n;
      while ((n = in.read(buffer)) > 0) {
        total += n;
        if (total > config.maxBytes()) {
          throw new ScriptError("script.remote.too-big", Integer.toString(total));
        }
        out.write(buffer, 0, n);
      }
    }
    String text = new String(out.toByteArray(), charset);
    if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
      text = text.substring(1);
    }
    return text;
  }

  /**
   * 保存前的整理: 只给了步骤数组就补上外层对象, 并把 name 换成目标名字。
   *
   * <p>编辑器那侧很可能直接吐一个数组(与 bot script create 的短写法同形), 这里补一层, 免得远端内容因为缺个花括号
   * 就在保存阶段被判成「根节点必须是对象」。
   */
  public static String prepareForSave(String body, String name) {
    String text = body == null ? "" : body.trim();
    if (text.startsWith("[")) {
      return "{\"schema\":1,\"name\":\"" + name + "\",\"steps\":" + text + "}";
    }
    return rename(text, name);
  }

  /** 执行前的整理: 只补外层, 不改名字(名字以内容里的声明为准)。 */
  public static String prepareForRun(String body, String fallback) {
    String text = body == null ? "" : body.trim();
    if (text.startsWith("[")) {
      return "{\"schema\":1,\"name\":\"" + fallback + "\",\"steps\":" + text + "}";
    }
    return text;
  }

  /**
   * 读脚本体自己声明的名字; 没有就返回 fallback。
   *
   * <p>「直接执行远端脚本」时用它做脚本名: 执行不改内容, 名字自然应当来自内容本身。
   */
  public static String declaredName(String body, String fallback) {
    try {
      Object parsed = Json.parse(body);
      if (parsed instanceof Map) {
        Object name = ((Map<?, ?>) parsed).get("name");
        if (name instanceof String && !((String) name).isEmpty()) {
          return (String) name;
        }
      }
    } catch (Json.SyntaxError ignored) {
      // 交给后面的解析器报错
    }
    return fallback;
  }

  /**
   * 把脚本体里的 name 改成目标名字。
   *
   * <p>只用于「从远端保存」这条路径: 远端的名字多半是编辑器里随手写的, 与本地文件名对不上, 而校验偏偏要求一致。
   * 保存时以本地名字为准, 是这里唯一合理的取舍; 直接执行时则不改, 用脚本自己声明的名字。
   */
  public static String rename(String body, String name) {
    try {
      Object parsed = Json.parse(body);
      if (!(parsed instanceof Map)) {
        return body;
      }
      @SuppressWarnings("unchecked")
      Map<String, Object> root = (Map<String, Object>) parsed;
      if (!root.containsKey("steps")) {
        return body;
      }
      root.put("name", name);
      return JsonWrite.pretty(root);
    } catch (Json.SyntaxError e) {
      // 解析不了就原样返回, 让保存时的校验给出准确提示
      return body;
    }
  }

  /**
   * 把远端返回整理成脚本文本。
   *
   * <p>官方编辑器还没上线, 返回形状只能按约定兼容三种: 直接是脚本对象; 包一层 {@code {"script": ...}}; 其中 script
   * 是字符串形式的脚本文本。认不出形状就原样返回, 交给后面的解析器报错 —— 猜错形状比报错更难查。
   */
  private static String normalize(String body) {
    String text = body == null ? "" : body.trim();
    if (text.isEmpty()) {
      throw new ScriptError("script.remote.empty", "");
    }
    if (!text.startsWith("{")) {
      return text;
    }
    Object parsed;
    try {
      parsed = Json.parse(text);
    } catch (Json.SyntaxError e) {
      // 不是合法 JSON 就原样交出去, 让解析器按「截断/语法错误」给出准确的提示
      return text;
    }
    if (!(parsed instanceof Map)) {
      return text;
    }
    Map<?, ?> map = (Map<?, ?>) parsed;
    if (map.containsKey("steps")) {
      return text;
    }
    Object inner = map.get("script");
    if (inner instanceof String) {
      return ((String) inner).trim();
    }
    return text;
  }
}
