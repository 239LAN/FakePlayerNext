/*
 * FakePlayerNext - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.store;

import java.util.Collections;
import java.util.Map;

/**
 * 假人属性与每玩家默认配置的落盘入口。
 *
 * <p>只认两种数据: 「某个假人的属性」(按名字) 与「某个玩家的默认配置」(按玩家名)。
 * 表里的值一律是字符串, 由调用方自己解释成布尔、坐标或数字 —— 存储层不解释语义,
 * 这样换掉后端(文件、SQLite、MySQL)时字段含义不会跟着变。
 *
 * <p>全部带默认实现, {@link #NONE} 就是一个空实现: 不接线时插件照常跑, 只是关服不记得任何东西。
 */
public interface BotStore {

  /** 空实现, 用于不落盘的场合。 */
  BotStore NONE = new BotStore() {};

  /** 读出全部假人记录, 键是规范化后的名字。 */
  default Map<String, Map<String, String>> loadBots() {
    return Collections.emptyMap();
  }

  /** 写入一个假人的记录(整条覆盖)。 */
  default void saveBot(String key, Map<String, String> fields) {}

  /** 删除一个假人的记录。 */
  default void removeBot(String key) {}

  /** 读出全部玩家默认配置, 键是规范化后的玩家名。 */
  default Map<String, Map<String, String>> loadPrefs() {
    return Collections.emptyMap();
  }

  /** 写入一个玩家的默认配置(整条覆盖)。 */
  default void savePrefs(String key, Map<String, String> fields) {}

  /** 落盘。内存实现是空操作, 文件实现把脏页写出去。 */
  default void flush() {}
}
