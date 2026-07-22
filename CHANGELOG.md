# VillagerControl 1.3.0

## 简体中文

### 新增

- 新增无职业村民的受限原版职业搜索队列。成年 `Profession.NONE` 村民不再无限期运行找工作站寻路。
- 默认每个水平 48 格范围最多 2 只、全服最多 8 只无职业成年村民同时搜索工作站；每次搜索最长 20 秒，仍未获得职业时休眠 10 秒后重试。
- 职业搜索共享原有 `max-active-ai-villagers` 的本地硬上限，不会把默认 6 只完整 AI 提高为 8 只。需要时会暂时让较年轻的已交易优先村民让位。
- 幼年村民默认关闭感知和普通寻路，但保留水流、气泡柱、重力与活塞搬运；成年时间通过受限 UUID 队列处理，不增加全服扫描。

### 修复与兼容

- 已获得职业但尚未交易的村民保持原版 AI，玩家仍可拆除、替换工作站和刷新交易。
- 职业变化、出生、治愈、区块加载、传送、死亡和卸载都会清理或恢复相应的队列状态，避免遗留完整 AI 租约。
- Citizens、手动豁免村民以及原本已被其他插件关闭 AI 或感知的村民继续不受接管。
- 异常停机遗留的职业搜索状态会在实体重新加载时安全回收；若其他插件之后修改 AI、感知或碰撞，本插件会退出自身管理且不覆盖外部设置。

### 性能

- 区块加载只将相关 UUID 加入去重队列，每 10 Tick 处理有限条目；不会为每只村民创建循环任务。
- 一个原来有 24 只完整 AI 村民的交易所，默认最多保留 6 只完整 AI，对应并发理论下降 75%。
- 一个原来有 24 只无职业成年村民同时找工作的交易所，现在最多只会有 2 只在运行职业寻路，对应寻路并发理论下降 91.7%。这些数字不等于全服 TPS/MSPT 固定提升；实际改善仍取决于红石、漏斗、其他实体和硬件。

### 升级

1. 完整停止服务器，不要使用 PlugMan、ServerUtils 等热重载工具。
2. 用 `VillagerControl-1.3.0.jar` 替换旧 JAR。
3. 旧 `config.yml` 没有 `profession-queue` 时会自动使用默认值；如需调整，再从 README 复制该段落。
4. 启动后执行 `/vlimit scan` 一次，让当前已加载村民立即进入新规则。

## English

### Added

- Added a bounded vanilla job-search queue for unassigned villagers. Adult `Profession.NONE` villagers no longer pathfind for a workstation indefinitely.
- Defaults: at most two seekers per horizontal 48-block area and eight server-wide; each search lasts up to 20 seconds, then sleeps for 10 seconds before retrying.
- Job seekers share the existing local `max-active-ai-villagers` hard cap. The default six full-AI limit is never raised to eight; a younger traded priority villager can yield temporarily when required.
- Children lose awareness and ordinary pathfinding by default while retaining water, bubble-column, gravity, and piston transport. A bounded UUID queue handles maturity without a global scan.

### Fixes and Compatibility

- Employed but untraded villagers remain vanilla so players can remove, replace, and reroll workstations normally.
- Profession changes, spawn, cures, chunk loading, teleport, death, and unload clean up or restore the relevant queue state so no full-AI lease is left behind.
- Citizens, manually exempt villagers, and villagers whose AI or awareness was already disabled by another plugin remain untouched.
- Stale job-search state left by an abnormal shutdown is reclaimed when the entity loads. If another plugin later changes AI, awareness, or collision, VillagerControl releases its own state without overwriting that external setting.

### Performance

- Chunk loads add only relevant UUIDs to a deduplicated queue, with bounded work every 10 ticks rather than one repeating task per villager.
- A hall that previously had 24 full-AI villagers keeps at most six by default, a theoretical 75% reduction in that concurrent workload.
- A hall that previously had 24 adult unassigned villagers job-searching at once now has at most two, a theoretical 91.7% reduction in that job-search concurrency. These figures are not fixed whole-server TPS/MSPT gains; actual results still depend on redstone, hoppers, other entities, and hardware.

### Upgrade

1. Fully stop the server. Do not use PlugMan, ServerUtils, or another hot-reload tool.
2. Replace the old JAR with `VillagerControl-1.3.0.jar`.
3. An old `config.yml` without `profession-queue` uses safe defaults. Copy the README block only to customize it.
4. Start the server and run `/vlimit scan` once so loaded villagers enter the new rules immediately.

---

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
