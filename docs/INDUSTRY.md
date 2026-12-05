# 工业：蒸汽机

工业模块的第一个可玩闭环：**燃料 → 机械能（kJ）**。

一句话：核心是发动机，相邻的熔炉/高炉是锅炉，水由炼药锅或铜水管供给。

```
        水管 ── 水管 ─┐
                     │
   [熔炉]  [核心]  [水管] ── 开放水域（湖/河/海）
   [熔炉]  [炼药锅]  ┘
```

## 1. 结构与规则

| 角色 | 方块 | 规则 |
| --- | --- | --- |
| 发动机 | `steelcloud-industry:steam_engine_core` | 六面中至少贴 1 台熔炉/高炉，否则状态为「无锅炉」 |
| 锅炉 | `minecraft:furnace` / `blast_furnace` / `smoker` | 只往**燃料槽**塞燃料；输入槽留空也会点火、进度条照走 |
| 给水 | `minecraft:water_cauldron[level=1..3]` | 手动/应急水源，每 20 tick 抽 1 级 |
| 管网 | `steelcloud-industry:copper_water_pipe` | 六面自动互连；任一段贴着「开放水域」即为取水口 |

- 一台炉子只能归一个核心：核心放置/邻居变化时向炉子写入 `steelcloud:steam_core` 标记，冲突时后来者跳过。
- 核心被拆：`detach()` 清除所有绑定；即使漏清，炉子下一次 tick 解析不到核心也会自行解绑并回到原版行为。

## 2. 数值

| 项 | 值 | 说明 |
| --- | --- | --- |
| 每圈结算 | 250 kJ × η | 熔炉 200 tick/圈，高炉与烟熏炉 100 tick/圈（时间减半 ⇒ 功率翻倍） |
| 效率 | η(N) = 1 + 0.15×(N−1)，N ≤ 6 | 1→6 台：1.00 / 1.15 / 1.30 / 1.45 / 1.60 / 1.75 |
| 缓冲上限 | 10,000 kJ | 满了继续产出，超出部分直接损耗 |
| 水耗 | 2,500 kJ / 级 | 一锅满水（3 级）= 7,500 kJ ≈ 3.75 个煤 |
| 单炉耗水 | 约 1 级 / 100 秒 | 手动也能接受，接管网后无需干预 |
| 取水口供水 | 1 级 / 秒 / 核心 | 一口就够单炉，多口服务于阵列 |

燃料仍按原版换算：1 burnTime = 1.25 kJ ⇒ 煤 2,000 kJ、木炭 2,375 kJ、煤炭块 25,000 kJ、岩浆桶 25,000 kJ。

传动与加工数值见 §5：段长上限 64 格、段内损耗 0.2%/格、每端暂存 200 kJ、段吞吐 200 kJ/s、转速 32 RPM。

## 3. 「开放水域」判定

口径参考原版钓鱼对 open water 的定义（5×4×5 内每层只能是纯水源或空气/睡莲、不允许流动水），落地为三条硬条件：

1. 取水那一格必须是**水源方块**，向下连续 **3 格**都是水源；
2. 上方 **2 格**通透（空气 / 睡莲 / 无碰撞含水方块），所以室内加盖水池不合格；
3. 该层附近必须存在一个 **3×3 纯水源窗口**（管道自身格不计）。

第 3 条为什么不是「接触水格四周 3×3」：取水口天然贴着岸边，接触格的外侧一定不是水，硬性要求会永远判定失败。改成「附近存在 3×3 窗口」既保留了「必须是大片水面」的意图，又让取水口能建在岸边。

效果：1×1、2×2 无限水源坑全部不合格；玩家必须把取水口建在真实的湖、河、海上。

## 4. 管网

- 不做流体模拟：管道只回答「有几个取水口」「旁边有哪些炼药锅」。
- 扫描由核心发起：BFS 遍历相连水管的非管道侧面，单次上限 4,096 格。
- 只在放置 / 邻居变化 / 区块加载时扫描，结果缓存在核心；**每 tick 不做世界查询**。
- 有取水口时，核心每 20 tick 补水 1 级（上限 3 级），并把管网旁的炼药锅补满（当作可视水箱）。

## 5. 机械能模型：传动轴、飞轮、液压机

```
 [熔炉]──[炼药锅]
       │
 [蒸汽机核心]──[传动轴]──[传动轴]──[传动轴]──[液压机]
                        └────────[飞轮]（可红石锁能）
```

### 5.0 四类装置的契约

