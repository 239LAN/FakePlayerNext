/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.spigotnms;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Bukkit;

/**
 * Spigot 侧符号名表。
 *
 * <p>Spigot 不给 NMS 编译期符号, 而不同大版本的类名、方法名会变。这里把「名字」集中成表: 每个符号给一组候选名,
 * 运行时按顺序探测, 命中即缓存。新增一个 Spigot 版本原则上只改这张表, 不复制实现代码。
 *
 * <p>表里刻意使用「宽候选」而不是精确版本分支: Spigot 的映射改名往往是整体性的(ServerPlayer / EntityPlayer),
 * 一次给两三个候选比维护十几份 if 更可靠。
 */
public final class SpigotSymbols {

  /** 探测结果: 哪个候选命中了, 排障时有用。 */
  private final Map<String, String> resolved = new LinkedHashMap<>();

  private final String version;

  private SpigotSymbols(String version) {
    this.version = version;
  }

  /** 从 Bukkit 版本串推断, 如 26.3-R0.1-SNAPSHOT -> 26.3。 */
  public static SpigotSymbols detect() {
    String raw = Bukkit.getBukkitVersion();
    int dash = raw.indexOf('-');
    String version = dash > 0 ? raw.substring(0, dash) : raw;
    return new SpigotSymbols(version);
  }

  public String version() {
    return version;
  }

  /** 服务端主类: 老版本带版本化包名, 新版本已去掉, 用实例反查最稳, 这里的候选只作兜底。 */
  public String[] serverClass() {
    String v = craftVersionSuffix();
    return v == null
        ? new String[] {"org.bukkit.craftbukkit.CraftServer"}
        : new String[] {"org.bukkit.craftbukkit." + v + ".CraftServer", "org.bukkit.craftbukkit.CraftServer"};
  }

  /** CraftWorld: 同样先按实例反查, 这里是兜底候选。 */
  public String[] worldClass() {
    String v = craftVersionSuffix();
    return v == null
        ? new String[] {"org.bukkit.craftbukkit.CraftWorld"}
        : new String[] {"org.bukkit.craftbukkit." + v + ".CraftWorld", "org.bukkit.craftbukkit.CraftWorld"};
  }

  /** 版本化包名后缀, 如 v1_21_R3; 新版 CraftBukkit 去掉了版本号, 此时返回 null。 */
  public String craftVersionSuffix() {
    // 26.x 起 CraftBukkit 不再按版本分包; 更老的版本才有, 这里只给出需要的形态
    if (version.startsWith("26.") || version.startsWith("1.2")) {
      return null;
    }
    return "v" + version.replace('.', '_') + "_R1";
  }

  /** 玩家实体类名候选。 */
  public String[] playerEntity() {
    return new String[] {
      "net.minecraft.server.level.EntityPlayer", // spigot 映射
      "net.minecraft.server.level.ServerPlayer" // mojang 映射(部分分支)
    };
  }

  /** 玩家列表类名候选。 */
  public String[] playerList() {
    return new String[] {"net.minecraft.server.players.PlayerList", "net.minecraft.server.PlayerList"};
  }

  /** 客户端信息类(skin 部件、主手): 用于构造玩家实体。 */
  public String[] clientInformation() {
    return new String[] {
      "net.minecraft.server.level.ClientInformation", "net.minecraft.server.level.ClientInformation$1"
    };
  }

  /** 连接监听器类名候选。 */
  public String[] gameListener() {
    return new String[] {
      "net.minecraft.server.network.ServerGamePacketListenerImpl",
      "net.minecraft.server.network.PlayerConnection"
    };
  }

  /** 登录握手时携带的 cookie(1.20.2+)。 */
  public String[] commonCookie() {
    return new String[] {"net.minecraft.server.network.CommonListenerCookie"};
  }

  /** 网络底层: 假人连接需要它, 但不需要真实 socket。 */
  public String[] serverConnection() {
    return new String[] {"net.minecraft.server.network.ServerConnection", "net.minecraft.server.network.ServerConnectionListener"};
  }

  /** 服务端主类的实例获取方法。 */
  public String[] serverGetter() {
    return new String[] {"getServer", "getMinecraftServer", "getHandle"};
  }

  /** 世界实例获取方法。 */
  public String[] worldGetter() {
    return new String[] {"getHandle", "getWorldServer"};
  }

  /** 玩家实体的服务端字段/方法。 */
  public String[] entityServer() {
    return new String[] {"server", "getServer", "minecraftServer"};
  }

  /** 维度字段, 用于把玩家放进指定世界。 */
  public String[] entityLevel() {
    return new String[] {"level", "getLevel", "serverLevel"};
  }

  /** 玩家列表插入入口。 */
  public String[] placePlayer() {
    return new String[] {"placeNewPlayer", "addPlayer", "onPlayerJoin"};
  }

  /** 玩家列表移除入口。 */
  public String[] removePlayer() {
    return new String[] {"remove", "removePlayer"};
  }

  /** 按名字查在线玩家。 */
  public String[] playerByName() {
    return new String[] {"getPlayerByName", "getPlayer", "lookupByName"};
  }

  /** 玩家实体 -> Bukkit 实体。 */
  public String[] bukkitEntity() {
    return new String[] {"getBukkitEntity", "getBukkitEntity0"};
  }

  /** 玩家档案。 */
  public String[] gameProfile() {
    return new String[] {"getGameProfile", "getProfile", "profile"};
  }

  /** 坐标设置。 */
  public String[] setPos() {
    return new String[] {"setPos", "setPosition", "absMoveTo"};
  }

  /** 视角设置。 */
  public String[] setRotation() {
    return new String[] {"setYRot", "setRotation"};
  }

  /** 记录一次探测命中, 便于 /bot debug 打出来。 */
  void note(String symbol, String winner) {
    resolved.put(symbol, winner);
  }

  /** 已命中的符号快照。 */
  public Map<String, String> resolved() {
    return Map.copyOf(resolved);
  }

  @Override
  public String toString() {
    return "SpigotSymbols[" + version + ", resolved=" + resolved.size() + "]";
  }
}
