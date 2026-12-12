/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.telemetry;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * 遥测的单一入口。
 *
 * <p>装在公共层的原因: 两套平台(Bukkit 系与 Fabric)的接线差别很大, 但「采什么、怎么脱敏、什么时候发」
 * 是同一套规则。平台侧只负责把异常喂进来、把平台信息填上。
 *
 * <p>默认开启, 启动时必打一行警告说明怎么关。所有上报走独立守护线程, 失败只当没发生。
 */
public final class Telemetry {

  private static final Charset UTF8 = Charset.forName("UTF-8");

  /** 未安装时的空实现: 平台侧不用到处判空。 */
  private static volatile Telemetry current = new Telemetry(null, null, null);

  private final TelemetryConfig config;
  private final Logger log;
  private final File dataDir;

  private final Sanitizer sanitizer = new Sanitizer();
  private final LogRing ring = new LogRing();
  private final Map<String, AtomicInteger> fingerprints = new ConcurrentHashMap<>();
  private final ArrayDeque<Long> hourWindow = new ArrayDeque<>();
  private final AtomicInteger sessionSent = new AtomicInteger();
  private final AtomicInteger suppressed = new AtomicInteger();
  private final AtomicInteger rejected = new AtomicInteger();
  private final AtomicLong totalCaptured = new AtomicLong();

  private volatile boolean started;
  private volatile boolean runtimeOff;
  /** 多个来源: 核心层给假人名, 平台层给在线玩家名。任一来源抛异常都不影响其它来源。 */
  private final java.util.List<Supplier<Collection<String>>> nameSources = new java.util.ArrayList<>();
  private volatile Transport transport;
  private ExecutorService worker;
  private String sessionId;
  private String incarnationId;
  private File sessionFile;
  private File tailFile;
  private Handler logHandler;

  private Telemetry(TelemetryConfig config, Logger log, File dataDir) {
    this.config = config;
    this.log = log;
    this.dataDir = dataDir;
  }

  /** 安装全局实例。重复安装时后者覆盖前者(平台的 reload 会重建)。 */
  public static void install(Telemetry instance) {
    if (instance != null) {
      current = instance;
    }
  }

  public static Telemetry get() {
    return current;
  }

  /** 建一个实例, 还没启动。 */
  public static Telemetry create(TelemetryConfig config, Logger log, File dataDir) {
    return new Telemetry(config, log, dataDir);
  }

  public boolean enabled() {
    return config != null && config.enabled() && !runtimeOff;
  }

  /** 运行期开关。不写回配置文件 —— 改文件是服主的动作, 我们只负责本进程。 */
  public void enabled(boolean on) {
    runtimeOff = !on;
  }

  public String sessionId() {
    return sessionId == null ? "" : sessionId;
  }

  public int sentCount() {
    return sessionSent.get();
  }

  public int suppressedCount() {
    return suppressed.get();
  }

  public int rejectedCount() {
    return rejected.get();
  }

  public long capturedCount() {
    return totalCaptured.get();
  }

  public int bufferedLines() {
    return ring.size();
  }

  public TelemetryConfig config() {
    return config;
  }

  /** 平台信息: 只放版本号与平台名, 没有服务器地址、名字、MOTD。 */
  private final Map<String, Object> platform = Json.object();

  public void platform(String platformName, String mcVersion, String variant, String pluginVersion) {
    platform.put("platform", platformName);
    platform.put("mc", mcVersion);
    platform.put("variant", variant);
    platform.put("version", pluginVersion);
    platform.put("java", System.getProperty("java.version", "?"));
  }

  /** 名字打码的来源: 核心层给假人名, 平台层给在线玩家名。可以多次调用, 结果取并集。 */
  public void names(Supplier<Collection<String>> source) {
    if (source != null) {
      nameSources.add(source);
    }
  }

