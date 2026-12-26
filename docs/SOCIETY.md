# 社会模块规格（售货员 / 市场 / 公司）

## 0. 政府账户与经济

- `EconomyService` 由社会模块实现（`impl/economy/EconomyLedgerService`），账户表落在统一存档 `Accounts`，UUID 主键；`deposit` 遇到陌生 UUID 会建号，`getBalance/withdraw/transfer` 对陌生 UUID 抛 `NoSuchAccountException`
- 转账税固定 5%（向下取整），税金进入政府账户；每日购进/售出限额默认 0 = 不限
- 政府账户 UUID 固定（`SocietyIds.GOVERNMENT`），**每个新存档首次启动**建号并存入 1000 SCC；判定用存档根上的 `Initialized` 标记，因此删档重来会重新发放，老存档不会重复发放
- 不预置任何测试企业：要试企业/售货员功能，用 `/steelcloud society company create <名称> <注册资金>` 自己建；企业操作权只认所有者本人
- 副产物：虚拟账户结算（`VirtualAccountServiceImpl.settle`）不再因为缺经济服务而抛异常；缺服务时保留账户不动，避免把钱删掉

## 1. 启动资金

- 触发：`ServerPlayConnectionEvents.JOIN`，首发一次、幂等（标记落在统一存档 `Granted.<uuid>`）
- 内容：1 个钱包 + 50 张 100 面额钢云铸币（5000 SCC）；已有钱包则合并进去，背包满则掉在脚下
- 配置：`grant.first_join.enabled` / `grant.note_value` / `grant.note_count`

## 2. 售货员实体

- id：`steelcloud-society:salesperson`，玩家外观（Steve 皮肤），无血量、无碰撞、不可推挤
- 移除途径：`/kill`；或工作方块/柜台任一被拆、被替换（每 20 tick 校验方块 id + state 字符串）
- NBT：
  - `Department`：`treasury`（政府）/ `company`
  - `Company`：公司售货员的公司 UUID
  - `Workstation` / `Counter`：`{Pos, Block, State}`
  - `Stock`：`{itemId → count}`
  - `Cash`：6 条 `{Item, Count, Denom}`
  - `RestockDay` / `Phase` / `RestockEnd`
- 生成：`SalespersonService.spawn(world, workstation, counter, department, companyId)`，实体生成在工作方块正上方
- 绑定方式：结构生成代码调 API；或调试命令 `/steelcloud society clerk spawn`（**工作方块 = 玩家脚下那格方块，柜台 = 该方块往东 2 格**，两个绑定同时建立，不对任何方块做修改，只记录坐标）
- 两个绑定各管一段：**工作方块**是每天清算营业额、补货、换班的地方；**柜台**是营业时站的位置。任一被拆都会让实体自动消失

## 3. 每日补货

```
清晨（timeOfDay 23000 → 0）
  → 走向工作方块（超时 30s 则传送）
  → 商品随机 8 种补到 64 件（seed = 实体 UUID ^ 游戏日）
  → 补货动作 5 秒（`clerk.restock_ticks`，默认 100 tick；期间不交易）
  → 换班：旧实体在工作方块旁冒烟消失，当场生成“新一天”的实体（NBT 模板继承库存/绑定，Phase 重置为走向柜台）
  → 走向柜台 → AT_COUNTER（营业）
```

售货员**身上不携带任何货币**：补货只上货、不备零钱；钱在成交那一刻由交易逻辑现收现铸。
因此拆柜台/换班/杀实体都不会涉及现金，也不存在“现金随实体消失”的问题。

- 换班可用 `clerk.rotate_after_restock=false` 关掉，关掉后旧实体直接走去柜台、整日不重建。
  换班是纯实体层的替换，不是“店关门”：新实体立刻接班，玩家不会遇到柜台空着的情况。

- 选品：`白名单命中 ∩ 已知物品 ∩ 有价`；探索知识决定“这个存档里玩家见过什么”，白名单决定“政府是否允许卖这一类”；种类数与每件数量由 `clerk.item_kinds` / `clerk.stock_per_item` 决定
- 营业额不在这里结算：每笔成交当场记入归属方账本（政府 → `EconomyService.deposit`，企业 → `CompanyService.depositAssets`），见第 3.1 节
- 全部时间/数量参数见第 9 节（`clerk.dawn_tick` / `clerk.move_timeout_ticks` / `clerk.item_kinds` / `clerk.stock_per_item` / `clerk.restock_ticks` / `society.day_length_ticks`）

