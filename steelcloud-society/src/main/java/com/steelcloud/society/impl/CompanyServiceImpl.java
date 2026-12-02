package com.steelcloud.society.impl;

import com.steelcloud.core.api.society.CompanyRecord;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.core.api.society.CompanyWallet;
import com.steelcloud.society.SocietyConfig;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/** 公司档案实现：数据落在 SocietyLedger 的 Companies 下。 */
public class CompanyServiceImpl implements CompanyService {
    private ServerWorld world;

    public void attach(ServerWorld overworld) {
        this.world = overworld;
    }

    private SocietyLedger ledger() {
        return SocietyLedger.get(world);
    }

    @Override
    public UUID create(UUID owner, String name, String description, long initialAssets) {
        int minLen = SocietyConfig.get().companyNameMinLength;
        int maxLen = SocietyConfig.get().companyNameMaxLength;
        if (name == null || name.trim().length() < minLen || name.trim().length() > maxLen) {
            throw new IllegalArgumentException("公司名称需 " + minLen + "-" + maxLen + " 个字符");
        }
        if (initialAssets < 0) {
            throw new IllegalArgumentException("起始资金不能为负");
        }
        if (nameTaken(name)) {
            throw new IllegalArgumentException("公司名称已被占用");
        }
        UUID id = UUID.randomUUID();
        NbtCompound c = ledger().company(id.toString());
        c.putString("Name", name.trim());
        c.putString("Desc", description == null ? "" : description.trim());
        c.putUuid("Owner", owner);
        c.putLong("CreatedAt", System.currentTimeMillis());
        c.putLong("Assets", initialAssets);
        ledger().companiesDirty();
        return id;
    }

    /**
     * 内部用：按固定 UUID 建档（给“新存档自动建 TEST 企业”这类引导流程用）。
     *
     * <p>与 {@link #create} 的区别：UUID 由调用方给、不做起始资金下限校验、名称重名时自动加
     * {@code -2/-3} 后缀而不是抛异常——引导流程绝不能因为玩家恰好占用了同名企业就开不了服。
     *
     * @return 是否真的新建了（已存在返回 false，不覆盖）
     */
    public boolean ensureCompany(UUID id, UUID owner, String name, String description, long assets) {
        NbtCompound all = ledger().companies();
        if (all.contains(id.toString())) {
            return false;
        }
        String base = name == null || name.trim().isEmpty() ? "COMPANY" : name.trim();
        String finalName = base;
        int suffix = 2;
        while (nameTaken(finalName)) {
            finalName = base + "-" + suffix++;
        }
        NbtCompound c = ledger().company(id.toString());
        c.putString("Name", finalName);
        c.putString("Desc", description == null ? "" : description.trim());
        c.putUuid("Owner", owner);
        c.putLong("CreatedAt", System.currentTimeMillis());
        c.putLong("Assets", Math.max(0L, assets));
        ledger().companiesDirty();
        return true;
    }

    @Override
    public Optional<CompanyRecord> get(UUID companyId) {
        NbtCompound all = ledger().companies();
        if (!all.contains(companyId.toString())) {
            return Optional.empty();
        }
        NbtCompound c = all.getCompound(companyId.toString());
        return Optional.of(new CompanyRecord(companyId, c.getString("Name"), c.getString("Desc"),
                c.getUuid("Owner"), c.getLong("CreatedAt"), c.getLong("Assets")));
    }

