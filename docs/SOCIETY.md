# 社会模块规格（售货员 / 市场 / 公司）

## 1. 启动资金

- 触发：`ServerPlayConnectionEvents.JOIN`，首发一次、幂等（标记落在统一存档 `Granted.<uuid>`）
- 内容：1 个钱包 + 50 张 100 面额彩虹币（5000 CHB）；已有钱包则合并进去，背包满则掉在脚下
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
  → 结算昨日营业额 = 补货创造现钞总额 − 剩余现钞总额
  → 剩余现钞清零，现金每种面额补到 64 张（总额 11904）
  → 商品随机 8 种补到 64 件（seed = 实体 UUID ^ 游戏日）
  → 补货动作 5 秒（`clerk.restock_ticks`，默认 100 tick；期间不交易）
  → 换班：旧实体在工作方块旁冒烟消失，当场生成“新一天”的实体（NBT 模板继承库存/现金/绑定，Phase 重置为走向柜台）
  → 走向柜台 → AT_COUNTER（营业）
```

- 换班可用 `clerk.rotate_after_restock=false` 关掉，关掉后旧实体直接走去柜台、整日不重建。
  换班是纯实体层的替换，不是“店关门”：新实体立刻接班，玩家不会遇到柜台空着的情况。

- 选品：`白名单命中 ∩ 已知物品 ∩ 有价`；探索知识决定“这个存档里玩家见过什么”，白名单决定“政府是否允许卖这一类”；种类数与每件数量由 `clerk.item_kinds` / `clerk.stock_per_item` 决定
- 营业额去向：政府 → `EconomyService.deposit(政府UUID)`；公司 → `CompanyService.depositAssets`。
  若经济服务未注册（只装了 core+society），营业额只记一条 WARN 不入账，补货与营业继续，**不会让实体 tick 抛异常**
- 全部时间/数量参数见第 9 节（`clerk.dawn_tick` / `clerk.move_timeout_ticks` / `clerk.item_kinds` / `clerk.stock_per_item` / `clerk.cash_per_denomination` / `clerk.restock_ticks` / `society.day_length_ticks`）

## 4. 探索知识（决定能卖什么）

- `ItemKnowledgeService` 单调只增
- 来源：配方书已解锁配方的产物；玩家背包出现过的物品
- 采样时机：**事件驱动**，不再有周期性轮询。`PlayerInventory` 的 `insertStack` / `setStack` / `removeStack` / `clear` 四个写入方法（mixin）只把一个 UUID 记进脏集合，真正扫描合并在同 tick 末尾；脏集合为空时零开销。覆盖拾取、容器取放、Shift 转移、合成产物、`/give` `/clear` 等全部写入路径；登录（含配方书）与重生各自扫一次
- 用途：售货员选品过滤

## 5. 市场价

- 每个物品保留最近 `market.window` 笔**非政府成交**单价（`MarketPriceService.recordTrade`，默认 10 笔）
- 定价：成交均价 → 村民基准价（最低绿宝石报价 × `market.chb_per_emerald`，默认 10 CHB）→ 无价不售
- 找村民报价的扫描半径由 `market.villager_scan_radius` 控制（默认 128 方块）

## 6. 售卖白名单（默认不售）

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

## 7. 公司

- 数据：统一存档 `Companies` —— 名称、简介、所有者、创建时间、账面资产、仓库、自定价格、现钞
- 规则：一名玩家可拥有多个公司；名称长度与全局唯一（忽略大小写，长度取 `company.name_min_length` / `company.name_max_length`，默认 2-20）；起始资金 ≥ `company.min_capital`（默认 1000）
- 营业执照：`steelcloud-society:business_license`，NBT `CompanyId`，`maxCount=1`；右键所有者看设置、非所有者只读
- 资产模型：账面 `assets` 与实体现钞分离；起始资金属于公司资产（等于把钱存进公司账户）

## 8. 虚拟账户

- `VirtualAccountService`：现场创建 → 玩家付款 → 结算进归属者账户 → 销毁
- 所有模拟网络支付的收款方都走这套（政府、公司、一次性业务）

## 9. 配置项

`config/steelcloud-society.properties`（首次启动自动生成模板）。实现类不写死任何数值，全部从下面这些键读；改完执行 `/steelcloud society reload` 生效，无需重启。

| 键 | 默认值 | 作用 |
| --- | --- | --- |
| `company.min_capital` | 1000 | 公司起始资金下限 |
| `company.name_min_length` | 2 | 公司名称最短字符数 |
| `company.name_max_length` | 20 | 公司名称最长字符数 |
| `clerk.item_kinds` | 8 | 每日补货的商品种类数 |
| `clerk.stock_per_item` | 64 | 每种商品补到多少件 |
| `clerk.cash_per_denomination` | 64 | 现金每种面额补到多少张 |
| `clerk.restock_ticks` | 100 | 补货动作持续 tick |
| `clerk.dawn_tick` | 23000 | 判定「清晨」的 tick（补货触发点） |
| `clerk.move_timeout_ticks` | 600 | 走向工位/柜台超时 tick，超时传送 |
| `clerk.rotate_after_restock` | true | 补货清算完是否换班（旧实体消失、当场重建“新一天”的实体，库存/现金沿用） |
| `grant.first_join.enabled` | true | 首次进入是否发启动资金 |
| `grant.note_value` | 100 | 启动资金单张面额 |
| `grant.note_count` | 50 | 启动资金张数 |
| `market.window` | 10 | 均价窗口（保留最近多少笔成交） |
| `market.chb_per_emerald` | 10 | 村民基准价：1 绿宝石 = 多少 CHB |
| `market.villager_scan_radius` | 128 | 找村民报价的扫描半径（方块） |
| `debug.sell_list` | false | 打印「物品进入售卖列表」的判定过程到日志（前缀 `[sell-debug]`），也可用命令临时开关 |
| `society.day_length_ticks` | 24000 | 游戏日长度，用于「补货日」与报价缓存按天失效 |
| `sale.whitelist_config_file` | `steelcloud-society-sale-whitelist.json` | 白名单追加配置文件的名字（位于 `config/`） |

命令：
- `/steelcloud society config` 打印当前生效值
- `/steelcloud society reload` 重读配置 + 白名单（同时把 `debug.sell_list` 的**运行时**开关重置回配置值）

> `knowledge.sample_period_ticks` 已废弃：老配置文件里留着那行会被忽略。

### 调试开关

- `/steelcloud society debug sell [on|off]`：开启后补货会打两类日志——`已知物品 +<item>（玩家 …）`（物品第一次进入售卖池）和 `补货候选 N 项；拒绝：白名单 a / 未解锁 b / 无价 c` + 逐条 `上架 <item> ×<n>`。运行时开关，不写回配置文件。
- `/steelcloud society debug highlight [on|off]`：只对执行命令的玩家自己生效，在其视角里给该玩家附近售货员的工作方块与柜台罩一层附魔光泽（原版附魔贴图 + 流动 UV），并补一圈淡紫色描边，便于确认绑定位置。状态存在内存，退出服务器或重启即清除；绑定位置通过实体的 tracked data 同步，换班重建后自动跟到新实体。

售货员白名单另有一份独立配置 `config/steelcloud-society-sale-whitelist.json`，见 `docs/SALE_WHITELIST.md`。
