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
import com.steelcloud.society.entity.SalespersonRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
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
        // 注意：1.20.1 的 World#getTimeOfDay() 不做 0..23999 归一化，会一直累加，
        // 所以不能用「上一次 >= dawn 且这一次 < dawn」来判跨日（那样永远不成立）。
        // 正确做法是在时间轴上按 mod 游戏日取当天时刻，检测「本次跨过 dawn 时刻」。
        long dayLength = Math.max(1L, SocietyConfig.get().dayLengthTicks);
        long dawn = SocietyConfig.get().clerkDawnTick % dayLength;
        long tod = Math.floorMod(now, dayLength);
        boolean dawnNow = tod >= dawn;
        if (lastTimeOfDay != Long.MIN_VALUE) {
            long prevTod = Math.floorMod(lastTimeOfDay, dayLength);
            boolean dawnBefore = prevTod >= dawn;
            if (!dawnBefore && dawnNow) {
                for (Entity e : world.iterateEntities()) {
                    if (e instanceof SalespersonEntity s) {
                        s.beginPhase(SalespersonEntity.Phase.TO_WORKSTATION, world.getTime());
                        s.startMovingTo(s.workstation(), 0.5);
                    }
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
                    if (SocietyConfig.get().clerkRotateAfterRestock) {
                        rotate(e);
                    } else {
                        e.beginPhase(SalespersonEntity.Phase.TO_COUNTER, now);
                        e.startMovingTo(e.counter(), 0.5);
                    }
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

    /**
     * 换班：旧的售货员在工作方块旁结算完、消失，当场换成“新一天”的实体。
     *
     * <p>做法是把旧实体整份 NBT（库存、现金、工位/柜台绑定、部门、公司）当模板，
     * 去掉 UUID 与坐标后创建新实体——这样库存与现金不会丢，Phase 被重置为走向柜台。
     * 新实体就是玩家看到的那一个，视觉上等于“昨天的人走了，今天的人来接柜”。
     */
    public static void rotate(SalespersonEntity e) {
        if (!(e.getWorld() instanceof net.minecraft.server.world.ServerWorld world)) {
            return;
        }
        NbtCompound template = new NbtCompound();
        e.writeNbt(template);
        // 新实体必须有自己的 UUID，否则会与旧实体冲突
        template.remove("UUID");
        // 坐标由下面统一设置，避免沿用旧实体的落地位置
        template.remove("Pos");
        template.remove("Motion");
        template.remove("Rotation");

        SalespersonEntity fresh = SalespersonRegistry.TYPE.create(world);
        if (fresh == null) {
            // 造不出来就退回原流程，至少别把店门关掉
            e.beginPhase(SalespersonEntity.Phase.TO_COUNTER, world.getTime());
            e.startMovingTo(e.counter(), 0.5);
            return;
        }
        fresh.readNbt(template);
        // readNbt 会照抄模板里的 UUID（已删则拿到全零），所以显式换一个新的
        fresh.setUuid(java.util.UUID.randomUUID());
        var workstation = e.workstation();
        fresh.refreshPositionAndAngles(workstation.getX() + 0.5, workstation.getY() + 1.0,
                workstation.getZ() + 0.5, e.getYaw(), 0f);
        fresh.beginPhase(SalespersonEntity.Phase.TO_COUNTER, world.getTime());
        fresh.startMovingTo(fresh.counter(), 0.5);
        world.spawnEntity(fresh);

        world.spawnParticles(ParticleTypes.POOF, e.getX(), e.getBodyY(0.5), e.getZ(),
                12, 0.3, 0.3, 0.3, 0.01);
        e.discard();
    }

    public static void restock(SalespersonEntity e) {
        SocietyConfig cfg = SocietyConfig.get();
        long leftover = e.cashValue();
        long created = fillCash(e, cfg);
        long revenue = Math.max(0L, created - leftover);

        if (revenue > 0) {
            if (SocietyIds.DEPT_TREASURY.equals(e.department())) {
                // 经济服务未必被安装（可选依赖）：缺失时只记 WARN，绝不让实体 tick 抛异常
                var economy = SteelCloudServices.find(EconomyService.class);
                if (economy.isPresent()) {
                    economy.get().deposit(SocietyIds.GOVERNMENT, revenue, "clerk-revenue");
                } else {
                    com.steelcloud.society.SteelCloudSociety.logWarn(
                            "EconomyService 未注册，政府营业额 " + revenue + " 未入账（售货员补货继续）");
                }
            } else if (e.companyId().isPresent()) {
                SteelCloudServices.find(CompanyService.class)
                        .ifPresent(company -> company.depositAssets(e.companyId().get(), revenue));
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
        int rejectedPolicy = 0;
        int rejectedUnknown = 0;
        int rejectedPrice = 0;
        for (Item item : Registries.ITEM) {
            if (item == net.minecraft.item.Items.AIR) {
                continue;
            }
            if (!policy.isSellable(new ItemStack(item))) {
                rejectedPolicy++;
                continue;
            }
            if (!knowledge.isKnown(item)) {
                rejectedUnknown++;
                continue;
            }
            if (prices.priceOf(item).isEmpty()) {
                rejectedPrice++;
                continue;
            }
            candidates.add(item);
        }
        DebugFlags.logSell("补货候选 {} 项；拒绝：白名单 {} / 未解锁 {} / 无价 {}",
                candidates.size(), rejectedPolicy, rejectedUnknown, rejectedPrice);
        if (candidates.isEmpty()) {
            return;
        }
        long seed = e.getUuid().getMostSignificantBits() ^ e.getUuid().getLeastSignificantBits()
                ^ e.getWorld().getTimeOfDay() / SocietyConfig.get().dayLengthTicks;
        Random random = new Random(seed);
        // 必须遍历副本：setStock(0) 会从 stock 里移除该键，直接遍历 keySet 会抛 ConcurrentModificationException
        for (Item item : new ArrayList<>(e.stock().keySet())) {
            e.setStock(item, 0);
        }
        int kinds = Math.min(cfg.clerkItemKinds, candidates.size());
        for (int i = 0; i < kinds; i++) {
            int index = random.nextInt(candidates.size());
            Item item = candidates.remove(index);
            e.setStock(item, cfg.clerkStockPerItem);
            DebugFlags.logSell("上架 {} ×{}（售货员 {}）",
                    Registries.ITEM.getId(item), cfg.clerkStockPerItem, e.getUuid());
        }
    }
}
