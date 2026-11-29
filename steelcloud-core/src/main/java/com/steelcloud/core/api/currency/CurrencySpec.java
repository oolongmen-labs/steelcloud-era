package com.steelcloud.core.api.currency;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 一种货币的完整定义。
 *
 * <p><b>两种面额模式</b>：
 * <ul>
 *   <li><b>固定面额</b>（nbtDenominationKey == null）：一个物品 = 一个面额，与旧行为一致，同一 Item 不允许对应多个面额。</li>
 *   <li><b>NBT 面额</b>（nbtDenominationKey != null）：同一种物品可以有多种面值，实际面额读物品栈 NBT 上的该键（int）；denominations 里的 value 变成“允许的面额阶梯”，item 字段用于标记该货币使用的物品。</li>
 * </ul>
 *
 * <p>NBT 模式下堆叠天然按面额隔离：Minecraft 的 ItemStack.canCombine 用 Objects.equals 比较 NBT，只有面额相同的纸币才会合并。
 */
public record CurrencySpec(
        Identifier id,
        Text displayName,
        String symbol,
        List<Denomination> denominations,
        /* nullable */ String nbtDenominationKey) {

    /** 物品栈上用于选择模型的 NBT 键（原版约定的键名，别改）。 */
    public static final String CUSTOM_MODEL_DATA_KEY = "CustomModelData";

    public CurrencySpec {
        if (id == null) throw new IllegalArgumentException("id must not be null");
        if (displayName == null) throw new IllegalArgumentException("displayName must not be null");
        if (denominations == null || denominations.isEmpty()) {
            throw new IllegalArgumentException("denominations must not be empty");
        }
        if (nbtDenominationKey != null && nbtDenominationKey.isBlank()) {
            throw new IllegalArgumentException("nbtDenominationKey must not be blank");
        }
        // 降序排序
        List<Denomination> sorted = denominations.stream()
                .sorted(Comparator.comparingInt(Denomination::value).reversed())
                .toList();
        // 校验面额值唯一
        Set<Integer> seen = new HashSet<>();
        // 固定面额模式：同一 Item 只能对应一个面额；NBT 面额模式：允许同一 Item 对应多个面额。
        Set<Item> seenItems = new HashSet<>();
        for (Denomination d : sorted) {
            if (!seen.add(d.value())) {
                throw new IllegalArgumentException("Duplicate denomination value: " + d.value());
            }
            if (nbtDenominationKey == null && !seenItems.add(d.item())) {
                throw new IllegalArgumentException(
                        "Item used by more than one denomination: " + d.item());
            }
        }
        denominations = sorted;
    }

    /** 固定面额模式的兼容构造器。 */
    public CurrencySpec(Identifier id, Text displayName, String symbol, List<Denomination> denominations) {
        this(id, displayName, symbol, denominations, null);
    }

    public boolean isNbtBased() {
        return nbtDenominationKey != null;
    }

    /** 面额阶梯（降序），NBT 模式下即“允许的面额集合”。 */
    public List<Integer> denominationValues() {
        return denominations.stream().map(Denomination::value).toList();
    }

    public boolean matchesItem(Item item) {
        for (Denomination d : denominations) {
            if (d.item() == item) return true;
        }
        return false;
    }

    /** 面额值对应的物品；找不到返回 null。 */
    public Item itemOf(int value) {
        for (Denomination d : denominations) {
            if (d.value() == value) return d.item();
        }
        return null;
    }

    /**
     * 读取物品栈的面额：不属于本货币返回 0。
     * NBT 模式下优先读 NBT；缺键视为未知面额（返回 0），不猜默认值。
     */
    public int denominationValueOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !matchesItem(stack.getItem())) {
            return 0;
        }
        if (!isNbtBased()) {
            for (Denomination d : denominations) {
                if (d.item() == stack.getItem()) return d.value();
            }
            return 0;
        }
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(nbtDenominationKey)) {
            return 0;
        }
        int value = nbt.getInt(nbtDenominationKey);
        return itemOf(value) != null ? value : 0;
    }

    /** 按面额造一张货币物品栈；NBT 模式下自动写入面额键。 */
    public ItemStack createStack(int value, int count) {
        Item item = itemOf(value);
        if (item == null) {
            throw new IllegalArgumentException("Unknown denomination " + value + " for currency " + id);
        }
        ItemStack stack = new ItemStack(item, count);
        if (isNbtBased()) {
            NbtCompound nbt = new NbtCompound();
            nbt.putInt(nbtDenominationKey, value);
            // 同一种物品要按面额换贴图，只能靠 CustomModelData 选模型：
            // assets/<namespace>/models/item/<path>.json 里按 custom_model_data 写 overrides。
            // 面额越高纹理越深，映射写在模型文件里，这里只负责把面额标上去。
            nbt.putInt(CUSTOM_MODEL_DATA_KEY, value);
            stack.setNbt(nbt);
        }
        return stack;
    }
}