  /**
   * 启动。会做三件事: 检查上次是不是非正常退出、写本次心跳、打那行必打的警告。
   */
  public void start() {
    if (config == null || log == null || dataDir == null) {
      return;
    }
    if (started) {
      return;
    }
    started = true;
    try {
      File dir = new File(dataDir, "telemetry");
      if (!dir.exists() && !dir.mkdirs()) {
        log.warning("遥测: 无法创建目录 " + dir.getName() + ", 本次会话不上报");
        runtimeOff = true;
        return;
      }
      sessionFile = new File(dir, "session.json");
      tailFile = new File(dir, "tail.log");
      worker = Executors.newSingleThreadExecutor(
          r -> {
            Thread t = new Thread(r, "FakePlayer-Telemetry");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
          });
      transport = new Transport(config.endpoint(), config.key(), 5000);
      sessionId = UUID.randomUUID().toString();
      incarnationId = UUID.randomUUID().toString();

      installLogHandler();
      reportPreviousCrash();
      // 上一段的尾巴已经随崩溃报告发走(或者本来就没有), 这里清空, 免得下一次崩溃把陈年日志一起带上。
      try {
        write(tailFile, "");
      } catch (Throwable ignored) {
        // 清不掉也不影响主流程, 只是尾巴会长一点
      }

      Map<String, Object> beat = Json.object();
      beat.put("session", sessionId);
      beat.put("started", System.currentTimeMillis() / 1000L);
      beat.put("version", String.valueOf(platform.get("version")));
      write(sessionFile, Json.write(beat));

      if (config.enabled()) {
        log.warning(
            "当前已开启遥测功能，将在插件出现问题时将错误报告上报至插件作者。"
                + "可能导致服务器日志被上传。如不想启用此功能，请修改配置项 telemetry.enabled 为 false");
        log.info("遥测: 接收端 " + config.endpoint() + ", 可用 /bot telemetry preview 查看上报内容, /bot telemetry off 关闭");
      } else {
        log.info("遥测功能已关闭 (telemetry.enabled: false), 不会上报任何内容");
      }
    } catch (Throwable t) {
      // 遥测自己起不来, 绝不能影响插件启用
      log.log(Level.FINE, "遥测初始化失败, 本次会话不上报", t);
      runtimeOff = true;
    }
  }

  /** 关服。把重复指纹的汇总发出去, 再删心跳文件。 */
  public void shutdown() {
    if (!started) {
      return;
    }
    try {
      if (enabled()) {
        flushRepeats();
      }
    } catch (Throwable ignored) {
      // 关服路径不允许再抛
    }
    try {
      if (worker != null) {
        worker.shutdown();
        // 关服不能等太久: 2 秒够一次本地网络的 POST, 够了就走。
        worker.awaitTermination(2, TimeUnit.SECONDS);
      }
    } catch (Throwable ignored) {
      // 同上
    }
    if (sessionFile != null) {
      // 正常退出: 删掉心跳, 下次启动不会误判成崩溃。
      sessionFile.delete();
    }
    if (logHandler != null && log != null) {
      try {
        log.removeHandler(logHandler);
      } catch (Throwable ignored) {
        // 同上
      }
    }
    started = false;
  }

  /**
   * 把当前该打码的名字(假人名、在线玩家名)收进清洗器。
   *
   * <p>必须在「组装报告之前」调用, 不是发送之前: 消息与栈是在组装那一刻就经过清洗的,
   * 发送时再登记名字已经晚了 —— 这一点是实测踩到的, 报告里的假人名原样漏了出去。
   */
  private void refreshNames() {
    for (Supplier<Collection<String>> source : nameSources) {
      try {
        sanitizer.rememberAll(source.get());
      } catch (Throwable ignored) {
        // 某个来源取不到就跳过它, 其它规则照旧
      }
    }
  }

  /** 喂一行我们自己的日志。平台侧的日志 Handler 会转进来。 */
  public void line(Level level, String message) {
    if (message == null) {
      return;
    }
    String stamped = levelName(level) + " " + message;
    ring.add(stamped);
    // 全部级别都落盘, 不只 WARNING: 崩溃报告的价值就在"出事前那几行", 而它们多半是 INFO。
    // 我们自己的日志很少, 写盘压力可以忽略; 文件超 64KB 会按内存里那 200 行重写。
    if (tailFile != null) {
      appendTail(stamped);
    }
  }

  /** 抓一个异常。{@code code} 是能力/场景码, 方便在同一类问题聚合。 */
  public void capture(String code, String command, Throwable t) {
    capture(code, command, t, -1);
  }