| 类型 | 代表 | 行为 |
| --- | --- | --- |
| 产出装置 | 蒸汽机核心 | 结算进自己的缓冲，超过 10,000 kJ 的部分直接损耗；作为链条起点被下游「拉」 |
| 传输装置 | 传动轴 | 接收上游能量，按段长损耗很小百分比，暂存（每端 200 kJ），超过阈值直接损耗 |
| 耗能装置 | 液压机、磨盘 | 每 tick 向相邻上游索取，直接消耗，加工产物 |
| 储能装置 | 飞轮 | 与传输类似但阈值大（20,000 kJ），红石充能时**不放出**，下游拉不到东西 |

**能量流是「拉」的**：链条只记录自己的上游（存的是“上游坐标 + 相接面”），
下游不知道自己后面有谁，所以必须是下游向上游索取。这样能量实时、链条缓存两件事天然成立。

### 5.1 传动轴：一段只有首尾两个方块实体

| 项 | 值 |
| --- | --- |
| 连接面 | **只有 `axis` 的两端**；四侧完全不连接，不能转向（转向用转向齿轮箱） |
| 取能面 | 端点只在自己“朝外”的那一面 `canConnect`；侧面、对端都不给能量，彻底杜绝“贴边蹭能” |
| 段长上限 | 64 格（超长不视为同一段，提示改用齿轮箱中继） |
| 方块实体 | 只有段首、段尾各一个；中段是纯方块，不 tick、不存数据 |
| 端点字段 | `peer`（对端坐标）、`length`（本段方块数）、`buffer`（本端暂存）、`speed_rpm` |
| 首尾判定 | 沿 `axis` 双向走到底；整段重新判定发生在**方块更新**时，不实时更新 |
| 段内损耗 | 0.2% / 格，上限 60% |
| 段吞吐 | 每端每 tick 最多 10 kJ（= 200 kJ/s） |
| 暂存 | 每端 200 kJ；有下游时每 tick 补 2 kJ，便于观察 |

实现要点：

- 方块始终是 `BlockEntityProvider`，但 `createBlockEntity` 在“中段”返回 **null**；
  端点降级为中段时手动 `WorldChunk.removeBlockEntity(pos)`。这样一条 100 段轴只产生 2 个 BE。
- `WorldChunk.setBlockState` 在状态带 BE 且该位置无 BE 时会自动补建，所以端点升级不需要另写创建逻辑。
- 对称：两端都是 BE，谁那一侧有产出装置谁就当“首”。两端可以同时服务各自的下游，不搞“单首单尾”。
- **单格轴**也要能自洽：`refreshAround` 会先处理“自己这一格”，否则单独放一根轴时没有“邻居是轴”可触发，
  段长会停在 0、`peer` 为空，下游拉不到任何能量（已修）。
- 修正旧模型缺陷：旧传动轴六面互连，两条交叉的轴会误连；只认 `axis` 后天然隔离。

### 5.2 拉取与损耗

```
液压机 → 索取 2.5 kJ → 尾端向对端要 ceil(2.5 / 0.992) ≈ 2.53 kJ
                        → 首端从缓冲/产出装置取 2.53 kJ
                        → 尾端交付 floor(2.53 × 0.992) = 2 kJ
```

损耗在**交付时按段长一次扣掉**（`0.2% × length`），中间不重复结算。
不足 1 kJ 的零头记在端点的 `lossCarry` 里，攒够再补，避免每 tick 截断吃掉半 kJ（小功率机器会被饿死）。

### 5.3 转速

自产出装置输出以来沿段传递、**不影响能量结算**，用途：加工节拍（`t = 20 tick × 32/R`）、
联轴器换算、将来的变速齿轮箱（转速 ×2、每转做功 ÷2）。蒸汽机 32 RPM，液压机没有读到转速时按 32 处理。

### 5.4 液压机

| 项 | 值 |
| --- | --- |
| 朝向 | 水平 `facing`，正面朝玩家 |
| 输入口 | 上方、背面（`SidedInventory`，原版漏斗可直接用） |
| 输出口 | 下方、正面 |
| 能量 | 必须相邻传动轴端点（或产出/储能装置），否则 `no_drive` 停机 |
| 配方 | `steelcloud-industry:pressing`，字段 `ingredient` / `result` / `energy_kj` / `ticks` |
| 首批配方 | 钢锭 → 钢板（50 kJ / 20 tick）、钢板 → 钢制轴承（80 kJ / 30 tick） |
| 手持交互 | 手持物品右键直接塞入输入槽；空手右键读状态 |
| 状态 | `lit` 方块状态表示正在工作 |