## 3.1 柜台交易

玩家在柜台买货走核心的 `TradeService.buy()`（柜台实现 `TradeCounter`，售货员实体就是其中一个实现），与 GUI、调试命令共用同一条路径，五件事按顺序做：

1. **校验**：库存够不够、单价是否已知、单笔金额是否超上限（10 万）
2. **收款**：`PaymentService.payToVoidWithChange()` —— 先试精确支付；凑不出时取“身上能凑出的最小金额 v ≥ 应付”，收走 v、由系统凭空铸造 `v − 应付` 作为找零
3. **扣货 + 交货**：`entity.setStock(item, 库存 − 数量)`，同时把商品塞进买家背包（塞不下由原版逻辑掉在脚下）
4. **入账**：政府柜台 → 政府账户；企业柜台 → 企业资产。**净额恒为“单价 × 数量”**
5. **记录**：只有**非政府**柜台才把成交价写入 `MarketPriceService.recordTrade`；政府柜台走物价表，成交不参与市场均价

资金模型是「现收现熔」：玩家的钱被收进系统后不落到任何人手里，找零由系统铸造；营业收入以虚拟资产形式记账。所以现金消失 ≠ 资产减少，账本照常增加。

- 找零求解：前缀可达性位图 + 逐面额回溯。位图一次移位覆盖 64 个金额，10 万上限下只有二十来次移位；重建时会校验每种面额实际张数，不会出现“同一张钱被算两次”。
- 面额阶梯含 1 时任何差额都能找开；不含 1 且差额不可表示时按 `CannotMakeChange` 失败处理（宁可拒绝，不铸造错误零钱）。
- 价格优先级：**政府柜台**只认物价表（`PriceTableService`，数据 `data/steelcloud/prices.json`）；**企业柜台**先看自定价（`company price`），没有才退回市场价。无价即不可售。
- 物价表写法：`buy` = 政府卖价，**写 `-1` 表示「只收不卖」**；`sell` = 收购价，缺省 `buy×90%`，**写 `-1` 表示「只卖不收」**。工业产物（钢锭、钢板、轴承、烧钢、铜网……）就是 `buy:-1`，政府只收购、不上架。
- 政府物价表是**终价**：不随成交变动、也不读近期成交均价（政府直营不管市场）。玩家卖出的钱来自政府账面，不在市面上形成新价格。

## 3.1 政府收购（玩家卖给柜台）

右键售货员打开交易界面：左栏上方纵向排列**本轮售卖清单**（点一下买 1 件，Shift 买 8 件），下方纵向排列**本轮收购清单**（点一下卖 1 件，Shift 卖整组）。命令等价入口 `/steelcloud society trade sell <itemId> <数量>`。

每个售货员实体每次补货都会重抽清单（补货相当于重建一次货架）：

- **售卖**：`clerk.item_kinds`（默认 8）种，每种 `clerk.stock_per_item`（默认 64）件；
- **收购**：`clerk.purchase_kinds`（默认 8）种，从「白名单 + 有收购价」的同类候选里抽，**只收清单里的物品**；
- 收购价一律是买价的 **90%**（向下取整），规则写在代码里，数据文件只填买价。

顺序同样是「先算后扣」：

1. **价格**：`TradeService.sellPrice()` → 政府物价表的 `sell` 价；表里没有收购价就拒收
2. **数量**：背包里（主背包 + 副手）必须够数
3. **门槛**：该物品必须**曾经出现在玩家背包里**（`ItemOwnershipService`，与配方书解锁无关）
4. **财政**：先从政府账面扣货款，账上不够 → `TREASURY_EMPTY`，一件不收
5. **扣货 → 付款 → 入货架**：付款失败会把货和政府的钱都还回去

## 3.2 定时解锁（慢慢把货架铺开）

`UnlockScheduler` 每隔 `unlock.interval_ticks`（默认 36000 tick，管理员可用 `/steelcloud society unlock interval <ticks>` 改并写回配置）随机放出一个「对游戏进度影响不大」的物品，标记为已知（于是进入补货候选）。判定口径：

