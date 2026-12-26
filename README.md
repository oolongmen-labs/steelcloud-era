# 钢云纪元（Steelcloud Era）

一个深度改造 Minecraft 玩法的大型整合包，拆成「核心 API + 内容模块」的多模块结构，全部模块同构建。

> 本文件为双语：上半为中文，English version below；最近变更只保留中文，放在文件最末尾。

## 模块

| 模块 | id | 状态 | 职责 |
| --- | --- | --- | --- |
| 核心 | `steelcloud-core` | 可用 | API 契约层：注册工具、服务发现、材料、纹饰、货币/支付、公司/售货员接口 |
| 生存 | `steelcloud-survival` | 进行中 | 竹系材料、盔甲与防护服、六套材质工具武器、食物 |
| 工业 | `steelcloud-industry` | 进行中 | 蒸汽机（核心 / 铜水管 / 传动轴 / 飞轮 / 液压机）+ Create 联轴器；后续烧钢锅、水车、磨盘、转向齿轮箱 |
| 社会 | `steelcloud-society` | 进行中 | 政府（启动资金/税收）与商业（售货员、市场价、公司） |
| 交通 | `steelcloud-transport` | 模板 | 列车、线路、车站与调度 |

## 已实现功能

### 工业
- 蒸汽机核心 `steelcloud-industry:steam_engine_core`：贴 1~6 台熔炉/高炉即为多方块蒸汽机，只往燃料槽塞燃料就能工作（输入槽留空进度条照走），每圈结算 250 kJ × 效率（η = 1 + 0.15×(N−1)，最多按 6 台算）
- 水的两个水位：**相邻炼药锅 = 可视水箱**（结算时先挖锅）、**内部水 = 取水口缓冲**（只由合法取水口补）；锅空且无取水口就真的缺水停炉，面板不再「锅空了还报正常」
- 能量缓冲 10,000 kJ，满了继续产出并直接损耗；水耗 2,500 kJ / 级（一锅满水 7,500 kJ），缺水自动压火
- 铜水管 `steelcloud-industry:copper_water_pipe`：六面自动互连，管网任一管段贴着「开放水域」即为取水口，自动补水；竖管末端停在水面上方一格也算（容差 +1）；2×2 无限水坑与室内加盖水池不合格（判定规则见 `docs/INDUSTRY.md` 3）
- 传动轴 `steelcloud-industry:drive_shaft`：`axis` 单轴（四侧不连、不能转向），**只有段首/段尾各一个方块实体**，中段纯方块；段长上限 64 格，段内损耗 0.2%/格，每端暂存 200 kJ、每端最多 200 kJ/s；两端**完全对称**（哪一端都能接产出/耗能装置），`running` 方块状态 + 4 帧滚动贴图显示在转
- 能量改成「拉」式：产出装置（蒸汽机）只结算进自己缓冲，由下游按需索取；传动轴尾端向对端要、对端向产出装置要，损耗在交付时按段长一次扣掉；链条不存列表，每格只记上游，方块更新时重扫首尾
- 飞轮 `steelcloud-industry:flywheel`：20,000 kJ 缓冲罐 + 0.5 kJ/s 轴承自放电，**红石充能时不放出能量**（下游拉不到东西），右键读储能 / 充满度 / 输入速率 / 锁能状态
- 液压机 `steelcloud-industry:hydraulic_press`：第一台加工型耗能装置，水平朝向；上方/背面进料、下方/正面出料（原版漏斗直接可用），必须接传动轴否则停机；配方类型 `steelcloud-industry:pressing`（`ingredient` / `result` / `energy_kj` / `ticks`），现有 5 条：钢锭→钢板、钢板→钢制轴承、铁锭→铁板、铜锭→铜板、烧钢锭→烧钢板，加工时间随转速缩放；**空手潜行右键 = 配方手册**
- `MechanicalEnergyStorage`（可存可取）与 `MechanicalEnergyConsumer`（只进）接口，为后续机器、调速器预留统一口径
- 机械联轴器 `steelcloud-industry:mechanical_coupling`（**仅在装了 Create 时注册**）：钢云 kJ 单向换 Create 应力，100 kJ/s 上限 → 512 SU × 0.9 损耗，固定 32 RPM；**没有钢云输入时转速也是 0**（Create 的轴不会贴着联轴器自己转），断料后应力容量归零，下游自动超载停机
- 兼容内容不单独开模组：`FabricLoader.isModLoaded("create")` + 反射加载 `compat.create.CreateCompat`，没装 Create 时该类根本不被 JVM 解析
- 编译期靠 `tools/prepare_create_compat.py` 把 Create（钉死 6.0.8.1，MIT）连同 22 个内嵌 JiJ 从 intermediary 重映射到 named，产物只作 `compileOnly`，不分发、不打进 jar
- 钢云检测仪 `steelcloud-industry:detector`：手持（主手或副手）并用准星对准任意装置，右上角 HUD 显示其实时数据；数据由服务端 `DiagnosticProvider` 提供，客户端只缓存显示；**没有方块实体的方块**（铜水管、传动轴中段、炼药锅、原版熔炉/高炉/烟熏炉）由 `ProbeSupport` 现场生成读数
- 调试：`/steelcloud industry steam <x y z>` 读核心状态（对锅炉使用则显示绑定关系）；`/steelcloud industry flywheel <x y z>` 读飞轮；`/steelcloud industry shaft <x y z>` 读传动轴端点（对端 / 段长 / 缓存 / 转速 / 损耗）；`/steelcloud industry press <x y z>` 读液压机（转速 / 缓存 / 消耗 / 进度 / 槽位）；`/steelcloud industry probe <x y z>` 读检测仪同源数据

