# 钢云纪元（Steelcloud Era）

一个深度改造 Minecraft 玩法的大型整合包，拆成「核心 API + 内容模块」的多模块结构，全部模块同构建。

## 模块

| 模块 | id | 状态 | 职责 |
| --- | --- | --- | --- |
| 核心 | `steelcloud-core` | 可用 | API 契约层：注册工具、服务发现、材料、纹饰、货币/支付、公司/售货员接口 |
| 生存 | `steelcloud-survival` | 进行中 | 竹系材料、盔甲与防护服、工具、食物 |
| 工业 | `steelcloud-industry` | 模板 | 矿物加工、板材与机械（烧钢锅、液压机、水车、转子） |
| 社会 | `steelcloud-society` | 进行中 | 政府（启动资金/税收）与商业（售货员、市场价、公司） |
| 交通 | `steelcloud-transport` | 模板 | 列车、线路、车站与调度 |

## 已实现功能

### 核心
- 钢、铝合金材料与 Phase A 盔甲、4 种功能纹饰
- 物理货币：彩虹币 `caihongcity:chb`（NBT 面额 `Denomination`，同面额才堆叠；提示框显示面额，贴图按面额分深浅，创造标签页每个面额各一份）
- 钱包 `steelcloud:wallet`：另一手存入 / 右键打开 9×3 箱格界面 / 潜行快捷取最大面额一叠；提示框列出内容物与合计
- 支付：净转移 + 两阶段 DP 找零，支持玩家↔玩家、玩家↔任意物品栏

### 社会
- 首次进入存档/服务器发放启动资金：1 个钱包 + 50 张 100 面额（= 5000 CHB），幂等
- 售货员 `steelcloud-society:salesperson`：玩家外观、无血量；同时绑定**工作方块**与**柜台**，任一被拆/被替换即移除；每天补货清算后在工位换班重生（可配置）
- 每日清晨自动补货：现金每种面额补到 64 张、商品随机 8 种补到 64 件（数量可在配置里改）
- 营业额结算：补货创造的现钞与剩余现钞的差额，回流政府或公司账面
- 市场价：近期非政府成交均价，无成交回退村民基准价（1 绿宝石 = 10 CHB）
- 探索知识：背包内容**变化时**才采样（拾取/容器/命令等写入点统一触发），不轮询
- 售卖白名单：默认不售，内置名单 `data/steelcloud-society/sale_whitelist.json` + 配置文件 `config/steelcloud-society-sale-whitelist.json` + 其它模组 API 注册，三处合并；货币/钱包/附魔永远不售
- 公司：可创建多个、名称全局唯一、起始资金 ≥ 1000（配置可改）、营业执照右键查看/设置入口
- 全部数值参数走 `config/steelcloud-society.properties`，`/steelcloud society reload` 热重载

## 调试命令

```
/steelcloud society clerk spawn <treasury|company>   # 工作方块=脚下那格方块，柜台=它往东 2 格（两者都会绑定，任一被拆售货员消失）
/steelcloud society clerk list | restock <uuid>
/steelcloud society company create <名称> <起始资金>
/steelcloud society company list | license <companyId>
/steelcloud society policy add|remove <itemId> | list | reload
/steelcloud society config | reload
/steelcloud society debug known
/steelcloud society debug sell [on|off]              # 打印补货时哪些物品进入了售卖列表
/steelcloud society debug highlight [on|off]         # 只对自己生效：给售货员的工作方块/柜台罩附魔光泽
```

## 构建

```
JAVA_HOME=<jdk17> ./gradlew build        # 详见 docs/BUILD.md
```

## 文档

- `docs/MODULES.md` 模块地图与新增模块步骤
- `docs/CORE_API.md` 核心 API（含 NBT 面额模式与社会/市场接口）
- `docs/SOCIETY.md` 社会模块规格（售货员、补货、市场、公司、配置项）
- `docs/SALE_WHITELIST.md` 售卖白名单：配置格式与模组接入方式
- `docs/CURRENCY_NBT.md` 货币 NBT 面额与彩虹市对接口径
- `docs/BUILD.md` 构建与多模块注意事项
