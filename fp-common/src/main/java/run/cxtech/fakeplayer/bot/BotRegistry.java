/*
 * FakePlayer - 239LAN_
 * Copyright (C) 2026 239LAN_
 * SPDX-License-Identifier: AGPL-3.0-only
 */
package run.cxtech.fakeplayer.bot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 假人登记表。读多写少, 全部无锁读。 */
public final class BotRegistry {

  private final Map<String, Bot> byName = new ConcurrentHashMap<>();
  private final Map<UUID, Bot> byId = new ConcurrentHashMap<>();

  /** 登记; 同名已存在时返回 null。 */
  public Bot add(Bot bot) {
    Bot prev = byName.putIfAbsent(NameRules.key(bot.name()), bot);
    if (prev != null) {
      return null;
    }
    byId.put(bot.id(), bot);
    return bot;
  }

  public Bot get(String name) {
    return name == null ? null : byName.get(NameRules.key(name));
  }

  public Bot get(UUID id) {
    return byId.get(id);
  }

  public Bot remove(String name) {
    Bot bot = byName.remove(NameRules.key(name));
    if (bot != null) {
      byId.remove(bot.id());
    }
    return bot;
  }

  /** 改名: 保持对象与 id 不变, 只换索引键。调用方需先确认新名未被占用。 */
  public boolean rename(Bot bot, String newName) {
    Bot prev = byName.putIfAbsent(NameRules.key(newName), bot);
    if (prev != null) {
      return false;
    }
    String oldKey = NameRules.key(bot.name());
    bot.rename(newName);
    byName.remove(oldKey);
    return true;
  }

  public Collection<Bot> all() {
    return Collections.unmodifiableList(new ArrayList<>(byName.values()));
  }

  public int size() {
    return byName.size();
  }

  public long countByCreator(String creator) {
    String key = NameRules.key(creator);
    return byName.values().stream().filter(b -> NameRules.key(b.creator()).equals(key)).count();
  }
}
