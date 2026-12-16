package com.steelcloud.survival.content.everlasting;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentTarget;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ElytraItem;
import net.minecraft.item.ItemStack;

/**
 * 「永存」：诅咒 / 宝藏魔咒，单级，数值与「经验修补」对齐（稀有度 RARE、代价 25～75）。
 *
 * <p><b>这是与 BottleCapMod 的共享魔咒。</b>两边的注册名都是 {@code bottlecapmod:everlasting}：
 * 物品 NBT 里存的是这个 id，所以无论由哪个模组注册、玩家先装哪个，存档里的魔咒都不会丢。
 * 本类必须与 BottleCapMod 的 {@code item/EverlastingEnchantment} 在下列各项上完全一致，
 * 否则"换加载方"就会变成"换效果"：稀有度、分类、槽位、代价、单级、宝藏、诅咒、排除鞘翅。
 *
 * <p>不能附在鞘翅上，其余任何有耐久、能附魔的物品都可以。
 * 生效逻辑见 {@link com.steelcloud.survival.enchant.EverlastingState} 与
 * {@code mixin/ItemStackDamageMixin}、{@code mixin/ItemStackLockMixin}。
 */
public class EverlastingEnchantment extends Enchantment {

    public EverlastingEnchantment() {
        super(Rarity.RARE, EnchantmentTarget.BREAKABLE,
                new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
                        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET});
    }

    @Override
    public int getMinPower(int level) {
        // 与经验修补一致：25
        return level * 25;
    }

    @Override
    public int getMaxPower(int level) {
        return getMinPower(level) + 50;
    }

    @Override
    public int getMaxLevel() {
        return 1;
    }

    @Override
    public boolean isTreasure() {
        return true;
    }

    /**
     * 诅咒魔咒：砂轮洗不掉。
     *
     * <p>否则玩家修物品时顺手过一遍砂轮就能把「永存」去掉，等于绕过"耐久耗尽会锁定"的代价。
     */
    @Override
    public boolean isCursed() {
        return true;
    }

    @Override
    public boolean isAcceptableItem(ItemStack stack) {
        if (stack.getItem() instanceof ElytraItem) {
            return false;
        }
        return super.isAcceptableItem(stack);
    }
}