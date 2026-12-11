#!/usr/bin/env python3
"""FakePlayerNext 遥测接收端。

设计前提:
  * 收的东西已经脱敏过了(客户端白名单 + 清洗 + 自检), 服务端只做聚合, 不做二次清洗;
  * 不留 IP: 日志里只有路径和状态码, 库里只有报告本身, 没有来源地址;
  * 一个指纹一行, 重复上报只加计数 —— 一个坏版本上线时, 服务器不会被几千条同样的报告塞满;
  * 只依赖标准库, 162 那台机器只有 1G 内存, 没有 JVM 也没有 pip 环境。

接口:
  POST /report     一条报告(gzip 或明文 JSON)
  GET  /healthz    存活与总数
  GET  /stats?key= 汇总(需要同样的口令)
"""

import gzip
import json
import os
import sqlite3
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ROOT = os.path.dirname(os.path.abspath(__file__))
DB_PATH = os.path.join(ROOT, "reports.db")
KEY_PATH = os.path.join(ROOT, "key.txt")
ALERT_PATH = os.path.join(ROOT, "alerts.log")
PORT = int(os.getenv("FP_TELEMETRY_PORT", "7801"))

MAX_BODY = 256 * 1024
# 同一个指纹累积到这个次数就写一行告警; 3 次说明不止一台机器, 10 次说明是普遍问题。
ALERT_AT = (3, 10, 50, 200)

_lock = threading.Lock()


def load_key():
    with open(KEY_PATH, "r", encoding="utf-8") as f:
        return f.read().strip()


def db():
    conn = sqlite3.connect(DB_PATH, timeout=10)
    conn.execute("PRAGMA journal_mode=WAL")
    return conn


def init_db():
    conn = db()
    with conn:
        conn.execute(
            """
            CREATE TABLE IF NOT EXISTS reports (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                fingerprint TEXT UNIQUE,
                first_seen TEXT NOT NULL,
                last_seen TEXT NOT NULL,
                count INTEGER NOT NULL DEFAULT 1,
                kind TEXT,
                plugin_version TEXT,
                platform TEXT,
                mc TEXT,
                variant TEXT,
                java TEXT,
                error_class TEXT,
                message TEXT,
                code TEXT,
                command TEXT,
                frames TEXT,
                log_tail TEXT,
                session TEXT,
                raw TEXT
            )
            """
        )
        conn.execute("CREATE INDEX IF NOT EXISTS idx_kind ON reports(kind)")
        conn.execute("CREATE INDEX IF NOT EXISTS idx_last ON reports(last_seen)")
    conn.close()


def now():
    return time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())


def alert_if_needed(count, kind, fingerprint, message):
    if count not in ALERT_AT:
        return
    line = "%s count=%d kind=%s fp=%s %s\n" % (now(), count, kind, fingerprint, (message or "")[:160])
    try:
        with open(ALERT_PATH, "a", encoding="utf-8") as f:
            f.write(line)
    except OSError:
        pass


def store(payload):
    plugin = payload.get("plugin") or {}
    fingerprint = payload.get("fingerprint") or ""
    if not fingerprint:
        raise ValueError("missing fingerprint")
    kind = payload.get("kind") or ""
    message = payload.get("message") or ""
    stamps = now()
    with _lock:
        conn = db()
        try:
            with conn:
                row = conn.execute(
                    "SELECT count FROM reports WHERE fingerprint = ?", (fingerprint,)
                ).fetchone()
                if row:
                    count = row[0] + 1
                    conn.execute(
                        "UPDATE reports SET last_seen = ?, count = ?, raw = ? WHERE fingerprint = ?",
                        (stamps, count, json.dumps(payload, ensure_ascii=False), fingerprint),
                    )
                else:
                    count = 1
                    conn.execute(
                        """
                        INSERT INTO reports (fingerprint, first_seen, last_seen, count, kind,
                            plugin_version, platform, mc, variant, java, error_class, message,
                            code, command, frames, log_tail, session, raw)
                        VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                        """,
                        (
                            fingerprint,
                            stamps,
                            stamps,
                            count,
                            kind,
                            plugin.get("version"),
                            plugin.get("platform"),
                            plugin.get("mc"),
                            plugin.get("variant"),
                            plugin.get("java"),
                            payload.get("error_class"),
                            message,
                            payload.get("code"),
                            payload.get("command"),
                            json.dumps(payload.get("frames") or [], ensure_ascii=False),
                            json.dumps(payload.get("log_tail") or [], ensure_ascii=False)[:20000],
                            payload.get("session"),
                            json.dumps(payload, ensure_ascii=False),
                        ),
                    )
                    count = 1
            total = conn.execute("SELECT COUNT(*) FROM reports").fetchone()[0]
        finally:
            conn.close()
    alert_if_needed(count, kind, fingerprint, message)
    return count, total


