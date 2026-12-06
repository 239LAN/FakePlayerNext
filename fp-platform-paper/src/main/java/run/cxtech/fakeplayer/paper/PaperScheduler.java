/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.paper;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import run.cxtech.fakeplayer.api.Scheduler;

/**
 * Paper 调度实现: 直接用 Paper 的区域调度器 API。
 *
 * <p>Paper 虽然只有一个主线程, 但它的 RegionScheduler / EntityScheduler 语义与 Folia 一致, 走同一套代码, 到 Folia 只换实现细节而不用改调用方。
 */
public final class PaperScheduler implements Scheduler {

  private final Plugin plugin;

  public PaperScheduler(Plugin plugin) {
    this.plugin = plugin;
  }

  @Override
  public void global(Runnable task) {
    if (Bukkit.isPrimaryThread()) {
      task.run();
      return;
    }
    Bukkit.getGlobalRegionScheduler().execute(plugin, task);
  }

  @Override
  public void atEntity(UUID entityId, Runnable task) {
    Entity entity = Bukkit.getEntity(entityId);
    if (entity == null) {
      global(task);
      return;
    }
    entity.getScheduler().run(plugin, t -> task.run(), null);
  }

  @Override
  public void atChunk(String world, int chunkX, int chunkZ, Runnable task) {
    World w = resolveWorld(world);
    if (w == null) {
      global(task);
      return;
    }
    if (Bukkit.isOwnedByCurrentRegion(w, chunkX, chunkZ)) {
      task.run();
      return;
    }
    Bukkit.getRegionScheduler().execute(plugin, w, chunkX, chunkZ, task);
  }

  @Override
  public void repeating(long periodTicks, Runnable task) {
    Bukkit.getGlobalRegionScheduler()
        .runAtFixedRate(plugin, t -> task.run(), Math.max(1L, periodTicks), Math.max(1L, periodTicks));
  }

  @Override
  public void async(Runnable task) {
    Bukkit.getAsyncScheduler().runNow(plugin, t -> task.run());
  }

  @Override
  public boolean ownsEntity(UUID entityId) {
    Entity entity = Bukkit.getEntity(entityId);
    return entity != null && Bukkit.isOwnedByCurrentRegion(entity);
  }

  @Override
  public long currentTick() {
    return Bukkit.getCurrentTick();
  }

  /**
   * 按世界名解析世界。
   *
   * <p>登记表与存档里存的是维度全键(minecraft:overworld), 而 Bukkit.getWorld 只认服务端口径的世界名
   * (world)。只按名字找不到时退回全局线程看起来「没报错」, 但在区域化服务端上等于在错误的线程里
   * 写世界, 创建假人会直接抛 NullPointerException —— 第十五轮的还原就是这么失败的。
   */
  private static World resolveWorld(String name) {
    World direct = Bukkit.getWorld(name);
    if (direct != null) {
      return direct;
    }
    String key = run.cxtech.fakeplayer.bot.WorldKey.normalize(name);
    for (World candidate : Bukkit.getWorlds()) {
      if (candidate.getKey().toString().equalsIgnoreCase(key)
          || candidate.getName().equalsIgnoreCase(name)
          || ("minecraft:" + candidate.getName()).equalsIgnoreCase(key)) {
        return candidate;
      }
    }
    return null;
  }
}