- 在白名单内、物价表有价、当前还不算已知；
- 有合成配方，且**配方里至少一种原材料已经获取过**（`ItemKnowledgeService`）——只会沿玩家现有材料链往外扩一层；
- 没有配方的物品不参与抽签。

关掉：`unlock.enabled=false`；想手动检查候选：`/steelcloud society unlock`，立刻抽一次：`/steelcloud society unlock force`。

## 4. 探索知识（决定能卖什么）

- `ItemKnowledgeService` 单调只增
- 来源：配方书已解锁配方的产物；玩家背包出现过的物品
- 采样时机：**事件驱动**，不再有周期性轮询。`PlayerInventory` 的 `insertStack` / `setStack` / `removeStack` / `clear` 四个写入方法（mixin）只把一个 UUID 记进脏集合，真正扫描合并在同 tick 末尾；脏集合为空时零开销。覆盖拾取、容器取放、Shift 转移、合成产物、`/give` `/clear` 等全部写入路径；登录（含配方书）与重生各自扫一次
- 用途：售货员选品过滤

## 5. 市场价

- 每个物品保留最近 `market.window` 笔**非政府成交**单价（`MarketPriceService.recordTrade`，默认 10 笔）
- 定价：只看成交均价，**没有成交就是没有市场价**（政府侧只认物价表，不受影响）
- 已删除「村民报价 × 绿宝石汇率」的兜底：绿宝石、辉夜石、钢云铸币是三套独立货币体系，任何折算都等于隐形兑换，不做。

## 5.5 每人每物品每日限额

- 由 `TradeQuotaService` 在交易引擎里统一把关：买、卖都先查剩余额度，超了直接 `LIMIT_REACHED`，不动背包也不扣钱。
- 额度按**金额**折算，所以每种物品天然有各自的件数上限：

```
每天可买件数 = max(1, limit.daily_value.buy  ÷ 政府卖价)
每天可卖件数 = max(1, limit.daily_value.sell ÷ 政府收购价)
```

默认每天每种物品 5000 SCC 额度：铁锭（收 32）≈ 156 件/天，钻石（收 810）≈ 6 件/天。`limit.*=0` 关闭限额。

**条目级件数上限（可选）**：如果某件物品希望按「件数」而不是「金额」封顶，在 `prices.json` 的条目里加 `daily_cap`：

```json
"steelcloud:steel_ingot": { "buy": -1, "sell": 45, "daily_cap": { "sell": 96 } },
"minecraft:iron_ingot":   { "buy": 36, "daily_cap": 128 }
```

- 写成数字 = 买卖同额；写成对象可分别设 `buy` / `sell`；只给「只收不卖」的物品写 `sell` 即可。
- 配了 `daily_cap` 的方向**直接按件数生效**，不再走金额折算；没配的方向仍按上面的公式算。
- `daily_cap: 0` 表示该方向一件都不许成交（可用于临时封停某件物品）；`limit.daily_value.*=0` 仍然是总开关，关掉时条目上限一并不生效。
- 目前 `prices.json` 只给 8 项工业产物配了上限（钢锭 96、钢板 64、轴承 20、烧钢锭 48、烧钢板 32、铜板/铁板 96、硬化铜网 64），其它物品继续按金额折算。
- 计数存在统一存档 `Limits` 段（玩家 UUID → `{Day, Buy, Sell}`），跨游戏日自动清零。
- 成效：刷铁机哪怕日产上万铁锭，单人每天最多按额度换成固定金额，剩下的只能留在箱子里。
- 界面表现：额度用完后该物品右侧箭头变灰并盖红叉，点击无效（与「售罄」同一套表现）；剩余额度随货架一起下发，成交后立刻刷新。

## 6. 政府财政

- 起始资金 2500 SCC（`SocietyIds.GOVERNMENT_INITIAL_BALANCE`，只对新存档生效）
- 每个游戏日清晨（`clerk.dawn_tick`，默认 23000）政府账上随机进账 **0 ~ 200 × 在线玩家数**（`treasury.daily_income_per_player`，默认 200）；没有玩家在线就不拨款
- 已发款的游戏日记在存档 `TreasuryIncomeDay`，重启不重复发
- 这笔钱是政府收购玩家的资金来源；收购支出从政府账面扣，不够就拒收

## 6.1 售卖白名单（默认不售）

