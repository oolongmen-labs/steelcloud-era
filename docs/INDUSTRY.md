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

## 5. 传动轴与飞轮

```
 [熔炉]──[炼药锅]
       │
 [蒸汽机核心]──[传动轴]──[传动轴]──[飞轮]
```

### 5.1 为什么能量由核心推送

传动轴每段都挂一个方块实体自己跑 tick，在长轴上代价随长度线性增长，而且多段同时推会重复结算。
这里改成：**只有核心在 tick**，结构变化时用一次 BFS 记住「轴段数量 + 负载坐标」，之后每 tick 按缓存列表推送。
铺 100 段轴与铺 1 段轴的逻辑开销一样。

### 5.2 传输规则

| 项 | 值 |
| --- | --- |
| 推送速率 | 200 kJ/s（每 tick 10 kJ，多负载均分） |
| 损耗 | 2% + 0.2% / 段轴，上限 20%（2 段 → 2.4%） |
| 结算 | 每 tick 从核心缓冲扣「毛额」，负载只收到「毛额 ×(1−损耗)」 |

损耗是真实扣账：轴上损耗的能量从核心账上消失，不会退回缓冲，也不进飞轮。

### 5.3 飞轮

| 项 | 值 | 说明 |
| --- | --- | --- |
| 容量 | 20,000 kJ | ≈ 10 个煤的完全燃烧能量 |
| 自放电 | 0.5 kJ/s | 轴承摩擦，20,000 kJ 可撑约 11 小时 |
| 读取 | 右键 / 命令 | 储能、充满度、最近一秒输入速率 |

飞轮同时实现 `MechanicalEnergyStorage`（可存可取）与 `MechanicalEnergyConsumer`（只进），
后续机器直接从它的存储接口抽能量，等于一个就近的能量缓冲。

### 5.4 代码落点

| 类 | 职责 |
| --- | --- |
| `ConnectorBlock` | 水管/传动轴共用的六向连接 + 形状缓存基类 |
| `DriveShaftBlock` | 钢制传动轴（六面互连，无方块实体） |
| `ShaftNetwork` | 从核心出发的 BFS：轴段数 + 负载坐标，上限同管网 4,096 格 |
| `MechanicalEnergyConsumer` | 负载接口：`acceptEnergy(amount, simulate)` |
| `FlywheelBlockEntity` | 飞轮：容量、自放电、状态行 |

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

飞轮只存一个 `steelcloud:flywheel_energy`（double，kJ），容量与自放电常量走代码。
轴段数量、负载坐标不落盘——它们每次结构变化都会重新扫描，读档后由 `neighborUpdate` / 首次 tick 重建。

## 8. 命令与验收

```
/steelcloud industry steam <x y z>     # 核心：能量 / 锅炉数 / 水位 / 取水口 / 状态
                                        # 锅炉：绑定到哪个核心（或未绑定）
/steelcloud industry steam here        # 用命令执行者当前位置
/steelcloud industry flywheel <x y z>  # 飞轮：储能 / 充满度 / 输入速率
```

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

传动轴验收（接在上一段实验里，核心仍是 `122 100 126`）：

```
setblock 123 100 126 steelcloud-industry:drive_shaft
setblock 124 100 126 steelcloud-industry:drive_shaft
setblock 125 100 126 steelcloud-industry:flywheel
# 等 15 秒
steelcloud industry steam 122 100 126
steelcloud industry flywheel 125 100 126
```

预期：核心状态多一行 `Drive: 2 shafts, 1 loads, loss 2.4%`，核心 `Energy` 长期贴近 0（产出即被推走），
飞轮 `Stored` 每秒涨约 56 kJ，`input` 显示 55~65 kJ/s（蒸汽机按圈结算，输入是脉冲式的，
显示值取一秒净增，所以会在均值附近抖动）。

## 9. 后续

- 第一台真正的耗能机器（磨盘 / 锯 / 锻锤），从飞轮的 `MechanicalEnergyStorage` 抽能量
- 调速器（按需燃烧，减少空转燃料浪费）
- 传动轴变体：皮带（跨距离、损耗更低）、齿轮箱（转向 + 变速）
- 水泵（抽水耗能）、海水结垢（硬水降效率，需除垢）
- 烟囱（+5% 效率，否则积灰）
