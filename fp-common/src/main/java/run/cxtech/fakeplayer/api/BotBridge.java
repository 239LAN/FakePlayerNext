/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.api;

import java.util.UUID;
import run.cxtech.fakeplayer.bot.Bot;
import run.cxtech.fakeplayer.bot.SpawnRequest;

/**
 * 平台侧真正干活的那一层: 创建实体、注销、驱动 tick、执行交互。
 *
 * <p>接口只吃 Bot 与原始类型, 不出现任何平台类型, 以保证四个平台各自实现、公共层零依赖。
 */
public interface BotBridge {

  /** 服务端当前是否已有同名玩家(真实玩家或假人)。 */
  boolean exists(String name);

  /** 创建假人并投入世界; 失败返回 false。 */
  boolean spawn(Bot bot);

  /** 注销假人; 实现必须保证 onDone 最终被执行(允许异步)。 */
  void despawn(Bot bot, Runnable onDone);

  /** 驱动一次实体 tick。 */
  void tick(Bot bot);

  /** 假人是否仍是存活的在线实体。 */
  boolean alive(Bot bot);

  /** 攻击目标实体; 目标无效返回 false。 */
  boolean attack(Bot bot, UUID target);

  /** 挖掘指定方块; 方块无效返回 false。 */
  boolean mine(Bot bot, int x, int y, int z);

  /** 使用/交互一次(右键语义)。 */
  boolean use(Bot bot);

  /**
   * 使用手上的物品(右键物品语义, 不指向任何方块)。
   *
   * <p>与 {@link #use(Bot)} 的区别: use 是「对着脚下的方块右键」, 钓竿这类物品的 useOn 一律返回 PASS,
   * 根本走不到物品自己的使用逻辑, 抛不出钩。自动钓鱼靠这个入口抛竿与收竿。
   *
   * @return 1 = 已调用, 0 = 假人不在线, -1 = 该 NMS 变体没实现(26.x 之前的档位)
   */
  default int useItem(Bot bot) {
    return -1;
  }

  /** 挥手动画; hand: 0 主手, 1 副手。 */
  void swing(Bot bot, int hand);

  /** 设置视角。 */
  void rotate(Bot bot, float yaw, float pitch);

  /** 丢弃手持物; allStack 为 true 时整栈丢出。 */
  void dropItem(Bot bot, boolean allStack);

  /** 把消息发给命令执行者。 */
  void send(Actor actor, String message);

  /** 解析命令执行者的出生点(玩家取脚下, 控制台取世界出生点)。 */
  SpawnRequest spawnPointOf(Actor actor);

  /** 按名字找实体(实体名或玩家名), 找不到返回 null。 */
  UUID resolveEntity(String name);

  /** 改名后同步平台侧显示名(不重建实体)。 */
  void rename(Bot bot, String oldName, String newName);

  /**
   * 换皮肤: 把 textures 属性换成给定的纹理值与签名, 并让在场客户端重新认一次这个人。
   *
   * <p>为什么不在 {@link BotExtras}: 换皮肤要动 GameProfile 的属性表, 还要构造玩家列表更新包往在场客户端推,
   * 这两件事都在 NMS 面; Bukkit 的 Player 上没有对应 API, 放 extras 会逼着平台层做反射。
   *
   * @return 1 = 已生效, 0 = 假人不在线或写入失败, -1 = 该 NMS 变体没实现(老版本)
   */
  default int setSkin(Bot bot, String value, String signature) {
    return -1;
  }

  /**
   * 去掉自定义皮肤, 回到按 UUID 推出来的离线默认皮肤。
   *
   * @return 同 {@link #setSkin}
   */
  default int clearSkin(Bot bot) {
    return -1;
  }

  /**
   * 读某个在线玩家身上的 textures 属性, 返回 {纹理值, 签名}; 读不到返回 null。
   *
   * <p>让「复制某个人的皮肤」不必走外网: 服务器上已经有人在线时, 他的档案里就带着 Mojang 签好的值。
   */
  default String[] skinOf(String playerName) {
    return null;
  }

  /**
   * 在指定坐标放置方块。
   *
   * <p>实现方须走原版「用手持物品点击某个面」的路径, 不得直接改方块, 否则保护插件与领地插件看不到这次放置。
   * 手持什么物品由调用方先用 {@code BotExtras#holdItem} 切好。
   *
   * @return 1 = 已发起放置, 0 = 条件不满足(目标不可替换、四周无依托、超出手臂距离), -1 = 该变体未实现
   */
  default int place(Bot bot, int x, int y, int z) {
    return -1;
  }

  /**
   * 伪造延迟: 把连接上的延迟字段改成给定毫秒, 并把新的延迟推给在场客户端。
   *
   * @return true = 已写入, false = 假人不在线、字段找不到或该变体没实现
   */
  default boolean setPing(Bot bot, int millis) {
    return false;
  }
}