  public void capture(String code, String command, Throwable t, int bots) {
    if (!enabled() || t == null) {
      return;
    }
    totalCaptured.incrementAndGet();
    refreshNames();
    Report report = new Report(Report.KIND_EXCEPTION, sanitizer).code(code).command(command).error(t);
    if (bots >= 0) {
      report.bots(bots);
    }
    send(report);
  }

  /** 不是异常, 但「走不通」: 某个变体缺能力、命令被这一代服务端拒绝之类。 */
  public void event(String code, String note) {
    if (!enabled()) {
      return;
    }
    totalCaptured.incrementAndGet();
    refreshNames();
    Report report = new Report(Report.KIND_CAPABILITY, sanitizer).code(code);
    if (note != null) {
      report.note("detail", note);
    }
    send(report);
  }

  /** 单次 tick 超过阈值: 假人越多越容易撞上, 但这条只报耗时不报内容。 */
  public void slowTick(long millis, int bots) {
    if (!enabled() || millis < 50L) {
      return;
    }
    totalCaptured.incrementAndGet();
    send(new Report(Report.KIND_SLOW_TICK, sanitizer).code("slow-tick").tickMillis(millis).bots(bots));
  }

  /** 手工上报: 服主遇到怪现象时可以带一句话发上来。 */
  public boolean manual(String note) {
    if (!enabled()) {
      return false;
    }
    refreshNames();
    Report report = new Report(Report.KIND_MANUAL, sanitizer).code("manual").note("detail", note);
    return send(report);
  }

  /**
   * 干跑: 把「如果现在出错会发什么」原样打出来。用的是合成样本, 但走的是同一条脱敏和组装路径。
   *
   * <p>这也是这套东西能被信任的前提 —— 服主不用相信我们, 自己看。
   */
  public String preview() {
    refreshNames();
    sanitizer.remember("Steve");
    Report report = new Report(Report.KIND_MANUAL, sanitizer)
        .code("preview")
        .command("spawn Steve")
        .bots(0)
        .note("detail", "这是一条预演, 不会真的发送");
    report.note("sample_path", "/home/example/server/plugins/FakePlayerNext/config.yml");
    report.note("sample_address", "play.example.com:25565 / 192.168.1.10");
    report.note("sample_player", "Steve");
    report.error(new IllegalStateException("示例: 变体没找到方法 setPing (world 12.5, 64.0, -30.2)"));
    if (config != null && config.includeLogTail()) {
      report.logTail(ring.snapshot());
    }
    Map<String, Object> out = Json.object();
    out.put("dry_run", true);
    out.put("session", sessionId == null ? "" : sessionId);
    out.put("plugin", platform);
    out.put("report", report.payload());
    return Json.write(out);
  }

  /**
   * 自检上报: 用一条带路径/IP/玩家名的假异常走完整条链路(清洗、指纹、限流、审计副本、发送)。
   *
   * <p>为什么不是直接拼一条报告: 服主和我们都得能验证「真实路径」而不只是「拼报告的函数」。
   * 消息里的路径与地址是故意写死的样本, 用来在接收端确认脱敏确实生效。
   */
  public boolean selfTest() {
    if (!enabled()) {
      return false;
    }
    IllegalStateException fake =
        new IllegalStateException(
            "自检样本: /var/lib/minecraft/server/plugins/FakePlayerNext/config.yml "
                + "连接 10.20.30.40:25565 失败, 玩家 Steve 触发");
    capture("self-test", "telemetry test", fake);
    return true;
  }

  // ------------------------------------------------------------------

