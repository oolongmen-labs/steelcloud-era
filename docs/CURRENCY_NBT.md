# 货币：钢云铸币的 id 与 NBT 面额

本文记录货币改造确认的口径，避免后面又按“一物品一面额”的旧假设改代码。
**1.1.2 起货币完全属于本模组**：id 是 `steelcloud:cast_coin`（中文「钢云铸币」，符号 `SCC`），
不再与彩虹市的 `caihongcity:chb` 共用、也不再检测 `caihongcity-currency`。

## 1. 三条前置提醒

1. **CurrencySpec 原本禁止“一物品多面额”**。构造器里用 seenItems 校验，同一个 Item 不能出现在两个 Denomination 里。它的理由是“物品栏扫描时无法确定面额”——这在固定面额模型下成立，但和“铸币是一个物品、靠 NBT 携带不同面值”直接冲突。现在的做法是加一个 nbtDenominationKey 开关：非空即 NBT 面额模式，允许同一 Item 出现多次，面额从物品栈 NBT 读。
2. **货币 id 只在一处定义**。`com.steelcloud.core.api.currency.CurrencyIds` 持有 `COIN` / `WALLET` / `SYMBOL` 三个常量；`CastCoin`、`WalletInventory`、`SteelWalletItem`、社会模块的 `SocietyIds.CURRENCY` 与 `FirstJoinGrant` 全部引用它，**不要在别处再写 `new Identifier(...)` 字面量**——1.1.2 改名时就是因为散落的字面量（社会模块、初入发币、钱包扫描各一份）差点漏改。
3. **面额清单与钱包交互已定稿**。阶梯是 100 / 50 / 20 / 10 / 5 / 1，要增删直接改 `CastCoin.LADDER`，同时改 `assets/steelcloud/models/item/cast_coin.json` 的 overrides 与 `tools/gen_currency_textures.py` 的环色表。钱包交互是“另一手存入 + 右键开箱格界面 + 潜行快捷取最大面额一叠”。

## 2. 物品 id

| 物品 | id | 说明 |
| --- | --- | --- |
| 钢云铸币 | `steelcloud:cast_coin` | 普通 `Item`，面额靠 NBT；注册在 `CastCoin.register()` |
| 钢云钱包 | `steelcloud:wallet` | `SteelWalletItem`（maxCount 1），条目按「货币 id + 物品 id + 面额」分组 |

- 注册**无条件执行**，不看别的模组装没装，因此没有“谁先初始化”的顺序问题。
- 彩虹市若另建自己的货币（`caihongcity:*`），两套货币各管各的，不互相复用、不自动兑换。
- 旧存档里已被移除的 `caihongcity:chb` 会变成未注册物品（显示 `Air`/丢失）。创造模式测试存档不需要迁移。

## 3. 面额数据格式

面额键统一为 `Denomination`（`NbtKeys.DENOMINATION`），刻意不带命名空间前缀，其它模组自发货币可照同一约定：

```
# 一张 100 面额钢云铸币
{ Denomination: 100 }
```

堆叠：ItemStack.canCombine 用 Objects.equals 比较 NBT，PlayerInventory 合并也走它 —— 不同面额不会叠，同面额才会叠，**不需要 mixin**。

## 4. 钱包格式

```
Contents: [
  { currency: "steelcloud:cast_coin", id: "steelcloud:cast_coin", denom: 100, count: 50 },
  { currency: "steelcloud:cast_coin", id: "steelcloud:cast_coin", denom: 5,   count: 3  }
]
```

- 按 (货币 id, 物品 id, 面额) 分组；
- 余额 = Σ denom × count；
- 容量无限。

## 5. 支付层改动

PaymentService 的对外签名不变，但实现层从“物品 = 面额”改成“面额值 = 面额”：

- Wallet.scan 按 CurrencySpec#denominationValueOf(stack) 统计，而不是按 stack.isOf(denom.item())；
- 扣钱时按“物品 + 实际面额”匹配，给钱时用 CurrencySpec#createStack(value, count) 自动写 NBT；
- 找零 DP（PaymentSolver）本来就是按面额值算的，不用改；
- 溢出掉落仍在接收方位置，pickupDelay = 10。

## 6. 物品表现（提示框 / 贴图 / 创造模式标签）

一物品多面额带来三个“看起来是什么”的问题，这里的口径是：

- **提示框**：`com.steelcloud.core.client.SteelCloudCoreClient` 用 `ItemTooltipCallback` 写两条
  - 钢云铸币：`面额 %s`（读 NBT `Denomination`；没有面额标记的混进来的旧物品显示“面额未知”）
  - 钱包：按面额汇总的 `面额 × 张数 = 小计`，最后一行是合计余额（`SCC`）；空钱包显示“空钱包”
- **贴图按面额换**：`createStack` 在写面额键的同时写 `CustomModelData = 面额值`，
  `assets/steelcloud/models/item/cast_coin.json` 用 `custom_model_data` 的 overrides 指向 `cast_coin_1` / `cast_coin_5` / … / `cast_coin_100`。
  overrides 按面额**升序**排列，Minecraft 取“最后一个命中的”规则，所以高面额会赢。
  贴图在 `assets/steelcloud/textures/item/cast_coin_*.png`：币面统一磨砂钢色，环色按「冶炼阶梯」区分（1 铁灰 / 5 铜橙 / 10 黄铜 / 20 青铜绿 / 50 银白 / 100 钨蓝），面额越高边越厚。
  没有 CustomModelData 的物品落到基础模型 `cast_coin`（1 面额的外观）。
- **创造模式标签**：`itemGroup.steelcloud.currency` 里每个面额各放一份（带 CustomModelData 的物品栈），不再只放一个“没面额”的铸币。

**资源归属**：`assets/steelcloud/models/item/cast_coin*.json` 与同路径贴图全部由本仓库提供，不再占用 `assets/caihongcity/`（1.1.2 已把整个目录删掉）。

## 7. 钱包箱格界面

- 打开：主手/副手拿钱包，另一只手空着时右键；服务端用原版 `minecraft:generic_9x3` 箱子界面，
  格子背后是 `WalletInventory`（不是真箱子，没有方块）。
- 每一格最多 64 张（同一面额可占多格）；一页 27 格放不下的部分留在钱包 NBT 里，仍在写回范围内、不丢，只是暂时看不到。
- 每次 `setStack` 立刻写回 `Contents`，中途退出/切维度不会丢钱；关界面时再存一次兜底。
- 只接受本钱包货币的铸币（`Inventory#isValid`），别的物品、连钱包自己都塞不进去；玩家背包里的铸币可以直接 shift-click 存进来。
- 潜行 + 右键仍是快捷取出：一次拿面额最大的一叠（最多 64 张），不开界面。

## 8. 待办

- [ ] 面额阶梯若要增删，`CastCoin.LADDER`、`cast_coin.json` 的 overrides、`tools/gen_currency_textures.py` 三处必须同步
- [ ] 旧存档迁移（若以后有非创造存档要沿用 `caihongcity:chb` 的值）才需要写转换逻辑，目前不做
