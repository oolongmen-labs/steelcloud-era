package com.steelcloud.society.impl;

import com.steelcloud.core.api.market.MarketPriceService;
import com.steelcloud.society.SocietyConfig;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtLong;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

/** 市场价：近期非政府成交均价；无成交回退村民基准价。 */
public class MarketPriceServiceImpl implements MarketPriceService {
    @Override
    public int window() {
        return SocietyConfig.get().marketWindow;
    }

    private final Map<Identifier, Long> villagerCache = new HashMap<>();
    private long villagerCacheDay = Long.MIN_VALUE;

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
        OptionalLong market = averagePrice(item);
        if (market.isPresent()) {
            return market;
        }
        long villager = villagerPrice(item);
        return villager > 0 ? OptionalLong.of(villager) : OptionalLong.empty();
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

    private long villagerPrice(Item item) {
        long day = SocietyRuntime.server().getOverworld().getTimeOfDay() / SocietyConfig.get().dayLengthTicks;
        if (day != villagerCacheDay) {
            villagerCacheDay = day;
            villagerCache.clear();
        }
        Long cached = villagerCache.get(Registries.ITEM.getId(item));
        if (cached != null) {
            return cached;
        }
        long best = 0;
        for (VillagerEntity v : nearbyVillagers()) {
            for (var offer : v.getOffers()) {
                ItemStack sell = offer.getSellItem();
                if (!sell.isOf(item)) {
                    continue;
                }
                ItemStack first = offer.getOriginalFirstBuyItem();
                if (!first.isOf(Items.EMERALD)) {
                    continue;
                }
                long price = (long) first.getCount() * SocietyConfig.get().chbPerEmerald;
                if (best == 0 || price < best) {
                    best = price;
                }
            }
        }
        villagerCache.put(Registries.ITEM.getId(item), best);
        return best;
    }

    private List<VillagerEntity> nearbyVillagers() {
        List<VillagerEntity> out = new ArrayList<>();
        for (ServerPlayerEntity p : SocietyRuntime.players()) {
            out.addAll(p.getServerWorld().getEntitiesByClass(VillagerEntity.class,
                    new Box(p.getBlockPos()).expand(SocietyConfig.get().villagerScanRadius), v -> true));
        }
        return out;
    }
}