- 判定顺序：**先硬性拒绝，再白名单**。硬性拒绝项无论谁加都卖不了；不在白名单里的也不售。
- 硬性拒绝（任何来源都覆盖不了）：所有已注册货币物品、钱包类（路径以 `wallet` 结尾）、附魔物品 / 附魔书、空气。
- 白名单三个来源，运行期合并，任一命中即通过：
  1. 内置数据 `data/steelcloud-society/sale_whitelist.json`（模组自带，装了什么模组就有什么）
  2. 配置文件 `config/steelcloud-society-sale-whitelist.json`（首次启动自动生成模板，服主/整合包追加；文件名可用 `sale.whitelist_config_file` 改）
  3. 其它模组调用 API：`registerSource(key, priority, Predicate<ItemStack>)` 或 `addItem(itemId)`
- 每类来源支持三种写法：`items`（物品 id 精确匹配）、`tags`（物品标签，如 `minecraft:logs`）、`keywords`（物品路径关键词，如 `plank`）。
- 内置默认名单只放基础物资：石类/土/沙/沙砾/黏土、玻璃、火把、梯子、箱子/木桶/工作台/熔炉/切石机、原木与木板、羊毛、煤炭与木炭、铜锭与铁锭、面包/苹果/胡萝卜/马铃薯/小麦等易获取食物。
- 不设黑名单：想让某个物品不卖，就别把它放进白名单；需要临时撤下已加的条目用 `/steelcloud society policy remove <itemId>`。
- 刷新：改完配置文件执行 `/steelcloud society policy reload`（只重读白名单）或 `/steelcloud society reload`（连配置一起重读），无需重启。

## 6.2 铁傀儡掉落

- 覆盖原版战利品表：铁傀儡不再掉 3~5 个铁锭，改为 **1~2 个粗铁**（+ 原有虞美人）。
- 粗铁必须烧炼成锭，等于每次产出都要付燃料钱；刷铁机的产量和利润同时被压低，配合每日限额基本堵死「量产 → 变现」的链路。

## 6.3 模块组合与可交易物品

社会模块只依赖核心；core + society 就能跑（材料物品不注册，货架只有原版）。

### 钢云材料（社会模块之外登记，政府按物价表收）

| 物品 | 政府卖价 | 政府收购价 | 每人每日上限（买/卖） |
| --- | --- | --- | --- |
| `steelcloud:steel_ingot` | 不卖 | 45 | 0 / 96 |
| `steelcloud:steel_plate` | 不卖 | 52 | 0 / 64 |
| `steelcloud:steel_bearing` | 不卖 | 260 | 0 / 20 |
| `steelcloud:copper_plate` | 不卖 | 22 | 0 / 96 |
| `steelcloud:iron_plate` | 不卖 | 44 | 0 / 96 |
| `steelcloud:scorched_steel_ingot` | 不卖 | 120 | 0 / 48 |
| `steelcloud:scorched_steel_plate` | 不卖 | 128 | 0 / 32 |
| `steelcloud:hardened_copper_mesh` | 不卖 | 48 | 0 / 64 |

### 核心铝系（核心登记，双向）

| 物品 | 卖价 | 收购价 |
| --- | --- | --- |
| `steelcloud:aluminum_ore` | 14 | 11 |
| `steelcloud:deepslate_aluminum_ore` | 16 | 13 |
| `steelcloud:aluminum_ingot` | 22 | 18 |
| `steelcloud:aluminum_block` | 196 | 160 |
| `steelcloud:aluminum_alloy_ingot` | 60 | 50 |
| `steelcloud:aluminum_alloy_block` | 540 | 450 |

### 生存竹系（生存模块登记，双向）

| 物品 | 卖价 | 收购价 |
| --- | --- | --- |
| `steelcloud:bamboo_fiber` | 4 | 3 |
| `steelcloud:bamboo_alloy_ingot` | 60 | 50 |
| `steelcloud:bamboo_alloy_block` | 540 | 450 |

### 工业机械（工业模块登记，**只卖不收**）