加工时间与转速挂钩：`requiredTicks = ceil(ticks × 32 / RPM)`，每秒耗能 `energy_kj / ticks × RPM/32`，
上限 10 kJ/tick（= 200 kJ/s）。

### 5.5 代码落点

| 类 | 职责 |
| --- | --- |
| `DriveShaftBlock` | `axis` + `end` 两个属性，端点才建 BE，右键读段信息 |
| `ShaftSegments` | 段的收集、首尾判定、补/撤端点 BE（带重入保护） |
| `DriveShaftBlockEntity` | 端点：`peer` / `length` / `buffer` / `speed_rpm`，实现拉取 |
| `MechanicalEnergyProvider` | 可被下游拉取的装置接口（核心、飞轮、轴端点） |
| `MechanicalEnergyStorage` | 可存可取容器（飞轮、核心） |
| `MechanicalEnergyConsumer` | 耗能装置标记（液压机、联轴器） |
| `HydraulicPressBlock(Entity)` | 液压机：漏斗、拉能、配方进度 |
| `PressingRecipe` / `IndustryRecipes` | `steelcloud-industry:pressing` 配方类型 |
| `FlywheelBlockEntity` | 20,000 kJ 储能、0.5 kJ/s 自放电、红石锁能 |

## 6. 状态机

| code | 状态 | 触发 |
| --- | --- | --- |
| 0 | 待机 | 有锅炉但没在烧 |
| 1 | 运行 | 至少一台锅炉正在燃烧 |
| 2 | 缺水 | 水值为 0 且无取水口；燃料不点火，已点燃的立即压火 |
| 3 | 已满 | 能量达到 10,000 kJ，继续产出即损耗 |
| 4 | 无锅炉 | 六面没有熔炉/高炉 |

## 7. 数据

核心方块实体的 NBT 键：

| 键 | 类型 | 含义 |
| --- | --- | --- |
| `steelcloud:steam_energy` | double | 当前能量（kJ） |
| `steelcloud:steam_water` | int | 水值（1000 = 1 级） |
| `steelcloud:steam_water_debt` | double | 不足 1 级水的小数累计 |
| `steelcloud:steam_furnaces` | long[] | 绑定的锅炉坐标 |

锅炉侧只存一个 `steelcloud:steam_core`（long 坐标），因此区块重载后仍能重新解析。

飞轮存 `steelcloud:flywheel_energy`（double，kJ）与 `steelcloud:flywheel_locked`（boolean，红石锁）。

传动轴端点存 `steelcloud:peer`（long 坐标）、`steelcloud:length`、`steelcloud:buffer`、`steelcloud:speed`。
**链条方块列表不落盘**：每格只记自己的上游（这里表现为端点的 `peer`），
段长与首尾在方块更新时重扫；中段根本没有方块实体，所以也没有数据。

液压机存 `steelcloud:press_buffer`、`steelcloud:press_progress`、`steelcloud:press_active` 与两个物品槽。

## 8. 命令与验收

```
/steelcloud industry steam <x y z>     # 核心：能量 / 锅炉数 / 水位 / 取水口 / 状态
                                        # 锅炉：绑定到哪个核心（或未绑定）
/steelcloud industry steam here        # 用命令执行者当前位置
/steelcloud industry flywheel <x y z>  # 飞轮：储能 / 充满度 / 输入速率 / 红石锁状态
/steelcloud industry shaft <x y z>     # 传动轴端点：对端坐标 / 段长 / 本端缓存 / 转速 / 段内损耗
/steelcloud industry press <x y z>     # 液压机：转速 / 缓存 / 消耗 / 进度 / 输入输出槽
/steelcloud industry probe <x y z>     # 检测仪同源数据：任意实现了 DiagnosticProvider 的装置
```

### 8.1 检测仪

`steelcloud-industry:detector`（钢云检测仪）是手持工具：拿在主手或副手、准星指着任意方块，
右上角 HUD 会显示该装置的数据面板（方块名 + 若干行实时数据），指到非装置则面板留空。

实现链路：

```
客户端：准星 → BlockPos → 每 5 tick 发 probe_request
服务端：DiagnosticProvider.diagnosticLines() → 打包成 JSON 文本 → probe_result（每玩家 4 tick 限流）
客户端：缓存 600 ms → ProbeHud 在右上角绘制
```

为什么不在客户端自己算：能量、进度这些字段只在服务端 tick 里更新，客户端方块实体不 tick，
本地读只会读到 0。所以数据一律服务端给。

新增装置只要实现 `DiagnosticProvider`（返回文本行即可）就自动被检测仪支持，不用动网络层。

服务端等效验收（控制台逐条执行，坐标可换）：

