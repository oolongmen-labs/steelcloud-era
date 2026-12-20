# 命令清单

全仓库的命令参考。**所有命令都挂在 `/steelcloud` 下**，README 只保留入口链接，不再重复维护。

权限列口径：

- **OP**：需要权限等级 2（`/op` 得到的是等级 4，控制台命令方块同样满足）。
- **任意玩家**：无权限门槛，进服即可用。

> 本文与代码同源：改命令树、改参数范围、改权限等级时，同一次提交里同步这里；README 的「最近变更」记一行即可。

---

## 前置：存档位置与售货员绑定

- 存档数据在 `<存档>/world/data/` 下按域拆成 `steelcloud_society_meta/accounts/market/companies.dat` 四份（损坏隔离），详见 `docs/SOCIETY.md` 8.5。开发期（0.x）布局随时可变、不做迁移；正式版之后所有新版本必须兼容旧正式版存档。
- 创建售货员时的绑定规则：工作方块 = 玩家脚下那格方块，柜台 = 它往东 2 格；两个都会绑定，任一被拆则售货员消失。

---

## 核心（`steelcloud-core`）

根命令 `/steelcloud` 由核心注册，下面挂核心、工业、社会三个分支。

| 命令 | 权限 | 作用 |
|---|---|---|
| `/steelcloud debug economy <玩家>` | OP | 占位：当前只回「尚未实现」 |
| `/steelcloud debug health <玩家>` | OP | 占位：当前只回「尚未实现」 |
| `/steelcloud debug currency <玩家> <货币ID>` | OP | 占位：当前只回「尚未实现」 |
| `/steelcloud debug train list` | OP | 占位：当前只回「尚未实现」 |
| `/steelcloud reload tables` | OP | 占位：计划用于热重载物价表，当前只回「尚未实现」 |
| `/steelcloud compat` | OP | 打印 ServerLang（汉化控制台）桥接状态，多行：未装 / 桥接失败原因 / 已接上的入口类 + API 版本 + 已注册条数（386 条）+ 自检示例键（`item.steelcloud.wallet` → 钱包）。0.2 的包名与 0.1 的旧包名都支持 |

## 工业（`steelcloud-industry`）

工业命令**不要求 OP**，任何玩家都能查自己面前的装置。除 `steam here` 外都要给坐标，支持相对坐标（`~ ~ ~`）。

| 命令 | 权限 | 作用 |
|---|---|---|
| `/steelcloud industry steam <x y z>` | 任意玩家 | 蒸汽机核心状态：缓冲 kJ / 锅炉数 / 水位 / 取水口 / 相连传动轴 / 运行状态 |
| `/steelcloud industry steam here` | 任意玩家 | 同上，用执行者所在位置 |
| `/steelcloud industry steam <锅炉坐标>` | 任意玩家 | 对熔炉/高炉/烟熏炉执行同一命令时，返回它绑定到哪个核心 |
| `/steelcloud industry flywheel <x y z>` | 任意玩家 | 飞轮：当前储能 / 充满度 / 最近一秒输入速率 / 红石放行状态 |
| `/steelcloud industry shaft <x y z>` | 任意玩家 | 传动轴端点：对端坐标 / 段长 / 本端缓存 / 转速 / 段内累计损耗 |
| `/steelcloud industry coupling <x y z>` | 任意玩家 | 联轴器：输入 kJ/s / 输出 SU（需装了 Create，否则方块不存在） |
| `/steelcloud industry press <x y z>` | 任意玩家 | 液压机：转速 / 缓存 / 每秒消耗 / 加工进度 / 输入输出槽内容 |
| `/steelcloud industry press recipes` | 任意玩家 | 列出全部压制配方（站在机器旁时按输入槽过滤）；别名 `press <x y z> recipes` |
| `/steelcloud industry probe <x y z>` | 任意玩家 | 与检测仪 HUD 同源的数据（任意实现 `DiagnosticProvider` 的装置都支持） |

联轴器也可以直接右键查看，输出与命令同源；装了 Create 时，轴上的护目镜（goggles）同样显示 SU。

## 社会（`steelcloud-society`）

**整个 `society` 分支统一要求 OP（权限等级 2）**，包含下面所有子命令。

### 售货员

| 命令 | 作用 |
|---|---|
| `/steelcloud society clerk spawn treasury` | 在脚下生成政府售货员 |
| `/steelcloud society clerk spawn company <企业名\|UUID>` | 生成企业售货员（必须是你自己的企业，带补全） |
| `/steelcloud society clerk list` | 列出世界上的售货员：UUID / 归属 / 位置 |
| `/steelcloud society clerk restock <uuid>` | 立即让指定售货员补货清算（不等黎明） |
| `/steelcloud society clerk remove <uuid>` | 移除指定售货员 |

