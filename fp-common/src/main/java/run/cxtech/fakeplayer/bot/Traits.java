/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bot;

import java.util.Map;

/**
 * 假人的运行期属性, 对应命令 <code>fp set</code> 与设置菜单。
 *
 * <p>与 {@link Bot} 的其余字段分开放, 是因为这一批属性有共同点: 都能被平台层一次性重新贴回实体,
 * 也都需要跟着假人一起落盘。放在一个对象里, 生成存档与还原存档各写一遍就够, 不用每加一项就改两处。
 *
 * <p>默认值取原版玩家的实际表现: 可受伤、有碰撞、能拾取、不发光、不隐身、不飞行、步行速度 0.2;
 * 六项自动化(无限饱食、自动补货、自动钓鱼等)默认全关, 因为它们是假人比玩家多出来的行为。
 */
public final class Traits {

  /** 原版玩家步行速度(格/tick), 也是「没改过」的判据。 */
  public static final float DEFAULT_WALK_SPEED = 0.2f;

  /** 模拟距离的合法下界(区块); 原版 per-player 模拟距离最小 2。 */
  public static final int MIN_SIMULATION_DISTANCE = 2;

  /** 模拟距离的合法上界(区块); 与原版客户端设置上限一致。 */
  public static final int MAX_SIMULATION_DISTANCE = 32;

  /** 模拟距离「跟随服务器」: 不下发 per-player 设置, 用服务端默认值。 */
  public static final int SIMULATION_FOLLOW_SERVER = 0;

  private volatile boolean invulnerable;
  private volatile boolean collidable = true;
  private volatile boolean glowing;
  private volatile boolean invisible;
  private volatile boolean flying;
  private volatile float walkSpeed = DEFAULT_WALK_SPEED;

  /** 能否拾取掉落物; 关掉之后由平台层拦下拾取事件, 不是把物品再丢出去。 */
  private volatile boolean pickup = true;

  /** 无限饱食: 每秒把饥饿值与消耗补回满值。 */
  private volatile boolean infiniteFood;

  /** 自动补货: 热键栏里的工具磨坏、物品用尽时, 从背包里换一份新的上来。 */
  private volatile boolean autoRestock;

  /** 自动钓鱼: 手上有鱼竿、身边有水时, 自己抛竿、等一会儿、收竿拿鱼。 */
  private volatile boolean autoFish;

  /** 模拟距离(区块); 0 表示跟随服务器。 */
  private volatile int simulationDistance = SIMULATION_FOLLOW_SERVER;

  public boolean invulnerable() { return invulnerable; }
  public void invulnerable(boolean v) { this.invulnerable = v; }

  public boolean collidable() { return collidable; }
  public void collidable(boolean v) { this.collidable = v; }

  public boolean glowing() { return glowing; }
  public void glowing(boolean v) { this.glowing = v; }

  public boolean invisible() { return invisible; }
  public void invisible(boolean v) { this.invisible = v; }

  public boolean flying() { return flying; }
  public void flying(boolean v) { this.flying = v; }

  public boolean pickup() { return pickup; }
  public void pickup(boolean v) { this.pickup = v; }

  public boolean infiniteFood() { return infiniteFood; }
  public void infiniteFood(boolean v) { this.infiniteFood = v; }

  public boolean autoRestock() { return autoRestock; }
  public void autoRestock(boolean v) { this.autoRestock = v; }

  public boolean autoFish() { return autoFish; }
  public void autoFish(boolean v) { this.autoFish = v; }

  public int simulationDistance() { return simulationDistance; }

  /** 模拟距离; 传 {@link #SIMULATION_FOLLOW_SERVER} 表示跟随服务器, 其余按 2 到 32 截断。 */
  public void simulationDistance(int chunks) {
    if (chunks <= SIMULATION_FOLLOW_SERVER) {
      this.simulationDistance = SIMULATION_FOLLOW_SERVER;
      return;
    }
    this.simulationDistance =
        Math.max(MIN_SIMULATION_DISTANCE, Math.min(chunks, MAX_SIMULATION_DISTANCE));
  }

  public float walkSpeed() { return walkSpeed; }

  /** 步行速度, 按原版上限截到 0.05 到 1.0; 传进来 0 或负数按 0.05 处理。 */
  public void walkSpeed(float v) {
    this.walkSpeed = v < 0.05f ? 0.05f : Math.min(v, 1.0f);
  }

  /** 是否有任何一项偏离默认值, 用于 status 与日志里判断「有没有被改过」。 */
  public boolean changed() {
    return invulnerable
        || !collidable
        || glowing
        || invisible
        || flying
        || !pickup
        || infiniteFood
        || autoRestock
        || autoFish
        || simulationDistance != SIMULATION_FOLLOW_SERVER
        || walkSpeed != DEFAULT_WALK_SPEED;
  }

  /** 写进存档。键名短, 但和命令里的属性名对得上, 手改文件时不会一头雾水。 */
  public void write(Map<String, String> out) {
    out.put("invulnerable", invulnerable ? "1" : "0");
    out.put("collidable", collidable ? "1" : "0");
    out.put("glowing", glowing ? "1" : "0");
    out.put("invisible", invisible ? "1" : "0");
    out.put("flying", flying ? "1" : "0");
    out.put("pickup", pickup ? "1" : "0");
    out.put("infinite-food", infiniteFood ? "1" : "0");
    out.put("auto-restock", autoRestock ? "1" : "0");
    out.put("auto-fish", autoFish ? "1" : "0");
    out.put("simulation-distance", String.valueOf(simulationDistance));
    out.put("walk-speed", String.valueOf(walkSpeed));
  }

  /** 从存档还原; 缺字段保持默认值, 值坏了也不抛异常 —— 存档是外部文件, 不能信。 */
  public void read(Map<String, String> in) {
    if (in == null) {
      return;
    }
    this.invulnerable = bool(in.get("invulnerable"), invulnerable);
    this.collidable = bool(in.get("collidable"), collidable);
    this.glowing = bool(in.get("glowing"), glowing);
    this.invisible = bool(in.get("invisible"), invisible);
    this.flying = bool(in.get("flying"), flying);
    this.pickup = bool(in.get("pickup"), pickup);
    this.infiniteFood = bool(in.get("infinite-food"), infiniteFood);
    this.autoRestock = bool(in.get("auto-restock"), autoRestock);
    this.autoFish = bool(in.get("auto-fish"), autoFish);
    String distance = in.get("simulation-distance");
    if (distance != null) {
      try {
        simulationDistance(Integer.parseInt(distance.trim()));
      } catch (NumberFormatException ignored) {
        // 坏值保持跟随服务器
      }
    }
    String speed = in.get("walk-speed");
    if (speed != null) {
      try {
        walkSpeed(Float.parseFloat(speed));
      } catch (NumberFormatException ignored) {
        // 坏值保持默认速度
      }
    }
  }

  private static boolean bool(String raw, boolean def) {
    if (raw == null) {
      return def;
    }
    if ("1".equals(raw) || "true".equalsIgnoreCase(raw)) {
      return true;
    }
    if ("0".equals(raw) || "false".equalsIgnoreCase(raw)) {
      return false;
    }
    return def;
  }
}
