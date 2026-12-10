# 钢云纪元（Steelcloud Era）

一个深度改造 Minecraft 玩法的大型整合包，拆成「核心 API + 内容模块」的多模块结构，全部模块同构建。

> 本文件为双语：上半为中文，English version below；最近变更只保留中文，放在文件最末尾。

## 模块

| 模块 | id | 状态 | 职责 |
| --- | --- | --- | --- |
| 核心 | `steelcloud-core` | 可用 | API 契约层：注册工具、服务发现、材料、纹饰、货币/支付、公司/售货员接口 |
| 生存 | `steelcloud-survival` | 进行中 | 竹系材料、盔甲与防护服、工具、食物 |
| 工业 | `steelcloud-industry` | 进行中 | 蒸汽机（核心 / 铜水管 / 传动轴 / 飞轮 / 液压机）+ Create 联轴器；后续烧钢锅、水车、磨盘、转向齿轮箱 |
| 社会 | `steelcloud-society` | 进行中 | 政府（启动资金/税收）与商业（售货员、市场价、公司） |
| 交通 | `steelcloud-transport` | 模板 | 列车、线路、车站与调度 |

## 已实现功能

### 工业
- 蒸汽机核心 `steelcloud-industry:steam_engine_core`：贴 1~6 台熔炉/高炉即为多方块蒸汽机，只往燃料槽塞燃料就能工作（输入槽留空进度条照走），每圈结算 250 kJ × 效率（η = 1 + 0.15×(N−1)，最多按 6 台算）
- 能量缓冲 10,000 kJ，满了继续产出并直接损耗；水耗 2,500 kJ / 级（一锅满水 7,500 kJ），缺水自动压火
- 铜水管 `steelcloud-industry:copper_water_pipe`：六面自动互连，管网任一管段贴着「开放水域」即为取水口，自动补水；2×2 无限水坑与室内加盖水池不合格（判定规则见 `docs/INDUSTRY.md` 3）
- 传动轴 `steelcloud-industry:drive_shaft`：改成 `axis` 单轴（四侧不连、不能转向），**只有段首/段尾各一个方块实体**，中段是纯方块；段长上限 64 格，段内损耗 0.2%/格，每端暂存 200 kJ、每端最多 200 kJ/s
- 能量改成「拉」式：产出装置（蒸汽机）只结算进自己缓冲，由下游按需索取；传动轴尾端向对端要、对端向产出装置要，损耗在交付时按段长一次扣掉；链条不存列表，每格只记上游，方块更新时重扫首尾
- 飞轮 `steelcloud-industry:flywheel`：20,000 kJ 缓冲罐 + 0.5 kJ/s 轴承自放电，**红石充能时不放出能量**（下游拉不到东西），右键读储能 / 充满度 / 输入速率 / 锁能状态
- 液压机 `steelcloud-industry:hydraulic_press`：第一台加工型耗能装置，水平朝向；上方/背面进料、下方/正面出料（原版漏斗直接可用），必须接传动轴否则停机；配方类型 `steelcloud-industry:pressing`（`ingredient` / `result` / `energy_kj` / `ticks`），首批：钢锭→钢板（50 kJ / 20 tick）、钢板→钢制轴承（80 kJ / 30 tick），加工时间随转速缩放
- `MechanicalEnergyStorage`（可存可取）与 `MechanicalEnergyConsumer`（只进）接口，为后续机器、调速器预留统一口径
- 机械联轴器 `steelcloud-industry:mechanical_coupling`（**仅在装了 Create 时注册**）：钢云 kJ 单向换 Create 应力，100 kJ/s 上限 → 512 SU × 0.9 损耗，固定 32 RPM；断料后应力容量归零，下游自动超载停机
- 兼容内容不单独开模组：`FabricLoader.isModLoaded("create")` + 反射加载 `compat.create.CreateCompat`，没装 Create 时该类根本不被 JVM 解析
- 编译期靠 `tools/prepare_create_compat.py` 把 Create（钉死 6.0.8.1，MIT）连同 22 个内嵌 JiJ 从 intermediary 重映射到 named，产物只作 `compileOnly`，不分发、不打进 jar
- 钢云检测仪 `steelcloud-industry:detector`：手持（主手或副手）并用准星对准任意装置，右上角 HUD 显示其实时数据；数据由服务端 `DiagnosticProvider` 提供，客户端只缓存显示
- 调试：`/steelcloud industry steam <x y z>` 读核心状态（对锅炉使用则显示绑定关系）；`/steelcloud industry flywheel <x y z>` 读飞轮；`/steelcloud industry shaft <x y z>` 读传动轴端点（对端 / 段长 / 缓存 / 转速 / 损耗）；`/steelcloud industry press <x y z>` 读液压机（转速 / 缓存 / 消耗 / 进度 / 槽位）；`/steelcloud industry probe <x y z>` 读检测仪同源数据

### 核心
- 钢、铝合金材料与 Phase A 盔甲、4 种功能纹饰
- 物理货币：彩虹币 `caihongcity:chb`（NBT 面额 `Denomination`，同面额才堆叠；提示框显示面额，贴图按面额分深浅，创造标签页每个面额各一份）
- 钱包 `steelcloud:wallet`：另一手存入 / 右键打开 9×3 箱格界面 / 潜行快捷取最大面额一叠；提示框列出内容物与合计
- 支付：净转移 + 两阶段 DP 找零，支持玩家↔玩家、玩家↔任意物品栏

### 社会
- 首次进入存档/服务器发放启动资金：1 个钱包 + 50 张 100 面额（= 5000 CHB），幂等
- 售货员 `steelcloud-society:salesperson`：玩家外观、无血量；同时绑定**工作方块**与**柜台**，任一被拆/被替换即移除；每天补货清算后在工位换班重生（可配置）
- 每日清晨自动补货：现金每种面额补到 64 张、商品随机 8 种补到 64 件（数量可在配置里改）
- 柜台交易：玩家在柜台买货，`payToVoidWithChange` 现收现铸（不足面额时多付找零），售货员不持有货币；营业收入当场进政府/企业账面
- 找零求解：前缀可达性位图 + 逐面额回溯，保证张数不超玩家持有，10 万上限下开销可忽略
- 市场价：近期非政府成交均价，无成交回退村民基准价（1 绿宝石 = 10 CHB）
- 探索知识：背包内容**变化时**才采样（拾取/容器/命令等写入点统一触发），不轮询
- 售卖白名单：默认不售，内置名单 `data/steelcloud-society/sale_whitelist.json` + 配置文件 `config/steelcloud-society-sale-whitelist.json` + 其它模组 API 注册，三处合并；货币/钱包/附魔永远不售
- 政府账户：每个新存档首次启动自动建立，账面初始 1000 CHB（营业额、税收的归集方）
- 公司：可创建多个、名称全局唯一、起始资金 ≥ 1000（配置可改）；**物品栏有两个按钮**——“创建企业”（填名称与起始资金，钱从身上现金扣）与“领取执照”（从自己可操作的企业里选一个，直接发一张营业执照）
- 不预置测试企业：用 `company create` 自己建一家即可；企业操作权只认所有者本人
- 营业执照：提示框显示归属企业与**企业 ID**；右键打开操作面板（当前为空白面板，功能待接入）
- 全部数值参数走 `config/steelcloud-society.properties`，`/steelcloud society reload` 热重载