| 物品 | 卖价 | 每人每日买 |
| --- | --- | --- |
| `steelcloud-industry:copper_water_pipe` | 4 | 按金额折算 |
| `steelcloud-industry:drive_shaft` | 110 | 45 |
| `steelcloud-industry:steam_engine_core` | 220 | 22 |
| `steelcloud-industry:flywheel` | 420 | 11 |
| `steelcloud-industry:hydraulic_press` | 800 | 6 |
| `steelcloud-industry:detector` | 220 | 22 |
| `steelcloud-industry:mechanical_coupling`（需 Create） | 420 | 11 |

机械写成「只卖不收」是因为政府若按 90% 回收，会出现「造机器卖给政府」的套利；装备、工具、食物同理不登记。

### 注册方式

条目**不在社会模块里写死**，而是由物品所属模块自己登记：

- 价格：`PriceTableExtension.addItemPrice(id, buy, sell)`（核心物价表的运行期扩展口，`sell=-1` = 政府不收）；
- 白名单：`SteelCloudServices.onAvailable(SalePolicyService.class, p -> p.registerSource(...))`——社会模块没装就不执行，装了但后初始化也会在它注册那一刻补上。

因此只装 core + society 时：铝/竹/机械都不存在，也不会有人来登记；只装 survival 时：钢材料与竹材料都在，政府按表收购；只装 industry 时：钢材料与机械都在。辉夜石属于独立货币材料，任何模块都不登记，永不参与政府买卖。

## 7. 公司

- 数据：统一存档 `Companies` —— 名称、简介、所有者、创建时间、账面资产、仓库、自定价格、现钞
- 规则：一名玩家可拥有多个公司；名称长度与全局唯一（忽略大小写，长度取 `company.name_min_length` / `company.name_max_length`，默认 2-20）；起始资金 ≥ `company.min_capital`（默认 1000）
- 营业执照：`steelcloud-society:business_license`，NBT `CompanyId` + `CompanyName`（冗余存名字，客户端才能画提示框），`maxCount=1`；提示框显示归属企业与**企业 ID**，右键打开操作面板（当前为空白面板）
  - 执照不再有“纸复制”配方：一律由物品栏“领取执照”按钮或 `/steelcloud society company license` 发放；重复领取会得到多张，使用时都指向同一企业
  - `CompanyName` 在打开面板时按账本刷新，企业改名后旧执照会自动跟上
- 物品栏两个按钮（客户端 `ScreenEvents.AFTER_INIT` 挂原版界面，不改原版界面类）：
  - **创建企业**：输入企业名与起始资金，客户端只发包，服务端校验名称/重名/下限，并从玩家身上现金扣走起始资金后建号
  - **领取执照**：向服务端要“自己可操作的企业列表”，选中一个后由服务端发放执照
  - 挂载位置（1.1.1 起两处都有；之前只挂生存物品栏，创造模式看不到按钮）：
    - `InventoryScreen`（生存物品栏，面板 176×166）：按钮在面板**正上方**，避开配方书按钮与快捷栏
    - `CreativeInventoryScreen`（创造物品栏，面板 195×136 + 顶部 28 px 标签/搜索框）：按钮在面板**正下方**，纵向钳制在屏幕内
  - 两个界面共用同一套按钮构造，回跳父界面沿用原 Screen
- 资产模型：账面 `assets` 与实体现钞分离；起始资金属于公司资产（等于把钱存进公司账户）

## 8. 虚拟账户

- `VirtualAccountService`：现场创建 → 玩家付款 → 结算进归属者账户 → 销毁
- 所有模拟网络支付的收款方都走这套（政府、公司、一次性业务）

## 8.5 存档布局

社会模块的持久化数据全部在**存档内**，删掉模组不会破坏存档：

```
<存档>/world/data/
  steelcloud_society_meta.dat        Initialized / Granted
  steelcloud_society_accounts.dat    Accounts（政府/企业/玩家账面、每日用量）+ VAccounts
  steelcloud_society_market.dat      Known（已解锁可售物品）+ Trades（最近成交价窗口）
  steelcloud_society_companies.dat   Companies（档案 / 所有者 / Warehouse / Prices）
```

