/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import run.cxtech.fakeplayer.api.BotExtras;
import run.cxtech.fakeplayer.api.BotStatus;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.WorldKey;
import run.cxtech.fakeplayer.core.FakePlayerCore;

/**
 * Paper 侧的玩家语义实现。
 *
 * <p>只碰 org.bukkit 这一层: 假人在 Bukkit 眼里就是普通玩家, 拿 Player 就能做状态、击杀、传送、姿态、发言、执行命令。
 * 因此八个 NMS 变体一行都不用改, 版本升级也不会碰到这里。
 */
final class PaperExtras implements BotExtras {

  private final Plugin plugin;
  private final FakePlayerCore core;

  PaperExtras(Plugin plugin, FakePlayerCore core) {
    this.plugin = plugin;
    this.core = core;
  }


  /**
   * 按世界名解析世界。
   *
   * <p>登记表里存的是维度全键(minecraft:overworld), 而 Bukkit.getWorld 只认服务端口径的世界名(world),
   * 两边写法都对得上才不至于「传送失败」。名字、命名空间键、去掉命名空间的键三种写法都试一遍。
   */
  private static World resolveWorld(String name) {
    World direct = Bukkit.getWorld(name);
    if (direct != null) {
      return direct;
    }
    String key = WorldKey.normalize(name);
    for (World candidate : Bukkit.getWorlds()) {
      if (candidate.getKey().toString().equalsIgnoreCase(key)
          || candidate.getName().equalsIgnoreCase(name)
          || ("minecraft:" + candidate.getName()).equalsIgnoreCase(key)) {
        return candidate;
      }
    }
    return null;
  }

  private Player player(Bot bot) {
    return bot == null ? null : Bukkit.getPlayer(bot.id());
  }

