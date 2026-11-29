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
- 绑定方式：结构生成代码调 API；或调试命令 `/steelcloud society clerk spawn`

## 3. 每日补货

```
清晨（timeOfDay 23000 → 0）
  → 走向工作方块（超时 30s 则传送）
  → 结算昨日营业额 = 补货创造现钞总额 − 剩余现钞总额
  → 剩余现钞清零，现金每种面额补到 64 张（总额 11904）
  → 商品随机 8 种补到 64 件（seed = 实体 UUID ^ 游戏日）
  → 补货动作 5 秒（RESTOCKING，期间不交易）
  → 走向柜台 → AT_COUNTER（营业）
```

- 选品：`已知物品 ∩ 禁售策略放行 ∩ 有价`
- 营业额去向：政府 → `EconomyService.deposit(政府UUID)`；公司 → `CompanyService.depositAssets`
- 配置：`clerk.item_kinds` / `clerk.stock_per_item` / `clerk.cash_per_denomination` / `clerk.restock_ticks`

## 4. 探索知识（决定能卖什么）

- `ItemKnowledgeService` 单调只增
- 来源：配方书已解锁配方的产物；玩家背包出现过的物品（每 5 秒采样）
- 用途：售货员选品过滤

## 5. 市场价

- 每个物品保留最近 10 笔**非政府成交**单价（`MarketPriceService.recordTrade`）
- 定价：成交均价 → 村民基准价（最低绿宝石报价 × 10 CHB）→ 无价不售

## 6. 禁售策略

- `SalePolicyService`：优先级规则，`veto`（禁售）/ `allow`（放行）
- 默认规则（数据驱动 `data/steelcloud-society/sale_policy.json`）：
  - 所有已注册货币物品、钱包类（按 `*wallet*` 路径）
  - 附魔物品 / 附魔书
  - 名单内物品（鞘翅、模板、不死图腾、命令方块等）
  - 关键词（gun / ammo / template / blueprint）
- 其它模组：注册更高优先级规则即可覆盖；默认名单本身也能直接改

## 7. 公司

- 数据：统一存档 `Companies` —— 名称、简介、所有者、创建时间、账面资产、仓库、自定价格、现钞
- 规则：一名玩家可拥有多个公司；名称 2-20 字符且全局唯一（忽略大小写）；起始资金 ≥ 1000（`company.min_capital`）
- 营业执照：`steelcloud-society:business_license`，NBT `CompanyId`，`maxCount=1`；右键所有者看设置、非所有者只读
- 资产模型：账面 `assets` 与实体现钞分离；起始资金属于公司资产（等于把钱存进公司账户）

## 8. 虚拟账户

- `VirtualAccountService`：现场创建 → 玩家付款 → 结算进归属者账户 → 销毁
- 所有模拟网络支付的收款方都走这套（政府、公司、一次性业务）

## 9. 配置项

`config/steelcloud-society.properties`：见第 1、3、7 节的键。
