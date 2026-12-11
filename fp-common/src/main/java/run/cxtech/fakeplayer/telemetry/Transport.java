/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.telemetry;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.zip.GZIPOutputStream;

/**
 * 上报通道。
 *
 * <p>三条纪律, 都是踩过才知道的:
 * 一是全程吞异常 —— 上报器的失败绝不能变成插件的第二次故障;
 * 二是超时压到 5 秒并且只重试一次 —— 服主开服时网络上不去, 不能卡住主线程(所以调用方是异步线程);
 * 三是关服时那条有 2 秒硬上限, 服务端不能为了发一条日志卡住关服。
 */
final class Transport {

  private static final Charset UTF8 = Charset.forName("UTF-8");

  private final String endpoint;
  private final String key;
  private final int timeoutMs;

  Transport(String endpoint, String key, int timeoutMs) {
    this.endpoint = endpoint;
    this.key = key;
    this.timeoutMs = timeoutMs;
  }

  /** 返回 HTTP 状态码; 失败返回 -1。 */
  int post(String body) {
    int code = once(body, timeoutMs);
    if (code == 200 || code == 202 || code == 204) {
      return code;
    }
    return once(body, 2000);
  }

  private int once(String body, int timeout) {
    HttpURLConnection conn = null;
    try {
      byte[] gzipped = gzip(body);
      URL url = new URL(endpoint);
      conn = (HttpURLConnection) url.openConnection();
      conn.setRequestMethod("POST");
      conn.setConnectTimeout(timeout);
      conn.setReadTimeout(timeout);
      conn.setDoOutput(true);
      conn.setUseCaches(false);
      conn.setInstanceFollowRedirects(false);
      conn.setRequestProperty("Content-Type", "application/json");
      conn.setRequestProperty("Content-Encoding", "gzip");
      conn.setRequestProperty("X-FP-Report-Key", key);
      conn.setFixedLengthStreamingMode(gzipped.length);
      OutputStream out = conn.getOutputStream();
      try {
        out.write(gzipped);
        out.flush();
      } finally {
        out.close();
      }
      int code = conn.getResponseCode();
      drain(conn);
      return code;
    } catch (Throwable t) {
      return -1;
    } finally {
      if (conn != null) {
        conn.disconnect();
      }
    }
  }

  private static void drain(HttpURLConnection conn) {
    try {
      InputStream in = conn.getResponseCode() >= 400 ? conn.getErrorStream() : conn.getInputStream();
      if (in == null) {
        return;
      }
      byte[] buf = new byte[512];
      while (in.read(buf) > 0) {
        // 丢弃: 服务端回话只用于排障, 不进日志
      }
      in.close();
    } catch (Throwable ignored) {
      // 读不回话不算失败
    }
  }

  private static byte[] gzip(String body) throws Exception {
    ByteArrayOutputStream bos = new ByteArrayOutputStream(body.length());
    GZIPOutputStream gz = new GZIPOutputStream(bos);
    try {
      gz.write(body.getBytes(UTF8));
    } finally {
      gz.close();
    }
    return bos.toByteArray();
  }
}