## 调试命令（全部要求 OP）

存档数据在 `<存档>/world/data/` 下按域拆成 `steelcloud_society_meta/accounts/market/companies.dat` 四份（损坏隔离），详见 `docs/SOCIETY.md` 8.5。开发期（0.x）存档布局随时可变、不做迁移；正式版之后所有新版本必须兼容旧正式版存档。

创建售货员时的绑定规则：工作方块 = 玩家脚下那格方块，柜台 = 它往东 2 格（两个都会绑定，任一被拆售货员消失）。

### 核心

```
/steelcloud debug economy|health|currency <玩家>   # 占位，当前只回「尚未实现」
/steelcloud debug train list                       # 占位
/steelcloud reload tables                          # 占位
/steelcloud compat                                 # 占位
```

### 工业

```
/steelcloud industry steam <x y z>        # 核心：能量 / 锅炉数 / 水位 / 取水口 / 传动轴 / 状态
/steelcloud industry steam here           # 用执行者当前位置
/steelcloud industry steam <锅炉坐标>      # 对锅炉使用同一条命令：显示绑定到哪个核心
/steelcloud industry flywheel <x y z>     # 飞轮：储能 / 充满度 / 最近一秒输入速率
/steelcloud industry coupling <x y z>     # 联轴器：输入 kJ/s / 输出 SU（需装了 Create，否则方块不存在）
/steelcloud industry shaft <x y z>        # 传动轴端点：对端坐标 / 段长 / 本端缓存 / 转速 / 段内损耗
/steelcloud industry press <x y z>        # 液压机：转速 / 缓存 / 每秒消耗 / 进度 / 输入输出槽
/steelcloud industry probe <x y z>        # 检测仪同源数据（任意 DiagnosticProvider 装置）
```

联轴器也可以直接右键：输出与命令同源；装了 Create 时轴上的护目镜（goggles）同样显示 SU。

### 社会

```
/steelcloud society clerk spawn treasury             # 政府售货员
/steelcloud society clerk spawn company <企业名|UUID> # 企业售货员（必须是你的企业）
/steelcloud society clerk list | restock <uuid> | remove <uuid>
/steelcloud society trade [list]                    # 身边 8 格售货员的货架与单价
/steelcloud society trade buy <itemId> <数量>        # 就近下单，与服务端 GUI 同一条路径
/steelcloud society trade sell <itemId> <数量>       # 就近把背包里的物品卖给柜台（政府按物价表收购）
/steelcloud society trade price <itemId>             # 就近柜台的买价 / 收购价
/steelcloud society price <itemId>                   # 直接查物价表（买价 / 收购价 / 每日上限 / 表版本），不需要玩家
/steelcloud society company create <名称> <起始资金>
/steelcloud society company create-free <名称> <资金>  # 同 create，但不从身上扣钱（管理员造测试企业）
/steelcloud society company list | license <企业名|UUID>
/steelcloud society company info <企业名|UUID>              # 资产 / 库存 / 所有者
/steelcloud society company assets <企业> add|remove <数量>  # 改账面资产（测试用）
/steelcloud society company stock <企业> <itemId> add|remove <数量>
/steelcloud society company price <企业> <itemId> <价格>
/steelcloud society policy add|remove <itemId> | list | reload
/steelcloud society config | reload
/steelcloud society debug known
/steelcloud society debug know <itemId>             # 手动把一个物品标记为「已知」（测试补货 / 解锁）
/steelcloud society unlock                          # 看定时解锁的候选数量
/steelcloud society unlock force                    # 立刻抽一个候选解锁
/steelcloud society unlock interval <ticks>         # 改定时解锁周期（写回配置）
/steelcloud society debug sell [on|off]              # 打印补货时哪些物品进入了售卖列表
/steelcloud society debug highlight [on|off]         # 只对自己生效：给售货员的工作方块/柜台罩附魔光泽
```

## 构建

```
JAVA_HOME=<jdk17> ./gradlew build        # 详见 docs/BUILD.md
```

## 文档索引

所有文档都在仓库里，按「先看哪份」排序。新增文档时同步加一行，并写清**什么时候该看它**。

| 文档 | 位置 | 用途 | 什么时候看 |
|---|---|---|---|
| 本文件 | `README.md` | 项目总览：模块划分、已实现功能、调试命令、最近变更 | 第一次进仓库 |
| 版本规则 | `docs/VERSIONING.md` | 版本号怎么定、什么时候递增、模块锁步与发版检查清单 | **发版前**、改版本号时 |
| 模块地图 | `docs/MODULES.md` | 五个模块的职责、依赖关系、共享材料归属、新增模块的步骤 | 想知道某功能该放哪个模块、或要加新模块 |
| 核心 API | `docs/CORE_API.md` | 核心对外契约：经济/交易/市场/公司接口、NBT 面额模式、版本规则 | **改任何接口签名之前**（先改文档再改代码） |
| 工业 | `docs/INDUSTRY.md` | 蒸汽机与管网、机械能模型（传动轴/飞轮/液压机）、转速、Create 兼容、验收命令 | 动工业数值、加机器、查机械能规则 |
| 生存 | `docs/SURVIVAL.md` | 生存模块边界、材料与盔甲、「光辉」附魔、随机附魔书 | 加生存物品/附魔，或查附魔行为 |
| 社会 | `docs/SOCIETY.md` | 政府账户与财政、售货员与补货、每日限额、公司、虚拟账户、存档布局、配置项 | 改经济数值、交易规则、配置键 |
| 售卖白名单 | `docs/SALE_WHITELIST.md` | 白名单判定流程、配置格式、其它模组接入方式 | 要调整政府卖什么、或在别的模组里登记商品 |
| 货币 NBT | `docs/CURRENCY_NBT.md` | 彩虹币面额的 NBT 口径与彩虹市对接约定 | 动货币物品、面额阶梯、跨模组兼容 |
| 链路状态 | `docs/STATUS.md` | 十条链路（机械能/经济/交易/货币/附魔/注册/存档/客户端…）逐环状态 + 实机测试清单 | **发版前**看还有哪些 🟡 待实机；测完往里填记录 |
| 构建说明 | `docs/BUILD.md` | JDK/Gradle 环境、多模块构建、常见构建问题 | 构建失败、换机器、加模块时 |
| Phase A 盔甲 | `docs/PHASE_A_ARMOR.md` | 盔甲与铝合金阶段的已裁定设计（含未实现项） | 回查早期设计取舍，或继续做盔甲纹饰 |
| 彩虹币贴图 | `steelcloud-core/src/main/resources/assets/caihongcity/textures/item/README.md` | 各面额贴图与 `CustomModelData` 的对应关系 | 画/改货币贴图时（资源目录内，避免和代码脱节） |