- **为什么拆**：不是为了性能（整份数据只有几百字节），而是损坏隔离与可审计——某一份写坏时不连坐。每份各自 `markDirty()`，原版只重写被标脏的那几份。
- **已知取舍**：跨域操作（成交会同时改账户、企业库存、成交历史）要写多份文件，它们之间没有事务；崩在两次写之间可能出现半截状态。单文件在这一点上更强，这是有意识接受的代价。
- **白名单不在这里**：售卖白名单是管理员可手改的配置（`config/`），不是存档状态，不随存档走。
- **删模组后**：这些 `.dat` 变成没人读的孤儿文件，存档正常加载；售货员实体会因未知实体类型被跳过，钱包/执照/钢云铸币这类物品会按无效物品丢弃（物品本身失去定义，不是存档损坏）。

### 8.5.1 版本兼容策略

- **开发期（0.x，含所有测试版）不保证存档兼容**：存档布局、NBT 键名、面额阶梯都可以随时改，不写迁移代码，旧测试档读不了就当新档。当前布局即唯一布局，没有「从旧单文件升级」这条路径。
- **正式版之后必须向前兼容**：一旦发布正式版，之后任何新版本都要能读**所有旧正式版**的存档；破坏性改动要么带迁移，要么不许进。
- 为此在正式版落地时会往 `meta.dat` 写一个 `SchemaVersion`，用于判定需要补哪些迁移；现在不写这个字段——没有历史版本可判，写了也是死字段。

## 8.9 文案与语言文件

- **玩家能看到的字**（物品名与提示框、GUI 标题/按钮/标签、聊天里的交易与建公司反馈）全部走
  `assets/steelcloud-society/lang/{zh_cn,en_us}.json`，Java 里只写键，不写中文。
- 社会用例层 `SocietyActions` 返回的 `Result` 携带的是 `Text.translatable(...)`，
  所以「服务端判定 → 客户端显示」时，中文客户端看中文、英文客户端看英文，命令与 GUI 用的是**同一份**文案。
  跨网络时按 JSON 传（`Text.Serializer.toJson`），不是把服务端语言的字符串发过去。
- 键的命名：`society.action.*`（用例结果）、`society.trade.shelf.owner.*`（柜台归属名）、`gui.steelcloud-society.*`（界面）、
  交易引擎自身的文案（货架头/明细、失败原因、支付失败描述）在核心的 `steelcloud.trade.*` / `steelcloud.pay.*`，
  `item.*` / `entity.*`（内容物）。
- **调试命令是例外**：`/steelcloud society ...` 的输出暂时硬编码**中英双语**（中文 + 灰色英文），
  这样看日志/截图的人不必切换客户端语言。等调试命令稳定后再考虑并入语言文件。
- 列表类输出（企业列表、售货员列表、库存明细）保持「数据为主」的排版，标签用 `中文/english` 并排，
  不追求句子级本地化。

## 9. 配置项

`config/steelcloud-society.properties`（首次启动自动生成模板）。实现类不写死任何数值，全部从下面这些键读；改完执行 `/steelcloud society reload` 生效，无需重启。

| 键 | 默认值 | 作用 |
| --- | --- | --- |
| `company.min_capital` | 1000 | 公司起始资金下限 |
| `company.name_min_length` | 2 | 公司名称最短字符数 |
| `company.name_max_length` | 20 | 公司名称最长字符数 |
| `clerk.item_kinds` | 8 | 每日补货的商品种类数 |
| `clerk.stock_per_item` | 64 | 每种商品补到多少件 |
| `clerk.restock_ticks` | 100 | 补货动作持续 tick |
| `clerk.dawn_tick` | 23000 | 判定「清晨」的 tick（补货触发点） |
| `clerk.move_timeout_ticks` | 600 | 走向工位/柜台超时 tick，超时传送 |
| `clerk.rotate_after_restock` | true | 补货完是否换班（旧实体消失、当场重建“新一天”的实体，库存沿用） |
| `grant.first_join.enabled` | true | 首次进入是否发启动资金 |
| `grant.note_value` | 100 | 启动资金单张面额 |
| `grant.note_count` | 50 | 启动资金张数 |
| `market.window` | 10 | 均价窗口（保留最近多少笔成交） |
| `market.chb_per_emerald` | 10 | 村民基准价：1 绿宝石 = 多少 SCC（键名沿用旧名，改键会破配置兼容） |
| `market.villager_scan_radius` | 128 | 找村民报价的扫描半径（方块） |
| `debug.sell_list` | false | 打印「物品进入售卖列表」的判定过程到日志（前缀 `[sell-debug]`），也可用命令临时开关 |
| `society.day_length_ticks` | 24000 | 游戏日长度，用于「补货日」与报价缓存按天失效 |
| `economy.daily_purchase_limit` | 0 | 每日购进限额（账面口径），0 = 不限 |
| `economy.daily_sale_limit` | 0 | 每日售出限额（账面口径），0 = 不限 |
| `sale.whitelist_config_file` | `steelcloud-society-sale-whitelist.json` | 白名单追加配置文件的名字（位于 `config/`） |
| `unlock.enabled` | true | 是否开启定时解锁 |
| `unlock.interval_ticks` | 36000 | 定时解锁周期（tick，最小 200），`unlock interval` 命令会写回这里 |
| `clerk.purchase_kinds` | 8 | 每个售货员每轮补货抽几种物品来收购 |

