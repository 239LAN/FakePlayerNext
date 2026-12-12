/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.folia;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.BotExtras;
import run.cxtech.fakeplayer.api.BotStatus;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.WorldKey;
import run.cxtech.fakeplayer.core.FakePlayerCore;
import run.cxtech.fakeplayer.ui.SettingsMenu;

/**
 * Folia / Lophine 侧的玩家语义实现。
 *
 * <p>与 Paper 版只差两处, 但都必须差:
 *
 * <ol>
 *   <li>传送走 teleportAsync: 区域化服务端上目标位置可能属于另一条区域线程, 同步传送会被线程检查拦下来。
 *   <li>代执行命令投到全局线程: dispatchCommand 会碰命令注册表, 不该在某个区域线程上直接调。
 * </ol>
 */
final class FoliaExtras implements BotExtras {

  private final Plugin plugin;
  private final FakePlayerCore core;
  private final SettingsMenu settingsMenu;
  private final FoliaScheduler scheduler;

  FoliaExtras(Plugin plugin, FakePlayerCore core, FoliaScheduler scheduler) {
    this.plugin = plugin;
    this.core = core;
    this.settingsMenu = new SettingsMenu(plugin, core);
    this.scheduler = scheduler;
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
        bot.onlineTicks(scheduler.currentTick()));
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
    // 区域化服务端上背包只能由持有该实体区域的线程读, 命令线程未必是那条线程,
    // 直接读会被线程检查拦下。改成回调式返回值之前, 这里明确回「当前平台不支持」,
    // 而不是抛异常或者抛到主线程之外。
    return null;
  }

  @Override
  public int drop(Bot bot, int mode) {
    // 同上: 丢物品要读背包算件数, 拿不到同步结果就不假装成功。
    return -1;
  }

  @Override
  public boolean swapHands(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    core.scheduler()
        .atEntity(
            bot.id(),
            () -> {
              Player self = player(bot);
              if (self == null || !self.isOnline()) {
                return;
              }
              PlayerInventory inv = self.getInventory();
              ItemStack main = inv.getItemInMainHand();
              ItemStack off = inv.getItemInOffHand();
              inv.setItemInMainHand(off);
              inv.setItemInOffHand(main);
            });
    return true;
  }

  @Override
  public int hold(Bot bot, int slot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return -1;
    }
    core.scheduler()
        .atEntity(
            bot.id(),
            () -> {
              Player self = player(bot);
              if (self == null || !self.isOnline()) {
                return;
              }
              // 切手持槽而不是往主手塞副本: 塞副本会凭空多出一件物品。
              self.getInventory().setHeldItemSlot(slot);
            });
    return 1;
  }

  @Override
  public boolean turn(Bot bot, float yaw, float pitch) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    core.scheduler()
        .atEntity(
            bot.id(),
            () -> {
              Player self = player(bot);
              if (self != null && self.isOnline()) {
                // 不能用 setRotation(服务端实现直接抛不支持), 原地重传一次只换朝向。
                Location base = self.getLocation();
                self.teleportAsync(
                    new Location(base.getWorld(), base.getX(), base.getY(), base.getZ(), yaw, pitch));
              }
            });
    return true;
  }

  @Override
  public boolean sleep(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    core.scheduler()
        .atEntity(
            bot.id(),
            () -> {
              Player self = player(bot);
              if (self == null || !self.isOnline()) {
                return;
              }
              Block bed = nearbyBed(self);
              if (bed == null) {
                return;
              }
              // 床被占用、时间不对、周围有怪物都会失败; 区域线程上不能把异常抛出去,
              // 所以这里吞掉失败, 只保证不崩。
              sleepAt(self, bed.getLocation());
            });
    return true;
  }

  @Override
  public boolean wakeup(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    core.scheduler()
        .atEntity(
            bot.id(),
            () -> {
              Player self = player(bot);
              if (self != null && self.isOnline() && self.isSleeping()) {
                wakeUp(self);
              }
            });
    return true;
  }

  /**
   * 世界时间与是否在床上。
   *
   * <p>这两个是只读, 直接从调用线程读 Bukkit 的 Player 就行 —— 核心层只在 tickOne 里问,
   * 那时候手上就是这个人所属的区域线程, 不需要再投递一次任务。
   */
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
    scheduler.global(() -> Bukkit.dispatchCommand(p, command));
    return true;
  }

  /**
   * 放置方块前把物品切到手中。
   *
   * <p>快捷栏里直接切槽; 只在背包里时把它和手持槽互换, 不复制物品 —— 复制会让服主看见凭空多出来的方块。
   * 物品 id 交给 Bukkit 的 Material 解析, 带不带命名空间都能认。
   */
  @Override
  public int holdItem(Bot bot, String itemId) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return -1;
    }
    org.bukkit.Material want = org.bukkit.Material.matchMaterial(itemId);
    if (want == null || want.isAir() || !want.isBlock()) {
      return -2;
    }
    PlayerInventory inv = p.getInventory();
    for (int slot = 0; slot < 9; slot++) {
      ItemStack it = inv.getItem(slot);
      if (it != null && it.getType() == want) {
        inv.setHeldItemSlot(slot);
        return slot;
      }
    }
    for (int slot = 9; slot < inv.getSize(); slot++) {
      ItemStack it = inv.getItem(slot);
      if (it == null || it.getType() != want) {
        continue;
      }
      int held = inv.getHeldItemSlot();
      ItemStack old = inv.getItem(held);
      inv.setItem(held, it);
      inv.setItem(slot, old);
      return held;
    }
    return -3;
  }

  /** 读方块 id, 供放置之后复核; 读不到返回 null。 */
  @Override
  public String blockAt(Bot bot, int x, int y, int z) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return null;
    }
    try {
      return p.getWorld().getBlockAt(x, y, z).getType().getKey().toString();
    } catch (RuntimeException e) {
      return null;
    }
  }

  @Override
  public boolean reload() {
    try {
      plugin.reloadConfig();
      core.settings(FoliaConfig.settings(plugin.getConfig()));
      core.policy(
          new run.cxtech.fakeplayer.config.PermissionPolicy(FoliaConfig.permissions(plugin.getConfig())));
      core.remote(FoliaConfig.scripts(plugin.getConfig()));
      core.messages().override(FoliaConfig.messages(plugin.getConfig()));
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

  // ===== 第十六轮: 设置菜单与六项自动化 =====

  /** 界面组件: 插件入口把它注册成事件监听器, 与这里的 open() 用同一个实例。 */
  SettingsMenu menuComponent() {
    return settingsMenu;
  }


  @Override
  public List<String> hotbar(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return null;
    }
    PlayerInventory inv = p.getInventory();
    List<String> out = new ArrayList<>(9);
    for (int slot = 0; slot < 9; slot++) {
      ItemStack item = inv.getItem(slot);
      out.add(
          item == null || item.getType().isAir() || item.getAmount() <= 0
              ? null
              : item.getType().getKey().toString());
    }
    return out;
  }

  @Override
  public int restock(Bot bot, List<String> last) {
    Player p = player(bot);
    if (p == null || !p.isOnline() || last == null) {
      return -1;
    }
    PlayerInventory inv = p.getInventory();
    int size = inv.getSize();
    int moved = 0;
    for (int slot = 0; slot < 9 && slot < last.size(); slot++) {
      String want = last.get(slot);
      ItemStack cur = inv.getItem(slot);
      boolean empty = cur == null || cur.getType().isAir() || cur.getAmount() <= 0;
      if (!empty && !wornOut(cur)) {
        continue;
      }
      if (empty && want == null) {
        continue;
      }
      if (!empty) {
        want = cur.getType().getKey().toString();
      }
      int found = -1;
      for (int s = 9; s < size; s++) {
        ItemStack spare = inv.getItem(s);
        if (spare == null || spare.getType().isAir() || spare.getAmount() <= 0) {
          continue;
        }
        if (!spare.getType().getKey().toString().equals(want) || wornOut(spare)) {
          continue;
        }
        found = s;
        break;
      }
      if (found < 0) {
        continue;
      }
      ItemStack spare = inv.getItem(found).clone();
      inv.setItem(slot, spare);
      // 磨坏的那一件换到背包里, 不直接删: 补货不该顺带销毁物品。
      inv.setItem(found, empty ? null : cur);
      moved++;
    }
    return moved;
  }

  /** 耐久只剩最后一点(下一次使用就会碎)算磨坏; 非工具永远不算。 */
  private static boolean wornOut(ItemStack stack) {
    try {
      int max = stack.getType().getMaxDurability();
      if (max <= 0) {
        return false;
      }
      ItemMeta meta = stack.getItemMeta();
      if (!(meta instanceof Damageable damageable)) {
        return false;
      }
      return damageable.getDamage() >= max - 1;
    } catch (Throwable ignored) {
      // 某个版本把这两个入口挪了位置: 判断不了就当没磨损, 只保留「用尽补货」。
      return false;
    }
  }

  @Override
  public boolean feed(Bot bot) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    // 饥饿值、饱和度回满, 疲劳度清零: 原版只有在饥饿值低于 20 或疲劳度累积时才会掉饱食。
    p.setFoodLevel(20);
    p.setSaturation(20.0f);
    p.setExhaustion(0.0f);
    return true;
  }

  @Override
  public int give(Bot bot, String material, int amount) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return -1;
    }
    Material m = Material.matchMaterial(material);
    if (m == null) {
      return 0;
    }
    ItemStack stack = new ItemStack(m, Math.max(1, amount));
    int before = stack.getAmount();
    int remain = 0;
    for (ItemStack rest : p.getInventory().addItem(stack).values()) {
      remain += rest.getAmount();
      // 背包塞不下就掉在脚下, 不静默吞掉。
      p.getWorld().dropItemNaturally(p.getLocation(), rest);
    }
    return before - remain;
  }

  @Override
  public boolean nearWater(Bot bot, int radius) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    Location base = p.getLocation();
    World world = base.getWorld();
    int bx = base.getBlockX();
    int by = base.getBlockY();
    int bz = base.getBlockZ();
    for (int dx = -radius; dx <= radius; dx++) {
      for (int dz = -radius; dz <= radius; dz++) {
        for (int dy = -2; dy <= 2; dy++) {
          if (world.getBlockAt(bx + dx, by + dy, bz + dz).getType() == Material.WATER) {
            return true;
          }
        }
      }
    }
    return false;
  }

  @Override
  public boolean simulationDistance(Bot bot, int chunks) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return false;
    }
    try {
      // 0 = 跟随服务器: 把世界默认值再写回去。
      int value = chunks <= 0 ? p.getWorld().getSimulationDistance() : chunks;
      p.setSimulationDistance(value);
      // 回读一行: 命令层只能看到我们记的值, 这里读实体上的真实字段, 两者对上才算真生效。
      core.log().info(
          "模拟距离: 假人 " + bot.name() + " 请求 " + value + " 回读 " + p.getSimulationDistance());
      return true;
    } catch (Throwable unsupported) {
      // Spigot 系没有 per-player 模拟距离, 老 Paper 也没有这个方法: 说实话, 不假装设上了。
      return false;
    }
  }

  @Override
  public boolean menu(Bot bot, Actor actor) {
    if (!(actor instanceof FoliaActor fa) || fa.player() == null) {
      return false;
    }
    // 开界面必须在玩家自己的区域线程上: 命令是投到假人区域执行的, 那里不属于这个玩家。
    Player viewer = fa.player();
    scheduler.atEntity(viewer.getUniqueId(), () -> settingsMenu.open(bot, viewer));
    return true;
  }

  @Override
  public int pickupNearby(Bot bot, double radius) {
    Player p = player(bot);
    if (p == null || !p.isOnline()) {
      return -1;
    }
    int taken = 0;
    for (Entity entity : p.getNearbyEntities(radius, radius, radius)) {
      if (!(entity instanceof Item item) || item.isDead() || item.getPickupDelay() > 0) {
        continue;
      }
      ItemStack stack = item.getItemStack();
      if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
        continue;
      }
      int before = stack.getAmount();
      int remain = 0;
      for (ItemStack rest : p.getInventory().addItem(stack.clone()).values()) {
        remain += rest.getAmount();
      }
      taken += before - remain;
      if (remain <= 0) {
        // 全收下才移除实体: 背包塞不下时留在地上, 不静默吞掉。
        item.remove();
      } else {
        stack.setAmount(remain);
        item.setItemStack(stack);
      }
    }
    return taken;
  }
}
