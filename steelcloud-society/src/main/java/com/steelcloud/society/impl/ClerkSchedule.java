package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.core.api.market.ItemKnowledgeService;
import com.steelcloud.core.api.market.MarketPriceService;
import com.steelcloud.core.api.market.SalePolicyService;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.entity.SalespersonEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 补货调度：清晨走向工作方块 → 结算营业额、补现金与商品 → 几秒后走向柜台 → 营业。 */
public final class ClerkSchedule {
    private static long lastTimeOfDay = Long.MIN_VALUE;

    private ClerkSchedule() {}

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(ClerkSchedule::onWorldTick);
    }

    private static void onWorldTick(ServerWorld world) {
        long now = world.getTimeOfDay();
        if (lastTimeOfDay != Long.MIN_VALUE && lastTimeOfDay >= SocietyConfig.get().clerkDawnTick
                && now < SocietyConfig.get().clerkDawnTick) {
            for (Entity e : world.iterateEntities()) {
                if (e instanceof SalespersonEntity s) {
                    s.beginPhase(SalespersonEntity.Phase.TO_WORKSTATION, world.getTime());
                    s.startMovingTo(s.workstation(), 0.5);
                }
            }
        }
        lastTimeOfDay = now;
    }

    public static void tickEntity(SalespersonEntity e) {
        long now = e.getWorld().getTime();
        switch (e.phase()) {
            case TO_WORKSTATION -> {
                if (e.isNear(e.workstation())) {
                    restock(e);
                    e.beginRestocking(now + SocietyConfig.get().restockTicks);
                } else if (now - e.phaseStartTick() > SocietyConfig.get().clerkMoveTimeoutTicks) {
                    e.teleportNear(e.workstation());
                }
            }
            case RESTOCKING -> {
                if (now >= e.restockEndTick()) {
                    e.beginPhase(SalespersonEntity.Phase.TO_COUNTER, now);
                    e.startMovingTo(e.counter(), 0.5);
                }
            }
            case TO_COUNTER -> {
                if (e.isNear(e.counter())) {
                    e.beginPhase(SalespersonEntity.Phase.AT_COUNTER, now);
                } else if (now - e.phaseStartTick() > SocietyConfig.get().clerkMoveTimeoutTicks) {
                    e.teleportNear(e.counter());
                }
            }
            default -> { }
        }
    }

    public static void restock(SalespersonEntity e) {
        SocietyConfig cfg = SocietyConfig.get();
        long leftover = e.cashValue();
        long created = fillCash(e, cfg);
        long revenue = Math.max(0L, created - leftover);

        if (SocietyIds.DEPT_TREASURY.equals(e.department())) {
            if (revenue > 0) {
                SteelCloudServices.get(EconomyService.class)
                        .deposit(SocietyIds.GOVERNMENT, revenue, "clerk-revenue");
            }
        } else if (e.companyId().isPresent()) {
            if (revenue > 0) {
                SteelCloudServices.get(CompanyService.class).depositAssets(e.companyId().get(), revenue);
            }
        }

        e.setLastRestockDay(e.getWorld().getTimeOfDay() / SocietyConfig.get().dayLengthTicks);
        restockStock(e, cfg);
    }

    private static long fillCash(SalespersonEntity e, SocietyConfig cfg) {
        CurrencyService currencies = SteelCloudServices.get(CurrencyService.class);
        CurrencySpec spec = currencies.getCurrency(SocietyIds.CURRENCY).orElse(null);
        if (spec == null) {
            return 0L;
        }
        var cash = e.cashInventory();
        for (int i = 0; i < cash.size(); i++) {
            cash.setStack(i, ItemStack.EMPTY);
        }

        long total = 0L;
        List<Integer> ladder = spec.denominationValues();
        for (int i = 0; i < ladder.size() && i < cash.size(); i++) {
            int denom = ladder.get(i);
            int count = cfg.clerkCashPerDenom;
            if (count <= 0) {
                continue;
            }
            cash.setStack(i, spec.createStack(denom, count));
            total += (long) denom * count;
        }
        return total;
    }

    private static void restockStock(SalespersonEntity e, SocietyConfig cfg) {
        MarketPriceService prices = SteelCloudServices.get(MarketPriceService.class);
        SalePolicyService policy = SteelCloudServices.get(SalePolicyService.class);
        ItemKnowledgeService knowledge = SteelCloudServices.get(ItemKnowledgeService.class);

        List<Item> candidates = new ArrayList<>();
        for (Item item : Registries.ITEM) {
            if (item == net.minecraft.item.Items.AIR) {
                continue;
            }
            if (!policy.isSellable(new ItemStack(item))) {
                continue;
            }
            if (!knowledge.isKnown(item)) {
                continue;
            }
            if (prices.priceOf(item).isEmpty()) {
                continue;
            }
            candidates.add(item);
        }
        if (candidates.isEmpty()) {
            return;
        }
        long seed = e.getUuid().getMostSignificantBits() ^ e.getUuid().getLeastSignificantBits()
                ^ e.getWorld().getTimeOfDay() / SocietyConfig.get().dayLengthTicks;
        Random random = new Random(seed);
        for (Item item : e.stock().keySet()) {
            e.setStock(item, 0);
        }
        int kinds = Math.min(cfg.clerkItemKinds, candidates.size());
        for (int i = 0; i < kinds; i++) {
            int index = random.nextInt(candidates.size());
            Item item = candidates.remove(index);
            e.setStock(item, cfg.clerkStockPerItem);
        }
    }
}