```
fill 120 98 120 124 100 124 minecraft:water
setblock 122 100 127 minecraft:furnace
setblock 123 100 126 minecraft:water_cauldron[level=3]
setblock 122 100 126 steelcloud-industry:steam_engine_core
setblock 122 100 125 steelcloud-industry:copper_water_pipe
item replace block 122 100 127 container.1 with minecraft:coal 16
# 等 25 秒
steelcloud industry steam 122 100 126
```

预期：`Boilers: 1`、`Pipes: 1, intakes: 1`、`Water: 3000 / 3000`、`State: running`，能量每 10 秒 +250 kJ（约 25 kJ/s）。

把 `fill` 改成 `fill 200 98 200 201 100 201 minecraft:water`（2×2 水坑）再试，`intakes` 应为 `0`。

传动轴段验收（核心 `5 -60 8`，轴沿 x 铺 6..9，液压机在 10）：

```
fill 3 -62 6 14 -58 10 air
setblock 5 -60 8 steelcloud-industry:steam_engine_core
setblock 5 -59 8 minecraft:furnace
item replace block 5 -59 8 container.0 with minecraft:iron_ingot 8
item replace block 5 -59 8 container.1 with minecraft:coal 16
setblock 4 -60 8 minecraft:water_cauldron[level=3]
setblock 6 -60 8 steelcloud-industry:drive_shaft[axis=x]
setblock 7 -60 8 steelcloud-industry:drive_shaft[axis=x]
setblock 8 -60 8 steelcloud-industry:drive_shaft[axis=x]
setblock 9 -60 8 steelcloud-industry:drive_shaft[axis=x]
setblock 10 -60 8 steelcloud-industry:hydraulic_press[facing=west]
setblock 10 -59 8 minecraft:hopper[facing=down]
item replace block 10 -59 8 container.0 with steelcloud:steel_ingot 5
# 等 25 秒
steelcloud industry shaft 6 -60 8
data get block 8 -60 8          # 必须是「不是方块实体」
steelcloud industry press 10 -60 8
steelcloud industry steam 5 -60 8
```

预期：端点显示 `peer 9, -60, 8，length 4`；中段 `data get` 报「不是方块实体」（说明只有首尾有 BE）；
液压机 `Drive: 32.0 RPM`，`Output: Steel Plate x5`；核心 `Drive: 1 adjacent shaft segments (32.0 RPM)`。

飞轮储能 + 红石锁验收（不接锅炉，直接灌能量）：

```
setblock 8 -60 8 steelcloud-industry:flywheel
data merge block 8 -60 8 {"steelcloud:flywheel_energy":20000.0d}
setblock 9 -60 8 steelcloud-industry:drive_shaft[axis=x]
setblock 10 -60 8 steelcloud-industry:drive_shaft[axis=x]
setblock 11 -60 8 steelcloud-industry:hydraulic_press[facing=west]
setblock 11 -59 8 minecraft:hopper[facing=down]
item replace block 11 -59 8 container.0 with steelcloud:steel_ingot 3
steelcloud industry press 11 -60 8
```

给飞轮旁边放红石块再读：`Not powered` 变 `Redstone powered: not releasing energy`，液压机随即停止加工。

## 9. 机械动力（Create）兼容

钢云不内置动力系统替代品，但允许把蒸汽机的能量「兑换」给 Create —— 只走一个门，而且是单向门。

### 9.1 三条红线

| 红线 | 含义 | 代码落点 |
| --- | --- | --- |
| Create 的白送动力不进钢云 | 风车/水车/创造马达的 SU **绝不可能**变成 kJ | 联轴器只实现 `MechanicalEnergyConsumer`（进 kJ），不实现任何把 SU 吐成能量的路径 |
| kJ → SU 必须单向、有上限、有损耗 | 单台最多 100 kJ/s，换 512 SU，再打 9 折 | `MAX_KJ_PER_SECOND` / `SU_PER_KJ` / `LOSS` |
| 断料即断供 | 钢云侧停炉 → 应力容量归零 → Create 网络超载停摆 | `updateCapacity()` 里容量按一秒窗口重算，`notifyStressCapacityChange` |

目标：Create 玩家想用钢云的能量，就必须先有蒸汽机（烧煤、有水）；钢云玩家想接 Create 机器，就必须付 10% 损耗与单台 100 kJ/s 的硬上限。两边的门槛都不被绕过。

### 9.2 换算表

