/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.paper;

import org.bukkit.plugin.Plugin;
import run.cxtech.fakeplayer.api.Scheduler;
import run.cxtech.fakeplayer.core.ServerVersion;

/**
 * 按服务端版本挑一个调度实现。
 *
 * <p>Paper 在 1.20 才把 Folia 那套 RegionScheduler / EntityScheduler 下放到普通 Paper, 1.18.2 上没有这些 API。
 * 于是这里按版本分两条路:
 *
 * <ul>
 *   <li>1.20 及以上走 {@link PaperScheduler}, 区域语义与 Folia 一致;
 *   <li>1.18.2 走 {@link LegacyPaperScheduler}, 退回经典的主线程调度 + 自维护 tick 计数。
 * </ul>
 *
 * <p>两条路都只碰 org.bukkit 这一层, 并且在装配期就决定好, 运行期不再判断版本。
 */
final class PaperSchedulers {

  /** Paper 开始提供 RegionScheduler API 的版本。 */
  private static final String REGION_API_SINCE = "1.20";

  private PaperSchedulers() {}

  static Scheduler create(Plugin plugin, String mcVersion) {
    if (!mcVersion.isEmpty() && ServerVersion.compare(mcVersion, REGION_API_SINCE) >= 0) {
      try {
        // 反射装配, 不写成直接 new: 1.18.2 上如果在本类里直接引用 PaperScheduler,
        // 验证/解析时可能把那个类一起拉进来, 而它的方法引用在 1.18.2 上并不存在。
        Class<?> type = Class.forName("run.cxtech.fakeplayer.paper.PaperScheduler");
        return (Scheduler) type.getConstructor(Plugin.class).newInstance(plugin);
      } catch (ReflectiveOperationException e) {
        plugin.getLogger().warning("区域调度器装配失败, 退回主线程调度: " + e);
      }
    }
    return new LegacyPaperScheduler(plugin);
  }
}
