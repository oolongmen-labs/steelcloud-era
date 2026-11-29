package com.steelcloud.core.impl.currency;

import com.steelcloud.core.api.currency.CurrencySpec;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import java.util.List;

/** 从 Inventory 扫描出的“面额 → 可用张数”。面额取物品栈实际 NBT 面额，因此支持一物品多面额。 */
public final class Wallet {
    private final CurrencySpec spec;
    private final int[] values;
    private final int[] stocks;

    private Wallet(CurrencySpec spec, int[] values, int[] stocks) {
        this.spec = spec;
        this.values = values;
        this.stocks = stocks;
    }

    public static Wallet scan(Inventory inv, CurrencySpec spec) {
        List<Integer> ladder = spec.denominationValues();
        int[] values = new int[ladder.size()];
        for (int i = 0; i < ladder.size(); i++) {
            values[i] = ladder.get(i);
        }
        int[] stocks = new int[values.length];
        for (int slot = 0; slot < inv.size(); slot++) {
            ItemStack stack = inv.getStack(slot);
            if (stack.isEmpty()) continue;
            int value = spec.denominationValueOf(stack);
            if (value <= 0) continue;
            for (int i = 0; i < values.length; i++) {
                if (values[i] == value) {
                    stocks[i] += stack.getCount();
                    break;
                }
            }
        }
        return new Wallet(spec, values, stocks);
    }

    public CurrencySpec spec() { return spec; }

    /** 面额阶梯（降序），与 {@link #stocks()} 同序。 */
    public int[] denomValues() { return values.clone(); }

    public int[] stocks() { return stocks.clone(); }

    public int stockOf(int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) return stocks[i];
        }
        return 0;
    }

    public long totalValue() {
        long sum = 0;
        for (int i = 0; i < values.length; i++) {
            sum += (long) values[i] * stocks[i];
        }
        return sum;
    }
}