**推荐阅读顺序**：`README` → `MODULES` → 对应模块文档（`INDUSTRY` / `SURVIVAL` / `SOCIETY`）→ 改接口前 `CORE_API` → 发版前 `STATUS`。

**维护约定**：根目录只放这一份 `README.md` 做索引；一个主题一个文档，不新开“临时说明.md”。文档内容变更跟代码同一次提交，README 的「最近变更」记一句。

- **更新日志（最近变更）固定在文档末尾**，不插在正文中间；条目按日期倒序，最新的在最上面。
- 「最近变更」只保留**最近 20 条**，多出的整段移到 [`docs/CHANGELOG_ARCHIVE.md`](docs/CHANGELOG_ARCHIVE.md)（按年份分段），由维护者或 AI 定期清理。

---

# Steelcloud Era (English)

A large modpack that deeply reworks Minecraft gameplay, split into a multi-module structure of "core API + content modules", all built together.

> Chinese version above, English version here. The changelog is kept in Chinese only, at the end of this file.

## Modules

| Module | id | Status | Responsibility |
| --- | --- | --- | --- |
| Core | `steelcloud-core` | usable | API contract layer: registration helpers, service discovery, materials, trims, currency/payment, company/salesperson interfaces |
| Survival | `steelcloud-survival` | in progress | Bamboo materials, armour and protective suits, tools, food |
| Industry | `steelcloud-industry` | in progress | Steam engine (core / copper pipe / drive shaft / flywheel / hydraulic press) plus the Create coupling; later the scorched-steel cauldron, water wheel, millstone, bevel gearbox |
| Society | `steelcloud-society` | in progress | Government (starting funds / taxes) and commerce (salespeople, market prices, companies) |
| Transport | `steelcloud-transport` | template | Trains, lines, stations and scheduling |

## Implemented features

