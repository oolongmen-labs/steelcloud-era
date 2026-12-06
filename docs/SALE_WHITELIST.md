# 售卖白名单

政府售货员默认**什么都不卖**。只有白名单里的物品才可能被选进补货清单，并且还要满足「玩家已经解锁/见过」和「有价格」两个条件。
货币、钱包、附魔物品属于硬性拒绝，无论谁把它们加进白名单都不会被售出。

## 1. 判定流程

```
物品 → 硬性拒绝？（货币 / *wallet* / 附魔 / 空气） → 是 → 不售
                                  ↓ 否
       命中白名单？（内置 ∪ 配置 ∪ API 来源） → 否 → 不售
                                  ↓ 是
       已知物品？（任一玩家解锁过配方或持有过） → 否 → 不售
                                  ↓ 是
       有价格？（政府物价表 data/steelcloud/prices.json，含标签兜底价） → 否 → 不售
                                  ↓ 是
                               可售
```

## 2. 三个来源

| 来源 | 位置 | 谁改 | 何时生效 |
| --- | --- | --- | --- |
| 内置 | jar 内 `data/steelcloud-society/sale_whitelist.json` | 模组作者 | `/steelcloud society reload` |
| 配置 | `config/steelcloud-society-sale-whitelist.json` | 服主 / 整合包 | `/steelcloud society policy reload` 或 `/steelcloud society reload` |
| API | 其它模组调用 | 模组作者 | 注册即生效 |

三处是**并集**：任何一处命中就算在白名单里，没有“优先级覆盖”这一层。
配置只会往上加，不能删内置条目 —— 想让内置条目失效，用 `/steelcloud society policy remove <itemId>`（仅本次运行）。

## 3. 配置格式

文件名默认 `steelcloud-society-sale-whitelist.json`，可用 `config/steelcloud-society.properties` 的 `sale.whitelist_config_file` 改成别的名字。

首次启动会自动生成模板：

```json
{
  "_comment": "在 items 里追加允许售卖的物品 id；tags 里写物品标签 id；keywords 匹配物品路径关键词。",
  "items": ["minecraft:bread", "yourmod:your_item"],
  "tags": ["minecraft:logs", "yourmod:basic_materials"],
  "keywords": ["plank"]
}
```

- `items`：物品 id 精确匹配（`namespace:path`）
- `tags`：物品标签 id；标签命中即整类放行（`minecraft:logs` 会放行所有原木）
- `keywords`：物品路径（`path` 部分）包含该词即放行；容易误伤，默认空
- 非法 id 会打一条 warn 日志后跳过，不影响其它条目

## 4. 模组接入

```java
SalePolicyService policy = SteelCloudServices.get(SalePolicyService.class);

// 方式一：单个物品
policy.addItem(new Identifier("yourmod", "basic_ore_chunk"));

// 方式二：自定义判定（标签不好覆盖的复杂规则，比如“仅未附魔的工具”）
policy.registerSource(new Identifier("yourmod", "tools"), 50,
        stack -> stack.isIn(ItemTags.PICKAXES) && !stack.hasEnchantments());

// 取消
policy.unregisterSource(new Identifier("yourmod", "tools"));
```

- `registerSource` 的 `priority` 只用于日志与排查，不参与判定（并集语义）
- `addItem` 不持久化：存档重载后失效，长期名单请让整合包写配置文件
- 注册建议放在模组初始化阶段；白名单在服务端启动时会重读一次内置与配置，但不会清空已注册的来源

## 5. 调试命令

```
/steelcloud society policy list                    # 列出当前白名单物品条目
/steelcloud society policy add <itemId>            # 运行期加入
/steelcloud society policy remove <itemId>         # 运行期移除
/steelcloud society policy reload                  # 重读内置 + 配置（只影响白名单）
/steelcloud society reload                         # 重读全部社会配置 + 白名单
/steelcloud society config                         # 打印当前生效参数
```

## 5.1 与之相关的可调参数

白名单只决定「能不能卖」；卖多少、补多少、按什么价折算由 `config/steelcloud-society.properties` 控制：
`clerk.item_kinds`、`clerk.stock_per_item`、`clerk.cash_per_denomination`、`clerk.restock_ticks`、`market.window`、`market.chb_per_emerald`、`market.villager_scan_radius`、`knowledge.sample_period_ticks`。
完整表格见 `docs/SOCIETY.md` 第 9 节。

## 6. 默认名单

内置名单只放“基础、易获取”的东西，避免政府抢走玩家公司/探索的生意：

- 建材：圆石、石头、花岗岩、闪长岩、安山岩、泥土、草方块、沙、红沙、沙砾、黏土球、玻璃、玻璃板、砖
- 容器与功能方块：箱子、木桶、工作台、熔炉、切石机、梯子、火把、灯笼
- 燃料与基础金属：煤炭、木炭、煤炭块、铜锭、铁锭
- 木材：`minecraft:logs`、`minecraft:planks`、`minecraft:saplings`
- 其它：`minecraft:wool`、`minecraft:sand`、`minecraft:coals`、`minecraft:base_stone_overworld`
- 食物：面包、苹果、胡萝卜、马铃薯、烤马铃薯、小麦、小麦种子、糖、鸡蛋、纸、书、桶

要扩：改配置文件；要缩：从配置文件里删（内置条目用命令 remove 临时顶掉）。

## 其它模组怎么加

白名单（运行期）：

```java
SalePolicyService policy = SteelCloudServices.get(SalePolicyService.class);
policy.registerSource(new Identifier("mymod", "materials"), 100,
        stack -> stack.isOf(MyItems.ALLOY_INGOT));   // 谓词命中即视为白名单
policy.addItem(new Identifier("mymod", "alloy_ingot"));  // 或直接加单个 id（不持久化）
```

物价（运行期补价，收购价自动按 90% 算）：

```java
PriceTableExtension prices = SteelCloudServices.get(PriceTableExtension.class);
prices.addItemPrice(new Identifier("mymod", "alloy_ingot"), 120);
prices.addTagPrice(TagKey.of(RegistryKeys.ITEM, new Identifier("mymod", "alloys")), 100);
```

其它模组也可以在自己的初始化阶段登记（比数据包更灵活，能跟着物品是否存在走）：

    SteelCloudServices.find(PriceTableExtension.class)
            .ifPresent(t -> t.addItemPrice(id, buy, sell)); // sell = -1 表示只卖不收
    SteelCloudServices.onAvailable(SalePolicyService.class,
            p -> p.registerSource(id("mymod", "items"), 30,
                    stack -> !stack.isEmpty() && MY_ITEMS.contains(stack.getItem())));

`registerSource` 的条目在 `/steelcloud society policy reload` 之后仍保留；`addItem` 会被重载清掉，只适合调试。

整合包/服主不写代码时，改 `config/steelcloud-society-sale-whitelist.json` 加白名单、
改 `data/steelcloud/prices.json`（数据包覆盖）加价即可。

## 收购侧

- 白名单现有 83 件（含 8 件「只收不卖」的工业产物）。
- 每个售货员每轮补货从「白名单 + 有收购价（物价表 sell 价）」的候选里随机抽 `clerk.purchase_kinds`（默认 8）种作为收购清单，**只收清单内物品**。
- 收购价固定为买价的 90%（向下取整）。
- 每天每人每件物品的收购量有上限：默认按金额折算（`limit.daily_value.sell`），物价表条目写了 `daily_cap.sell` 时改用件数；工业产物已配（钢锭 96、钢板 64、轴承 20 等），详见 `docs/SOCIETY.md` §5.5。
