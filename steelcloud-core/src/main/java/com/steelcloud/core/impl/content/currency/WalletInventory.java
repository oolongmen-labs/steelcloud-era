package com.steelcloud.core.impl.content.currency;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 钱包的“箱格视图”：把 {@code Contents} 里的 {@code {currency,id,denom,count}}
 * 摊成若干个最多 64 张的物品栈，让原版 9×3 箱子界面直接读写。
 *
 * <p>设计要点：
 * <ul>
 *   <li>每次 {@link #setStack} 立刻写回钱包 NBT，玩家中途下线/切维度不会丢东西；</li>
 *   <li>同一面额超过 64 张会摊到多格；一页 27 格放不下的部分留在缓冲里，
 *       仍然参与写回，不会被截断（只是暂时看不到）；</li>
 *   <li>看不懂的货币条目（别的模组塞进来的别的 currency）原样保留，不做转换。</li>
 * </ul>
 */
public final class WalletInventory implements Inventory {
    /** 9×3 箱子界面能显示的格数。 */
    public static final int VISIBLE_SLOTS = 27;
    /** 单格最多多少张（和物品自身的最大堆叠保持一致）。 */
    public static final int SLOT_CAPACITY = 64;

    private final ItemStack wallet;
    private final List<ItemStack> buffer = new ArrayList<>();
    private final List<NbtCompound> foreignEntries = new ArrayList<>();

    public WalletInventory(ItemStack wallet) {
        this.wallet = wallet;
        load();
    }

    private CurrencySpec spec() {
        CurrencyService service = SteelCloudServices.get(CurrencyService.class);
        return service.getCurrency(RainbowCurrency.CHB_ID).orElse(null);
    }

    /** 从 NBT 摊平；无法识别的条目先收起来，写回时原样放回。 */
    private void load() {
        buffer.clear();
        foreignEntries.clear();
        for (NbtCompound entry : WalletInventory.entriesOf(wallet)) {
            Identifier currencyId = Identifier.tryParse(entry.getString(SteelWalletItem.CURRENCY));
            Identifier itemId = Identifier.tryParse(entry.getString(SteelWalletItem.ID));
            int denom = entry.getInt(SteelWalletItem.DENOMINATION);
            int count = entry.getInt(SteelWalletItem.COUNT);
            CurrencySpec spec = spec();
            if (spec == null || currencyId == null || itemId == null || denom <= 0 || count <= 0
                    || !spec.id().equals(currencyId) || spec.itemOf(denom) == null
                    || !itemId.equals(net.minecraft.registry.Registries.ITEM.getId(spec.itemOf(denom)))) {
                foreignEntries.add(entry.copy());
                continue;
            }
            int remaining = count;
            while (remaining > 0) {
                int chunk = Math.min(remaining, SLOT_CAPACITY);
                buffer.add(spec.createStack(denom, chunk));
                remaining -= chunk;
            }
        }
    }

    private static List<NbtCompound> entriesOf(ItemStack wallet) {
        List<NbtCompound> result = new ArrayList<>();
        NbtCompound nbt = wallet == null ? null : wallet.getNbt();
        if (nbt == null || !nbt.contains(SteelWalletItem.CONTENTS)) {
            return result;
        }
        NbtList list = nbt.getList(SteelWalletItem.CONTENTS, NbtList.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            result.add(list.getCompound(i));
        }
        return result;
    }

    /** 把缓冲里所有物品栈按 (货币, 物品, 面额) 合并回 NBT。 */
    private void save() {
        CurrencySpec spec = spec();
        NbtCompound nbt = wallet.getOrCreateNbt();
        NbtList list = new NbtList();

        // 用 LinkedHashMap 保持“面额降序”的稳定顺序，界面每次打开顺序都一样
        Map<String, NbtCompound> merged = new java.util.LinkedHashMap<>();
        for (ItemStack stack : buffer) {
            if (stack == null || stack.isEmpty() || spec == null) {
                continue;
            }
            int denom = spec.denominationValueOf(stack);
            if (denom <= 0) {
                continue;
            }
            String itemId = net.minecraft.registry.Registries.ITEM.getId(stack.getItem()).toString();
            String key = spec.id() + "|" + itemId + "|" + denom;
            NbtCompound entry = merged.get(key);
            if (entry == null) {
                entry = new NbtCompound();
                entry.putString(SteelWalletItem.CURRENCY, spec.id().toString());
                entry.putString(SteelWalletItem.ID, itemId);
                entry.putInt(SteelWalletItem.DENOMINATION, denom);
                entry.putInt(SteelWalletItem.COUNT, 0);
                merged.put(key, entry);
            }
            entry.putInt(SteelWalletItem.COUNT,
                    entry.getInt(SteelWalletItem.COUNT) + stack.getCount());
        }
        // 按面额降序输出，读起来符合“大票在前”
        List<NbtCompound> ordered = new ArrayList<>(merged.values());
        ordered.sort((a, b) -> Integer.compare(
                b.getInt(SteelWalletItem.DENOMINATION), a.getInt(SteelWalletItem.DENOMINATION)));
        for (NbtCompound entry : ordered) {
            list.add(entry);
        }
        for (NbtCompound entry : foreignEntries) {
            list.add(entry);
        }
        if (list.isEmpty()) {
            nbt.remove(SteelWalletItem.CONTENTS);
        } else {
            nbt.put(SteelWalletItem.CONTENTS, list);
        }
    }

    @Override
    public int size() {
        return VISIBLE_SLOTS;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : buffer) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return foreignEntries.isEmpty();
    }

    @Override
    public ItemStack getStack(int slot) {
        return slot >= 0 && slot < buffer.size() ? buffer.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeStack(int slot, int amount) {
        if (slot < 0 || slot >= buffer.size()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = buffer.get(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = amount >= stack.getCount() ? stack.copy() : stack.split(amount);
        if (amount >= stack.getCount()) {
            buffer.set(slot, ItemStack.EMPTY);
        }
        compact();
        save();
        return taken;
    }

    @Override
    public ItemStack removeStack(int slot) {
        return removeStack(slot, Integer.MAX_VALUE);
    }

    @Override
    public void setStack(int slot, ItemStack stack) {
        if (slot < 0 || slot >= VISIBLE_SLOTS) {
            // 多于 27 格的部分不接受直接写入，只能通过 save() 的合并逻辑回落
            if (!stack.isEmpty()) {
                return;
            }
        }
        while (buffer.size() <= slot) {
            buffer.add(ItemStack.EMPTY);
        }
        buffer.set(slot, stack);
        compact();
        save();
    }

    /** 清掉空栈并保持面额降序，避免界面留一堆空洞。 */
    private void compact() {
        List<ItemStack> nonEmpty = new ArrayList<>();
        for (ItemStack stack : buffer) {
            if (!stack.isEmpty()) {
                nonEmpty.add(stack);
            }
        }
        CurrencySpec spec = spec();
        if (spec != null) {
            Map<Integer, Integer> order = new HashMap<>();
            List<Integer> ladder = spec.denominationValues();
            for (int i = 0; i < ladder.size(); i++) {
                order.put(ladder.get(i), i);
            }
            nonEmpty.sort((a, b) -> Integer.compare(
                    order.getOrDefault(spec.denominationValueOf(a), Integer.MAX_VALUE),
                    order.getOrDefault(spec.denominationValueOf(b), Integer.MAX_VALUE)));
        }
        buffer.clear();
        buffer.addAll(nonEmpty);
    }

    @Override
    public void markDirty() {
        save();
    }

    @Override
    public boolean canPlayerUse(PlayerEntity player) {
        return true;
    }

    @Override
    public void clear() {
        buffer.clear();
        foreignEntries.clear();
        save();
    }

    /** 只接受本钱包货币的纸币；别的东西（包括钱包自己）一律进不来。 */
    @Override
    public boolean isValid(int slot, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return true;
        }
        CurrencySpec spec = spec();
        return spec != null && spec.denominationValueOf(stack) > 0;
    }

    @Override
    public int getMaxCountPerStack() {
        return SLOT_CAPACITY;
    }

    @Override
    public void onClose(PlayerEntity player) {
        save();
    }

    /** 供提示框用：当前摊平后的所有物品栈（含超出一页的部分）。 */
    public List<ItemStack> allStacks() {
        return new ArrayList<>(buffer);
    }

    /** 提示框文案：按面额汇总，例 “100 × 50 → 5000 CHB”。 */
    public static List<Text> describe(ItemStack wallet) {
        List<Text> lines = new ArrayList<>();
        if (wallet == null || wallet.isEmpty()) {
            return lines;
        }
        Map<Integer, Integer> byDenom = new java.util.TreeMap<>(java.util.Collections.reverseOrder());
        long total = 0L;
        for (NbtCompound entry : entriesOf(wallet)) {
            int denom = entry.getInt(SteelWalletItem.DENOMINATION);
            int count = entry.getInt(SteelWalletItem.COUNT);
            if (denom <= 0 || count <= 0) {
                continue;
            }
            byDenom.merge(denom, count, Integer::sum);
            total += (long) denom * count;
        }
        if (byDenom.isEmpty()) {
            return lines;
        }
        for (Map.Entry<Integer, Integer> e : byDenom.entrySet()) {
            lines.add(Text.translatable("item.steelcloud.wallet.tooltip.entry",
                    e.getKey(), e.getValue(), (long) e.getKey() * e.getValue()));
        }
        lines.add(Text.translatable("item.steelcloud.wallet.tooltip.total", total));
        return lines;
    }
}
