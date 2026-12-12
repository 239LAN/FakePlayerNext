/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.fabric26;

import net.minecraft.util.Prediction;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import run.cxtech.fakeplayer.api.Actor;
import run.cxtech.fakeplayer.api.BotExtras;
import run.cxtech.fakeplayer.api.BotStatus;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.core.FakePlayerCore;

/**
 * Fabric 侧的玩家语义实现。
 *
 * <p>Fabric 没有 Bukkit 那一层, 但假人在服务端眼里就是原版 {@link ServerPlayer}, 所以这一层直接对
 * 原版实体动手, 不需要任何变体代码: 八份 NMS 桥接一行都不用改。
 *
 * <p>三处与原版服务端的能力差如实回「不支持」, 不假装设上了: 图形设置菜单(原版没有服务端可开的箱子界面),
 * 每玩家模拟距离(原版没有这个概念), 碰撞开关(原版实体没有可写开关)。其余全部实现。
 */
final class FabricExtras implements BotExtras {

  private final MinecraftServer server;
  private final FakePlayerCore core;

  FabricExtras(MinecraftServer server, FakePlayerCore core) {
    this.server = server;
    this.core = core;
  }

  private ServerPlayer player(Bot bot) {
    return bot == null ? null : server.getPlayerList().getPlayer(bot.id());
  }

  /**
   * 按世界键解析维度。
   *
   * <p>登记表里存的是维度全键(minecraft:overworld), 命令里也允许只写 overworld / world,
   * 三种写法都试一遍, 免得「传送失败」其实是名字没对上。
   */
  private ServerLevel resolveWorld(String name) {
    if (name == null || name.isEmpty()) {
      return server.overworld();
    }
    String key = name.toLowerCase(java.util.Locale.ROOT);
    String full = key.contains(":") ? key : "minecraft:" + key;
    for (ServerLevel level : server.getAllLevels()) {
      String id = level.dimension().identifier().toString().toLowerCase(java.util.Locale.ROOT);
      String path = level.dimension().identifier().getPath().toLowerCase(java.util.Locale.ROOT);
      if (id.equals(full) || path.equals(key) || ("minecraft:" + path).equals(full)) {
        return level;
      }
    }
    // Bukkit 口径的 "world" 就是主世界
    if ("world".equals(key) || "minecraft:world".equals(full)) {
      return server.overworld();
    }
    return null;
  }