### Industry
- Steam engine core `steelcloud-industry:steam_engine_core`: attach 1–6 furnaces/blast furnaces to form a multiblock steam engine; feeding only the fuel slot is enough (an empty input slot still advances the bar); each cycle pays 250 kJ × efficiency (η = 1 + 0.15×(N−1), capped at 6 furnaces)
- Energy buffer 10,000 kJ; when full it keeps producing and simply loses the surplus; water costs 2,500 kJ per level (a full cauldron holds 7,500 kJ), and running dry throttles the fire automatically
- Copper water pipe `steelcloud-industry:copper_water_pipe`: auto-connects on all six faces; any pipe segment touching "open water" becomes an intake and refills automatically; 2×2 infinite pools and roofed indoor pools do not qualify (rules in `docs/INDUSTRY.md` 3)
- Drive shaft `steelcloud-industry:drive_shaft`: single `axis` (no side connections, cannot turn), **only the two ends of a run hold a block entity**, the middle is a plain block; run length ≤ 64 blocks, 0.2 % loss per block, 200 kJ buffered per end and at most 200 kJ/s per end
- Energy is pull-based: producers (the steam engine) only settle energy into their own buffer and downstream consumers pull on demand; the shaft's far end asks the other end, which asks the producer, and loss is deducted once per delivery by run length; the chain stores no list, each block only remembers its upstream, and the ends are rescanned on block updates
- Flywheel `steelcloud-industry:flywheel`: 20,000 kJ buffer plus 0.5 kJ/s bearing self-discharge; **it releases nothing while redstone-powered** (downstream pulls nothing); right click reads stored energy / fill / input rate / lock state
- Hydraulic press `steelcloud-industry:hydraulic_press`: the first processing consumer, horizontal facing; input from above/back, output below/front (vanilla hoppers work directly), idle without a drive shaft; recipe type `steelcloud-industry:pressing` (`ingredient` / `result` / `energy_kj` / `ticks`); first recipes: steel ingot → steel plate (50 kJ / 20 ticks), steel plate → steel bearing (80 kJ / 30 ticks), processing time scales with RPM
- `MechanicalEnergyStorage` (store and take) and `MechanicalEnergyConsumer` (take only) interfaces, giving later machines and governors one shared contract
- Mechanical coupling `steelcloud-industry:mechanical_coupling` (**registered only when Create is installed**): one-way Steelcloud kJ → Create stress, 100 kJ/s ceiling → 512 SU × 0.9 loss, fixed 32 RPM; with no input the stress capacity drops to zero and the Create network overloads and stops
- Compatibility code does not become its own mod: `FabricLoader.isModLoaded("create")` plus reflective loading of `compat.create.CreateCompat`; without Create the JVM never parses that class
- At compile time `tools/prepare_create_compat.py` remaps Create (pinned to 6.0.8.1, MIT) and its 22 embedded JiJ jars from intermediary to named; the output is `compileOnly` only, never distributed or bundled into the jar
- Steelcloud detector `steelcloud-industry:detector`: hold it (main or off hand) and aim at any device to see live data on a top-right HUD; data comes from the server-side `DiagnosticProvider`, the client only caches and draws
- Debug: `/steelcloud industry steam <x y z>` reads the core (used on a boiler it shows the binding); `... flywheel <x y z>`; `... shaft <x y z>` (peer / length / buffer / RPM / loss); `... press <x y z>` (RPM / buffer / draw / progress / slots); `... probe <x y z>` (the detector's data source)

### Core
- Steel and aluminium alloy materials, Phase A armour and 4 functional trims
- Physical currency: the rainbow coin `caihongcity:chb` (NBT `Denomination`, only equal denominations stack; tooltips show the denomination, textures are tiered by value, the creative tab holds one entry per denomination)
- Wallet `steelcloud:wallet`: deposit from the other hand / right click opens a 9×3 chest grid / sneak to take one stack of the largest denomination; the tooltip lists contents and total
- Payment: net transfer plus two-phase DP change-making, supporting player↔player and player↔any inventory

### Society
- Starting funds on first join of a save/server: 1 wallet + 50×100 (= 5000 CHB), idempotent
- Salesperson `steelcloud-society:salesperson`: player appearance, no health; bound to both a **work block** and a **counter**, removed when either is broken or replaced; after the daily restock settlement it respawns on shift at its workstation (configurable)
- Automatic restock every dawn: cash refilled to 64 of each denomination, 8 random goods refilled to 64 each (counts configurable)
- Counter trading: the player buys at the counter and `payToVoidWithChange` mints on the spot (overpay produces change); the salesperson holds no money, revenue lands in the government/company ledger immediately
- Change-making: prefix-reachability bitmap plus per-denomination backtracking, guaranteeing the player is never asked for more notes than they hold; negligible cost even at the 100k ceiling
- Market price: recent average of non-government trades, falling back to villager base prices when there are none (1 emerald = 10 CHB)
- Discovery knowledge: sampled only **when inventory contents change** (pickup/container/command write points all trigger it), never polled
- Sale whitelist: nothing is sold by default; the built-in list `data/steelcloud-society/sale_whitelist.json`, the config file `config/steelcloud-society-sale-whitelist.json` and other mods' API registrations are merged; currency, wallets and enchanted books are never sold
- Government account: created automatically on the first start of every new save, starting balance 1000 CHB (the sink for revenue and taxes)
- Companies: several per save, globally unique names, starting capital ≥ 1000 (configurable); the **inventory has two buttons** — "create company" (name plus starting capital, paid from carried cash) and "claim licence" (pick one of your companies and receive a business licence)
- No test companies are pre-seeded: create one with `company create`; operating rights belong only to the owner
- Business licence: the tooltip shows the owning company and its **company ID**; right click opens the operation panel (currently blank, features pending)
- All numeric parameters live in `config/steelcloud-society.properties`, hot-reloaded by `/steelcloud society reload`

## Debug commands (all require OP)

Save data lives under `<save>/world/data/`, split by domain into four files `steelcloud_society_meta/accounts/market/companies.dat` (corruption isolation), see `docs/SOCIETY.md` 8.5. During 0.x the layout may change at any time with no migration; after the first stable release every new version must stay compatible with all older stable saves.

Salesperson binding on creation: the work block is the block under the player's feet, the counter is 2 blocks east of it (both are bound; breaking either removes the salesperson).

### Core

```
/steelcloud debug economy|health|currency <player>  # placeholder, currently answers "not implemented"
/steelcloud debug train list                        # placeholder
/steelcloud reload tables                           # placeholder
/steelcloud compat                                  # placeholder
```

### Industry

```
/steelcloud industry steam <x y z>        # core: energy / boilers / water level / intake / shaft / state
/steelcloud industry steam here           # use the executor's position
/steelcloud industry steam <boiler pos>   # same command on a boiler: shows which core it is bound to
/steelcloud industry flywheel <x y z>     # flywheel: stored / fill / input rate over the last second
/steelcloud industry coupling <x y z>     # coupling: input kJ/s / output SU (needs Create, otherwise no such block)
/steelcloud industry shaft <x y z>        # shaft end: peer position / run length / local buffer / RPM / loss
/steelcloud industry press <x y z>        # press: RPM / buffer / draw per second / progress / in and out slots
/steelcloud industry probe <x y z>        # the detector's data source (any DiagnosticProvider device)
```

The coupling also answers on right click with the same output; with Create installed, goggles on the shaft show SU too.

### Society

```
/steelcloud society clerk spawn treasury              # government salesperson
/steelcloud society clerk spawn company <name|UUID>   # company salesperson (must be your company)
/steelcloud society clerk list | restock <uuid> | remove <uuid>
/steelcloud society trade [list]                      # stock and unit prices of salespeople within 8 blocks
/steelcloud society trade buy <itemId> <count>        # buy from the nearest counter, same path as the GUI
/steelcloud society trade sell <itemId> <count>       # sell from the inventory to the nearest counter (government buys at price table)
/steelcloud society trade price <itemId>              # nearest counter's buy / buy-back price
/steelcloud society price <itemId>                    # price table lookup (buy / buy-back / daily cap / table version), no player needed
/steelcloud society company create <name> <capital>
/steelcloud society company create-free <name> <funds> # same as create but without charging the player (admin test companies)
/steelcloud society company list | license <name|UUID>
/steelcloud society company info <name|UUID>               # assets / stock / owner
/steelcloud society company assets <company> add|remove <n> # adjust ledger assets (testing)
/steelcloud society company stock <company> <itemId> add|remove <n>
/steelcloud society company price <company> <itemId> <price>
/steelcloud society policy add|remove <itemId> | list | reload
/steelcloud society config | reload
/steelcloud society debug known
/steelcloud society debug know <itemId>               # mark an item as known (test restock / unlocks)
/steelcloud society unlock                            # number of scheduled-unlock candidates
/steelcloud society unlock force                      # unlock one random candidate now
/steelcloud society unlock interval <ticks>           # change the unlock period (written back to config)
/steelcloud society debug sell [on|off]               # log which items entered the sale list during restock
/steelcloud society debug highlight [on|off]          # self only: glint the salesperson's work block / counter
```

## Build

```
JAVA_HOME=<jdk17> ./gradlew build        # see docs/BUILD.md
```

## Documentation index

All docs live in the repo, ordered by "what to read first". When adding a doc, add a row and state **when to read it**.

| Doc | Location | Purpose | When to read |
|---|---|---|---|
| This file | `README.md` | Project overview: module split, implemented features, debug commands, recent changes | First time in the repo |
| Version rules | `docs/VERSIONING.md` | How versions are chosen, when to increment, module lock-step and release checklist | **Before a release**, when bumping versions |
| Module map | `docs/MODULES.md` | Responsibilities and dependencies of the five modules, shared material ownership, steps to add a module | Deciding where a feature belongs, or adding a module |
| Core API | `docs/CORE_API.md` | Core contracts: economy/trade/market/company interfaces, NBT denomination model, version rules | **Before changing any interface signature** (docs first, code second) |
| Industry | `docs/INDUSTRY.md` | Steam engine and pipes, mechanical energy model (shaft/flywheel/press), RPM, Create compatibility, acceptance commands | Touching industry numbers, adding machines, checking energy rules |
| Survival | `docs/SURVIVAL.md` | Survival boundaries, materials and armour, the "Glory" enchantment, random enchantment books | Adding survival items/enchantments, or checking enchantment behaviour |
| Society | `docs/SOCIETY.md` | Government accounts and finances, salespeople and restocking, daily caps, companies, virtual accounts, save layout, config keys | Changing economy numbers, trade rules, config keys |
| Sale whitelist | `docs/SALE_WHITELIST.md` | Whitelist decision flow, config format, how other mods register goods | Adjusting what the government sells, or registering goods from another mod |
| Currency NBT | `docs/CURRENCY_NBT.md` | Rainbow coin denomination NBT and the CaihongCity integration contract | Changing currency items, denomination ladder, cross-mod compatibility |
| Link status | `docs/STATUS.md` | Ten links (mechanical energy / economy / trade / currency / enchantments / registration / saves / client …) stage by stage + live checklist | **Before a release** to see what is still 🟡; fill in results after testing |
| Build guide | `docs/BUILD.md` | JDK/Gradle environment, multi-module build, common build problems | Build failures, new machine, adding modules |
| Phase A armour | `docs/PHASE_A_ARMOR.md` | Settled design for the armour and aluminium alloy phase (including unimplemented items) | Looking back at early design decisions, or continuing armour trims |
| Coin textures | `steelcloud-core/src/main/resources/assets/caihongcity/textures/item/README.md` | Mapping between denomination textures and `CustomModelData` | Drawing/changing coin textures (kept in the resource dir so it stays with the code) |

**Recommended reading order**: `README` → `MODULES` → the relevant module doc (`INDUSTRY` / `SURVIVAL` / `SOCIETY`) → `CORE_API` before changing interfaces → `STATUS` before a release.

**Maintenance rules**: only this one `README.md` sits at the root as the index; one topic per doc, no ad-hoc "notes.md". Docs change in the same commit as the code, with a line in the README changelog.

- **The changelog ("recent changes") is fixed at the end of the document**, never in the middle; entries are ordered newest first.
- Keep only the **latest 20 entries**; older ones move to [`docs/CHANGELOG_ARCHIVE.md`](docs/CHANGELOG_ARCHIVE.md) (split by year), cleaned up periodically by the maintainer or an AI.

---

## 最近变更（仅中文）

### 2026-12-11 README 双语

- README 改为中英双语：中文全文在前，英文全文在后（含模块、已实现功能、调试命令、文档索引全部对照）；最近变更只保留中文，放在文件最末尾。

### 2026-12-10 文档：更新日志移到末尾 + 只留最近 20 条

- 「最近变更」从正文中间（调试命令之后）移到文档最末尾，新条目仍按日期倒序放最前。
- 只保留最近 20 条，更早的 4 条整段移到 `docs/CHANGELOG_ARCHIVE.md`（按年份分段）；后续由维护者或 AI 定期把溢出条目归档过去。
- 「文档索引」的维护约定补上这两条口径，与彩虹市、瓶盖模组保持同一套文档机制。

### 2026-12-06 修复：方块挖掘工具与掉落 / loader 统一 0.16.10

- **修复：工业机器与竹合金块挖了不掉东西**。`requiresTool()` 与 `mineable/pickaxe` 标签必须成对出现：只写 `requiresTool()` 不进标签，1.20.1 会判定「工具不对」，镐子挖下去只碎不落。上一轮合并标签时只列了 5 个方块，`hydraulic_press`、`mechanical_coupling`、`bamboo_alloy_block` 三个漏在标签外。
- 标签结构改为「核心一份 + 子模块子标签」：`data/minecraft/tags/blocks/*` 仍只在 `steelcloud-core` 一份，子模块方块通过 `steelcloud:` 命名空间的 `#steelcloud:blocks/pickaxe_industry`、`..._industry_create`、`..._survival` 引用进来。联轴器单独挂 `fabric:mod_loaded: create`——它本来就只有装了 Create 才注册，挂在通用子标签里会在没装 Create 时留下悬空 id。
- 所有 11 个注册方块的 `Settings` 统一显式 `requiresTool()`，并全部进 `mineable/pickaxe` + `needs_stone_tool`（石镐及以上）；掉落表逐一核对，`<命名空间>:<方块名>` 一一对应，无缺漏。
- `tools/gen_phase_a_assets.py` 同步改为生成子标签结构，避免重跑生成器把修复覆盖回旧版本。
- **Fabric Loader 下界统一为 `>=0.16.10`**：五个模块的 `fabric.mod.json` 与 `gradle.properties` 的 `loader_version`（0.17.2 → 0.16.10）一起对齐，与 BottleCapMod、CaihongCity 同一口径。此前声明 `>=0.15.0`，而实际用的 Fabric API 0.92.6 要求 ≥0.16.10，声明与事实不符。

### 2026-12-06 修复：货币注册顺序 / 原版标签与竹系贴图同路径冲突

- `RainbowCurrency.register()` 不再在「彩虹市已进包但还没跑初始化」时提前 `return`：改为先自行注册 `caihongcity:chb` 兜底（彩虹市随后 `registerOrReuse` 复用），钱包 `steelcloud:wallet`、`CurrencySpec`、货币物品栏一律无条件注册。
  修掉 `steelcloud-core` 先于 `caihongcity-currency` 初始化时钱包缺失、`FirstJoinGrant` 拿 `AIR` 拼出空物品栈、新玩家启动资金被吞却仍标记「已发放」的问题。
- 原版方块标签收归核心：`data/minecraft/tags/blocks/mineable/pickaxe.json`、`needs_stone_tool.json` 只在 `steelcloud-core` 保留一份（铝矿/铝块 + 工业四件套的并集，`fabric:any_mod_loaded` 门控 industry / survival），删掉 survival、industry 里的同名副本。
  数据包不会合并同路径文件，两个模块各放一份时后加载者会整体覆盖，另一半方块就丢镐标签。
- 删掉 `steelcloud-core` 里与 `steelcloud-survival` 重名且内容不同的 `bamboo_fiber.png` / `bamboo_alloy_ingot.png`：竹系物品贴图只由 survival 提供，不再取决于加载顺序。
- `tools/gen_phase_a_assets.py` 同步改为写合并后的标签（含工业方块与加载条件），避免重新生成资源时把上面的修复覆盖回去。

### 2026-12-06 版本：全部模块统一为 1.0.0 + 版本号规则

- `mod_version` 与 `core_api_version` 由 0.1.0 升到 1.0.0；四个子模块 `fabric.mod.json` 的前置下界同步为 `>=1.0.0`。
- 新增 `docs/VERSIONING.md`：开发中版本号 = 下一个正式版号（不用 SNAPSHOT）；1.0.0 正式发布后，下一个测试版由维护者通知改为 1.1.0；PATCH 只做热修；模块锁步同号；`SchemaVersion` 与 mod 版本解耦；附发版检查清单。
- `docs/CORE_API.md` 去掉“v0.1.0 构思阶段”的过期说明，改为与 `mod_version` 同步；`docs/MODULES.md` 的依赖示例同步。

### 2026-12-06 文档：README 增加完整文档索引

- 根目录 `README.md` 的「文档」小节改为「文档索引」表格，覆盖全部 12 份 Markdown（模块/API/工业/生存/社会/白名单/货币/状态/构建/Phase A/货币贴图说明），每份标注位置、用途和「什么时候看」。
- 补充推荐阅读顺序与维护约定（根目录只留一份 README 做索引）。

### 2026-12-06 文档：链路状态与实机测试清单

- 新增 `docs/STATUS.md`：按「产物 → 传输/结算 → 消费端」列出机械能、机械动力兼容、政府经济、售货员交易、货币、附魔、模块注册、存档、客户端呈现、交通共 10 条链路，逐环标注 ✅已实现 / 🟡待实机 / 🟠部分 / ⛔未实现。
- 附 P0/P1/P2 三档实机测试清单（只收客户端才能验证的项）与实测记录表；README 文档索引已加链接。

### 2026-12-06 生存：随机附魔书

- 新增三档随机附魔书（三个独立 id，贴图直接对应，避免 NBT 档位与模型错位）：
  - `steelcloud:random_enchant_book`（一阶，附魔等级 5–19，深紫）
  - `steelcloud:random_enchant_book_t2`（二阶，20–29，青碧）
  - `steelcloud:random_enchant_book_t3`（三阶，30–39，金橙，宝藏附魔开放，可出经验修补）
- 右键按档位抽一个附魔等级，用附魔台同款 `EnchantmentHelper.generateEnchantments(..., treasureAllowed=true)` 生成候选并随机取一条写入附魔书；不消耗经验、无冷却。
- 贴图以原版附魔书为骨架重映射配色 + 问号：一阶金问号、二阶浅青问号、三阶暖白问号加深棕描边（金底上深色问号辨识度太低，已改），脚本 `tools/gen_random_enchant_book.py`（一次出三张 + 并排预览）。
- 创造栏三档各一个；**获取方式待定**，暂不加入合成与掉落表。
- 实测（开发服）：三个 id 召唤后分别显示 `Tier I / II / III`，无新报错。

### 2026-12-06 各子模块自己登记政府交易条目

- 新增登记通道：物品所属模块在初始化时把价格与白名单报给社会模块，不再由社会模块硬编码别人的物品。
  - 价格：`PriceTableExtension.addItemPrice(id, buy, sell)`（新增带收购价的重载，`sell=-1` = 政府不收）。
  - 白名单：`SteelCloudServices.onAvailable(SalePolicyService.class, p -> p.registerSource(...))`——社会模块没装就不执行，装了但更晚初始化就在它注册那一刻补上，`reload()` 后也保留。
- 已登记条目：
  - 核心铝系（双向）：铝矿 14/11、深层铝矿 16/13、铝锭 22/18、铝块 196/160、铝合金锭 60/50、铝合金块 540/450。
  - 生存竹系（双向）：竹纤维 4/3、竹合金锭 60/50、竹合金块 540/450。
  - 工业机械（只卖不收）：铜水管 4、传动轴 110、蒸汽机核心 220、飞轮 420、液压机 800、检测仪 220、机械联轴器 420（仅 Create）。
- 装备/工具/食物、辉夜石仍不登记：前者是玩家进度，后者是独立货币材料。
- 实测（开发服）：白名单外部来源 3（core_materials / survival materials / industry machines）；`aluminum_ingot` 卖 22 / 收 18；`bamboo_alloy_ingot` 卖 60 / 收 50；`hydraulic_press` 卖 800 / 不收、每日买 6；`drive_shaft` 卖 110 / 不收、每日买 45；钢锭仍是只收 45、上限 96。

### 2026-12-06 只装核心 + 社会也能启动：材料数据按模块归属

- 修掉“只装 `steelcloud-core` + `steelcloud-society` 时服务端直接起不来”的问题：核心原先随包带 15 个材料配方、5 个方块掉落表、37 个材料标签，但钢/铝/烧钢材料是**按需注册**的（只装 survival 或 industry 才注册），于是配方解析硬报 `Item: steelcloud:steel_ingot does not exist`，服务器停在 `Failed to load datapacks`。
- 配方与掉落表加 `fabric:any_mod_loaded`（`steelcloud-survival` / `steelcloud-industry` 任一）加载条件；材料标签则移到 `steelcloud-core/material-tags`（随 survival + industry 打进 jar）与 `steelcloud-core/survival-tags`（只随 survival），两个模块的 `processResources` 各取所需——标签不支持加载条件，只能跟着“会注册材料的模块”走。
- 顺带把 `minecraft:mineable/pickaxe`、`minecraft:needs_stone_tool` 里的铝矿/铝块条目并进 survival 与 industry 自己的标签，避免构建期同路径文件冲突。
- 结果：**只装 core + society** 可正常启动，白名单 83 件、货架只出原版物品，`price steelcloud:steel_ingot` 报「未知物品」；**装齐所有模块**时日志恢复干净（仅剩一条原版对自定义实体的 `No data fixer` 提示）。政府可收购的钢云物品与价格见 `docs/SOCIETY.md` §6.3。

### 2026-12-06 物价表条目级上限 daily_cap + 命令支持直接写 ID

- `prices.json` 每个条目新增**可选** `daily_cap`：写数字表示买卖同额，写对象分别设 `{ "buy": a, "sell": b }`；只给「只收不卖」的物品写 `sell` 即可。
- 语义：配了的方向**直接按件数封顶**，不再走 `limit.daily_value` 的金额折算；没配的方向保持原逻辑；`0` = 该方向禁止成交，`limit.daily_value.*=0` 仍是总开关。
- 物价表升到 **v2.1.0**：先给 8 项工业产物配了上限——钢锭 96、钢板 64、轴承 20、烧钢锭 48、烧钢板 32、铜板 96、铁板 96、硬化铜网 64（只收不卖，所以只写 `sell`）。
- `/steelcloud society price <itemId>` 现在一并打印「每日上限 买 X / 卖 Y」（`不限` 表示 -1）；`price` / `limits` / `debug know` / `trade buy|sell|price` 的 `item` 参数改成 identifier 类型，可以直接敲 `minecraft:iron_ingot`，不必再加引号，并带物品 ID 补全。
- 实测（开发服）：物价表 `77 项 + 10 组标签价 + 8 项显式收购价 + 16 项每日件数上限（v2.1.0）`；`steel_ingot` 收 45、上限 96；`steel_bearing` 收 260、上限 20；`iron_ingot` 买 138 / 卖 156 件（未配上限，走金额折算）；`diamond` 买 5 / 卖 6 件。

### 2026-12-06 交易界面：达上限画红叉

- 售卖 / 收购条目右侧加了一个箭头（自绘，不依赖字体），成交方向更直观。
- 当某物品**今日额度用完**（或售卖侧库存为 0）时，箭头变灰并盖一个红叉，点击不再发交易包；和原版村民界面「不可交易」的观感一致。
- 服务端在推货架时一并下发每项的今日剩余额度，成交后立即重推，所以叉会在同一屏刷新出来。
- Shift 批量买入会按剩余额度自动收窄（不浪费一次点击）。

### 2026-12-06 每日限额 + 财政 2500 + 拨款随在线人数 + 铁傀儡改掉粗铁

- 新增 `TradeQuotaService`：**每个玩家、每种物品、每个游戏日**都有买卖上限，额度按金额折算（`limit.daily_value.buy/sell`，默认各 5000 CHB），超限返回 `LIMIT_REACHED` 且不动背包 / 不扣钱。计数在存档 `Limits` 段，跨日清零。铁锭每天约 156 件、钻石约 6 件。
- 政府起始资金 1000 → **2500**（仅新存档）；每日清晨拨款改为 **0 ~ 200 × 在线玩家数**，无人在线不拨。
- 覆盖铁傀儡战利品表：3~5 铁锭 → **1~2 粗铁**，必须再烧炼，刷铁机的产量与利润同时被压低。
- 新增 `/steelcloud society limits <itemId>` 查当日额度。
- 实测：`loot spawn … entities/iron_golem` 掉落 `minecraft:raw_iron ×2`；`limit.daily_value.buy/sell=5000`、`treasury.daily_income_per_player=200` 生效；0 人在线时推时间到清晨不拨款。

### 2026-12-06 物价表 v2.0：只卖不收 / 只收不卖 + 按获得难度重定价 + 政府每日拨款

- 物价表支持哨兵：`buy: -1` = 政府**只收不卖**（工业产物就是这种），`sell: -1` = **只卖不收**；`sell` 缺省仍是 `buy×90%`。
- 钢云工业产物改为「只收不卖」：钢锭收 45、钢板 52、轴承 260、烧钢锭 120、烧钢板 128、铜板 22、铁板 44、硬化铜网 48；政府货架不会出现它们。
- 全表按「出现率 + 燃料 + 加工步数」重定价（v2.0.0，77 项 + 10 组标签价 + 8 项显式收购价）：木头 6/木板 2、石 2~3、玻璃 5、砖 15、煤 24（8 次烧炼 × 3）、铁锭 36、铜锭 18、桶 108（3 铁）、灯笼 38、面包 18（3 麦）、干草块 54、书 30。
- **绿宝石、辉夜石从物价表移除**，并删掉「村民报价 × 绿宝石汇率」的整段兜底：三套货币体系互不兑换，政府既不收也不卖。
- 政府每个游戏日清晨（`clerk.dawn_tick`）随机进账 1~200 CHB（`treasury.daily_income_min/max`），作为收购资金来源；已发款日记录在存档，重启不重发。
- 实测：`steel_ingot` 不卖 / 收 45；`iron_ingot` 36/32；`emerald` 不卖不收；`bucket` 108/97；连续两日清晨分别拨款 75 / 56 CHB。

### 2026-12-06 白名单扩容到 75 件 + 模组补价接口

- 白名单从 39 件扩到 **75 件 / 11 组标签**：补了建筑石料（石砖、深板岩、凝灰岩、方解石、玄武岩、砂岩、泥砖……）、木制楼梯/台阶、陶瓦、作物与杂物（甘蔗、竹、海带、南瓜、蜂蜜块、粘液球、火药、骨头、墨囊……）。
- 物价表升到 v1.2.0：**89 项 + 10 组标签价**，白名单 75 件全部有价，低价物品统一不低于 2 CHB（避免 90% 向下取整后收购价为 0）。
- 新增 `PriceTableExtension`：其它模组可在初始化时 `addItemPrice` / `addTagPrice` 给自带物品补价，收购价仍自动 ×90%，且不随数据文件重载丢失。

### 2026-12-06 售货员交易界面 + 收购清单 + 价格表补全

- 右键售货员直接打开交易界面：左栏上方纵向排售卖（点买 1 / Shift 买 8），下方纵向排收购（点卖 1 / Shift 卖整组）；不再需要潜行右键。
- 每个售货员实体每轮补货抽 **8 种售卖（`clerk.item_kinds`）+ 8 种收购（新增 `clerk.purchase_kinds`）**，收购只收清单内物品；两个清单都随实体 NBT 存档。
- 收购价统一为买价的 **90%**（`buy × 90 / 100`，向下取整），改规则只需改代码常量；数据文件只填 `buy`。
- 物价表补全：白名单 39 件逐件定价，并支持 `tag_prices`（原木 8 / 木板 4 / 羊毛 10 / 煤炭类 18 / 基础石 2 / 树苗 6）兜底整族价格；`prices.json` 升到 v1.1.0（49 项 + 6 组标签价）。
- 定时解锁默认周期改为 **36000 tick**，新增 `/steelcloud society unlock interval <ticks>` 写回配置并立即生效。
- 实测（开发服）：物价表 `49 项 + 6 组标签价`；`iron_ingot` 买 40 / 收 36，`oak_log` 8/7（标签价），`white_wool` 10/9；`unlock interval 5000` 写入后 `config` 立即显示 5000。

### 2026-12-06 社会：政府物价表 + 收购 + 定时解锁

- 新增 `PriceTableService` 实现（`PriceTableServiceImpl`）与数据 `data/steelcloud/prices.json`（37 项，v1.0.0）：政府柜台买卖都只认这张表，**价格不再由近期成交均价生成、也不再随成交变化**。表项 `{buy, sell}` 两个价，`banned` 列表强制禁售；表里没有的物品政府不买不卖。
- 政府柜台成交不再回写 `MarketPriceService.recordTrade`（政府直营不管市场）；企业自定价柜台仍按市场价样本走。
- 新增政府收购：售货员**潜行 + 右键**卖出手中整组，或 `trade sell`。收购价 = 物价表 `sell`；门槛是「该物品曾经出现在玩家背包里」（新增 `ItemOwnershipService`，与配方书解锁无关）；货款从政府账面支出，账上不够则拒收；扣货后付款失败会把货和政府款都退回。
- 新增定时解锁：`UnlockScheduler` 每 `unlock.interval_ticks`（默认 12000）随机把一个「白名单内、有价、未解锁、配方里已有已知原材料」的物品标为已知，让货架慢慢铺开；`unlock.enabled=false` 可关。
- 售货员补货选品的价格判定改为「政府看物价表、企业看市场价」，与成交口径一致。
- 新增调试命令：`society price|unlock|debug know`、`trade sell|price`，全部登记进本节上方「调试命令」。
- 实测（开发服）：物价表加载 37 项 / 禁售 6 项；`trade price` 走表；把 `coal` 标为已知后定时器自动解锁 `minecraft:torch`（候选 1 项）。

### 2026-12-06 检测仪 + 直贴供能确认

- 新增 `steelcloud-industry:detector`（钢云检测仪）：手持并对准装置，HUD 右上角显示其实时数据。数据由服务端 `DiagnosticProvider` 生成，经 `probe_request` / `probe_result` 回包（每玩家 4 tick 限流），客户端缓存 600 ms 后绘制。
- 已接入检测仪：蒸汽机核心、飞轮、传动轴端点、液压机、机械联轴器；新装置只要实现 `DiagnosticProvider` 就自动支持。
- 新增 `/steelcloud industry probe <x y z>`：与 HUD 同源的服务端读表命令。
- 确认并实测：液压机**直接贴蒸汽机核心**（中间没有传动轴）可以工作——产出装置本身也是 `MechanicalEnergyProvider`，下游照常拉取，3 个钢锭压成 3 块钢板。

### 2026-12-06 传动轴取能口收紧 + 单格段修复

- `MechanicalEnergyProvider` 增加 `canConnect(face)` / `provideEnergy(face, …)`：传动轴端点只在自己朝外的那一面供能，四侧与对端一律拒绝；液压机、飞轮、联轴器都按面取能。侧着贴一台液压机不再能蹭能量（实测 `0.0 RPM`、`0 / 0 tick`）。
- 修 `ShaftSegments.refreshAround` 不处理“自己这一格”的问题：单独一根 1 格轴以前 `peer` 为空、下游拉不到能量。
- 段内损耗的不足 1 kJ 零头改为 `lossCarry` 累积，避免每 tick 取整把 2.5 kJ 的需求饿死；同时去掉无条件的 2 kJ/tick 预取（改成“下游最近 10 tick 要过才预取”），杜绝空转掉能量。

### 2026-12-05 机械能模型重写 + 液压机

- **传动轴几何重做**：去掉六面互连和六个布尔属性，改成 `axis` + `end`；只从两端接轴、四侧忽略、不能转向（转向留给转向齿轮箱）。一段最多 64 格。
- **每段只有首尾两个方块实体**：`createBlockEntity` 在中段返回 null，端点降级时手动 `WorldChunk.removeBlockEntity`；端点升级由 `setBlockState` 自动补建。一条 100 段轴从 100 个 BE 降到 2 个。
- **链条结构**：不存方块列表，只在方块更新时从该格沿 `axis` 双向重扫首尾（`ShaftSegments`，带重入保护）；每格只记自己的上游（端点存 `peer`）。
- **能量改成拉力式**：新增 `MechanicalEnergyProvider`；蒸汽机不再主动推送（`ShaftNetwork` 推送逻辑删除），改为被下游 `provideEnergy` 索取。传动轴尾端向对端要、对端向产出装置要，损耗 `0.2% × 段长` 在交付时一次扣掉。
- **飞轮**：支持红石锁能（充能时不放出），改为从相邻上游拉能量。
- **液压机**：新方块 + 方块实体 + `steelcloud-industry:pressing` 配方类型；漏斗进料/出料、必须接传动轴、单件耗能与转速缩放；贴图 `hydraulic_press.png`。
- **新命令**：`/steelcloud industry shaft <pos>`、`/steelcloud industry press <pos>`。
- 服务端实测（dev server）：4 段轴 → 中段 `data get` 报「不是方块实体」、两端 `peer/length 4`；蒸汽机 25 kJ/s → 4 段轴 → 液压机，5 个钢锭全部压成钢板；飞轮灌 20,000 kJ 供能同样通过。

### 2026-12-05 机械动力兼容第一件：机械联轴器（单向 kJ → SU）

- 新增兼容模块 `steelcloud-industry` 内的 `compat.create` 包：`CreateCompat`（注册）、`MechanicalCouplingBlock`、`MechanicalCouplingBlockEntity`。
- 新增方块 `steelcloud-industry:mechanical_coupling`（机械联轴器）+ 16×16 贴图（`tools/gen_industry_textures.py` 增加 `mechanical_coupling()`，可重跑覆盖）。
- 换算口径：单台 **100 kJ/s 上限** → `100 × 5.12 = 512 SU/s`，扣 **10%** 机械损耗，固定 **32 RPM**（`capacity = 461 ÷ 32 ≈ 14.4 SU/RPM`）；输入按 20 tick 窗口结算，避免钢云脉冲式供能导致应力跳变。
- 单向保证：联轴器只实现 `MechanicalEnergyConsumer`（吃 kJ），不提供任何把 Create 应力转成 kJ 的路径；钢云侧断料 → 应力容量归零 → Create 网络超载停摆，两边的门槛都不被越过。
- 条件注册：`SteelCloudIndustry#onInitialize` 先 `FabricLoader.isModLoaded("create")`，再用 `Class.forName` 反射进入 `CreateCompat`；未装 Create 时日志打印「跳过联轴器等兼容内容」，`/setblock` 该方块失败但不报错。
- 新增主模块标记接口 `MechanicalPortBlock`，`DriveShaftBlock` 只认接口不认 Create 类，避免主模块被兼容代码污染。
- 构建：新增 `tools/prepare_create_compat.py` + Gradle 任务 `prepareCreateCompat`，下载钉死的 Create `6.0.8.1+build.1744-mc1.20.1`（MIT），用 tiny-remapper 把外层 jar 与 22 个内嵌 JiJ 依赖从 intermediary 重映射到 yarn named，输出 `build/create-compat/named` 作 `compileOnly`；产物不进 jar、不分发。
- 配方门槛：钢板 ×2 + 钢制轴承 ×2 + `create:andesite_casing`；掉落表与配方均挂 `fabric:mod_loaded create`。
- 命令新增 `/steelcloud industry coupling <x y z>`，与右键读表同源（走主模块的 `MechanicalPort` 接口，命令层不认识 Create 类）。
- 工程版本随之上调：`loader_version` 0.15.11 → **0.17.2**、`fabric_version` 0.92.2 → **0.92.6+1.20.1**（Create 6.0.8.1 的硬性要求，低于它 Create 直接拒绝加载）。
- 实测（dev 服务端 + Create 6.0.8.1）：单锅炉 25 kJ/s → 联轴器 `Input 24.4/100 kJ/s`、`Output 112 SU @ 32 RPM`，Create 网络 `Capacity 112.4`；拆掉锅炉一秒后窗口清零、`Capacity` 归 0。
- 踩坑：应力容量必须同时写 BE 的 `capacity` 字段再 `notifyStressCapacityChange`，只 notify 的话 Create 的 NBT / 护目镜仍读 0。
- 踩坑：蒸汽机按 10 秒一圈脉冲供能，1 秒采样会让容量在 460/0 之间跳；改成 10 秒滑动平均后稳定在 112 SU。
- 修掉一条启动噪音：不再把联轴器写进原版 `mineable/pickaxe` 标签（未装 Create 时会刷 `missing references`），改用掉落表的 `match_tool -> #minecraft:pickaxes`，行为不变、控制台干净。
- 文档：`docs/INDUSTRY.md` 新增 §9「机械动力（Create）兼容」，含三条红线、换算表、条件注册原理与双环境验收命令。
- 踩坑：Create 发布 jar 是 JiJ 大包，Loom 只重映射外层，内层仍是 intermediary，javac 会逐层报缺类（`CustomRenderBoundingBoxEntity` → `VirtualBlockEntity` → `RenderDataBlockEntity`）；必须把内嵌 jar 也重映射。
- 踩坑：Gradle 8 下 `remapSourcesJar` 会隐式读取 `compileOnly` 文件树，需显式 `dependsOn prepareCreateCompat`。
