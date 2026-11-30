# 货币：NBT 面额与彩虹市兼容

本文记录 v3.39 做货币改造时确认的口径，避免后面又按“一物品一面额”的旧假设改代码。

## 1. 三条前置提醒

1. **CurrencySpec 原本禁止“一物品多面额”**。构造器里用 seenItems 校验，同一个 Item 不能出现在两个 Denomination 里。它的理由是“物品栏扫描时无法确定面额”——这在固定面额模型下成立，但和“彩虹币是一个物品、靠 NBT 携带不同面值”直接冲突。现在的做法是加一个 nbtDenominationKey 开关：非空即 NBT 面额模式，允许同一 Item 出现多次，面额从物品栈 NBT 读。
2. **彩虹市要有自己的一套面值 API**，因为它可能单独运行（不带钢云纪元）。规则是：装了 steelcloud-core 就停用彩虹市的 API，面额权威交回 CurrencyService；没装则彩虹市按 NBT 自管。否则同一个 caihongcity:chb 会出现两套面额解释。
3. **面额清单与钱包交互已定稿**。当前钢云纪元的阶梯是 100 / 50 / 20 / 10 / 5 / 1（与文档“1/5/20/50/100 可共存、不强制规范”一致），要增删直接改 RainbowCurrency.LADDER，同时改 `assets/caihongcity/models/item/chb.json` 的 overrides。钱包交互是“另一手存入 + 右键开箱格界面 + 潜行快捷取最大面额一叠”。

## 2. 物品 id 与分工

| 物品 | 钢云纪元 | 彩虹市 | 说明 |
| --- | --- | --- | --- |
| 彩虹币 | caihongcity:chb | caihongcity:chb | **id 完全相同**。装了彩虹市就复用它的物品，钢云纪元不再注册（重复 id 会崩 Registry） |
| 钱包 | steelcloud:wallet | caihongcity:wallet | id 不同、命名空间不同，**功能相同、NBT 格式相同**，可以并存 |

**启用优先级**：两个项目完全重复的部分（彩虹币物品本体）优先启用彩虹市。判断方式：ModCompatService.isLoaded("caihongcity-currency")。

## 3. 面额数据格式

面额键统一为 Denomination（NbtKeys.DENOMINATION），刻意不带命名空间前缀，两个模组共用：

```
# 一张 100 面额彩虹币
{ Denomination: 100 }
```

堆叠：ItemStack.canCombine 用 Objects.equals 比较 NBT，PlayerInventory 合并也走它 —— 不同面额不会叠，同面额才会叠，**不需要 mixin**。

## 4. 钱包格式

两个钱包都存同一个结构，所以钱包可以互相换着用：

```
Contents: [
  { currency: "caihongcity:chb", id: "caihongcity:chb", denom: 100, count: 50 },
  { currency: "caihongcity:chb", id: "caihongcity:chb", denom: 5,   count: 3  }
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
  - 彩虹币：`面额 %s`（读 NBT `Denomination`；没有面额标记的旧纸币显示“面额未知”）
  - 钱包：按面额汇总的 `面额 × 张数 = 小计`，最后一行是合计余额；空钱包显示“空钱包”
- **贴图按面额换**：`createStack` 在写面额键的同时写 `CustomModelData = 面额值`，
  `assets/caihongcity/models/item/chb.json` 用 `custom_model_data` 的 overrides 指向 `chb_1` / `chb_5` / … / `chb_100`。
  overrides 按面额**升序**排列，Minecraft 取“最后一个命中的”规则，所以高面额会赢。
  贴图在 `assets/caihongcity/textures/item/chb_*.png`：面额越高主色越深、边也越厚，16×16 下也能靠颜色+厚度分出面额。
  没有 CustomModelData 的旧纸币落到基础模型 `chb`（1 面额的外观）。
- **创造模式标签**：`itemGroup.steelcloud.currency` 里每个面额各放一份（带 CustomModelData 的物品栈），不再只放一个“没面额”的彩虹币。

**与彩虹市的资源冲突**：`assets/caihongcity/models/item/chb.json` 以及同路径贴图**只能有一个来源**。
现在这份由钢云纪元提供；如果彩虹市也 ship 同路径，两者会按模组加载顺序互相覆盖，必须二选一（建议彩虹市停用自己的 chb 模型，统一用钢云纪元的）。

## 7. 钱包箱格界面

- 打开：主手/副手拿钱包，另一只手空着时右键；服务端用原版 `minecraft:generic_9x3` 箱子界面，
  格子背后是 `WalletInventory`（不是真箱子，没有方块）。
- 每一格最多 64 张（同一面额可占多格）；一页 27 格放不下的部分留在钱包 NBT 里，仍在写回范围内、不丢，只是暂时看不到。
- 每次 `setStack` 立刻写回 `Contents`，中途退出/切维度不会丢钱；关界面时再存一次兜底。
- 只接受本钱包货币的纸币（`Inventory#isValid`），别的物品、连钱包自己都塞不进去；玩家背包里的纸币可以直接 shift-click 存进来。
- 潜行 + 右键仍是快捷取出：一次拿面额最大的一叠（最多 64 张），不开界面。

## 8. 待办

- [ ] 彩虹市那边如果也 ship 了 `assets/caihongcity/models/item/chb.json`，需要同步删掉，避免贴图打架
- [ ] 面额阶梯若最终只要 100 一种，需要同步改 RainbowCurrency.LADDER 与彩虹市的默认面额
