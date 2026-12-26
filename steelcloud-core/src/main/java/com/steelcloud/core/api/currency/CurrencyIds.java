package com.steelcloud.core.api.currency;

import net.minecraft.util.Identifier;

/**
 * 钢云纪元自有货币的 id 常量。
 *
 * <p>其它模块要引用「本模组的钱」时只用这里，不要再自己写 {@code new Identifier(...)} 字面量——
 * 1.1.2 把货币从 {@code caihongcity:chb} 换成 {@code steelcloud:cast_coin} 时，就是因为散落的
 * 字面量（社会模块的 {@code SocietyIds}、初入发币、钱包扫描各一份）导致漏改。
 */
public final class CurrencyIds {
    private CurrencyIds() {}

    /** 货币符号：界面与命令里加在数字后面（"余额 120 SCC"）。 */
    public static final String SYMBOL = "SCC";

    /** 钢云铸币：NBT 面额，阶梯 1 / 5 / 10 / 20 / 50 / 100。 */
    public static final Identifier COIN = new Identifier("steelcloud", "cast_coin");

    /** 钢云钱包（一只装多张铸币的物品，条目按「货币 id + 物品 id + 面额」分组）。 */
    public static final Identifier WALLET = new Identifier("steelcloud", "wallet");
}