  @Override
  public BotStatus status(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return null;
    }
    Location l = p.getLocation();
    return new BotStatus(
        p.getName(),
        l.getWorld().getKey().toString(),
        l.getX(),
        l.getY(),
        l.getZ(),
        l.getYaw(),
        l.getPitch(),
        p.getHealth(),
        p.getMaxHealth(),
        p.getFoodLevel(),
        p.getLevel(),
        p.getPing(),
        p.getGameMode().name(),
        p.isDead(),
        p.isSneaking(),
        p.isSprinting(),
        bot.onlineTicks(core.scheduler().currentTick()));
  }

  @Override
  public boolean kill(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.setHealth(0.0D);
    return true;
  }

  @Override
  public boolean teleport(
      Bot bot, String world, double x, double y, double z, float yaw, float pitch) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    World w = resolveWorld(world);
    if (w == null) {
      return false;
    }
    // 假人的连接是桩, 不会回传送确认包; 同步 teleport 会一直卡在「等待确认」并返回 false。
    // teleportAsync 不依赖确认包, 服务端侧直接落位, 跨世界也走同一条路径。
    p.teleportAsync(new Location(w, x, y, z, yaw, pitch));
    return true;
  }

  @Override
  public boolean sneak(Bot bot, boolean on) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.setSneaking(on);
    return true;
  }

  @Override
  public boolean sprint(Bot bot, boolean on) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.setSprinting(on);
    return true;
  }

  @Override
  public boolean jump(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    Vector v = p.getVelocity();
    p.setVelocity(new Vector(v.getX(), 0.42D, v.getZ()));
    return true;
  }

  @Override
  public List<String> inventory(Bot bot, boolean ender) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return null;
    }
    Inventory inv = ender ? p.getEnderChest() : p.getInventory();
    List<String> lines = new ArrayList<>();
    ItemStack[] contents = inv.getContents();
    for (int slot = 0; slot < contents.length; slot++) {
      ItemStack item = contents[slot];
      if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
        continue;
      }
      lines.add("[" + slot + "] " + itemName(item) + " x" + item.getAmount());
    }
    return lines;
  }

  @Override
  public int drop(Bot bot, int mode) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return -1;
    }
    PlayerInventory inv = p.getInventory();
    if (mode == 2) {
      int dropped = 0;
      ItemStack[] contents = inv.getContents();
      for (int slot = 0; slot < contents.length; slot++) {
        ItemStack item = contents[slot];
        if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
          continue;
        }
        dropped += item.getAmount();
        p.getWorld().dropItemNaturally(p.getLocation(), item.clone());
        contents[slot] = null;
      }
      inv.setContents(contents);
      return dropped;
    }
    ItemStack hand = inv.getItemInMainHand();
    if (hand == null || hand.getType().isAir() || hand.getAmount() <= 0) {
      return 0;
    }
    int amount = mode == 1 ? hand.getAmount() : 1;
    ItemStack drop = hand.clone();
    drop.setAmount(amount);
    p.getWorld().dropItemNaturally(p.getLocation(), drop);
    int left = hand.getAmount() - amount;
    if (left <= 0) {
      inv.setItemInMainHand(null);
    } else {
      hand.setAmount(left);
      inv.setItemInMainHand(hand);
    }
    return amount;
  }

  @Override
  public boolean swapHands(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    PlayerInventory inv = p.getInventory();
    ItemStack main = inv.getItemInMainHand();
    ItemStack off = inv.getItemInOffHand();
    inv.setItemInMainHand(off);
    inv.setItemInOffHand(main);
    return true;
  }

  @Override
  public int hold(Bot bot, int slot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return -1;
    }
    PlayerInventory inv = p.getInventory();
    ItemStack item = inv.getItem(slot);
    if (item == null || item.getType().isAir()) {
      return 0;
    }
    // 切手持槽而不是往主手塞一份副本: 塞副本会凭空多出一件物品。
    inv.setHeldItemSlot(slot);
    return 1;
  }

  @Override
  public boolean turn(Bot bot, float yaw, float pitch) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    // 不能走 Player#setRotation: CraftPlayer 直接抛 UnsupportedOperationException(「Consider teleporting instead」)。
    // 原地重传一次最稳, 位置不变只换朝向; 用 teleportAsync 是因为假人的连接桩不回传送确认包。
    Location base = p.getLocation();
    p.teleportAsync(new Location(base.getWorld(), base.getX(), base.getY(), base.getZ(), yaw, pitch));
    return true;
  }

  @Override
  public boolean sleep(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    Block bed = nearbyBed(p);
    if (bed == null) {
      return false;
    }
    sleepAt(p, bed.getLocation());
    return p.isSleeping();
  }

  @Override
  public boolean wakeup(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline() || !p.isSleeping()) {
      return false;
    }
    wakeUp(p);
    return true;
  }

  @Override
  public long dayTime(Bot bot) {
    Player p = player(bot);
    return p == null || !p.isOnline() ? -1L : p.getWorld().getTime();
  }

  @Override
  public boolean sleeping(Bot bot) {
    Player p = player(bot);
    return p != null && p.isOnline() && p.isSleeping();
  }

  /** 脚边 3 格内的床; 用材质名后缀判断, 避免逐个版本枚举 BED 常量。 */
  private static Block nearbyBed(Player p) {
    Location base = p.getLocation();
    for (int dx = -3; dx <= 3; dx++) {
      for (int dy = -1; dy <= 2; dy++) {
        for (int dz = -3; dz <= 3; dz++) {
          Block block =
              base
                  .getWorld()
                  .getBlockAt(base.getBlockX() + dx, base.getBlockY() + dy, base.getBlockZ() + dz);
          if (block.getType().name().endsWith("_BED")) {
            return block;
          }
        }
      }
    }
    return null;
  }

  /**
   * 上床。
   *
   * <p>HumanEntity#sleep 在 1.20 之后多了一个 force 参数, 而平台层要同时在 1.18.2 与 26.x 上加载,
   * 编译期只能挑一个签名; 这里按「两参优先、一参兜底」反射调用, 只在上床这一条命令里用, 不是热路径。
   */
  private static void sleepAt(Player p, Location bed) {
    try {
      Player.class.getMethod("sleep", Location.class, boolean.class).invoke(p, bed, Boolean.TRUE);
      return;
    } catch (ReflectiveOperationException ignored) {
      // 老版本没有两参重载, 走下面的单参
    }
    try {
      Player.class.getMethod("sleep", Location.class).invoke(p, bed);
    } catch (ReflectiveOperationException ignored) {
      // 两个签名都不可用, 当作睡不了
    }
  }

  /** 起床; 同样两个签名择一。 */
  private static void wakeUp(Player p) {
    try {
      Player.class.getMethod("wakeup").invoke(p);
      return;
    } catch (ReflectiveOperationException ignored) {
      // 新版本只剩带参数的
    }
    try {
      Player.class.getMethod("wakeup", boolean.class).invoke(p, Boolean.FALSE);
    } catch (ReflectiveOperationException ignored) {
      // 都不可用, 保持现状
    }
  }

  private static String itemName(ItemStack item) {
    ItemMeta meta = item.getItemMeta();
    if (meta != null && meta.hasDisplayName()) {
      return meta.getDisplayName();
    }
    return item.getType().name().toLowerCase(Locale.ROOT);
  }

  @Override
  public int probe(Bot bot, int x, int y, int z) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return PROBE_UNKNOWN;
    }
    World w = p.getWorld();
    if (y < w.getMinHeight() || y >= w.getMaxHeight()) {
      // 世界上下边界之外按实心处理, 寻路不会把假人算到虚空里去。
      return PROBE_SOLID;
    }
    if (!w.isChunkLoaded(x >> 4, z >> 4)) {
      // 未加载的区块不去加载: 寻路只是想知道能不能走, 顺带把区块全拉起来就太贵了。
      return PROBE_UNKNOWN;
    }
    try {
      return classify(w.getBlockAt(x, y, z));
    } catch (RuntimeException e) {
      // 区域化服务端跨区读取会抛, 当作读不到。
      return PROBE_UNKNOWN;
    }
  }

  /** 方块只分四类: 寻路只关心能不能站、要不要绕。 */
  private static int classify(Block block) {
    String name = block.getType().name();
    if (name.contains("LAVA")
        || "FIRE".equals(name)
        || "SOUL_FIRE".equals(name)
        || "CACTUS".equals(name)
        || "MAGMA_BLOCK".equals(name)
        || "POWDER_SNOW".equals(name)) {
      return PROBE_HAZARD;
    }
    if (name.contains("WATER")) {
      return PROBE_LIQUID;
    }
    return block.isPassable() ? PROBE_OPEN : PROBE_SOLID;
  }

  @Override
  public boolean moveTo(Bot bot, double x, double y, double z, float yaw) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    // 与 teleport 同样的理由: 假人的连接是桩, 同步传送会卡在等确认包上。
    p.teleportAsync(new Location(p.getWorld(), x, y, z, yaw, p.getPitch()));
    return true;
  }

  @Override
  public int mount(Bot bot, java.util.UUID vehicle) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return -1;
    }
    org.bukkit.entity.Entity target = Bukkit.getEntity(vehicle);
    if (target == null || target == p) {
      return 0;
    }
    try {
      return target.addPassenger(p) ? 1 : 0;
    } catch (RuntimeException e) {
      // 跨区域、实体在上车瞬间消失, 都算「上不去」。
      return 0;
    }
  }

  @Override
  public boolean dismount(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline() || !p.isInsideVehicle()) {
      return false;
    }
    p.leaveVehicle();
    return true;
  }

  @Override
  public boolean riding(Bot bot) {
    Player p = player(bot);
    return p != null && p.isOnline() && p.isInsideVehicle();
  }

  @Override
  public boolean invulnerable(Bot bot, boolean on) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.setInvulnerable(on);
    return true;
  }

  @Override
  public boolean collidable(Bot bot, boolean on) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.setCollidable(on);
    return true;
  }

  @Override
  public boolean glowing(Bot bot, boolean on) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.setGlowing(on);
    return true;
  }

  @Override
  public boolean invisible(Bot bot, boolean on) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.setInvisible(on);
    return true;
  }

  @Override
  public boolean flying(Bot bot, boolean on) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    // 顺序不能反: 先撤飞行再撤许可, 否则服务端会把「半空中却不让飞」当成异常状态把人往下拽。
    if (on) {
      p.setAllowFlight(true);
      p.setFlying(true);
    } else {
      p.setFlying(false);
      p.setAllowFlight(false);
    }
    return true;
  }

  @Override
  public boolean walkSpeed(Bot bot, float value) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.setWalkSpeed(value);
    return true;
  }

  @Override
  public boolean say(Bot bot, String text) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    p.chat(text);
    return true;
  }

  @Override
  public boolean command(Bot bot, String command) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    Bukkit.dispatchCommand(p, command);
    return true;
  }

  @Override
  public boolean reload() {
    try {
      plugin.reloadConfig();
      core.settings(PaperConfig.settings(plugin.getConfig()));
      core.messages().override(PaperConfig.messages(plugin.getConfig()));
      return true;
    } catch (RuntimeException e) {
      plugin.getLogger().log(Level.WARNING, "重新加载配置失败", e);
      return false;
    }
  }

  @Override
  public String version() {
    return plugin.getDescription().getVersion();
  }
}
