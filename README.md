# VillagerControl

[简体中文](#简体中文) | [English](#english)

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Leaf/Paper 26.1.2 的高性能交易村民控制插件。它按村民年龄优先级管理交易所的 AI、限制局部村民密度，并在原版规则下临时唤醒售罄村民进行补货。

---

## 简体中文

### 功能概览

- **年龄优先 AI**：已受控的交易村民按持久化年龄排序，最老的村民优先保留完整 AI；年龄相同时使用稳定 UUID 排序，不会随机轮换。
- **交易所密度限制**：默认以水平 48 格为范围，最多允许 24 只普通村民和 6 只正常 AI 村民。Y 高度不影响统计。
- **物理搬运兼容**：默认不写入 `NoAI`。非优先村民关闭感知和碰撞，但仍可被水流、气泡柱、重力与活塞装置移动。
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
| 同时补货唤醒数 | 4 | 全服最多同时唤醒 4 只售罄村民。 |
| 单村民每日补货次数 | 2 | 使用 Minecraft 游戏日计算。 |

达到总数上限时，插件会阻止繁殖以及配置中的刷怪蛋来源；刷怪蛋也可能在正常 AI 名额已满时被阻止。僵尸村民治愈始终按原版规则放行，不受本插件的人数限制影响。也会阻止村民被传送到已经满员的交易所。自然村庄生成和 `CUSTOM` 生成不会被本插件拦截。

### 安装

1. 完整停止服务器。
2. 将 `VillagerControl-1.2.0.jar` 放入服务器的 `plugins` 文件夹，并删除旧版本的同名 JAR，避免重复加载。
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

### 年龄优先与补货说明

村民在**第一次成功完成交易后**才进入本插件的控制范围。插件会保存其原本的 AI、感知与碰撞状态，再按照年龄优先级重排附近交易所。

- 新生成村民会立即记录出生顺序。
- 对服务器已有村民，插件第一次发现时会使用原版已存活 Tick 推断年龄；之后顺序会持久化保存，并在服务器重启后保留。
- 最老的受控村民优先保留完整 AI；同龄时以 UUID 作稳定排序。
- 同一位置短时间内的重复变化会合并，不同位置会单独排队；因此相邻交易所会在相关事件触发后进行局部重排，而不是对全服做高频扫描。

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

restock:
  max-restocks-per-minecraft-day: 2
  work-time-start: 2000
  work-time-end: 9000
  wake-timeout-seconds: 60
  retry-cooldown-seconds: 300
  max-simultaneously-awake: 4
```

修改配置后执行 `/vlimit reload`。设置较短的工作时间窗口时，插件会自动保证窗口至少为 1200 Tick，避免补货检查永远错过工作时间。

### 性能策略

本插件避免把“限制村民”变成新的性能问题：

- 不监听实体移动事件。
- 不每 Tick 扫描全服实体。
- 村民生成、死亡、交易、传送和区块加载时，只把附近交易所加入延迟队列。
- 每 10 Tick 最多处理 4 个局部区域；重复事件会合并。
- 默认只在启动后校验一次已加载村民；将 `scan-interval-seconds` 设为大于 `0` 的值时，才会开启可选的周期校验。
- 补货队列按 20 Tick 检查，并受全服最多 4 只同时唤醒的上限保护。

### 移除与回滚

准备删除插件前，请按下面步骤操作，避免村民保持受控状态：

1. 让各交易所所在区块处于已加载状态。
2. 执行 `/vlimit restoreall`。
3. 确认命令返回已恢复的数量后，完整停止服务器。
4. 删除 `plugins/VillagerControl-1.2.0.jar`，再启动服务器。

插件正常停服时也会尝试恢复当前已加载且由它接管的村民。它不会改变原本就被其他插件关闭 AI 的实体。

### 构建与验证

构建环境：JDK 25、Maven、Paper API `26.1.2.build.74-stable`。

```bash
mvn clean package
```

构建产物位于 `target/VillagerControl-1.2.0.jar`。源码中包含 5 个独立 self-test（年龄优先、局部重排、限制规则、补货规则、资源结构）；`v1.2.0` 发布前已执行这些验证，并在 Leaf 26.1.2 环境中确认可加载。

### 许可证

本项目以 [MIT License](LICENSE) 开源。

---

## English

### Overview

VillagerControl is a high-performance trading-villager control plugin for Leaf/Paper 26.1.2. It manages local trading-hall AI by villager age, limits local villager density, and temporarily wakes sold-out villagers so they can restock through vanilla behavior.

### Features

- **Age-priority AI**: Managed trading villagers are ordered by persistent age. The oldest villagers keep full AI first; equal ages are resolved with a stable UUID order, not random rotation.
- **Trading-hall density limits**: The default horizontal radius is 48 blocks, with up to 24 ordinary villagers and 6 normally-AI villagers. Vertical distance is not considered.
- **Physical transport compatibility**: `NoAI` is not written by default. Non-priority villagers lose awareness and collision, but can still be moved by water, bubble columns, gravity, and pistons.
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
| Concurrent restock wakeups | 4 | At most 4 sold-out villagers can be awake server-wide. |
| Restocks per villager per Minecraft day | 2 | Counted using Minecraft game days. |

At the total cap, the plugin blocks breeding and configured spawn-egg sources. Spawn eggs can also be blocked when the normal-AI cap is full. Zombie-villager cures always follow vanilla rules and bypass this plugin's population limit. The plugin also blocks villager teleports into a full trading hall. Natural village generation and `CUSTOM` spawns are not blocked.

### Installation

1. Fully stop the server.
2. Put `VillagerControl-1.2.0.jar` in the server `plugins` folder and remove the old JAR with the same plugin, so it is not loaded twice.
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

### Age Priority and Restocking

A villager enters plugin management after its **first successful trade**. The plugin records its original AI, awareness, and collision settings, then recalculates the nearby trading hall by age priority.

- Newly spawned villagers receive a birth-order record immediately.
- For existing villagers, the first discovery uses vanilla lived ticks to estimate age. The resulting order is then persisted across restarts.
- The oldest managed villagers keep full AI first. Equal ages use stable UUID ordering.
- Repeated changes at the same position are merged, while different positions are queued separately. Nearby trading halls are therefore recalculated locally after relevant events instead of through high-frequency global scans.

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

restock:
  max-restocks-per-minecraft-day: 2
  work-time-start: 2000
  work-time-end: 9000
  wake-timeout-seconds: 60
  retry-cooldown-seconds: 300
  max-simultaneously-awake: 4
```

Run `/vlimit reload` after editing the configuration. If a custom work window is shorter than 1200 ticks, the plugin expands it to at least 1200 ticks so restock checks do not permanently miss work time.

### Performance Design

The plugin is designed so villager limits do not become a new server-performance problem:

- No entity-move event listener.
- No every-tick global entity scan.
- Villager spawn, death, trading, teleport, and chunk-load events queue only nearby trading halls.
- Up to four local areas are processed every 10 ticks; duplicate events are merged.
- By default, loaded villagers are reconciled once after startup. A periodic reconciliation runs only when `scan-interval-seconds` is set above `0`.
- The restock queue is checked every 20 ticks and is protected by a server-wide cap of four simultaneous wakeups.

### Removal and Rollback

Before removing the plugin, use the following sequence so villagers do not remain managed:

1. Keep each trading-hall chunk loaded.
2. Run `/vlimit restoreall`.
3. Confirm the restored count returned by the command, then fully stop the server.
4. Remove `plugins/VillagerControl-1.2.0.jar` and start the server again.

On a normal shutdown, the plugin also attempts to restore currently loaded villagers that it manages. It does not alter entities whose AI was originally disabled by another plugin.

### Build and Verification

Build requirements: JDK 25, Maven, and Paper API `26.1.2.build.74-stable`.

```bash
mvn clean package
```

The build output is `target/VillagerControl-1.2.0.jar`. The source contains five standalone self-tests for age priority, local rebalance, limit policy, restock policy, and resource structure. These checks were run before the `v1.2.0` release, and the plugin was confirmed to load on Leaf 26.1.2.

### License

This project is released under the [MIT License](LICENSE).