  private boolean send(Report report) {
    try {
      // 日志尾巴是在这里才组装的, 所以发送前再刷一次名字。
      refreshNames();
      report.payload().put("session", sessionId);
      report.payload().put("incarnation", incarnationId);
      report.payload().put("plugin", platform);
      report.payload().put("client_time", System.currentTimeMillis() / 1000L);
      if (config.includeLogTail() && !report.payload().containsKey("log_tail")) {
        report.logTail(ring.snapshot());
      }
      String fingerprint = report.fingerprint(String.valueOf(platform.get("version")),
          String.valueOf(platform.get("platform")));
      report.payload().put("fingerprint", fingerprint);

      if (!report.clean()) {
        int count = rejected.incrementAndGet();
        // 静默丢弃是最坏的: 报告发不出去, 我们和服主都不知道。前三次和每百次打一行。
        if (count <= 3 || count % 100 == 0) {
          log.warning("遥测: 报告未通过脱敏自检, 已丢弃 (" + fingerprint + ", 累计 " + count + " 条)");
        }
        return false;
      }

      AtomicInteger seen = fingerprints.get(fingerprint);
      if (seen != null) {
        seen.incrementAndGet();
        suppressed.incrementAndGet();
        return false;
      }

      String body = Json.write(report.payload());
      fingerprints.putIfAbsent(fingerprint, new AtomicInteger(1));
      if (!allow()) {
        suppressed.incrementAndGet();
        return false;
      }

      saveAudit(fingerprint, body);
      final String payloadBody = body;
      ExecutorService pool = worker;
      if (pool == null) {
        return false;
      }
      pool.submit(
          () -> {
            int code = transport.post(payloadBody);
            if (code <= 0 || code >= 300) {
              log.fine("遥测: 上报未成功 (HTTP " + code + "), 已放弃");
            }
          });
      sessionSent.incrementAndGet();
      return true;
    } catch (Throwable t) {
      return false;
    }
  }

  /** 限流: 每小时 3 条、每次会话 20 条。防的不是恶意, 是一个坏版本上线后刷屏。 */
  private synchronized boolean allow() {
    long now = System.currentTimeMillis();
    while (!hourWindow.isEmpty() && now - hourWindow.peekFirst() > 3_600_000L) {
      hourWindow.pollFirst();
    }
    if (hourWindow.size() >= config.hourlyLimit()) {
      return false;
    }
    if (sessionSent.get() >= config.sessionLimit()) {
      return false;
    }
    hourWindow.addLast(now);
    return true;
  }

  /** 重复出现的同一问题, 关服时汇总一条, 说明「发生过 N 次」。 */
  private void flushRepeats() {
    for (Map.Entry<String, AtomicInteger> e : fingerprints.entrySet()) {
      int count = e.getValue().get();
      if (count <= 1) {
        continue;
      }
      Report report = new Report(Report.KIND_MANUAL, sanitizer).code("repeat");
      report.payload().put("session", sessionId);
      report.payload().put("incarnation", incarnationId);
      report.payload().put("plugin", platform);
      report.payload().put("client_time", System.currentTimeMillis() / 1000L);
      report.payload().put("repeat_of", e.getKey());
      report.payload().put("count", count);
      final String body = Json.write(report.payload());
      ExecutorService pool = worker;
      if (pool == null) {
        return;
      }
      pool.submit(() -> transport.post(body));
    }
  }

  /** 上次是崩溃退出? 把攒下的日志尾巴和版本信息发一条。 */
  private void reportPreviousCrash() {
    if (sessionFile == null || !sessionFile.exists()) {
      return;
    }
    if (!config.enabled()) {
      sessionFile.delete();
      return;
    }
    List<String> tail = readTail();
    Report report = new Report(Report.KIND_CRASH, sanitizer).code("unclean-exit");
    report.payload().put("plugin", platform);
    report.payload().put("client_time", System.currentTimeMillis() / 1000L);
    // 只取两个标量: 上次的会话 UUID 对我们没用, 而原样塞进 payload 会被 UUID 规则拦下。
    String previous = read(sessionFile);
    report.note("previous_started", rawField(previous, "\"started\":"));
    report.note("previous_version", rawField(previous, "\"version\":\"", "\""));
    if (config.includeLogTail()) {
      report.logTail(tail);
    }
    log.warning("检测到上次是非正常退出, 已把日志尾巴作为崩溃报告上报");
    send(report);
    sessionFile.delete();
  }

  private List<String> readTail() {
    if (tailFile == null || !tailFile.exists()) {
      return Collections.emptyList();
    }
    List<String> out = new ArrayList<>();
    String text = read(tailFile);
    if (text == null) {
      return out;
    }
    for (String line : text.split("\n")) {
      if (!line.trim().isEmpty()) {
        out.add(line);
      }
    }
    if (out.size() > 200) {
      out = out.subList(out.size() - 200, out.size());
    }
    return out;
  }

