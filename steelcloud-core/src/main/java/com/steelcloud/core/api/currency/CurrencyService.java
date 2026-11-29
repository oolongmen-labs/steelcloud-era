package com.steelcloud.core.api.currency;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CurrencyService {
    /** 重复 id 抛 IllegalStateException。 */
    void registerCurrency(CurrencySpec spec);

    Optional<CurrencySpec> getCurrency(Identifier id);
    Collection<CurrencySpec> getAllCurrencies();

    /** 按物品查找其所属货币面额；非货币物品返回 empty。NBT 面额模式下仅对固定面额货币有意义。 */
    Optional<Denomination> getDenomination(Identifier currencyId, Item item);

    /** 读取物品栈的面额（NBT 面额模式的入口）；不属于该货币返回 0。 */
    int getDenominationValue(Identifier currencyId, ItemStack stack);

    /** 该货币的面额阶梯（降序）；未注册返回空列表。 */
    List<Integer> getDenominationValues(Identifier currencyId);

    /** 扫描物品栏求和；只读操作。 */
    long getBalance(PlayerEntity player, Identifier currencyId);
}
