/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * 网格 A* 寻路, 只走「能站住」的格子。
 *
 * <p>为什么自己写: 假人是 ServerPlayer, 原版没有给玩家用的寻路(PathNavigation 属于 Mob),
 * Bukkit 也没有寻路 API; 借 Mob 的寻路要先造一个怪物实体再搬家, 代价和风险都比写这一百多行大。
 *
 * <p>约束写在明处:
 *
 * <ul>
 *   <li>不破坏方块、不搭方块、不游泳 —— 水、岩浆、火都按不可走处理, 找不到路就明说找不到。
 *   <li>能上的台阶 1 格, 能下的落差 3 格; 更高的悬崖不走, 免得跳下去摔死。
 *   <li>节点数与水平半径都有上限(配置项), 达到上限就当失败, 不在区域线程上无限搜。
 * </ul>
 *
 * <p>不持有任何平台类型: 方块通行性由调用方以 {@link Probe} 注入, 因此三个平台共用同一份实现。
 */
public final class PathFinder {

  /** 方块通行性探测; 返回值用 BotExtras 的 PROBE_* 常量。 */
  public interface Probe {
    int probe(int x, int y, int z);
  }

  /** 一次搜索结果: 一串落脚点(不含起点), 以及实际展开的节点数(用于回话与性能观测)。 */
  public static final class Result {

    private final int[] xs;
    private final int[] ys;
    private final int[] zs;
    private final int length;
    private final int visited;

    Result(int[] xs, int[] ys, int[] zs, int length, int visited) {
      this.xs = xs;
      this.ys = ys;
      this.zs = zs;
      this.length = length;
      this.visited = visited;
    }

    public int length() {
      return length;
    }

    public int visited() {
      return visited;
    }

    public int x(int i) {
      return xs[i];
    }

    public int y(int i) {
      return ys[i];
    }

    public int z(int i) {
      return zs[i];
    }

    /** 摊平成 x,y,z 三元组, 直接交给行走动作。 */
    public double[] flatten() {
      double[] out = new double[length * 3];
      for (int i = 0; i < length; i++) {
        out[i * 3] = xs[i] + 0.5d;
        out[i * 3 + 1] = ys[i];
        out[i * 3 + 2] = zs[i] + 0.5d;
      }
      return out;
    }
  }

  /** 能一次抬多高。 */
  private static final int MAX_UP = 1;

  /** 能一次落多深; 再深就不走了, 免得摔死。 */
  private static final int MAX_DROP = 3;

  /** 竖直方向相对起点的活动范围。 */
  private static final int MAX_VERTICAL = 8;

  private static final int UNKNOWN = -1;
  private static final int OPEN = 0;
  private static final int SOLID = 1;

  private PathFinder() {}

  /**
   * 求一条从起点到终点的路。
   *
   * @return null 表示找不到(或超出节点/半径上限), 此时调用方应回话说明原因
   */
  public static Result find(
      Probe probe,
      int sx,
      int sy,
      int sz,
      int gx,
      int gy,
      int gz,
      int maxNodes,
      int maxDistance) {
    Map<Long, Integer> blocks = new HashMap<>(256);
    if (!standable(blocks, probe, gx, gy, gz)) {
      // 终点站不住的情况很多: 坐标给到了墙里、给到了半空。上下各让一格再试,
      // 比直接回「找不到路」有用得多。
      if (standable(blocks, probe, gx, gy + 1, gz)) {
        gy = gy + 1;
      } else if (standable(blocks, probe, gx, gy - 1, gz)) {
        gy = gy - 1;
      } else {
        return null;
      }
    }
    if (sx == gx && sy == gy && sz == gz) {
      return new Result(new int[0], new int[0], new int[0], 0, 0);
    }

    PriorityQueue<Node> open = new PriorityQueue<>();
    Map<Long, Double> best = new HashMap<>(512);
    Map<Long, Long> parent = new HashMap<>(512);

    long startKey = key(sx, sy, sz);
    long goalKey = key(gx, gy, gz);
    Node start = new Node(sx, sy, sz, 0.0d, heuristic(sx, sy, sz, gx, gy, gz, 0.0d), startKey);
    open.add(start);
    best.put(startKey, 0.0d);

    int visited = 0;
    int maxSq = maxDistance * maxDistance;

    while (!open.isEmpty()) {
      Node cur = open.poll();
      Double known = best.get(cur.key);
      if (known != null && cur.g > known + 1e-6) {
        continue;
      }
      visited++;
      if (cur.key == goalKey) {
        return reconstruct(parent, cur, visited);
      }
      if (visited >= maxNodes) {
        break;
      }

      for (int dx = -1; dx <= 1; dx++) {
        for (int dz = -1; dz <= 1; dz++) {
          if (dx == 0 && dz == 0) {
            continue;
          }
          int nx = cur.x + dx;
          int nz = cur.z + dz;
          int ox = nx - sx;
          int oz = nz - sz;
          if (ox * ox + oz * oz > maxSq) {
            continue;
          }
          for (int dy = MAX_UP; dy >= -MAX_DROP; dy--) {
            int ny = cur.y + dy;
            if (Math.abs(ny - sy) > MAX_VERTICAL) {
              continue;
            }
            if (!standable(blocks, probe, nx, ny, nz)) {
              continue;
            }
            if (dx != 0 && dz != 0 && !cornerClear(blocks, probe, cur, dx, dz, ny)) {
              continue;
            }
            double step = dx != 0 && dz != 0 ? 1.41421356d : 1.0d;
            if (dy > 0) {
              step += 0.6d;
            } else if (dy < 0) {
              step += 0.3d * -dy;
            }
            long nk = key(nx, ny, nz);
            double ng = cur.g + step;
            Double old = best.get(nk);
            if (old != null && old <= ng + 1e-6) {
              continue;
            }
            best.put(nk, ng);
            parent.put(nk, cur.key);
            open.add(new Node(nx, ny, nz, ng, ng + heuristic(nx, ny, nz, gx, gy, gz, 0.0d), nk));
            // 每一列只取第一个能站的落脚点: 同一列的更低处一定是继续往下掉, 没必要再展开。
            break;
          }
        }
      }
    }
    return null;
  }