| 输入（钢云） | 输出（Create） | 说明 |
| --- | --- | --- |
| 0 kJ/s | 0 SU | 断料，下游立刻超载 |
| 25 kJ/s（默认单锅炉实测 24.4） | 112~115 SU @ 32 RPM | 一台蒸汽机 + 一台锅炉的稳态输出 |
| 50 kJ/s | 230 SU @ 32 RPM | |
| 100 kJ/s（上限） | 461 SU @ 32 RPM | 512 SU × 0.9 |

转速固定 32 RPM（Create 侧按 RPM 折算容量：`capacity = SU ÷ 32`，100 kJ/s 时 14.4 SU/RPM）。
为什么要定死转速：钢云的能量是「按量」结算的，没有真实转速；固定一个低速档，既不会让 Create 的转速依赖被打乱，也让它看起来像一台真正的低速大扭矩动力源。

### 9.3 方块与配方的门槛

- 方块：`steelcloud-industry:mechanical_coupling`（机械联轴器），六面可放，`axis` 决定哪两面能接轴；放置时优先对齐相邻的 Create 动力学方块或钢云传动轴。
- 配方：钢板 ×2 + 钢制轴承 ×2 + **Create 的石英安山机壳**（`create:andesite_casing`）。钢板/轴承只有液压机能做，所以链路是：蒸汽机 → 液压机 → 钢板/轴承 → 联轴器。
- 掉落、配方都挂 `fabric:mod_loaded create` 条件；没装 Create 时方块根本不会注册，存档里也不会出现「幽灵方块」。

### 9.4 条件注册（不单独开模组）

`SteelCloudIndustry#onInitialize` 先问 `FabricLoader.isModLoaded("create")`，命中才用 `Class.forName` 反射进入 `com.steelcloud.industry.compat.create.CreateCompat`。
这样 `CreateCompat` 里所有 Create 类型的 import 都不会在无 Create 的环境下被 JVM 解析，也就不需要「兼容附属模组」这种拆包。

编译期同理：Create 的发布 jar 是 intermediary 命名且带 22 个内嵌 JiJ 依赖，javac 直接读不了。
`tools/prepare_create_compat.py` 会下载钉死版本的 Create（`6.0.8.1+build.1744-mc1.20.1`，MIT），
用 tiny-remapper 把外层与全部内嵌 jar 从 intermediary 重映射到 yarn named，产物在 `build/create-compat/named`，
只作为 `compileOnly` 参与编译，**不会**打进我们的 jar、也不会被分发。

### 9.5 验收

无 Create 时（默认工程版本即可）：

```
# 启动日志应出现：未检测到 Create（机械动力），跳过联轴器等兼容内容
setblock 122 100 126 steelcloud-industry:mechanical_coupling
```

预期：`setblock` 失败（未知方块），服务端无异常、无 NoClassDefFoundError。
联轴器不写进原版 `mineable/pickaxe` 标签（否则没装 Create 时会刷 `missing references` 报错），
改成掉落表里挂 `minecraft:match_tool -> #minecraft:pickaxes`：效果一样是「必须用镐才掉」，但控制台干净。

有 Create 时（把 Create 与 fabric-api ≥ 0.92.6、loader ≥ 0.17.2 装上）：

```
setblock 122 100 126 steelcloud-industry:steam_engine_core
setblock 123 100 126 steelcloud-industry:drive_shaft
setblock 124 100 126 steelcloud-industry:mechanical_coupling
# 另一侧接 Create 的传动轴 + 一台 Create 机器（如磨盘）
# 等 20 秒
steelcloud industry steam 122 100 126
```

预期：`/steelcloud industry coupling 202 100 200` 与右键同源，稳定后显示
`输入 24.4 / 100.0 kJ/s`、`输出 112 SU @ 32 RPM`；`/data get block 202 100 200` 里
`Network.Capacity` 约 `112.4`，相邻 Create 轴的 `Speed` 为 `32.0f`、`Source` 指向联轴器。

把相邻的熔炉拆掉（煤炭一块要烧 80 秒，拆熔炉才能立刻断供），等待约 10 秒滑动窗口走完：
`Input 0.0`、`Output 0 SU`、`Network.Capacity 0.0` —— Create 侧有负载时即变红 overstressed。

## 10. 后续

- 更多耗能机器（磨盘 / 锯 / 锻锤），沿用 `MechanicalEnergyProvider` 拉取模型
- 调速器（按需燃烧，减少空转燃料浪费）
- 传动轴变体：转向齿轮箱（现在还不能转向）、皮带（跨距离、损耗更低）、变速齿轮箱（改 `speed_rpm`）
- 水泵（抽水耗能）、海水结垢（硬水降效率，需除垢）
- 烟囱（+5% 效率，否则积灰）
