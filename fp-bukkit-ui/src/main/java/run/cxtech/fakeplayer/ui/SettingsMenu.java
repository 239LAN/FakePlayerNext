/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.core.FakePlayerCore;

/**
 * 每个假人一份的设置菜单(箱子界面)。
 *
 * <p>七项: 实体碰撞、拾取物品、无敌状态、无限饱食、自动补货、自动钓鱼、模拟距离。
 * 前六项是开关, 模拟距离是档位(2/4/6/8/10/12/16/32, 再点一次回到跟随服务器)。
 *
 * <p>三个 Bukkit 系平台(Paper / Spigot / Folia)共用这一份: 里面只出现 org.bukkit 的东西。
 * 点一下改一项, 改完就地重画, 不关界面 —— 关掉再开会闪一下, 连续改几项时很难受。
 *
 * <p>线程模型: 点击事件一定在打开界面的玩家所属线程上; 而假人的实体状态只能在自己所属的区域线程上碰。
 * 所以「改」投到假人的线程, 「重画」投回玩家的线程, 当前线程本来就对的话直接跑, 不绕调度。
 */
public final class SettingsMenu implements Listener {

  /** 27 格(9x3): 中间一行七项, 右下角一个关闭。 */
  private static final int SIZE = 27;

  private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16};

  private static final int CLOSE_SLOT = 22;

  /** 模拟距离的档位; 再点一次从最后一档回到「跟随服务器」。 */
  private static final int[] DISTANCE_STEPS = {2, 4, 6, 8, 10, 12, 16, 32};

  /** 七项的键, 与 fp set 的属性名一致, 顺序与 SLOTS 对应。 */
  private static final String[] KEYS = {
    "collide", "pickup", "invincible", "food", "restock", "fish", "simdistance"
  };

  /** 图标材质名; 取不到就退回纸, 不为了一个图标把整个菜单开不出来。 */
  private static final String[] ICONS = {
    "slime_ball", "hopper", "golden_apple", "cooked_beef", "iron_pickaxe", "fishing_rod", "spyglass"
  };

  private final Plugin plugin;
  private final FakePlayerCore core;

  public SettingsMenu(Plugin plugin, FakePlayerCore core) {
    this.plugin = plugin;
    this.core = core;
  }

  /** 给玩家打开某个假人的菜单。调用方负责保证这是玩家自己的线程。 */
  public void open(Bot bot, Player viewer) {
    MenuHolder holder = new MenuHolder(bot.name());
    Inventory inventory =
        Bukkit.createInventory(holder, SIZE, core.messages().get("menu.title", bot.name()));
    holder.inventory(inventory);
    fill(inventory, bot);
    viewer.openInventory(inventory);
  }

  @EventHandler
  public void onClick(InventoryClickEvent event) {
    if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
      return;
    }
    // 整个界面都不允许拿走东西: 图标只是按钮。
    event.setCancelled(true);
    if (!(event.getWhoClicked() instanceof Player viewer)) {
      return;
    }
    int slot = event.getRawSlot();
    if (slot >= SIZE) {
      return;
    }
    if (slot == CLOSE_SLOT) {
      viewer.closeInventory();
      return;
    }
    String key = keyAt(slot);
    if (key == null) {
      return;
    }
    Bot bot = core.registry().get(holder.botName());
    if (bot == null || !bot.online()) {
      viewer.closeInventory();
      viewer.sendMessage(core.messages().raw("prefix") + core.messages().raw("menu.gone"));
      return;
    }
    Inventory inventory = event.getInventory();
    Runnable apply = () -> toggle(bot, key, viewer);
    if (core.scheduler().ownsEntity(bot.id())) {
      apply.run();
    } else {
      core.scheduler().atEntity(bot.id(), apply);
    }
    // 重画要在玩家自己的线程上: 区域化服务端上玩家的界面不属于假人的区域。
    core.scheduler()
        .atEntity(
            viewer.getUniqueId(),
            () -> {
              if (viewer.getOpenInventory().getTopInventory().equals(inventory)) {
                fill(inventory, bot);
              }
            });
  }

  /**
   * 切换一项。跑在假人的区域线程上。
   *
   * <p>先问平台肯不肯改, 肯改才写进 Bot 并落盘: 平台回 false 说明假人已经下线或这个版本做不到,
   * 那时改了 Bot 只会让界面显示一个并不存在的状态。
   */
  private void toggle(Bot bot, String key, Player viewer) {
    boolean ok;
    if ("simdistance".equals(key)) {
      ok = cycleDistance(bot, viewer);
    } else {
      boolean next = !current(bot, key);
      if ("collide".equals(key)) {
        ok = core.extras().collidable(bot, next);
        if (ok) {
          bot.traits().collidable(next);
        }
      } else if ("invincible".equals(key)) {
        ok = core.extras().invulnerable(bot, next);
        if (ok) {
          bot.traits().invulnerable(next);
        }
      } else if ("food".equals(key)) {
        ok = !next || core.extras().feed(bot);
        if (ok) {
          bot.traits().infiniteFood(next);
        }
      } else if ("pickup".equals(key)) {
        bot.traits().pickup(next);
        ok = true;
      } else if ("restock".equals(key)) {
        bot.traits().autoRestock(next);
        ok = true;
      } else {
        bot.traits().autoFish(next);
        ok = true;
      }
    }
    if (!ok) {
      core.scheduler()
          .atEntity(
              viewer.getUniqueId(),
              () ->
                  viewer.sendMessage(
                      core.messages().raw("prefix") + core.messages().raw("menu.failed")));
      return;
    }
    core.persist(bot);
    core.log().info("菜单: 假人 " + bot.name() + " " + key + "=" + describe(bot, key));
    core.scheduler()
        .atEntity(
            viewer.getUniqueId(),
            () ->
                viewer.sendMessage(
                    core.messages().raw("prefix")
                        + core.messages().get(
                            "set.ok", bot.name(), key, describe(bot, key))));
  }

  /** 模拟距离按档位循环; 平台不支持时不改 Bot 里的值。 */
  private boolean cycleDistance(Bot bot, Player viewer) {
    int current = bot.traits().simulationDistance();
    int next;
    if (current <= 0) {
      next = DISTANCE_STEPS[0];
    } else {
      int index = 0;
      for (int i = 0; i < DISTANCE_STEPS.length; i++) {
        if (DISTANCE_STEPS[i] == current) {
          index = i;
          break;
        }
      }
      next = index + 1 < DISTANCE_STEPS.length ? DISTANCE_STEPS[index + 1] : 0;
    }
    if (!core.extras().simulationDistance(bot, next)) {
      return false;
    }
    bot.traits().simulationDistance(next);
    return true;
  }

  private static String keyAt(int slot) {
    for (int i = 0; i < SLOTS.length; i++) {
      if (SLOTS[i] == slot) {
        return KEYS[i];
      }
    }
    return null;
  }

  /** 当前值: 开关类读 Traits, 模拟距离读档位。 */
  private static boolean current(Bot bot, String key) {
    switch (key) {
      case "collide":
        return bot.traits().collidable();
      case "pickup":
        return bot.traits().pickup();
      case "invincible":
        return bot.traits().invulnerable();
      case "food":
        return bot.traits().infiniteFood();
      case "restock":
        return bot.traits().autoRestock();
      case "fish":
        return bot.traits().autoFish();
      default:
        return false;
    }
  }

  /** 展示值, 与命令层同一套口径。 */
  private String describe(Bot bot, String key) {
    if ("simdistance".equals(key)) {
      int chunks = bot.traits().simulationDistance();
      return chunks <= 0
          ? core.messages().raw("menu.follow")
          : chunks + " " + core.messages().raw("menu.chunks");
    }
    return core.messages().raw(current(bot, key) ? "on" : "off");
  }

  /** 重画整个界面: 七项图标 + 关闭按钮。 */
  private void fill(Inventory inventory, Bot bot) {
    inventory.clear();
    for (int i = 0; i < SLOTS.length; i++) {
      inventory.setItem(SLOTS[i], icon(bot, KEYS[i], ICONS[i]));
    }
    ItemStack close = new ItemStack(iconOf("barrier"));
    ItemMeta meta = close.getItemMeta();
    if (meta != null) {
      meta.setDisplayName(core.messages().raw("menu.close"));
      meta.setLore(new ArrayList<>(Arrays.asList(core.messages().raw("menu.lore.toggle"))));
      close.setItemMeta(meta);
    }
    inventory.setItem(CLOSE_SLOT, close);
  }

  private ItemStack icon(Bot bot, String key, String iconName) {
    ItemStack stack = new ItemStack(iconOf(iconName));
    ItemMeta meta = stack.getItemMeta();
    if (meta == null) {
      return stack;
    }
    boolean on = current(bot, key);
    String label = core.messages().raw("menu.item." + keyLabel(key));
    meta.setDisplayName((on ? "§a" : "§7") + label);
    List<String> lore = new ArrayList<>();
    String state = describe(bot, key);
    // 开关按开/关着色, 模拟距离单用蓝色, 免得「跟随服务器」被涂成红色像是出了问题。
    String colored =
        "simdistance".equals(key) ? "§b" + state : (on ? "§a" : "§c") + state;
    lore.add(core.messages().get("menu.lore.state", colored));
    lore.add(
        core.messages()
            .raw("simdistance".equals(key) ? "menu.lore.simdist" : "menu.lore.toggle"));
    meta.setLore(lore);
    stack.setItemMeta(meta);
    return stack;
  }

  /** 键名到文案键: 只有模拟距离的键是缩写(simdistance -> simdist), 避免文案里出现一长串。 */
  private static String keyLabel(String key) {
    return "simdistance".equals(key) ? "simdist" : key.toLowerCase(Locale.ROOT);
  }

  /** 材质名取不到时退回纸, 免得因为一个版本缺了某个物品就让菜单开不出来。 */
  private static Material iconOf(String name) {
    Material material = Material.matchMaterial(name);
    return material == null ? Material.PAPER : material;
  }
}