  @Override
  public BotStatus status(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return null;
    }
    return new BotStatus(
        p.getGameProfile().name(),
        p.level().dimension().identifier().toString(),
        p.getX(),
        p.getY(),
        p.getZ(),
        p.getYRot(),
        p.getXRot(),
        p.getHealth(),
        p.getMaxHealth(),
        p.getFoodData().getFoodLevel(),
        p.experienceLevel,
        0, // 假人的连接是桩, 没有真实往返延迟, 这里如实填 0 而不是编一个数
        p.gameMode.getGameModeForPlayer().getName(),
        p.isDeadOrDying(),
        p.isShiftKeyDown(),
        p.isSprinting(),
        bot.onlineTicks(core.scheduler().currentTick()));
  }

  @Override
  public boolean kill(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    // 走正常死亡: 掉落、死亡消息、墓碑重建都跟真人一样。
    p.hurtServer(p.level(), p.damageSources().genericKill(), Float.MAX_VALUE);
    if (!p.isDeadOrDying()) {
      p.setHealth(0.0F);
      p.die(p.damageSources().genericKill());
    }
    return true;
  }

  @Override
  public boolean teleport(
      Bot bot, String world, double x, double y, double z, float yaw, float pitch) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    ServerLevel level = resolveWorld(world);
    if (level == null) {
      return false;
    }
    // 原版 ServerPlayer#teleportTo 直接把位置写进实体并下发位置包; 假人的连接是桩, 包丢了也无所谓,
    // 关键是服务端侧已经落位, 不像 Bukkit 的同步传送会等确认包。
    p.teleportTo(level, x, y, z, java.util.Set.of(), yaw, pitch, false);
    return true;
  }

  @Override
  public boolean sneak(Bot bot, boolean on) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    p.setShiftKeyDown(on);
    return true;
  }

  @Override
  public boolean sprint(Bot bot, boolean on) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    p.setSprinting(on);
    return true;
  }

  @Override
  public boolean jump(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    Vec3 v = p.getDeltaMovement();
    p.setDeltaMovement(v.x, 0.42D, v.z);
    return true;
  }

  @Override
  public List<String> inventory(Bot bot, boolean ender) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return null;
    }
    Inventory inv = p.getInventory();
    net.minecraft.world.Container bag = ender ? p.getEnderChestInventory() : inv;
    List<String> lines = new ArrayList<>();
    for (int slot = 0; slot < bag.getContainerSize(); slot++) {
      ItemStack stack = bag.getItem(slot);
      if (stack == null || stack.isEmpty()) {
        continue;
      }
      lines.add("[" + slot + "] " + itemName(stack) + " x" + stack.getCount());
    }
    return lines;
  }

  @Override
  public int drop(Bot bot, int mode) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return -1;
    }
    Inventory inv = p.getInventory();
    if (mode == 2) {
      int dropped = 0;
      for (int slot = 0; slot < inv.getContainerSize(); slot++) {
        ItemStack stack = inv.getItem(slot);
        if (stack == null || stack.isEmpty()) {
          continue;
        }
        dropped += stack.getCount();
        p.drop(stack.copy(), false, Prediction.PREDICTED);
        inv.setItem(slot, ItemStack.EMPTY);
      }
      return dropped;
    }
    ItemStack hand = inv.getItem(inv.getSelectedSlot());
    if (hand == null || hand.isEmpty()) {
      return 0;
    }
    int amount = mode == 1 ? hand.getCount() : 1;
    ItemStack one = hand.copy();
    one.setCount(amount);
    p.drop(one, false, Prediction.PREDICTED);
    int left = hand.getCount() - amount;
    if (left <= 0) {
      inv.setItem(inv.getSelectedSlot(), ItemStack.EMPTY);
    } else {
      hand.setCount(left);
      inv.setItem(inv.getSelectedSlot(), hand);
    }
    return amount;
  }

  @Override
  public boolean swapHands(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    Inventory inv = p.getInventory();
    ItemStack main = inv.getItem(inv.getSelectedSlot());
    ItemStack off = inv.getItem(40);
    inv.setItem(inv.getSelectedSlot(), off);
    inv.setItem(40, main);
    return true;
  }

  @Override
  public int hold(Bot bot, int slot) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return -1;
    }
    Inventory inv = p.getInventory();
    if (slot < 0 || slot > 8) {
      return 0;
    }
    ItemStack stack = inv.getItem(slot);
    if (stack == null || stack.isEmpty()) {
      return 0;
    }
    inv.setSelectedSlot(slot);
    return 1;
  }

  @Override
  public boolean turn(Bot bot, float yaw, float pitch) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    p.setYRot(yaw);
    p.setXRot(pitch);
    p.setOldPosAndRot();
    return true;
  }

  @Override
  public boolean sleep(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    BlockPos bed = nearbyBed(p);
    if (bed == null) {
      return false;
    }
    p.startSleeping(bed);
    return p.isSleeping();
  }

  @Override
  public boolean wakeup(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null || !p.isSleeping()) {
      return false;
    }
    p.stopSleeping();
    return true;
  }

  @Override
  public long dayTime(Bot bot) {
    ServerPlayer p = player(bot);
    return p == null ? -1L : p.level().getOverworldClockTime();
  }

  @Override
  public boolean sleeping(Bot bot) {
    ServerPlayer p = player(bot);
    return p != null && p.isSleeping();
  }

  /** 脚边 3 格内的床; 按方块类判断, 不逐个枚举颜色。 */
  private static BlockPos nearbyBed(ServerPlayer p) {
    ServerLevel level = p.level();
    BlockPos base = p.blockPosition();
    for (int dx = -3; dx <= 3; dx++) {
      for (int dy = -1; dy <= 2; dy++) {
        for (int dz = -3; dz <= 3; dz++) {
          BlockPos pos = base.offset(dx, dy, dz);
          BlockState state = level.getBlockState(pos);
          if (state.getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
            return pos;
          }
        }
      }
    }
    return null;
  }

  private static String itemName(ItemStack stack) {
    if (stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME) != null) {
      return stack.getHoverName().getString();
    }
    Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
    return id.toString();
  }

  @Override
  public int probe(Bot bot, int x, int y, int z) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return PROBE_UNKNOWN;
    }
    ServerLevel level = p.level();
    if (y < level.getMinY() || y >= level.getMaxY()) {
      // 上下边界之外按实心: 寻路不会把假人算到虚空里去。
      return PROBE_SOLID;
    }
    BlockPos pos = new BlockPos(x, y, z);
    if (!level.hasChunkAt(pos)) {
      // 未加载的区块不去加载: 寻路只想知道能不能走, 顺手把区块全拉起来太贵。
      return PROBE_UNKNOWN;
    }
    return classify(level, pos);
  }

  /** 方块只分四类: 寻路只关心能不能站、要不要绕。 */
  private static int classify(ServerLevel level, BlockPos pos) {
    BlockState state = level.getBlockState(pos);
    if (state.is(Blocks.LAVA)
        || state.is(Blocks.FIRE)
        || state.is(Blocks.SOUL_FIRE)
        || state.is(Blocks.CACTUS)
        || state.is(Blocks.MAGMA_BLOCK)
        || state.is(Blocks.POWDER_SNOW)) {
      return PROBE_HAZARD;
    }
    if (state.getFluidState().is(FluidTags.WATER)) {
      return PROBE_LIQUID;
    }
    return state.getCollisionShape(level, pos).isEmpty() ? PROBE_OPEN : PROBE_SOLID;
  }

  @Override
  public boolean moveTo(Bot bot, double x, double y, double z, float yaw) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    p.teleportTo(p.level(), x, y, z, java.util.Set.of(), yaw, p.getXRot(), false);
    return true;
  }

  @Override
  public int mount(Bot bot, UUID vehicle) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return -1;
    }
    Entity target = null;
    for (ServerLevel level : server.getAllLevels()) {
      Entity found = level.getEntity(vehicle);
      if (found != null) {
        target = found;
        break;
      }
    }
    if (target == null || target == p) {
      return 0;
    }
    try {
      return p.startRiding(target) ? 1 : 0;
    } catch (RuntimeException e) {
      // 实体在上车瞬间消失、已经在骑, 都算上不去。
      return 0;
    }
  }

  @Override
  public boolean dismount(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null || !p.isPassenger()) {
      return false;
    }
    p.stopRiding();
    return true;
  }

  @Override
  public boolean riding(Bot bot) {
    ServerPlayer p = player(bot);
    return p != null && p.isPassenger();
  }

  @Override
  public boolean invulnerable(Bot bot, boolean on) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    p.getAbilities().invulnerable = on;
    p.onUpdateAbilities();
    return true;
  }

  @Override
  public boolean collidable(Bot bot, boolean on) {
    // 原版实体没有可写的碰撞开关(Paper 的 Player#setCollidable 是服务端实现), 如实回不支持。
    return false;
  }

  @Override
  public boolean glowing(Bot bot, boolean on) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    p.setGlowingTag(on);
    return true;
  }

  @Override
  public boolean invisible(Bot bot, boolean on) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    p.setInvisible(on);
    return true;
  }

  @Override
  public boolean flying(Bot bot, boolean on) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    // 顺序不能反: 先撤飞行再撤许可, 否则服务端会把「半空中却不让飞」当异常状态往下拽。
    if (on) {
      p.getAbilities().mayfly = true;
      p.getAbilities().flying = true;
    } else {
      p.getAbilities().flying = false;
      p.getAbilities().mayfly = false;
    }
    p.onUpdateAbilities();
    return true;
  }

  @Override
  public boolean walkSpeed(Bot bot, float value) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    // Bukkit 口径的 0.2 等于原版的 0.1, 这里按 0.5 折算, 让两边的数字含义一致。
    p.getAbilities().setWalkingSpeed(value * 0.5F);
    p.onUpdateAbilities();
    return true;
  }

  @Override
  public boolean say(Bot bot, String text) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    server
        .getPlayerList()
        .broadcastSystemMessage(
            net.minecraft.network.chat.Component.literal("<" + p.getGameProfile().name() + "> " + text),
            false);
    return true;
  }

  @Override
  public boolean command(Bot bot, String command) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    String line = command.startsWith("/") ? command.substring(1) : command;
    server.getCommands().performPrefixedCommand(p.createCommandSourceStack(), line);
    return true;
  }

  /** 放置方块前把物品切到手中: 快捷栏直接切, 背包里与手持槽互换。 */
  @Override
  public int holdItem(Bot bot, String itemId) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return -1;
    }
    String want = itemId.indexOf(':') >= 0 ? itemId : "minecraft:" + itemId;
    Inventory inv = p.getInventory();
    for (int slot = 0; slot < 9; slot++) {
      if (matches(inv.getItem(slot), want)) {
        inv.setSelectedSlot(slot);
        return slot;
      }
    }
    for (int slot = 9; slot < 36; slot++) {
      if (!matches(inv.getItem(slot), want)) {
        continue;
      }
      int held = inv.getSelectedSlot();
      ItemStack old = inv.getItem(held);
      inv.setItem(held, inv.getItem(slot));
      inv.setItem(slot, old);
      return held;
    }
    return -3;
  }

  private static boolean matches(ItemStack stack, String want) {
    return stack != null
        && !stack.isEmpty()
        && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(want);
  }

  /** 读方块 id, 供放置之后复核; 读不到返回 null。 */
  @Override
  public String blockAt(Bot bot, int x, int y, int z) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return null;
    }
    try {
      BlockState state = p.level().getBlockState(new BlockPos(x, y, z));
      return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    } catch (RuntimeException e) {
      return null;
    }
  }

  @Override
  public boolean reload() {
    // Fabric 版没有自己的配置文件, 全部走默认值, 没有可重读的东西。
    return false;
  }

  @Override
  public String version() {
    return FabricLoader.getInstance()
        .getModContainer("fakeplayernext")
        .map(c -> c.getMetadata().getVersion().getFriendlyString())
        .orElse("");
  }

  @Override
  public List<String> hotbar(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return null;
    }
    Inventory inv = p.getInventory();
    List<String> out = new ArrayList<>(9);
    for (int slot = 0; slot < 9; slot++) {
      ItemStack stack = inv.getItem(slot);
      out.add(
          stack == null || stack.isEmpty()
              ? null
              : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }
    return out;
  }

  @Override
  public int restock(Bot bot, List<String> last) {
    ServerPlayer p = player(bot);
    if (p == null || last == null) {
      return -1;
    }
    Inventory inv = p.getInventory();
    int moved = 0;
    for (int slot = 0; slot < 9 && slot < last.size(); slot++) {
      String want = last.get(slot);
      ItemStack cur = inv.getItem(slot);
      boolean empty = cur == null || cur.isEmpty();
      if (!empty && !wornOut(cur)) {
        continue;
      }
      if (empty && want == null) {
        continue;
      }
      if (!empty) {
        want = BuiltInRegistries.ITEM.getKey(cur.getItem()).toString();
      }
      int found = -1;
      for (int s = 9; s < 36; s++) {
        ItemStack spare = inv.getItem(s);
        if (spare == null || spare.isEmpty() || wornOut(spare)) {
          continue;
        }
        if (!BuiltInRegistries.ITEM.getKey(spare.getItem()).toString().equals(want)) {
          continue;
        }
        found = s;
        break;
      }
      if (found < 0) {
        continue;
      }
      ItemStack spare = inv.getItem(found).copy();
      inv.setItem(slot, spare);
      // 磨坏的那件退回背包, 补货不顺带销毁物品。
      inv.setItem(found, empty ? ItemStack.EMPTY : cur);
      moved++;
    }
    return moved;
  }

  /** 耐久只剩最后一点算磨坏; 非工具永远不算。 */
  private static boolean wornOut(ItemStack stack) {
    if (!stack.isDamageableItem()) {
      return false;
    }
    return stack.getDamageValue() >= stack.getMaxDamage() - 1;
  }

  @Override
  public boolean feed(Bot bot) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    p.getFoodData().setFoodLevel(20);
    p.getFoodData().setSaturation(20.0F);
    // 26.3 的 FoodData 去掉了 setExhaustion, 只能往上加。每 tick 把饥饿与饱和重新顶满,
    // 消耗速度(4.0 才掉一格)追不上重置, 效果与设 0 一致。
    return true;
  }

  @Override
  public int give(Bot bot, String material, int amount) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return -1;
    }
    Identifier id =
        Identifier.tryParse(material.indexOf(':') >= 0 ? material : "minecraft:" + material);
    if (id == null) {
      return 0;
    }
    Item item = BuiltInRegistries.ITEM.getValue(id);
    if (item == null || item == Items.AIR) {
      return 0;
    }
    ItemStack stack = new ItemStack(item, Math.max(1, amount));
    int before = stack.getCount();
    boolean all = p.getInventory().add(stack);
    int remain = all ? 0 : stack.getCount();
    if (remain > 0) {
      ItemStack rest = new ItemStack(item, remain);
      // 背包塞不下就掉在脚下, 不静默吞掉。
      p.drop(rest, false, Prediction.PREDICTED);
    }
    return before - remain;
  }

  @Override
  public boolean nearWater(Bot bot, int radius) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return false;
    }
    ServerLevel level = p.level();
    BlockPos base = p.blockPosition();
    for (int dx = -radius; dx <= radius; dx++) {
      for (int dz = -radius; dz <= radius; dz++) {
        for (int dy = -2; dy <= 2; dy++) {
          BlockPos pos = base.offset(dx, dy, dz);
          if (!level.hasChunkAt(pos)) {
            continue;
          }
          if (level.getFluidState(pos).is(FluidTags.WATER)) {
            return true;
          }
        }
      }
    }
    return false;
  }

  @Override
  public boolean simulationDistance(Bot bot, int chunks) {
    // 原版服务端只有全局模拟距离, 没有 per-player 的概念, 如实回不支持。
    return false;
  }

  @Override
  public boolean menu(Bot bot, Actor actor) {
    // 原版服务端没有可给玩家打开的箱子界面(那要自己接管容器点击包), 让命令层退回文字清单。
    return false;
  }

  @Override
  public int pickupNearby(Bot bot, double radius) {
    ServerPlayer p = player(bot);
    if (p == null) {
      return -1;
    }
    ServerLevel level = p.level();
    AABB box = p.getBoundingBox().inflate(radius);
    int taken = 0;
    for (Entity entity : level.getEntities(p, box)) {
      if (!(entity instanceof ItemEntity item) || item.isRemoved() || item.tickCount < 10) {
        continue;
      }
      ItemStack stack = item.getItem();
      if (stack == null || stack.isEmpty()) {
        continue;
      }
      int before = stack.getCount();
      ItemStack copy = stack.copy();
      boolean all = p.getInventory().add(copy);
      int remain = all ? 0 : copy.getCount();
      taken += before - remain;
      if (remain <= 0) {
        // 全收下才移除实体: 塞不下时留在地上。
        item.discard();
      }
    }
    return taken;
  }
}
