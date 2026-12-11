/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bukkit;

import java.util.Locale;
import org.bukkit.Bukkit;

/**
 * 运行期平台判定。
 *
 * <p>合并包里三套接线并存, 但同一时刻只有一套能被加载: Paper 那套会 new PaperSchedulers,
 * Spigot 上没有那些类, 静态引用会在解析阶段直接 NoClassDefFoundError。所以判定只能靠字符串,
 * 判定结果再交给 {@link FakePlayerBukkitPlugin} 反射装配。
 *
 * <p>判定顺序: 版本串优先, 类探测只做兜底。原因是类探测会把 Paper 判成 Folia ——
 * Paper 1.21.x 自带 {@code io.papermc.paper.threadedregions.scheduler.RegionScheduler}
 * (给要兼容 Folia 的插件编译用), 拿它当判据的话 Paper 服会加载 Folia 接线, 然后在
 * 「假人 tick 全部由 global region 投递」这条路上出问题。实测 1.21.1 上就是这么翻的车。
 */
final class Platform {

  private Platform() {}

  /** 返回 paper / spigot / folia。 */
  static String detect() {
    String banner = (safe(Bukkit::getName) + " " + safe(Bukkit::getVersion)).toLowerCase(Locale.ROOT);

    // 1. 区域化服务端。Lophine 是 Folia 的分支, 版本串里不出现 folia, 只能单列。
    if (banner.contains("folia") || banner.contains("lophine")) {
      return "folia";
    }
    // 2. Paper 系 (含 Purpur / Leaf 这类派生, 它们的 Bukkit.getName() 仍回报 Paper;
    //    改了 brand 的也大多留着 paper 字样)。
    if (banner.contains("paper")) {
      return "paper";
    }
    // 3. 版本串没写名字: 先探只在 folia-api 里出现的那个类, 再探 Paper 专有的配置类。
    //    绝不能拿 RegionScheduler 当判据 —— Paper 也有。
    if (hasClass("io.papermc.paper.threadedregions.RegionizedServerInitEvent")
        || hasClass("io.papermc.paper.threadedregions.TickRegions")) {
      return "folia";
    }
    if (hasClass("io.papermc.paper.configuration.Configuration")
        || hasClass("com.destroystokyo.paper.PaperConfig")
        || hasClass("io.papermc.paper.plugin.configuration.PluginMeta")) {
      return "paper";
    }
    return "spigot";
  }

  /** 接线类名。用字符串而不是 Class 引用, 原因见类注释。 */
  static String wireClass(String platform) {
    switch (platform) {
      case "paper":
        return "run.cxtech.fakeplayer.paper.PaperWire";
      case "folia":
        return "run.cxtech.fakeplayer.folia.FoliaWire";
      default:
        return "run.cxtech.fakeplayer.spigot.SpigotWire";
    }
  }

  private static String safe(java.util.function.Supplier<String> supplier) {
    try {
      String s = supplier.get();
      return s == null ? "" : s;
    } catch (Throwable t) {
      return "";
    }
  }

  private static boolean hasClass(String name) {
    try {
      Class.forName(name, false, Platform.class.getClassLoader());
      return true;
    } catch (Throwable t) {
      return false;
    }
  }
}
