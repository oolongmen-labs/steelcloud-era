# 货币：NBT 面额与彩虹市兼容

本文记录 v3.39 做货币改造时确认的口径，避免后面又按“一物品一面额”的旧假设改代码。

## 1. 三条前置提醒

1. **CurrencySpec 原本禁止“一物品多面额”**。构造器里用 seenItems 校验，同一个 Item 不能出现在两个 Denomination 里。它的理由是“物品栏扫描时无法确定面额”——这在固定面额模型下成立，但和“彩虹币是一个物品、靠 NBT 携带不同面值”直接冲突。现在的做法是加一个 nbtDenominationKey 开关：非空即 NBT 面额模式，允许同一 Item 出现多次，面额从物品栈 NBT 读。
2. **彩虹市要有自己的一套面值 API**，因为它可能单独运行（不带钢云纪元）。规则是：装了 steelcloud-core 就停用彩虹市的 API，面额权威交回 CurrencyService；没装则彩虹市按 NBT 自管。否则同一个 caihongcity:chb 会出现两套面额解释。
3. **面额清单与钱包交互尚未定稿**。当前钢云纪元的阶梯是 100 / 50 / 20 / 10 / 5 / 1（与文档“1/5/20/50/100 可共存、不强制规范”一致），要增删直接改 RainbowCurrency.LADDER。钱包交互目前是“存入 + 潜行取最大面额 + 聊天栏列出内容”，三栏 GUI 还没做。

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

## 6. 待办

- [ ] 钱包三栏 GUI（存入 / 余额 / 按面额取出）
- [ ] 开局发放“1 个钱包 + 50 张 100 面额”（属于 society 模块的首次进入钩子）
- [ ] 面额阶梯若最终只要 100 一种，需要同步改 RainbowCurrency.LADDER 与彩虹市的默认面额