命令（整棵 `/steelcloud` 命令树都要求 OP / 权限等级 2）：
- `/steelcloud society clerk spawn treasury`｜`clerk spawn company <企业名|UUID>`｜`clerk list`｜`clerk restock <uuid>`｜`clerk remove <uuid>`
- `/steelcloud society company create <名称> <起始资金>`｜`list`｜`license <企业>`｜`info <企业>`｜`assets <企业> add|remove <数量>`｜`stock <企业> <itemId> add|remove <数量>`｜`price <企业> <itemId> <价格>`
- 企业参数统一支持「UUID 或企业名（忽略大小写）」，并带名称补全
- `company create` 与物品栏「创建企业」按钮**完全等效**（同一份 `SocietyActions.createCompany`：同样的名称/资金校验、同样的从身上扣款、失败同样退款、执照同样带企业名）；`company create-free <名称> <起始资金>` 走同一用例但跳过扣款，供管理员造测试企业
- `license` 与执照面板的「领取」同样共用 `SocietyActions.issueLicense`（同一套 `CompanyAccess.canOperate` 校验与执照 NBT）
- `/steelcloud society trade [list]`：打印身边 8 格内售货员的货架与单价
- `/steelcloud society trade buy <itemId> <数量>`：就近下单，走与 GUI 相同的服务端逻辑（定价/收款/找零/扣货/交货/入账）
- `/steelcloud society trade sell <itemId> <数量>`：就近把背包里的物品卖给柜台（校验收购价、数量、曾拥有、政府余额）
- `/steelcloud society trade price <itemId>`：就近柜台报买价 / 收购价（政府为物价表口径）
- `/steelcloud society price <itemId>`：不需要玩家和售货员，直接查物价表买价 / 收购价与表版本
- `/steelcloud society limits <itemId>`：看自己今天对这件物品的买卖额度与已用件数
- `/steelcloud society unlock`｜`unlock force`：查看定时解锁的候选数量 / 立刻抽一个
- `/steelcloud society unlock interval <ticks>`：改定时解锁周期（写回配置文件，立即生效）
- `/steelcloud society debug know <itemId>`：把物品标记为已知（测试解锁与补货用）
- `/steelcloud society money balance`｜`money treasury`｜`money give <数量>`：看自己账面+手上现金、看政府账户、领一笔测试现金
- `/steelcloud society config` 打印当前生效值
- `/steelcloud society reload` 重读配置 + 白名单（同时把 `debug.sell_list` 的**运行时**开关重置回配置值）

> `knowledge.sample_period_ticks` 已废弃：老配置文件里留着那行会被忽略。

### 调试开关

- `/steelcloud society debug sell [on|off]`：开启后补货会打两类日志——`已知物品 +<item>（玩家 …）`（物品第一次进入售卖池）和 `补货候选 N 项；拒绝：白名单 a / 未解锁 b / 无价 c` + 逐条 `上架 <item> ×<n>`。运行时开关，不写回配置文件。
- `/steelcloud society debug highlight [on|off]`：只对执行命令的玩家自己生效，在其视角里给该玩家附近售货员的工作方块与柜台罩一层附魔光泽（原版附魔贴图 + 流动 UV），并补一圈淡紫色描边，便于确认绑定位置。状态存在内存，退出服务器或重启即清除；绑定位置通过实体的 tracked data 同步，换班重建后自动跟到新实体。

售货员白名单另有一份独立配置 `config/steelcloud-society-sale-whitelist.json`，见 `docs/SALE_WHITELIST.md`。