  /** 只追加 WARNING 以上, 且文件超 64KB 就按内存里那 200 行重写一遍。 */
  private synchronized void appendTail(String line) {
    try {
      if (tailFile.length() > 64 * 1024) {
        StringBuilder sb = new StringBuilder();
        for (String kept : ring.snapshot()) {
          sb.append(kept).append('\n');
        }
        write(tailFile, sb.toString());
        return;
      }
      FileOutputStream out = new FileOutputStream(tailFile, true);
      try {
        out.write((line + "\n").getBytes(UTF8));
      } finally {
        out.close();
      }
    } catch (Throwable ignored) {
      // 日志尾巴写不进去, 不影响主流程
    }
  }

  /** 审计副本: 每次真发出去的报告都在本地留一份, 服主随时能对着看。 */
  private void saveAudit(String fingerprint, String body) {
    try {
      File dir = new File(tailFile.getParentFile(), "reports");
      if (!dir.exists() && !dir.mkdirs()) {
        return;
      }
      String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date());
      write(new File(dir, stamp + "-" + fingerprint + ".json"), body);
      File[] all = dir.listFiles();
      if (all != null && all.length > 50) {
        java.util.Arrays.sort(all, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (int i = 0; i < all.length - 50; i++) {
          all[i].delete();
        }
      }
    } catch (Throwable ignored) {
      // 审计副本是附加价值, 失败不上报
    }
  }

  private void installLogHandler() {
    if (logHandler != null) {
      return;
    }
    logHandler =
        new Handler() {
          @Override
          public void publish(LogRecord record) {
            if (record == null) {
              return;
            }
            StringBuilder sb = new StringBuilder();
            sb.append(String.valueOf(record.getMessage()));
            if (record.getThrown() != null) {
              StringWriter sw = new StringWriter();
              PrintWriter pw = new PrintWriter(sw);
              record.getThrown().printStackTrace(pw);
              pw.flush();
              sb.append(" | ").append(sw.toString().split("\n")[0]);
            }
            line(record.getLevel(), sb.toString());
          }

          @Override
          public void flush() {
            // 无缓冲
          }

          @Override
          public void close() {
            // 无资源
          }
        };
    logHandler.setLevel(Level.INFO);
    log.addHandler(logHandler);
  }

  private static String levelName(Level level) {
    if (level == null) {
      return "INFO";
    }
    if (level.intValue() >= Level.SEVERE.intValue()) {
      return "SEVERE";
    }
    if (level.intValue() >= Level.WARNING.intValue()) {
      return "WARN";
    }
    return "INFO";
  }

  private static void write(File file, String text) throws IOException {
    FileOutputStream out = new FileOutputStream(file, false);
    try {
      out.write(text.getBytes(UTF8));
    } finally {
      out.close();
    }
  }

  private static String read(File file) {
    try {
      java.io.FileInputStream in = new java.io.FileInputStream(file);
      try {
        byte[] buf = new byte[(int) Math.min(file.length(), 256 * 1024)];
        int read = 0;
        while (read < buf.length) {
          int n = in.read(buf, read, buf.length - read);
          if (n < 0) {
            break;
          }
          read += n;
        }
        return new String(buf, 0, read, UTF8);
      } finally {
        in.close();
      }
    } catch (Throwable t) {
      return null;
    }
  }

  /** 从 JSON 里抠一个标量, 不引解析器: 心跳文件是我们自己写的, 形状固定。 */
  private static String rawField(String json, String prefix) {
    return rawField(json, prefix, ",");
  }

  private static String rawField(String json, String prefix, String terminator) {
    if (json == null) {
      return "";
    }
    int at = json.indexOf(prefix);
    if (at < 0) {
      return "";
    }
    int from = at + prefix.length();
    int to = json.indexOf(terminator, from);
    if (to < 0) {
      to = json.length();
    }
    String value = json.substring(from, to).trim();
    if (value.startsWith("\"")) {
      value = value.substring(1);
    }
    if (value.endsWith("\"")) {
      value = value.substring(0, value.length() - 1);
    }
    return value;
  }

  private static String shorten(String text) {
    if (text == null) {
      return "";
    }
    String one = text.replace('\n', ' ').trim();
    return one.length() > 200 ? one.substring(0, 200) : one;
  }
}