def stats(key):
    conn = db()
    try:
        out = {
            "total_fingerprints": conn.execute("SELECT COUNT(*) FROM reports").fetchone()[0],
            "total_events": conn.execute("SELECT COALESCE(SUM(count),0) FROM reports").fetchone()[0],
            "by_kind": dict(conn.execute("SELECT kind, SUM(count) FROM reports GROUP BY kind").fetchall()),
            "by_platform": dict(conn.execute("SELECT platform, SUM(count) FROM reports GROUP BY platform").fetchall()),
            "by_version": dict(conn.execute("SELECT plugin_version, SUM(count) FROM reports GROUP BY plugin_version").fetchall()),
            "recent": [
                {"fp": r[0], "first": r[1], "last": r[2], "count": r[3], "kind": r[4],
                 "version": r[5], "platform": r[6], "mc": r[7], "code": r[8],
                 "error_class": r[9], "message": (r[10] or "")[:200]}
                for r in conn.execute(
                    "SELECT fingerprint, first_seen, last_seen, count, kind, plugin_version, platform, mc,"
                    " code, error_class, message FROM reports ORDER BY last_seen DESC LIMIT 50"
                ).fetchall()
            ],
        }
    finally:
        conn.close()
    return out


class Handler(BaseHTTPRequestHandler):
    server_version = "FakePlayerTelemetry/1"
    protocol_version = "HTTP/1.1"

    # 覆盖日志: 不写来源地址, 只写方法/路径/状态码
    def log_message(self, fmt, *args):
        sys.stderr.write("%s %s\n" % (now(), fmt % args))

    def _send(self, code, obj):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        path = self.path.split("?")[0]
        if path == "/healthz":
            conn = db()
            try:
                total = conn.execute("SELECT COALESCE(SUM(count),0) FROM reports").fetchone()[0]
            finally:
                conn.close()
            self._send(200, {"ok": True, "events": total})
            return
        if path == "/stats":
            q = self.path.split("?", 1)[1] if "?" in self.path else ""
            key = ""
            for part in q.split("&"):
                if part.startswith("key="):
                    key = part[4:]
            if key != load_key():
                self._send(401, {"ok": False, "error": "unauthorized"})
                return
            self._send(200, stats(key))
            return
        self._send(404, {"ok": False, "error": "not found"})

    def do_POST(self):
        if self.path.split("?")[0] != "/report":
            self._send(404, {"ok": False, "error": "not found"})
            return
        if self.headers.get("X-FP-Report-Key") != load_key():
            self._send(401, {"ok": False, "error": "bad key"})
            return
        try:
            length = int(self.headers.get("Content-Length") or 0)
        except ValueError:
            length = 0
        if length <= 0 or length > MAX_BODY:
            self._send(400, {"ok": False, "error": "bad length"})
            return
        raw = self.rfile.read(length)
        if (self.headers.get("Content-Encoding") or "").lower() == "gzip":
            try:
                raw = gzip.decompress(raw)
            except OSError:
                self._send(400, {"ok": False, "error": "bad gzip"})
                return
        try:
            payload = json.loads(raw.decode("utf-8"))
        except (ValueError, UnicodeDecodeError):
            self._send(400, {"ok": False, "error": "bad json"})
            return
        if not isinstance(payload, dict) or payload.get("schema") != 1:
            self._send(400, {"ok": False, "error": "bad schema"})
            return
        try:
            count, total = store(payload)
        except (ValueError, sqlite3.Error) as exc:
            self._send(400, {"ok": False, "error": str(exc)[:200]})
            return
        self._send(200, {"ok": True, "count": count, "total": total})


def main():
    init_db()
    server = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    server.daemon_threads = True
    sys.stderr.write("%s listening on %d, db=%s\n" % (now(), PORT, DB_PATH))
    server.serve_forever()


if __name__ == "__main__":
    main()
