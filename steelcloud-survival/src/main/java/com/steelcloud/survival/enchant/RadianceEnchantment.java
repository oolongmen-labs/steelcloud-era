package com.steelcloud.survival.enchant;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentTarget;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;

/**
 * 光辉：剑专属附魔，只有一级。
 *
 * <p>与经验修补互斥——两者都靠「事件回耐久」，同时存在会让一把剑几乎永不损坏。
 */
public class RadianceEnchantment extends Enchantment {
    public RadianceEnchantment() {
        super(Rarity.RARE, EnchantmentTarget.WEAPON, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
    }

    @Override
    public int getMaxLevel() {
        return 1;
    }

    @Override
    public boolean canAccept(Enchantment other) {
        return other != Enchantments.MENDING && super.canAccept(other);
    }

    @Override
    public boolean isAvailableForRandomSelection() {
        return true;
    }

    @Override
    public boolean isAvailableForEnchantedBookOffer() {
        return true;
    }
}