  private static Result reconstruct(Map<Long, Long> parent, Node goal, int visited) {
    List<long[]> chain = new ArrayList<>();
    long key = goal.key;
    while (true) {
      chain.add(unkey(key));
      Long up = parent.get(key);
      if (up == null) {
        break;
      }
      key = up;
    }
    // chain 是「终点 → 起点」: chain[0] 是终点, chain[size-1] 是起点。
    // 路点要去掉起点、从终点那边的下一个开始倒序, 所以第 i 个路点是 chain[size-2-i]。
    int length = chain.size() - 1;
    int[] xs = new int[length];
    int[] ys = new int[length];
    int[] zs = new int[length];
    for (int i = 0; i < length; i++) {
      long[] p = chain.get(length - 1 - i);
      xs[i] = (int) p[0];
      ys[i] = (int) p[1];
      zs[i] = (int) p[2];
    }
    return new Result(xs, ys, zs, length, visited);
  }

  /** 斜着走不许切角: 两侧的正交格子都得能过去, 否则擦着墙角会被卡住。 */
  private static boolean cornerClear(
      Map<Long, Integer> cache, Probe probe, Node cur, int dx, int dz, int ny) {
    return standable(cache, probe, cur.x + dx, ny, cur.z)
        && standable(cache, probe, cur.x, ny, cur.z + dz);
  }

  /** 能站住: 脚下一格与头顶一格可穿过, 再下面一格是实心。 */
  private static boolean standable(Map<Long, Integer> cache, Probe probe, int x, int y, int z) {
    return code(cache, probe, x, y, z) == OPEN
        && code(cache, probe, x, y + 1, z) == OPEN
        && code(cache, probe, x, y - 1, z) == SOLID;
  }

  private static int code(Map<Long, Integer> cache, Probe probe, int x, int y, int z) {
    long k = key(x, y, z);
    Integer hit = cache.get(k);
    if (hit != null) {
      return hit;
    }
    int value;
    try {
      value = probe.probe(x, y, z);
    } catch (RuntimeException e) {
      // 区域化服务端跨区读取会抛, 统一当作「读不到」。
      value = UNKNOWN;
    }
    if (value != OPEN && value != SOLID) {
      value = UNKNOWN;
    }
    cache.put(k, value);
    return value;
  }

  private static double heuristic(int x, int y, int z, int gx, int gy, int gz, double extra) {
    int dx = Math.abs(x - gx);
    int dz = Math.abs(z - gz);
    int dy = Math.abs(y - gy);
    // 八方向的对角距离, 再加上一点竖直惩罚, 免得为了抄近路绕上下坡。
    double horizontal = dx + dz + (0.41421356d - 2.0d) * Math.min(dx, dz);
    return horizontal + 0.4d * dy + extra;
  }

  /** 坐标打包成一个 long: x / y / z 各占固定位宽, 用作哈希键。 */
  private static long key(int x, int y, int z) {
    return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (z & 0x3FFFFFF);
  }

  private static long[] unkey(long key) {
    int x = (int) (key >> 38);
    int y = (int) ((key >> 26) & 0xFFF);
    int z = (int) (key & 0x3FFFFFF);
    // 补回符号位: 打包时用了固定位宽, 负数会被截成正数。
    if (x >= 0x2000000) {
      x -= 0x4000000;
    }
    if ((y & 0x800) != 0) {
      y -= 0x1000;
    }
    if (z >= 0x2000000) {
      z -= 0x4000000;
    }
    return new long[] {x, y, z};
  }

  /** 优先队列里的节点。 */
  private static final class Node implements Comparable<Node> {

    final int x;
    final int y;
    final int z;
    final double g;
    final double f;
    final long key;

    Node(int x, int y, int z, double g, double f, long key) {
      this.x = x;
      this.y = y;
      this.z = z;
      this.g = g;
      this.f = f;
      this.key = key;
    }

    @Override
    public int compareTo(Node other) {
      return Double.compare(f, other.f);
    }
  }
}