### 生存
- 魔咒「永存」`bottlecapmod:everlasting`：诅咒 + 宝藏、单级，与瓶盖模组共享同一 id（同时安装时由本模块注册，瓶盖那边让位）；耐久打光不销毁、钉在 1 点并完全禁用，修到总量 1/3 解锁。判定细节见 `docs/SURVIVAL.md` 7
- 自检：`./gradlew :steelcloud-survival:runServer -Pselftest` 起服跑 19 项断言后自动关服

### 核心
- 钢、铝合金材料与 Phase A 盔甲、4 种功能纹饰
- 工具与武器：6 套材质（竹纤维 / 竹合金 / 铝合金 / 石英 / 钢 / 烧钢）× 剑镐斧锹锄 = 30 件，配原版同款合成图案（详见 `docs/SURVIVAL.md` 2.3）
- 物理货币：**钢云币** `steelcloud:coin`（NBT 面额 `Denomination`，阶梯 100/50/20/10/5/1，同面额才堆叠；提示框显示面额，贴图按面额分环色与厚度，创造标签页每个面额各一份）。1.1.3 起 id 与贴图全在本模组命名空间下（外观沿用原金面彩环），不再与彩虹市共用、也不再检测 caihongcity-currency
- 钱包 `steelcloud:wallet`：另一手存入 / 右键打开 9×3 箱格界面 / 潜行快捷取最大面额一叠；提示框列出内容物与合计
- 支付：净转移 + 两阶段 DP 找零，支持玩家↔玩家、玩家↔任意物品栏
- 汉化控制台（ServerLang）软兼容：装了 serverlang 时，启动会把五个模块自带的中英语言表整表注册过去（各语言 193 条、合计 386 条），控制台里本模组的玩法提示、工业调试命令、物品名按控制台语言显示；没装则完全无感，不构成前置（`/steelcloud compat` 可查状态）

### 社会
- 首次进入存档/服务器发放启动资金：1 个钱包 + 50 张 100 面额（= 5000 SCC），幂等
- 售货员 `steelcloud-society:salesperson`：玩家外观、无血量；同时绑定**工作方块**与**柜台**，任一被拆/被替换即移除；每天补货清算后在工位换班重生（可配置）
- 每日清晨自动补货：现金每种面额补到 64 张、商品随机 8 种补到 64 件（数量可在配置里改）
- 柜台交易：玩家在柜台买货，`payToVoidWithChange` 现收现铸（不足面额时多付找零），售货员不持有货币；营业收入当场进政府/企业账面
- 找零求解：前缀可达性位图 + 逐面额回溯，保证张数不超玩家持有，10 万上限下开销可忽略
- 市场价：近期非政府成交均价，无成交回退村民基准价（1 绿宝石 = 10 SCC）
- 探索知识：背包内容**变化时**才采样（拾取/容器/命令等写入点统一触发），不轮询
- 售卖白名单：默认不售，内置名单 `data/steelcloud-society/sale_whitelist.json` + 配置文件 `config/steelcloud-society-sale-whitelist.json` + 其它模组 API 注册，三处合并；货币/钱包/附魔永远不售
- 政府账户：每个新存档首次启动自动建立，账面初始 1000 SCC（营业额、税收的归集方）
- 公司：可创建多个、名称全局唯一、起始资金 ≥ 1000（配置可改）；**物品栏有两个按钮**——“创建企业”（填名称与起始资金，钱从身上现金扣）与“领取执照”（从自己可操作的企业里选一个，直接发一张营业执照）；生存物品栏（按钮在面板上方）与创造模式物品栏（按钮在面板下方）都有，1.1.1 起不再只限生存
- 不预置测试企业：用 `company create` 自己建一家即可；企业操作权只认所有者本人
- 营业执照：提示框显示归属企业与**企业 ID**；右键打开操作面板（当前为空白面板，功能待接入）
- 全部数值参数走 `config/steelcloud-society.properties`，`/steelcloud society reload` 热重载

