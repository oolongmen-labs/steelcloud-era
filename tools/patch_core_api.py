import re
import sys

p = 'docs/CORE_API.md'
s = open(p, encoding='utf-8').read()
if '2.27.1 NBT' in s:
    print('already patched, nothing to do')
    sys.exit(0)

SEC = '''2.27.1 NBT 面额模式（v3.39 追加）

定位：让“同一种物品承载多种面额”，面额由物品栈 NBT 决定，而不是“一物品一面额”。

规则：
• nbtDenominationKey == null：固定面额模式，行为与旧版完全一致；同一 Item 不得对应多个面额（构造器校验）。
• nbtDenominationKey != null：NBT 面额模式，denominations 里的 value 变成“允许的面额阶梯”（仍要求 value 唯一），item 字段只用来标记该货币使用的物品，同一 Item 可以出现多次。
• 读数统一走 CurrencySpec#denominationValueOf(ItemStack)：不属于该货币返回 0；NBT 模式下缺键视为未知面额（返回 0），不猜默认值。
• 造栈统一走 CurrencySpec#createStack(int value, int count)：NBT 模式自动写入面额键。
• 堆叠：Minecraft 的 ItemStack.canCombine 用 Objects.equals 比较 NBT，不同面额的纸币天然不会合并，无需 mixin。
• 与彩虹市对齐：caihongcity:chb 使用键 "Denomination"（NbtKeys.DENOMINATION），两个模组能互相读懂对方造出来的纸币。
'''

ADD = '''

    // 读取物品栈的面额（NBT 面额模式的入口）；不属于该货币返回 0
    int getDenominationValue(Identifier currencyId, ItemStack stack);

    // 该货币的面额阶梯（降序）；未注册返回空列表
    List<Integer> getDenominationValues(Identifier currencyId);'''

s, n1 = re.subn(r'(List<Denomination> denominations)\) \{',
                lambda m: m.group(1) + ',\n        /* nullable */ String nbtDenominationKey) {', s, count=1)
s, n2 = re.subn(r'(\n2\.28 CurrencyService)',
                lambda m: '\n' + SEC + m.group(1), s, count=1)
s, n3 = re.subn(r'(\n    Optional<Denomination> getDenomination\(Identifier currencyId, Item item\);)',
                lambda m: m.group(1) + ADD, s, count=1)
s, n4 = re.subn(r'(\n    public static final String SLOTS[^\n]*)',
                lambda m: m.group(1) + '\n    public static final String DENOMINATION = "Denomination";   // 货币面额（int），与彩虹市共用', s, count=1)

print('replacements:', n1, n2, n3, n4)
if min(n1, n2, n3, n4) == 0:
    print('anchor not found, abort')
    sys.exit(1)

open(p, 'w', encoding='utf-8').write(s)
print('CORE_API.md patched')
