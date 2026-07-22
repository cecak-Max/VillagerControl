# VillagerControl

[简体中文](#简体中文) | [English](#english)

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Leaf/Paper 26.1.2 的高性能交易村民控制插件。它按村民年龄优先级管理交易所 AI、限制局部村民密度，并用受限的原版职业搜索队列处理无职业村民和补货。

---

## 简体中文

### 这个插件解决什么问题

原版村民会持续运行感知、职业与工作站检查、寻路、碰撞和交易补货逻辑。少量村民通常没有问题，但生存服同时存在多个大型交易所、繁殖机以及大量无职业村民时，这些 AI 会集中占用主线程，表现为 MSPT 升高、TPS 波动，甚至玩家靠近交易所就出现卡顿。

VillagerControl 用“限制同时运行的 AI，而不是删除村民或伪造交易”的方式处理这个问题。它保留原版职业绑定、工作站刷新、僵尸村民治愈、繁殖机、补货和物理搬运，同时把无职业寻路、交易村民 AI 与补货唤醒放入有明确上限的队列。已经超过数量上限的旧交易所不会被清空；插件只阻止配置来源继续新增村民。

它适合希望保留原版生存玩法、但需要控制大型交易所 CPU 开销的 Leaf/Paper 服务器。它不是通用红石、漏斗或区块优化器，只管理配置世界中的普通村民；Citizens NPC 和其他世界不会受到影响。

### 功能概览

- **年龄优先 AI**：已受控的交易村民按持久化年龄排序，最老的村民优先保留完整 AI；年龄相同时使用稳定 UUID 排序，不会随机轮换。
- **交易所密度限制**：默认以水平 48 格为范围，最多允许 24 只普通村民和 6 只正常 AI 村民。Y 高度不影响统计。
- **物理搬运兼容**：默认不写入 `NoAI`。非优先村民关闭感知和碰撞，但仍可被水流、气泡柱、重力与活塞装置移动。
- **无职业村民队列**：成年 `Profession.NONE` 村民只会获得短暂的原版 AI 来寻找并认领附近工作站。每个 48 格范围最多 2 只、全服最多 8 只同时寻找；每次最多 20 秒，失败或未找到时冷却 10 秒后重试。
- **幼年村民低 AI**：幼年村民关闭感知和普通寻路，但保留水流、气泡柱、重力与活塞搬运。成年后自动进入职业搜索队列，不需要玩家靠近唤醒。
- **原版职业兼容**：插件不指定职业、不修改交易。已获得职业但尚未交易的村民保持原版行为，玩家仍可正常移除或更换工作站来刷新交易。
- **原版补货**：交易售罄后，在原版工作时间临时恢复完整 AI，让村民按原版逻辑前往自己的工作站补货；完成后重新接受优先级管理。
- **安全控制范围**：只统计已加载实体，不会为了计数而加载远处区块；不监听实体移动，也不每 Tick 扫描全服。
- **兼容 Citizens**：Citizens NPC 自动豁免。已被其他插件关闭 AI 或感知的村民不会被本插件接管。

### 默认适用范围

默认仅在以下世界管理普通村民：

```yml
world
bigworld
plotworld
redstone_world
```

默认限制如下：

| 项目 | 默认值 | 说明 |
| --- | ---: | --- |
| 水平统计半径 | 48 格 | 只计算 X/Z 平面距离，Y 高度不限。 |
| 普通村民总数 | 24 | 满员后阻止指定来源的新村民进入该范围。 |
| 正常 AI 村民 | 6 | 指同时拥有 AI 与感知的普通村民。 |
| 优先级调度 | 每 10 Tick | 每次最多重算 4 个附近交易所。 |
| 已加载村民扫描 | 启动后一次 | 默认不做周期全服扫描；管理员可按需执行 `/vlimit scan`。 |
| 本地职业搜索 AI | 2 | 每 48 格最多 2 只无职业成年村民同时寻找工作站。 |
| 全服职业搜索 AI | 8 | 所有启用世界合计最多 8 只；仍占用下方的 6 个本地 AI 硬上限。 |
| 职业搜索租约 | 20 秒 | 仍无职业时休眠 10 秒后再排队。 |
| 同时补货唤醒数 | 4 | 全服最多同时唤醒 4 只售罄村民。 |
| 单村民每日补货次数 | 2 | 使用 Minecraft 游戏日计算。 |

达到总数上限时，插件会阻止繁殖以及配置中的刷怪蛋来源；刷怪蛋也可能在正常 AI 名额已满时被阻止。僵尸村民治愈始终按原版规则放行，不受本插件的人数限制影响。也会阻止村民被传送到已经满员的交易所。自然村庄生成和 `CUSTOM` 生成不会被本插件拦截。

### 安装

1. 完整停止服务器。
2. 将 `VillagerControl-1.3.0.jar` 放入服务器的 `plugins` 文件夹，并删除旧版本的同名 JAR，避免重复加载。
3. 启动服务器。首次启动后会生成 `plugins/VillagerControl/config.yml`。
4. 输入 `/vlimit status` 查看插件是否已加载、启用世界和当前统计。
5. 输入 `/vlimit report` 查看已加载区块中普通村民最密集的前 10 个位置。

不要使用 PlugMan、ServerUtils 等工具热加载或热卸载实体控制插件。上传新 JAR 后，必须在下一次完整重启后才会生效。

### 管理命令

所有命令需要权限 `villagercontrol.admin`，默认只有 OP 拥有该权限。

| 命令 | 作用 |
| --- | --- |
| `/vlimit status` | 查看启用世界、限制值、受控村民与补货唤醒统计。 |
| `/vlimit inspect` | 查看自己所在位置附近的统计，仅玩家可用。 |
| `/vlimit report [世界名]` | 列出已加载区块中普通村民最多的前 10 个位置。 |
| `/vlimit scan` | 立即扫描已加载村民，并重新应用管理规则。 |
| `/vlimit reload` | 重新读取 `config.yml`。移出启用列表的世界会先恢复其中已受控村民。 |
| `/vlimit thaw [半径]` | 恢复附近受控村民，并将其设为手动豁免；默认 16 格，可填 1-128，仅玩家可用。 |
| `/vlimit unexempt [半径]` | 取消附近村民的手动豁免，仅玩家可用。 |
| `/vlimit restoreall` | 暂停控制并恢复当前已加载、由本插件接管的村民。 |
| `/vlimit resume` | 恢复控制并重新扫描已加载村民。 |

`/villagercontrol` 是 `/vlimit` 的完整命令别名。

### 年龄优先、职业队列与补货说明

村民在**第一次成功完成交易后**进入交易村民的年龄优先管理。插件会保存其原本的 AI、感知与碰撞状态，再按照年龄优先级重排附近交易所。

- 新生成村民会立即记录出生顺序。
- 对服务器已有村民，插件第一次发现时会使用原版已存活 Tick 推断年龄；之后顺序会持久化保存，并在服务器重启后保留。
- 最老的受控村民优先保留完整 AI；同龄时以 UUID 作稳定排序。
- 同一位置短时间内的重复变化会合并，不同位置会单独排队；因此相邻交易所会在相关事件触发后进行局部重排，而不是对全服做高频扫描。

无职业成年村民不再一直运行寻路。它们先进入休眠队列，再按年龄和 UUID 的稳定顺序轮流获得原版 AI：

- 每个 48 格范围最多 2 只、全服最多 8 只同时寻找工作站。
- 每次职业搜索最长 20 秒；仍未获得职业时关闭感知，10 秒后重试。
- 职业搜索会占用现有的 6 个本地正常 AI 名额，不会把上限提高成 `6 + 2`。需要时只会临时让较年轻的已交易优先村民让出席位。
- 幼年村民同样关闭感知但保留物理搬运；插件只在其预计成年时做一次受限检查，不扫描全服寻找幼年村民。
- 取得职业后立即退出队列并恢复原始状态。未交易但已有职业的村民始终保持原版 AI，方便玩家绑定、拆除或更换工作站。

当交易售罄时，村民会进入补货检查队列。补货只会在世界时间 `2000-8999` 内尝试，且须满足原版条件：村民有自己的工作站，并能按原版行为接近工作站。单次唤醒最长 60 秒；未成功会重新冻结，5 分钟后再试。补货过程完全依赖原版逻辑，因此农民等职业在短暂唤醒期间也可能执行正常工作站行为。

若当地的 6 个正常 AI 名额已满，系统会暂时让一个较年轻的普通优先级名额让出位置，以保证售罄村民仍有补货机会；补货结束后立即按年龄重新排序。

### 配置

配置文件：`plugins/VillagerControl/config.yml`

```yml
enabled-worlds:
  - world
  - bigworld
  - plotworld
  - redstone_world

limits:
  horizontal-radius: 48.0
  max-total-villagers: 24
  max-active-ai-villagers: 6

freeze:
  preserve-physical-movement: true
  scan-interval-seconds: 0

priority:
  rebalance-delay-ticks: 10
  max-rebalances-per-dispatch: 4

profession-queue:
  enabled: true
  freeze-babies: true
  max-simultaneously-seeking-per-area: 2
  max-simultaneously-seeking-global: 8
  seek-timeout-seconds: 20
  retry-cooldown-seconds: 10

restock:
  max-restocks-per-minecraft-day: 2
  work-time-start: 2000
  work-time-end: 9000
  wake-timeout-seconds: 60
  retry-cooldown-seconds: 300
  max-simultaneously-awake: 4
```

修改配置后执行 `/vlimit reload`。设置较短的工作时间窗口时，插件会自动保证窗口至少为 1200 Tick，避免补货检查永远错过工作时间。

从 1.2.0 升级时，旧配置没有 `profession-queue` 段也能直接运行以上默认值；`saveDefaultConfig()` 不会自动把新段落写进已有文件。需要修改职业队列数值时，再将示例段落手动加入旧 `config.yml`。

### 性能对比与测量

本插件避免把“限制村民”变成新的性能问题：

- 不监听实体移动事件。
- 不每 Tick 扫描全服实体。
- 村民生成、职业变化、死亡、传送和区块加载时，只将相关 UUID 放入去重的受限队列；区块加载不会为每只村民立即创建独立循环任务。
- 每 10 Tick 最多处理 4 个局部区域；重复事件会合并。
- 默认只在启动后校验一次已加载村民；将 `scan-interval-seconds` 设为大于 `0` 的值时，才会开启可选的周期校验。
- 职业队列每 10 Tick 最多核对少量到期条目，职业搜索同时最多 2/区域、8/全服；没有全服轮询。
- 补货队列按 20 Tick 检查，并受全服最多 4 只同时唤醒的上限保护。

以下对比使用“同一个 48 格范围内有 24 只村民”的高负载交易所作为例子：

| 场景 | 原版可能同时运行 | 默认配置下 | 相关并发理论下降 |
| --- | ---: | ---: | ---: |
| 普通完整 AI 村民 | 24 只 | 最多 6 只 | 75% |
| 无职业成年村民寻找工作站 | 24 只 | 最多 2 只 | 91.7% |
| 多个交易所同时寻找职业 | 无插件级全服上限 | 所有启用世界合计最多 8 只 | 工作量有硬上限 |
| 售罄村民同时补货 | 取决于当时所有村民状态 | 全服最多 4 只临时唤醒 | 避免集中唤醒峰值 |

`75%` 和 `91.7%` 是对应村民 AI 工作的**理论并发下降**，不代表全服 MSPT 或 CPU 一定下降相同比例。若服务器主要消耗来自红石、漏斗、区块生成或其他实体，整体改善会更小；若卡顿主要来自大型交易所，改善会更明显。TPS 在 MSPT 低于 50 时通常仍显示 20，因此应重点比较高峰期的平均 MSPT、最大 MSPT 和村民 AI 在 Spark 火焰图中的占比。

推荐在相同在线人数和相同交易所加载范围下，分别在安装前后运行 Spark 采样，再比较结果。不要用空服与高峰服数据直接对比，也不要只看瞬时 TPS。

### 移除与回滚

准备删除插件前，请按下面步骤操作，避免村民保持受控状态：

1. 让各交易所所在区块处于已加载状态。
2. 执行 `/vlimit restoreall`。
3. 确认命令返回已恢复的数量后，完整停止服务器。
4. 删除 `plugins/VillagerControl-1.3.0.jar`，再启动服务器。

插件正常停服时也会尝试恢复当前已加载且由它接管的村民。它不会改变原本就被其他插件关闭 AI 的实体。

### 构建与验证

构建环境：JDK 25、Maven、Paper API `26.1.2.build.74-stable`。

```bash
mvn clean package
```

构建产物位于 `target/VillagerControl-1.3.0.jar`。源码中包含 6 个独立 self-test（年龄优先、局部重排、限制规则、补货规则、职业队列规则、资源结构）；`v1.3.0` 发布前执行这些验证，并在 Leaf 26.1.2 API 环境中编译通过。

### 许可证

本项目以 [MIT License](LICENSE) 开源。

---

## English

### Overview

VillagerControl is a high-performance trading-villager control plugin for Leaf/Paper 26.1.2. It manages local trading-hall AI by villager age, limits local villager density, and uses bounded vanilla job-search and restock leases.

### What This Plugin Solves

Vanilla villagers continuously run sensing, profession and workstation checks, pathfinding, collision, and restock behavior. A few villagers are normally harmless, but several large trading halls, breeders, and groups of unassigned villagers can concentrate that work on the main thread, raising MSPT and causing TPS instability when their chunks are loaded.

VillagerControl limits how many villagers may run expensive behavior at the same time instead of deleting villagers or replacing vanilla trades. It preserves vanilla profession assignment, workstation rerolls, zombie-villager curing, breeders, restocking, and physical transport while placing job search, managed trading AI, and restock wakeups behind bounded queues. Existing halls above the population limit are not purged; only configured new arrivals are blocked.

The plugin is intended for Leaf/Paper survival servers that want vanilla mechanics with predictable trading-hall CPU cost. It is not a general redstone, hopper, or chunk optimizer. Only ordinary villagers in configured worlds are managed; Citizens NPCs and other worlds remain untouched.

### Features

- **Age-priority AI**: Managed trading villagers are ordered by persistent age. The oldest villagers keep full AI first; equal ages are resolved with a stable UUID order, not random rotation.
- **Trading-hall density limits**: The default horizontal radius is 48 blocks, with up to 24 ordinary villagers and 6 normally-AI villagers. Vertical distance is not considered.
- **Physical transport compatibility**: `NoAI` is not written by default. Non-priority villagers lose awareness and collision, but can still be moved by water, bubble columns, gravity, and pistons.
- **Unassigned-villager queue**: Adult `Profession.NONE` villagers receive only a short vanilla-AI lease to find and claim a nearby workstation. At most two may seek per 48-block area and eight server-wide; each lease lasts up to 20 seconds, followed by a 10-second retry cooldown.
- **Low-AI children**: Children keep normal physics but do not run awareness or ordinary pathfinding. They enter the job queue automatically when adult, with no player-proximity wakeup.
- **Vanilla profession compatibility**: The plugin never assigns professions or changes trades. An employed but untraded villager remains vanilla so players can reroll or reassign its workstation normally.
- **Vanilla restocking**: When trades sell out, the villager is temporarily given full AI during vanilla work hours so it can use its own workstation. It returns to priority management after restocking.
- **Safe scope**: Only loaded entities are counted. The plugin does not load distant chunks just to count villagers, listen to entity-move events, or scan the whole server every tick.
- **Citizens compatibility**: Citizens NPCs are exempt. Villagers whose AI or awareness was already disabled by another plugin are not taken over.

### Default Scope

By default, only ordinary villagers in these worlds are managed:

```yml
world
bigworld
plotworld
redstone_world
```

| Setting | Default | Meaning |
| --- | ---: | --- |
| Horizontal radius | 48 blocks | Only X/Z distance is counted; Y is unlimited. |
| Ordinary villager limit | 24 | New villagers from configured sources are blocked when the area is full. |
| Normally-AI villager limit | 6 | A villager with both AI and awareness enabled. |
| Priority dispatch | Every 10 ticks | At most 4 nearby trading halls are recalculated per dispatch. |
| Loaded-villager scan | Once after startup | No periodic global scan by default; administrators can run `/vlimit scan` when needed. |
| Local job-search AI | 2 | At most two adult unassigned villagers seek per 48-block area. |
| Global job-search AI | 8 | At most eight across all enabled worlds; they still use the existing six local AI hard cap. |
| Job-search lease | 20 seconds | A villager that remains unassigned sleeps for 10 seconds before retrying. |
| Concurrent restock wakeups | 4 | At most 4 sold-out villagers can be awake server-wide. |
| Restocks per villager per Minecraft day | 2 | Counted using Minecraft game days. |

At the total cap, the plugin blocks breeding and configured spawn-egg sources. Spawn eggs can also be blocked when the normal-AI cap is full. Zombie-villager cures always follow vanilla rules and bypass this plugin's population limit. The plugin also blocks villager teleports into a full trading hall. Natural village generation and `CUSTOM` spawns are not blocked.

### Installation

1. Fully stop the server.
2. Put `VillagerControl-1.3.0.jar` in the server `plugins` folder and remove the old JAR with the same plugin, so it is not loaded twice.
3. Start the server. The first startup creates `plugins/VillagerControl/config.yml`.
4. Run `/vlimit status` to check that the plugin, enabled worlds, and counters are loaded.
5. Run `/vlimit report` to see the 10 loaded locations with the most ordinary villagers.

Do not hot-load or hot-unload an entity-control plugin with PlugMan, ServerUtils, or similar tools. A newly uploaded JAR takes effect only after a full server restart.

### Administrative Commands

All commands require `villagercontrol.admin`, which is granted to OP by default.

| Command | Purpose |
| --- | --- |
| `/vlimit status` | Shows enabled worlds, limits, managed villagers, and restock wakeups. |
| `/vlimit inspect` | Shows counters near your current position. Player only. |
| `/vlimit report [world]` | Lists the 10 loaded locations with the most ordinary villagers. |
| `/vlimit scan` | Immediately scans loaded villagers and reapplies management rules. |
| `/vlimit reload` | Reloads `config.yml`. Villagers managed in removed worlds are restored first. |
| `/vlimit thaw [radius]` | Restores nearby managed villagers and marks them manually exempt. Default 16 blocks; 1-128; player only. |
| `/vlimit unexempt [radius]` | Removes nearby villagers' manual exemption. Player only. |
| `/vlimit restoreall` | Pauses management and restores loaded villagers managed by this plugin. |
| `/vlimit resume` | Resumes management and rescans loaded villagers. |

`/villagercontrol` is the full alias for `/vlimit`.

### Age Priority, Job Queue, and Restocking

A villager enters age-priority trading management after its **first successful trade**. The plugin records its original AI, awareness, and collision settings, then recalculates the nearby trading hall by age priority.

- Newly spawned villagers receive a birth-order record immediately.
- For existing villagers, the first discovery uses vanilla lived ticks to estimate age. The resulting order is then persisted across restarts.
- The oldest managed villagers keep full AI first. Equal ages use stable UUID ordering.
- Repeated changes at the same position are merged, while different positions are queued separately. Nearby trading halls are therefore recalculated locally after relevant events instead of through high-frequency global scans.

Adult unassigned villagers no longer keep pathfinding indefinitely. They sleep in a deterministic queue and take turns receiving vanilla AI:

- At most two seekers per 48-block area and eight seekers server-wide.
- Each job-search lease lasts at most 20 seconds. A villager that remains unassigned loses awareness and retries after 10 seconds.
- Job seekers consume the existing six local normally-AI seats. The limit is never raised to `6 + 2`; a younger traded priority villager can yield only while a seeker needs that seat.
- Children also lose awareness while keeping physical transport. The plugin checks only their bounded maturity entries, never scans the server for children.
- On a successful profession change, the villager immediately leaves the queue and restores its original state. Employed but untraded villagers remain vanilla for normal workstation rerolls.

Sold-out villagers join the restock check queue. Restocking is attempted only from world time `2000-8999`, under vanilla conditions: the villager needs its own reachable workstation and uses normal vanilla behavior to get there. Each wakeup lasts at most 60 seconds. A failed wakeup is frozen again and retried after 5 minutes. Because vanilla logic performs the restock, professions such as farmers may also perform normal workstation behavior during this brief awake period.

If all six local normally-AI slots are occupied, the system temporarily yields a younger ordinary-priority slot so the sold-out villager can restock. It reapplies age priority immediately afterward.

### Configuration

Configuration file: `plugins/VillagerControl/config.yml`

```yml
enabled-worlds:
  - world
  - bigworld
  - plotworld
  - redstone_world

limits:
  horizontal-radius: 48.0
  max-total-villagers: 24
  max-active-ai-villagers: 6

freeze:
  preserve-physical-movement: true
  scan-interval-seconds: 0

priority:
  rebalance-delay-ticks: 10
  max-rebalances-per-dispatch: 4

profession-queue:
  enabled: true
  freeze-babies: true
  max-simultaneously-seeking-per-area: 2
  max-simultaneously-seeking-global: 8
  seek-timeout-seconds: 20
  retry-cooldown-seconds: 10

restock:
  max-restocks-per-minecraft-day: 2
  work-time-start: 2000
  work-time-end: 9000
  wake-timeout-seconds: 60
  retry-cooldown-seconds: 300
  max-simultaneously-awake: 4
```

Run `/vlimit reload` after editing the configuration. If a custom work window is shorter than 1200 ticks, the plugin expands it to at least 1200 ticks so restock checks do not permanently miss work time.

When upgrading from 1.2.0, an existing configuration without `profession-queue` still uses the defaults above. `saveDefaultConfig()` does not merge new sections into an existing file; add the example block manually only when you want to customize those values.

### Performance Comparison and Design

The plugin is designed so villager limits do not become a new server-performance problem:

- No entity-move event listener.
- No every-tick global entity scan.
- Spawn, profession-change, death, teleport, and chunk-load events add only relevant UUIDs to deduplicated bounded queues. A chunk load does not create a repeating task for every villager.
- Up to four local areas are processed every 10 ticks; duplicate events are merged.
- By default, loaded villagers are reconciled once after startup. A periodic reconciliation runs only when `scan-interval-seconds` is set above `0`.
- The job queue checks only a small number of due entries every 10 ticks, with caps of two per area and eight globally. It does not poll all villagers.
- The restock queue is checked every 20 ticks and is protected by a server-wide cap of four simultaneous wakeups.

The following comparison uses a high-load trading hall with 24 villagers inside one 48-block area:

| Scenario | Vanilla may run concurrently | With default settings | Theoretical related-concurrency reduction |
| --- | ---: | ---: | ---: |
| Ordinary full-AI villagers | 24 | At most 6 | 75% |
| Adult unassigned villagers seeking workstations | 24 | At most 2 | 91.7% |
| Job seeking across multiple halls | No plugin-level global cap | At most 8 across enabled worlds | Work is hard-bounded |
| Sold-out villagers attempting restock | Depends on all current villager states | At most 4 temporary wakeups server-wide | Avoids concentrated wakeup spikes |

The `75%` and `91.7%` figures describe the **theoretical concurrency reduction for those villager-AI workloads**. They do not mean whole-server MSPT or CPU usage will fall by the same percentages. Results are smaller when redstone, hoppers, chunk generation, or other entities dominate the tick, and larger when trading-hall AI is the actual bottleneck. TPS often remains at 20 whenever MSPT stays below 50, so compare average and peak MSPT plus villager-AI share in a Spark profile.

For a fair measurement, sample with Spark before and after installation under similar player counts and with the same trading halls loaded. Do not compare an empty server with a peak-time server or rely on a single instantaneous TPS reading.

### Removal and Rollback

Before removing the plugin, use the following sequence so villagers do not remain managed:

1. Keep each trading-hall chunk loaded.
2. Run `/vlimit restoreall`.
3. Confirm the restored count returned by the command, then fully stop the server.
4. Remove `plugins/VillagerControl-1.3.0.jar` and start the server again.

On a normal shutdown, the plugin also attempts to restore currently loaded villagers that it manages. It does not alter entities whose AI was originally disabled by another plugin.

### Build and Verification

Build requirements: JDK 25, Maven, and Paper API `26.1.2.build.74-stable`.

```bash
mvn clean package
```

The build output is `target/VillagerControl-1.3.0.jar`. The source contains six standalone self-tests for age priority, local rebalance, limit policy, restock policy, profession-queue policy, and resource structure. These checks were run before the `v1.3.0` release, and the source compiles against the Leaf 26.1.2 API.

### License

This project is released under the [MIT License](LICENSE).
