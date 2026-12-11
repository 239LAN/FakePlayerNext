/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bukkit;

import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import run.cxtech.fakeplayer.api.PluginWire;

/**
 * 合并包入口: 一个 jar 同时支持 Paper / Spigot / Folia。
 *
 * <p>这里只做三件事: 判定平台、反射装配对应的接线层、把 Bukkit 的生命周期回调转给它。
 * 真正的接线 (调度器、Extras、Actor、命令台账) 分别在各平台模块里, 三份代码各自独立 —— 这一轮
 * 刻意不合并它们: 三份之间共有七百多行差异, 混进来会让「平台选对了没有」这个唯一的新风险不好定位。
 *
 * <p>反射是必须的, 不是图省事: 直接 new PaperWire 会让 Spigot 在类解析阶段就抛 NoClassDefFoundError,
 * 连一句人话都留不下。
 */
public final class FakePlayerBukkitPlugin extends JavaPlugin {

  /** 命中的接线层。装配失败时为 null, 命令回调据此回绝。 */
  private PluginWire wire;

  @Override
  public void onEnable() {
    String platform = Platform.detect();
    String wireClass = Platform.wireClass(platform);
    getLogger()
        .info(
            "平台判定: "
                + platform
                + " ("
                + org.bukkit.Bukkit.getName()
                + " "
                + org.bukkit.Bukkit.getVersion()
                + "), 接线层 "
                + wireClass);

    try {
      Class<?> type = Class.forName(wireClass, true, getClass().getClassLoader());
      Object instance = type.getConstructor(Object.class).newInstance(this);
      if (!(instance instanceof PluginWire)) {
        getLogger().severe("接线层 " + wireClass + " 未实现 PluginWire, FakePlayer 不会加载");
        getServer().getPluginManager().disablePlugin(this);
        return;
      }
      wire = (PluginWire) instance;
    } catch (Throwable t) {
      // 走到这里通常是「平台判对了但接线层装配失败」, 比如依赖的类被服务端改名。
      // 把根因打出来, 而不是让服主对着一堆堆栈猜。
      getLogger().severe("接线层装配失败, FakePlayer 不会加载: " + describe(t));
      if (t.getCause() != null) {
        getLogger().severe("根因: " + describe(t.getCause()));
      }
      getServer().getPluginManager().disablePlugin(this);
      return;
    }

    wire.enable(this);
  }

  @Override
  public void onDisable() {
    if (wire != null) {
      wire.disable();
    }
  }

  @Override
  public boolean onCommand(
      CommandSender sender,
      org.bukkit.command.Command command,
      String label,
      String[] args) {
    if (wire == null) {
      sendNotReady(sender);
      return true;
    }
    return wire.command(sender, command, label, args);
  }

  private void sendNotReady(CommandSender sender) {
    sender.sendMessage("§c插件尚未初始化完成");
  }

  private static String describe(Throwable t) {
    String msg = t.getMessage();
    return t.getClass().getName() + (msg == null ? "" : ": " + msg);
  }
}