    /**
     * 按 UUID 或企业名解析（名称忽略大小写，全局唯一）。
     * 命令里都走这个方法，玩家不必手抄 UUID。
     */
    public Optional<CompanyRecord> resolve(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Optional.empty();
        }
        String s = raw.trim();
        try {
            return get(UUID.fromString(s));
        } catch (IllegalArgumentException ignored) {
            // 不是 UUID，按名称找
        }
        for (CompanyRecord r : getAll()) {
            if (r.name().equalsIgnoreCase(s)) {
                return Optional.of(r);
            }
        }
        return Optional.empty();
    }

    @Override
    public Collection<CompanyRecord> getAll() {
        List<CompanyRecord> out = new ArrayList<>();
        for (String key : ledger().companies().getKeys()) {
            try {
                get(UUID.fromString(key)).ifPresent(out::add);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return out;
    }

    @Override
    public List<CompanyRecord> getByOwner(UUID owner) {
        List<CompanyRecord> out = new ArrayList<>();
        for (CompanyRecord r : getAll()) {
            if (r.owner().equals(owner)) {
                out.add(r);
            }
        }
        return out;
    }

    @Override
    public boolean isOwner(UUID companyId, UUID player) {
        return get(companyId).map(r -> r.owner().equals(player)).orElse(false);
    }

    @Override
    public boolean nameTaken(String name) {
        String needle = name == null ? "" : name.trim();
        for (CompanyRecord r : getAll()) {
            if (r.name().equalsIgnoreCase(needle)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public long assets(UUID companyId) {
        return get(companyId).map(CompanyRecord::assets).orElse(0L);
    }

    @Override
    public boolean depositAssets(UUID companyId, long amount) {
        if (amount <= 0) {
            return false;
        }
        NbtCompound all = ledger().companies();
        if (!all.contains(companyId.toString())) {
            return false;
        }
        NbtCompound c = all.getCompound(companyId.toString());
        c.putLong("Assets", c.getLong("Assets") + amount);
        ledger().companiesDirty();
        return true;
    }

    @Override
    public boolean withdrawAssets(UUID companyId, long amount) {
        if (amount <= 0) {
            return false;
        }
        NbtCompound all = ledger().companies();
        if (!all.contains(companyId.toString())) {
            return false;
        }
        NbtCompound c = all.getCompound(companyId.toString());
        long now = c.getLong("Assets");
        if (now < amount) {
            return false;
        }
        c.putLong("Assets", now - amount);
        ledger().companiesDirty();
        return true;
    }

    @Override
    public int stockOf(UUID companyId, Item item) {
        NbtCompound c = companyNbt(companyId);
        return c == null ? 0 : c.getCompound("Warehouse").getInt(Registries.ITEM.getId(item).toString());
    }

    @Override
    public boolean addStock(UUID companyId, Item item, int count) {
        if (count <= 0) {
            return false;
        }
        NbtCompound c = companyNbt(companyId);
        if (c == null) {
            return false;
        }
        NbtCompound wh = warehouse(c);
        String key = Registries.ITEM.getId(item).toString();
        wh.putInt(key, wh.getInt(key) + count);
        ledger().companiesDirty();
        return true;
    }

    @Override
    public boolean removeStock(UUID companyId, Item item, int count) {
        if (count <= 0) {
            return false;
        }
        NbtCompound c = companyNbt(companyId);
        if (c == null) {
            return false;
        }
        NbtCompound wh = warehouse(c);
        String key = Registries.ITEM.getId(item).toString();
        int have = wh.getInt(key);
        if (have < count) {
            return false;
        }
        if (have == count) {
            wh.remove(key);
        } else {
            wh.putInt(key, have - count);
        }
        ledger().companiesDirty();
        return true;
    }

    @Override
    public OptionalLong priceOf(UUID companyId, Item item) {
        NbtCompound c = companyNbt(companyId);
        if (c == null) {
            return OptionalLong.empty();
        }
        NbtCompound prices = c.getCompound("Prices");
        String key = Registries.ITEM.getId(item).toString();
        return prices.contains(key) ? OptionalLong.of(prices.getLong(key)) : OptionalLong.empty();
    }

    @Override
    public void setPrice(UUID companyId, Item item, long price) {
        NbtCompound c = companyNbt(companyId);
        if (c == null) {
            return;
        }
        NbtCompound prices = c.getCompound("Prices");
        prices.putLong(Registries.ITEM.getId(item).toString(), Math.max(0, price));
        ledger().companiesDirty();
    }

    @Override
    public CompanyWallet walletOf(UUID companyId) {
        return new CompanyWalletImpl(ledger(), companyId);
    }

    private NbtCompound companyNbt(UUID companyId) {
        NbtCompound all = ledger().companies();
        return all.contains(companyId.toString()) ? all.getCompound(companyId.toString()) : null;
    }

    private static NbtCompound warehouse(NbtCompound company) {
        if (!company.contains("Warehouse")) {
            company.put("Warehouse", new NbtCompound());
        }
        return company.getCompound("Warehouse");
    }

    /** 公司现钞箱：读写都落 SocietyLedger，6 格对应 6 种面额。 */
    public static final class CompanyWalletImpl implements CompanyWallet {
        private final SocietyLedger ledger;
        private final UUID companyId;
        private final net.minecraft.inventory.SimpleInventory inv = new net.minecraft.inventory.SimpleInventory(6);

        CompanyWalletImpl(SocietyLedger ledger, UUID companyId) {
            this.ledger = ledger;
            this.companyId = companyId;
            load();
        }

        private void load() {
            NbtCompound all = ledger.companies();
            if (!all.contains(companyId.toString())) {
                return;
            }
            NbtList list = all.getCompound(companyId.toString()).getList("Cash", NbtList.COMPOUND_TYPE);
            for (int i = 0; i < list.size() && i < inv.size(); i++) {
                NbtCompound e = list.getCompound(i);
                Identifier id = Identifier.tryParse(e.getString("Item"));
                if (id == null) {
                    continue;
                }
                net.minecraft.item.ItemStack stack =
                        new net.minecraft.item.ItemStack(Registries.ITEM.get(id), e.getInt("Count"));
                stack.getOrCreateNbt().putInt(com.steelcloud.core.api.NbtKeys.DENOMINATION, e.getInt("Denom"));
                inv.setStack(i, stack);
            }
        }

        public void flush() {
            NbtCompound all = ledger.companies();
            if (!all.contains(companyId.toString())) {
                return;
            }
            NbtCompound c = all.getCompound(companyId.toString());
            NbtList list = new NbtList();
            for (int i = 0; i < inv.size(); i++) {
                net.minecraft.item.ItemStack stack = inv.getStack(i);
                if (stack.isEmpty()) {
                    continue;
                }
                NbtCompound e = new NbtCompound();
                e.putString("Item", Registries.ITEM.getId(stack.getItem()).toString());
                e.putInt("Count", stack.getCount());
                e.putInt("Denom", stack.getOrCreateNbt().getInt(com.steelcloud.core.api.NbtKeys.DENOMINATION));
                list.add(e);
            }
            c.put("Cash", list);
            ledger.companiesDirty();
        }

        @Override
        public net.minecraft.inventory.Inventory inventory() {
            return inv;
        }

        @Override
        public long totalValue() {
            var spec = com.steelcloud.core.api.SteelCloudServices
                    .get(com.steelcloud.core.api.currency.CurrencyService.class)
                    .getCurrency(com.steelcloud.society.SocietyIds.CURRENCY).orElse(null);
            if (spec == null) {
                return 0L;
            }
            long sum = 0;
            for (int i = 0; i < inv.size(); i++) {
                net.minecraft.item.ItemStack stack = inv.getStack(i);
                if (!stack.isEmpty()) {
                    sum += (long) spec.denominationValueOf(stack) * stack.getCount();
                }
            }
            return sum;
        }

        @Override
        public void clear() {
            for (int i = 0; i < inv.size(); i++) {
                inv.setStack(i, net.minecraft.item.ItemStack.EMPTY);
            }
            flush();
        }
    }
}