## 命令

全部命令（含权限等级与作用）集中在 [`docs/COMMANDS.md`](docs/COMMANDS.md)，README 不再维护命令清单。

## 构建

```
JAVA_HOME=<jdk17> ./gradlew build        # 详见 docs/BUILD.md
```

产物为 `<模块>/build/libs/steelcloud-<模块>-1.0.0.jar`（六个模块各一个）。**这些 jar 直接入库**：`.gitignore` 只忽略 `build/` 下的编译中间件，`build/libs/*.jar` 会被跟踪，改完代码构建一次并提交即可让仓库里始终是最新可下载的 jar，`*-sources.jar` 不入库。

## 文档索引

所有文档都在仓库里，按「先看哪份」排序。新增文档时同步加一行，并写清**什么时候该看它**。

| 文档 | 位置 | 用途 | 什么时候看 |
|---|---|---|---|
| 本文件 | `README.md` | 项目总览：模块划分、已实现功能、最近变更 | 第一次进仓库 |
| 命令清单 | `docs/COMMANDS.md` | 全部 `/steelcloud` 子命令：权限等级、作用、参数范围 | 要敲命令，或改命令树时 |
| 版本规则 | `docs/VERSIONING.md` | 版本号怎么定、什么时候递增、模块锁步与发版检查清单 | **发版前**、改版本号时 |
| 模块地图 | `docs/MODULES.md` | 五个模块的职责、依赖关系、共享材料归属、新增模块的步骤 | 想知道某功能该放哪个模块、或要加新模块 |
| 核心 API | `docs/CORE_API.md` | 核心对外契约：经济/交易/市场/公司接口、NBT 面额模式、版本规则 | **改任何接口签名之前**（先改文档再改代码） |
| 工业 | `docs/INDUSTRY.md` | 蒸汽机与管网、机械能模型（传动轴/飞轮/液压机）、转速、Create 兼容、验收命令 | 动工业数值、加机器、查机械能规则 |
| 生存 | `docs/SURVIVAL.md` | 生存模块边界、材料与盔甲、「光辉」附魔、随机附魔书 | 加生存物品/附魔，或查附魔行为 |
| 社会 | `docs/SOCIETY.md` | 政府账户与财政、售货员与补货、每日限额、公司、虚拟账户、存档布局、配置项 | 改经济数值、交易规则、配置键 |
| 售卖白名单 | `docs/SALE_WHITELIST.md` | 白名单判定流程、配置格式、其它模组接入方式 | 要调整政府卖什么、或在别的模组里登记商品 |
| 货币 NBT | `docs/CURRENCY_NBT.md` | 钢云币的 id、面额 NBT 口径与钱包条目格式 | 动货币物品、面额阶梯、钱包 NBT |
| 链路状态 | `docs/STATUS.md` | 十二条链路（机械能/机械动力兼容/经济/交易/货币/附魔/注册/存档/客户端/交通/控制台语言/仓库协作与推送）逐环状态 + 实机测试清单 + 实测记录表 | **发版前**看还有哪些 🟡 待实机；测完往里填记录 |
| 构建说明 | `docs/BUILD.md` | JDK/Gradle 环境、多模块构建、常见构建问题 | 构建失败、换机器、加模块时 |
| Phase A 盔甲 | `docs/PHASE_A_ARMOR.md` | 盔甲与铝合金阶段的已裁定设计（含未实现项） | 回查早期设计取舍，或继续做盔甲纹饰 |
| 钢云币贴图 | `steelcloud-core/src/main/resources/assets/steelcloud/textures/item/README.md` | 各面额贴图与 `CustomModelData` 的对应关系 | 画/改货币贴图时（资源目录内，避免和代码脱节） |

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
- Two water levels: **adjacent cauldrons are a visible tank** (drained first), **internal water is the intake buffer** (refilled only by legal intakes); an empty cauldron with no intake really is dry, throttles the fire and shows "out of water"
- Copper water pipe `steelcloud-industry:copper_water_pipe`: auto-connects on all six faces; any pipe segment touching "open water" becomes an intake and refills automatically; a vertical pipe ending one block above the surface also counts; 2×2 infinite pools and roofed indoor pools do not qualify (rules in `docs/INDUSTRY.md` 3)
- Drive shaft `steelcloud-industry:drive_shaft`: single `axis` (no side connections, cannot turn), **only the two ends of a run hold a block entity**, the middle is a plain block; run length ≤ 64 blocks, 0.2 % loss per block, 200 kJ buffered per end and at most 200 kJ/s per end; the two ends are **fully symmetric** (either end may take a producer or a consumer), and a `running` block state plus a 4-frame scrolling texture shows it spinning
- Energy is pull-based: producers (the steam engine) only settle energy into their own buffer and downstream consumers pull on demand; the shaft's far end asks the other end, which asks the producer, and loss is deducted once per delivery by run length; the chain stores no list, each block only remembers its upstream, and the ends are rescanned on block updates
- Flywheel `steelcloud-industry:flywheel`: 20,000 kJ buffer plus 0.5 kJ/s bearing self-discharge; **it releases nothing while redstone-powered** (downstream pulls nothing); right click reads stored energy / fill / input rate / lock state
- Hydraulic press `steelcloud-industry:hydraulic_press`: the first processing consumer, horizontal facing; input from above/back, output below/front (vanilla hoppers work directly), idle without a drive shaft; recipe type `steelcloud-industry:pressing` (`ingredient` / `result` / `energy_kj` / `ticks`), 5 recipes now: steel ingot → steel plate, steel plate → steel bearing, iron ingot → iron plate, copper ingot → copper plate, scorched steel ingot → scorched steel plate, processing time scales with RPM; **sneak + empty hand right-click = recipe book**
- `MechanicalEnergyStorage` (store and take) and `MechanicalEnergyConsumer` (take only) interfaces, giving later machines and governors one shared contract
- Mechanical coupling `steelcloud-industry:mechanical_coupling` (**registered only when Create is installed**): one-way Steelcloud kJ → Create stress, 100 kJ/s ceiling → 512 SU × 0.9 loss, fixed 32 RPM; **with no Steelcloud input the generated speed is 0 too** (Create shafts no longer spin just by touching the coupling); with no input the stress capacity drops to zero and the Create network overloads and stops
- Compatibility code does not become its own mod: `FabricLoader.isModLoaded("create")` plus reflective loading of `compat.create.CreateCompat`; without Create the JVM never parses that class
- At compile time `tools/prepare_create_compat.py` remaps Create (pinned to 6.0.8.1, MIT) and its 22 embedded JiJ jars from intermediary to named; the output is `compileOnly` only, never distributed or bundled into the jar
- Steelcloud detector `steelcloud-industry:detector`: hold it (main or off hand) and aim at any device to see live data on a top-right HUD; data comes from the server-side `DiagnosticProvider`, the client only caches and draws; blocks **without** a block entity (copper pipe, shaft middle, cauldron, vanilla furnace/blast furnace/smoker) are covered by `ProbeSupport`
- Debug: `/steelcloud industry steam <x y z>` reads the core (used on a boiler it shows the binding); `... flywheel <x y z>`; `... shaft <x y z>` (peer / length / buffer / RPM / loss); `... press <x y z>` (RPM / buffer / draw / progress / slots), `... press recipes`; `... probe <x y z>` (the detector's data source)

### Core
- Steel and aluminium alloy materials, Phase A armour and 4 functional trims
- Tools and weapons: 6 materials (bamboo fiber / bamboo alloy / aluminium alloy / quartz / steel / scorched steel) × sword, pickaxe, axe, shovel, hoe = 30 items, vanilla-shaped recipes (see `docs/SURVIVAL.md` 2.3)
- Physical currency: the **steelcloud cast coin** `steelcloud:coin` (NBT `Denomination`, ladder 100/50/20/10/5/1, only equal denominations stack; tooltips show the denomination, textures vary ring colour and thickness by value, the creative tab holds one entry per denomination). Since 1.1.3 the id and textures live entirely in this mod's namespace — nothing is shared with, or probed from, CaihongCity
- Wallet `steelcloud:wallet`: deposit from the other hand / right click opens a 9×3 chest grid / sneak to take one stack of the largest denomination; the tooltip lists contents and total
- Payment: net transfer plus two-phase DP change-making, supporting player↔player and player↔any inventory
- Soft compatibility with ServerLang (localized server console): when `serverlang` is installed, startup registers the five modules' bundled `en_us`/`zh_cn` tables (193 entries per language, 386 total) with it, so this mod's gameplay messages, industry debug output and item names follow the console language; without it nothing changes and it is not a dependency (`/steelcloud compat` reports the state)

### Society
- Starting funds on first join of a save/server: 1 wallet + 50×100 (= 5000 SCC), idempotent
- Salesperson `steelcloud-society:salesperson`: player appearance, no health; bound to both a **work block** and a **counter**, removed when either is broken or replaced; after the daily restock settlement it respawns on shift at its workstation (configurable)
- Automatic restock every dawn: cash refilled to 64 of each denomination, 8 random goods refilled to 64 each (counts configurable)
- Counter trading: the player buys at the counter and `payToVoidWithChange` mints on the spot (overpay produces change); the salesperson holds no money, revenue lands in the government/company ledger immediately
- Change-making: prefix-reachability bitmap plus per-denomination backtracking, guaranteeing the player is never asked for more notes than they hold; negligible cost even at the 100k ceiling
- Market price: recent average of non-government trades, falling back to villager base prices when there are none (1 emerald = 10 SCC)
- Discovery knowledge: sampled only **when inventory contents change** (pickup/container/command write points all trigger it), never polled
- Sale whitelist: nothing is sold by default; the built-in list `data/steelcloud-society/sale_whitelist.json`, the config file `config/steelcloud-society-sale-whitelist.json` and other mods' API registrations are merged; currency, wallets and enchanted books are never sold
- Government account: created automatically on the first start of every new save, starting balance 1000 SCC (the sink for revenue and taxes)
- Companies: several per save, globally unique names, starting capital ≥ 1000 (configurable); the **inventory has two buttons** — "create company" (name plus starting capital, paid from carried cash) and "claim licence" (pick one of your companies and receive a business licence)
- No test companies are pre-seeded: create one with `company create`; operating rights belong only to the owner
- Business licence: the tooltip shows the owning company and its **company ID**; right click opens the operation panel (currently blank, features pending)
- All numeric parameters live in `config/steelcloud-society.properties`, hot-reloaded by `/steelcloud society reload`

## Commands

Every command (permission level, effect, argument ranges) lives in [`docs/COMMANDS.md`](docs/COMMANDS.md); the README no longer duplicates the list.

## Build

```
JAVA_HOME=<jdk17> ./gradlew build        # see docs/BUILD.md
```

Outputs land in `<module>/build/libs/steelcloud-<module>-1.0.0.jar` (one per module). **These jars are committed**: `.gitignore` still ignores everything else under `build/` but tracks `build/libs/*.jar`, so the repo always carries the latest downloadable jar; `*-sources.jar` is not committed.

## Documentation index

All docs live in the repo, ordered by "what to read first". When adding a doc, add a row and state **when to read it**.

| Doc | Location | Purpose | When to read |
|---|---|---|---|
| This file | `README.md` | Project overview: module split, implemented features, recent changes | First time in the repo |
| Commands | `docs/COMMANDS.md` | Every `/steelcloud` subcommand: permission level, effect, argument ranges | Running a command, or changing the command tree |
| Version rules | `docs/VERSIONING.md` | How versions are chosen, when to increment, module lock-step and release checklist | **Before a release**, when bumping versions |
| Module map | `docs/MODULES.md` | Responsibilities and dependencies of the five modules, shared material ownership, steps to add a module | Deciding where a feature belongs, or adding a module |
| Core API | `docs/CORE_API.md` | Core contracts: economy/trade/market/company interfaces, NBT denomination model, version rules | **Before changing any interface signature** (docs first, code second) |
| Industry | `docs/INDUSTRY.md` | Steam engine and pipes, mechanical energy model (shaft/flywheel/press), RPM, Create compatibility, acceptance commands | Touching industry numbers, adding machines, checking energy rules |
| Survival | `docs/SURVIVAL.md` | Survival boundaries, materials and armour, the "Glory" enchantment, random enchantment books | Adding survival items/enchantments, or checking enchantment behaviour |
| Society | `docs/SOCIETY.md` | Government accounts and finances, salespeople and restocking, daily caps, companies, virtual accounts, save layout, config keys | Changing economy numbers, trade rules, config keys |
| Sale whitelist | `docs/SALE_WHITELIST.md` | Whitelist decision flow, config format, how other mods register goods | Adjusting what the government sells, or registering goods from another mod |
| Currency NBT | `docs/CURRENCY_NBT.md` | Cast coin id, denomination NBT format and wallet entry layout | Changing currency items, denomination ladder, wallet NBT |
| Link status | `docs/STATUS.md` | Twelve links (mechanical energy / Create compatibility / economy / trade / currency / enchantments / registration / saves / client / transit / console language / repo & push workflow) stage by stage + live checklist + test log table | **Before a release** to see what is still 🟡; fill in results after testing |
| Build guide | `docs/BUILD.md` | JDK/Gradle environment, multi-module build, common build problems | Build failures, new machine, adding modules |
| Phase A armour | `docs/PHASE_A_ARMOR.md` | Settled design for the armour and aluminium alloy phase (including unimplemented items) | Looking back at early design decisions, or continuing armour trims |
| Cast coin textures | `steelcloud-core/src/main/resources/assets/steelcloud/textures/item/README.md` | Mapping between denomination textures and `CustomModelData` | Drawing/changing coin textures (kept in the resource dir so it stays with the code) |

**Recommended reading order**: `README` → `MODULES` → the relevant module doc (`INDUSTRY` / `SURVIVAL` / `SOCIETY`) → `CORE_API` before changing interfaces → `STATUS` before a release.

**Maintenance rules**: only this one `README.md` sits at the root as the index; one topic per doc, no ad-hoc "notes.md". Docs change in the same commit as the code, with a line in the README changelog.

- **The changelog ("recent changes") is fixed at the end of the document**, never in the middle; entries are ordered newest first.
- Keep only the **latest 20 entries**; older ones move to [`docs/CHANGELOG_ARCHIVE.md`](docs/CHANGELOG_ARCHIVE.md) (split by year), cleaned up periodically by the maintainer or an AI.

---

## 最近变更（仅中文）

### 2026-12-26 1.1.3：货币定为「钢云币」，与彩虹市彻底解耦

- **改名 + 换命名空间**：`彩虹币 caihongcity:chb` → **钢云币 `steelcloud:coin`**（中文「钢云币」、英文 "Steelcloud Coin"），符号 `SCC`（界面与命令里写在数字后面，如「账面 120 SCC」）。阶梯仍是 100/50/20/10/5/1，NBT 键仍是 `Denomination`。
- **取消对彩虹市货币的兼容**：删掉 `RainbowCurrency`（含 `ModCompatService.isLoaded("caihongcity-currency")` 的检测/复用分支、以及「彩虹市先注册就 return」的兜底），新建 `SteelCoin` 无条件注册自己的物品；钱包 `steelcloud:wallet` 不变。好处是没有初始化顺序问题了，代价是旧存档里的 `caihongcity:chb` 会变成未注册物品（创造模式测试存档直接扔）。
- **散落字面量收口**：新增 `com.steelcloud.core.api.currency.CurrencyIds`（`COIN` / `WALLET` / `SYMBOL`），`SteelCoin`、`WalletInventory`、`SteelWalletItem`、社会模块的 `SocietyIds.CURRENCY` 与 `FirstJoinGrant`（原来硬编码 `new Identifier("caihongcity","chb")`）全部改成引用它，以后改名只需动一处。
- **资源搬到本模组命名空间、外观沿用原图**：删掉 `assets/caihongcity/`（7 张 `chb*.png` + 7 个模型 + 贴图 README），改为 `assets/steelcloud/models/item/coin{,_{1,5,10,20,50,100}}.json` 与 `assets/steelcloud/textures/item/coin*.png`；**贴图就是原来那套金面彩环币**（1 青 / 5 草绿 / 10 黄绿 / 20 橙 / 50 红 / 100 紫，逐像素与 1.1.1 的 `chb*.png` 一致），只换文件名，不重画。`tools/gen_currency_textures.py` 同步改为写 `coin*.png`。
- **文案与语言文件**：`item.caihongcity.chb*` → `item.steelcloud.coin*`；钱包余额/取出提示、社会模块启动资金播报（`message.steelcloud-society.grant`）、社会命令 `money balance|treasury|give` 输出、政府拨款日志里的 `CHB` 全部改为 `SCC`（走 `CurrencyIds.SYMBOL`）；`prices.json` 的 `_comment` 同步。
- 文档：`docs/CURRENCY_NBT.md` 整篇重写为自有货币口径（删掉彩虹市 id 对照表、启用优先级、资源冲突三节），`docs/SOCIETY.md`、`docs/STATUS.md`、`docs/CORE_API.md`、`docs/COMMANDS.md` 一并改；新增贴图说明 `assets/steelcloud/textures/item/README.md`。脚本默认不再重画钱包与营业执照贴图（手工微调过），需 `--with-wallet-license` 才覆盖。
- **验收**：`/steelcloud society money balance` 应显示 `… SCC`；`/give @s steelcloud:coin` 后潜行存入钱包，余额按面额累加，提示框显示「面额 N」；创造模式货币标签页 7 个条目（无面额兜底 + 6 档面额）；启动日志一行 `钢云币已注册：steelcloud:coin（面额 6 档），钱包 steelcloud:wallet`。

### 2026-12-20 1.1.1：创造模式物品栏也出现「创建企业 / 领取执照」

- 之前只在 `InventoryScreen`（生存物品栏）上挂 `ScreenEvents.AFTER_INIT`，创造模式进的是 `CreativeInventoryScreen`，所以按钮完全不显示。
- 1.1.1 两个界面都挂：生存物品栏仍放面板正上方（176×166 居中，配方书展开不遮挡）；创造物品栏面板是 195×136、顶部还有分组标签与搜索框，按钮改放**面板正下方**，并做了纵向钳制，窗口再矮也不会跑到屏幕外。
- 两个界面的按钮共用 `addButtons(client, parent, left, y)`，回跳父界面沿用原来的 Screen，不改原版界面类。

### 2026-12-20 1.1.0：实机试玩 10 条反馈逐条修复

- **传动轴两端对称**：`outward` 不再死认 `+axis`，由 `peer` 坐标推出「朝外」那一侧，反方向布置也能供能；单格段两侧轴向面都算接口。
- **转速不再常驻 0**：端点每 tick 跟随外侧产出装置的转速；蒸汽机 / 飞轮只在 `energy > 0` 时报 32 RPM。
- **能看出在转**：新增 `running` 方块属性与 4 帧滚动贴图（`tools/gen_drive_shaft_spin.py` 生成），端点每 10 tick 把状态刷到整段。
- **飞轮补 blockstate**：`blockstates/flywheel.json` 之前漏了，模型和贴图都在却没有变体。
- **蒸汽机两个水位拆开**：炼药锅成为可视水箱，结算顺序「先挖锅 → 再扣内部水 → 取水口兜底」，锅空即 `hasWater()` 为假、立即压火。
- **取水口容差 +1**：管道正下方隔一格的水也算开放水域（竖管停在水面上方一格这种摆法终于能用）。
- **联轴器无输入不出转速**：`getGeneratedSpeed()` 按 `generating` 返回 32 / 0，状态翻转调 `updateGeneratedRotation()`。
- **检测仪覆盖面扩到无方块实体的方块**：`ProbeSupport` 支持铜水管、传动轴中段、炼药锅、原版熔炉/高炉/烟熏炉。
- **液压机可查配方**：空手潜行右键出配方手册（按输入槽过滤，最多 12 条），另加 `/steelcloud industry press recipes`；补铁板、铜板、烧钢板三条压制配方。
- **生存线补工具武器**：6 套材质 × 剑镐斧锹锄 = 30 件，`ToolItems` 注册，贴图/模型/配方由 `tools/gen_tool_textures.py` 生成。
- `mod_version` 升到 **1.1.0**，仓库内 jar 换成六个 `-1.1.0.jar`，旧的 `-1.0.0.jar` 移除；文档同步 `docs/INDUSTRY.md` §11 对照表、`docs/SURVIVAL.md` §2.3、`docs/STATUS.md` 链路表与实测记录。

### 2026-12-16 生存模块新增共享魔咒「永存」

- 注册 `bottlecapmod:everlasting`（诅咒 + 宝藏、单级、代价 25～75、BREAKABLE、鞘翅除外），与瓶盖模组内容逐项一致，物品上的魔咒在两种安装组合之间互认。
- 耐久将被耗尽时拦住：钉在 1 点、不销毁、写 NBT `EverlastingLocked` 进入锁定；锁定期属性清空、挖掘按手算、右键与拉弓失效、耐久条变灰、说明加一行；修到总量 1/3 自动解锁。
- 共存时本模块优先：瓶盖模组检测到 `steelcloud-survival` 就不注册并让出锁定注入，说明行不会重复；本模块注册前先查表，遇到旧版瓶盖已占用则复用不重复注册。
- 新增 `debug/EverlastingSelfTest`（`-Pselftest`）：注册、诅咒/宝藏、代价、可附魔与鞘翅拒绝、耐久打光不销毁、钉 1 点、锁定后属性/挖掘/颜色/说明/使用全拦、修到 1/3 解锁，19 项全 OK。

### 2026-12-13 仓库：模块 jar 入库，不再只靠 Actions 产物

- `.gitignore` 从「整体忽略 `build/`」改为「只放行 `build/libs/*.jar`」：编译中间件、`*-sources.jar` 仍然不入库，仓库体积只增加六个 remapJar（合计约 750 KB）。
- 首次提交 `steelcloud-{core,dev,industry,society,survival,transport}-1.0.0.jar`（JDK 17 + `./gradlew build` 产物），以后每次改代码构建完顺手提交，GitHub 上直接就能下。
- 注意 `steelcloud-dev` 的 jar 只有 475 B，它本身不含业务代码，是开发辅助模块的空壳，属正常。

### 2026-12-13 兼容：ServerLang 0.2 改包名，桥接重做

- 上游 0.2 把包名迁到 `com.lamian.serverlang.api`，并改用 Architectury 单源双构建。`ConsoleLangCompat` 从「写死旧包名」改为**候选入口类列表**：先试 `com.lamian.serverlang.api.ServerLangApi`，失败再退回旧包 `io.github.railwayloverlm.serverlang.api.ServerLangApi`；`registerAll(String, Map<String,String>)` 签名没变，仍然是纯反射、没有编译期依赖。
- 新增两项可观测信息：反射读 `API_VERSION`（0.2 回 `0.2`、旧包回 `0.1`），以及**注册后自检**——反射调 `translate("item.steelcloud.wallet", Object[])`，回「钱包」说明整条链路真的通了，接口缺失时显示「自检跳过」。
- `/steelcloud compat` 改成多行输出：未装 / 桥接失败（带异常摘要）/ 入口类全名 + API 版本 + 已注册条数 + 自检结果。
- 实测：Fabric 1.20.1 + Loader 0.16.10 + Fabric API 0.92.6 + Architectury 9.2.14 + 由上游源码 `:fabric:build` 出来的 serverlang 0.2，控制台里 `compat` 回 386 条、`/serverlang status` 回「zh_cn（已加载 909 条）」，工业命令输出全中文；只装旧包桩的环境自动退回 0.1 入口并显示「自检跳过」。
- 文档同步：`docs/CORE_API.md` 第 7 章、`docs/STATUS.md` 第 11 条与实测记录、`docs/COMMANDS.md` 的 `compat` 行一起改写。上游构建方式的变化只影响依赖形式，不影响我们的调用路径。
- 同日排查推送链路并写进 `docs/STATUS.md` 第 12 条：main 的 ruleset 只放行 bypass 身份 —— GitHub Actions 的 `GITHUB_TOKEN` 能建/推分支但推 main 被 `GH013` 拒，OAuth 连接器（admin）与网页上传可直推；连接器改旧文件必须带 blob SHA，二进制仍走本地 git 或网页。

### 2026-12-12 文档：命令清单独立成 docs/COMMANDS.md

- 新增 `docs/COMMANDS.md`：核心 / 工业 / 社会三块的完整命令树，逐条写清权限等级、作用、参数范围，并补上此前 README 漏记的 `society money balance|treasury|give`、`society limits <item>`、`company create-free` 等。
- README 的中英「调试命令」两节整体替换为一行入口链接，命令不再在 README 里维护；文档索引加一行「命令清单」，本文件的用途描述同步去掉「调试命令」。
- 顺带纠正一处旧说辞：工业命令（`industry` 的六个子命令）**不要求 OP**，旧 README 写的「全部要求 OP」只对社会与核心成立。

### 2026-12-12 兼容：汉化控制台（ServerLang）

- 新增 `com.steelcloud.core.impl.compat.ConsoleLangCompat`：启动时若检测到 `serverlang`，就把五个模块自带的 `assets/<ns>/lang/en_us.json`、`zh_cn.json` 整表注册进它的 API 层（各语言 193 条、合计 386 条），所有已写成 `Text.translatable` 的文案（玩法提示、工业调试命令、物品名）在控制台按控制台语言渲染，调用点零改动。
- 键值直接从模组自身资源读取（`ClassLoader#getResourceAsStream`），不硬编码文案、不复制一份语言表；ServerLang 的 `registered` 层优先级最高且 `/serverlang reload` 不会清掉。
- `assets/minecraft/lang` 里的原版键**跳过不注册**：那批是覆写原版名称用的，注册进去会连带改掉控制台里的原版文案。
- 失败或未安装都只是软降级（只打一条 warn / 直接不发日志），不构成前置；`fabric.mod.json` 增加 `recommends.serverlang`。
- `/steelcloud compat` 从占位改为真实状态：未装 / 已装但桥接失败（带异常摘要）/ 已注册 N 条。
- 已知边界：社会模块的调试命令仍是「中文 + 灰英文」双语硬编码（设计如此，控制台第一段就是中文），日志 `LOGGER` 输出不走命令输出链，ServerLang 也不翻译。

### 2026-12-12 构建：Windows 上不再写死 `python3`

- `steelcloud-industry` 的 `prepareCreateCompat` 原来直接 `commandLine 'python3'`，Windows 没有这个命令名（只有 `python` / `py`），`runClient` 会卡在 exit 9009。
- 改为跨平台探测：按 `-PpythonBin=` → 环境变量 `PYTHON` / `PYTHONBIN` → Windows 的 `python`/`python3`/`py`（其它平台 `python3`/`python`）顺序试，只有返回 `Python 3.x` 才采用；全失败时抛出带解决指引的 `GradleException`。
- `docs/BUILD.md` 环境要求补一条「Python 3」，常见问题补 `exit value 9009` 的处置方式。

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
