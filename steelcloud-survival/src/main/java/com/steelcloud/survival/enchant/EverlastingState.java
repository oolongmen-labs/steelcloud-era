package com.steelcloud.survival.enchant;


import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/**
 * 「永存」的运行时状态：一根 NBT 标记 + 一条"耐久回升到总量 1/3 就解锁"的规则。
 *
 * <p>NBT 键与阈值和瓶盖模组逐字一致（{@code EverlastingLocked}），所以两个模组可以互相接手
 * 同一件已经锁定的物品：换加载方之后锁还是那个锁。
 */
public final class EverlastingState {

    /** 物品 NBT 键：true = 已触发过、正在等待修复。与瓶盖模组共用。 */
    public static final String TAG_LOCK = "EverlastingLocked";

    private EverlastingState() {
    }

    /** 物品是否带「永存」。 */
    public static boolean has(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        Enchantment ench = SteelCloudEnchantments.everlasting();
        if (ench == null) {
            return false;
        }
        return EnchantmentHelper.getLevel(ench, stack) > 0;
    }

    /** 是否处于锁定（不能用）状态；耐久回升到 1/3 时会当场解锁并清掉标记。 */
    public static boolean isLocked(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        NbtCompound tag = stack.getNbt();
        if (tag == null || !tag.getBoolean(TAG_LOCK)) {
            return false;
        }
        int max = stack.getMaxDamage();
        int remaining = max - stack.getDamage();
        if (remaining >= unlockAt(max)) {
            tag.remove(TAG_LOCK);
            return false;
        }
        return true;
    }

    /** 解锁阈值：总量的 1/3，向上取整。 */
    public static int unlockAt(int maxDamage) {
        return (maxDamage + 2) / 3;
    }

    /** 耐久刚耗尽时的兜底：钉到 1 点并锁定。 */
    public static void trigger(ItemStack stack) {
        stack.setDamage(Math.max(0, stack.getMaxDamage() - 1));
        stack.getOrCreateNbt().putBoolean(TAG_LOCK, true);
    }
}