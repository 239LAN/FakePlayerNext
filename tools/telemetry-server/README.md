# 遥测接收端（162 / fp-telemetry）

## 目的

收集插件自身的错误报告（已脱敏），把「只有某个服务端版本才出现的故障」从服主口述变成可查的记录。

## 位置与运行方式

- 主机：162.14.119.232（成都节点），目录 /opt/fp-telemetry
- 进程：systemd 单元 fp-telemetry.service，`systemctl status fp-telemetry`
- 监听：0.0.0.0:7801
- 存储：reports.db（SQLite，WAL 模式）
- 口令：key.txt（0600）。这个口令随 jar 公开分发，只用于挡住随手乱灌的脚本，不是机密。

## 接口

- `POST /report`：报告体，gzip 或明文 JSON，需请求头 X-FP-Report-Key。校验 schema=1、fingerprint 非空、体积 ≤256KB。
- `GET /healthz`：存活与事件总数。
- `GET /stats?key=<口令>`：按类别/平台/版本汇总，附最近 50 条。

入库规则：按 fingerprint 去重，重复上报只累加 count 并更新 last_seen；累计次数等于 3/10/50/200 时写一行 alerts.log。

## 隐私

- 不记录来源 IP：访问日志被覆盖为「时间 + 请求行 + 状态码」，库里只有报告本身。
- 报告在客户端已脱敏（白名单字段 + 清洗 + 自检），服务端不做二次清洗，也不校验内容真实性。
- 未开 TLS：载荷不含机密，但链路上可被读取与伪造。需要加固时在 openresty 上加一层 443 反代并让 endpoint 指向它。

## 运维动作

```sh
systemctl restart fp-telemetry          # 改 server.py 后
curl -s localhost:7801/healthz          # 存活
curl -s "localhost:7801/stats?key=$(cat /opt/fp-telemetry/key.txt)" | head -c 400
```

备份：`reports.db` 与 key.txt 直接拷走即可；数据量以千条计，不需要额外归档策略。

## 未来要补

- TLS 与来源鉴权（当前仅有共享口令）
- 告警推送（现在只写 alerts.log）
- 保留期与清理（当前不自动删）
