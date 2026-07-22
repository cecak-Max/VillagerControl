# VillagerControl 1.2.0

## 简体中文

### 修复

- 繁殖不再受 `max-active-ai-villagers` 限制。48 格范围内少于 `max-total-villagers` 时，原版村民繁殖机可以正常产出幼年村民；达到总数上限后才静默阻止下一只。
- 僵尸村民治愈永远放行，不再因为附近村民数量或旧配置中的 `CURED` 而失败。
- 已被旧版本接管、但职业仍为 `NONE` 的村民会恢复原版 AI，并清除插件自己的交易标记，让它可以正常认领工作站和绑定职业。

### 性能

- 默认只在插件启动后做一次已加载村民校验，不再每 5 分钟重复全服扫描。日常状态通过交易、区块加载、死亡和传送事件局部处理。
- 区块加载时只恢复已交易或曾被本插件接管的村民，普通未交易村民不会被逐只排入任务队列。
- 保留“最老的 6 只受控交易村民优先拥有完整 AI”的规则，也保留水流、气泡柱、重力和活塞搬运兼容性。

### 从 1.1.0 更新

1. 完整停止服务器，不要使用 PlugMan、ServerUtils 等热重载工具。
2. 用 `VillagerControl-1.2.0.jar` 替换旧 JAR。
3. 旧配置即使仍含有 `CURED` 也不会阻止治愈；为保持配置清晰，可将其删除，并设置：

```yml
freeze:
  scan-interval-seconds: 0

notifications:
  enabled: false
```

4. 启动服务器后执行 `/vlimit scan` 一次即可。之后繁殖机和职业绑定按原版行为运行。

## English

### Fixes

- Breeding no longer checks `max-active-ai-villagers`. Vanilla breeders work below `max-total-villagers` in the local 48-block area and only silently stop at the total cap.
- Zombie-villager cures always pass, including installations that still have `CURED` in an older configuration.
- Legacy managed villagers with `Profession.NONE` are restored to vanilla behavior so they can claim a workstation and obtain a profession.

### Performance

- The default performs one startup reconciliation instead of a repeated five-minute global scan.
- Chunk-load handling only schedules villagers that were traded or previously managed by this plugin.
- The oldest six managed trading villagers still receive AI priority, with water, bubble-column, gravity, and piston transport preserved.

### Upgrade From 1.1.0

Stop the server fully, replace the JAR, set `freeze.scan-interval-seconds: 0` and `notifications.enabled: false`, then start the server and run `/vlimit scan` once. Older configurations that still include `CURED` remain safe because cures always bypass the population limit.
