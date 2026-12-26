package com.steelcloud.society.impl;

import com.steelcloud.core.api.market.MarketPriceService;
import com.steelcloud.society.SocietyConfig;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtLong;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.OptionalLong;

/**
 * 市场价：只统计近期**非政府**成交的均价。
 *
 * <p>刻意不再拿村民报价折算钢云铸币：绿宝石、辉夜石、钢云铸币分属三套货币体系，
 * 任何「1 绿宝石 = N SCC」的折算都是一次隐性兑换，所以整段逻辑已删除；
 * 没有成交就没有市场价，政府侧本来就只认物价表。
 */
public class MarketPriceServiceImpl implements MarketPriceService {
    @Override
    public int window() {
        return SocietyConfig.get().marketWindow;
    }

    @Override
    public void recordTrade(Item item, long unitPrice) {
        recordTrade(Registries.ITEM.getId(item), unitPrice);
    }

    @Override
    public void recordTrade(Identifier itemId, long unitPrice) {
        if (unitPrice <= 0) {
            return;
        }
        NbtList list = ledgerList(itemId);
        list.add(NbtLong.of(unitPrice));
        while (list.size() > window()) {
            list.remove(0);
        }
        SocietyRuntime.ledger().trades().put(itemId.toString(), list);
        SocietyRuntime.ledger().marketDirty();
    }

    @Override
    public OptionalLong averagePrice(Item item) {
        NbtList list = ledgerList(Registries.ITEM.getId(item));
        if (list.isEmpty()) {
            return OptionalLong.empty();
        }
        long sum = 0;
        for (int i = 0; i < list.size(); i++) {
            sum += ((NbtLong) list.get(i)).longValue();
        }
        return OptionalLong.of(sum / list.size());
    }

    @Override
    public OptionalLong priceOf(ItemStack stack) {
        return stack.isEmpty() ? OptionalLong.empty() : priceOf(stack.getItem());
    }

    @Override
    public OptionalLong priceOf(Item item) {
        return averagePrice(item);
    }

    @Override
    public int tradeCount(Item item) {
        return ledgerList(Registries.ITEM.getId(item)).size();
    }

    private NbtList ledgerList(Identifier itemId) {
        var trades = SocietyRuntime.ledger().trades();
        String key = itemId.toString();
        if (!trades.contains(key)) {
            trades.put(key, new NbtList());
        }
        NbtList list = trades.getList(key, NbtElement.LONG_TYPE);
        return list == null ? new NbtList() : list;
    }

}