### 交易（与 GUI 同一套逻辑）

| 命令 | 作用 |
|---|---|
| `/steelcloud society trade` \| `/steelcloud society trade list` | 身边 8 格内售货员的货架与单价 |
| `/steelcloud society trade buy <itemId> <数量>` | 就近下单，走服务端 GUI 同一条路径（数量 1–4096） |
| `/steelcloud society trade sell <itemId> <数量>` | 就近把背包里的物品卖给柜台（政府按物价表收购，数量 1–4096） |
| `/steelcloud society trade price <itemId>` | 就近柜台的买价 / 收购价 |

### 货币（调试向）

| 命令 | 作用 |
|---|---|
| `/steelcloud society money balance` | 自己：账面余额 + 手上现金 + 合计 |
| `/steelcloud society money treasury` | 政府账户当前余额 |
| `/steelcloud society money give <数量>` | 给自己发一笔现金（1–100,000 CHB，`debug-give` 名义入账） |

### 企业

| 命令 | 作用 |
|---|---|
| `/steelcloud society company create <名称> <起始资金>` | 创建企业，从自己身上扣起始资金 |
| `/steelcloud society company create-free <名称> <资金>` | 同上但不扣钱（管理员造测试企业） |
| `/steelcloud society company list` | 列出所有企业：名称 / 资产 / 所有者 / id |
| `/steelcloud society company license <企业名\|UUID>` | 发一张营业执照给自己 |
| `/steelcloud society company info <企业名\|UUID>` | 资产 / 库存 / 所有者 |
| `/steelcloud society company assets <企业> add\|remove <数量>` | 改账面资产（测试用，不产生现金流） |
| `/steelcloud society company stock <企业> <itemId> add\|remove <数量>` | 改企业库存 |
| `/steelcloud society company price <企业> <itemId> <价格>` | 改企业对自己商品的定价 |

### 政策（政府售卖 / 收购白名单）

| 命令 | 作用 |
|---|---|
| `/steelcloud society policy add <itemId>` | 把物品加进白名单（立刻可被选入售卖/收购列表） |
| `/steelcloud society policy remove <itemId>` | 从白名单移除 |
| `/steelcloud society policy list` | 列出当前白名单物品 id |
| `/steelcloud society policy reload` | 重读白名单（不重读配置） |

### 物价、限额、解锁、配置

| 命令 | 作用 |
|---|---|
| `/steelcloud society price <itemId>` | 查物价表：政府卖价 / 收购价 / 每日上限（买/卖）/ 表版本号；不需要玩家在场 |
| `/steelcloud society limits <itemId>` | 查**自己**今天在该物品上的额度：已买/上限、已卖/上限、第几天 |
| `/steelcloud society unlock` | 看定时解锁当前有多少候选 |
| `/steelcloud society unlock force` | 立刻抽一个候选解锁（不等周期） |
| `/steelcloud society unlock interval <ticks>` | 改定时解锁周期（200–20,000,000 tick，写回配置文件） |
| `/steelcloud society config` | 打印当前生效的全部社会配置项 |
| `/steelcloud society reload` | 重读配置 + 白名单（同时把 `debug.sell_list` 恢复成配置文件的值） |

### 调试开关

| 命令 | 作用 |
|---|---|
| `/steelcloud society debug known` | 打印「已知物品」数量（探索门槛用，存档里） |
| `/steelcloud society debug know <itemId>` | 手动把一个物品标记为「已知」，用于测补货 / 解锁 |
| `/steelcloud society debug sell` | 查看售卖列表调试开关状态（等价于 `on\|off` 不带参数的查询） |
| `/steelcloud society debug sell on\|off` | 开启/关闭日志前缀 `[sell-debug]`，打印每轮补货进了哪些售卖项（不影响玩法） |
| `/steelcloud society debug highlight` | 查看自己的方块高亮状态 |
| `/steelcloud society debug highlight on\|off` | 仅对自己生效：给售货员的工作方块与柜台罩上附魔光泽，方便定位绑定 |

## 生存（`steelcloud-survival`）与交通（`steelcloud-transport`）

当前没有注册任何命令。交通模块（MTR / OPanel / 线路图）尚未实现，见 `docs/STATUS.md` 第 10 条。

---

## 相关文档

- 物价表格式、白名单判定、配置键：`docs/SOCIETY.md`、`docs/SALE_WHITELIST.md`
- 工业数值与机械能模型：`docs/INDUSTRY.md`
- 每环实现进度与实机测试清单：`docs/STATUS.md`
