package com.steelcloud.core.api.market;

import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.function.Predicate;

/** 禁售策略：高优先级先判，veto 命中即禁售、allow 命中即放行。 */
public interface SalePolicyService {
    void registerRule(Identifier key, int priority, boolean veto, Predicate<ItemStack> rule);

    boolean unregisterRule(Identifier key);

    Verdict verdict(ItemStack stack);

    enum Verdict {
        VETO,
        ALLOW,
        PASS
    }
}
