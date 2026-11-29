package com.steelcloud.core.impl.trim;

import com.steelcloud.core.api.trim.TrimService;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/** 读 Trim.material，按「≥2 件同材料」判定激活；最多结算 2 种材料。 */
public class TrimServiceImpl implements TrimService {
    public static final int MIN_PIECES = 2;
    public static final int MAX_MATERIALS = 2;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    @Override
    public String materialOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) {
            return null;
        }
        NbtCompound trim = stack.getNbt().getCompound("Trim");
        if (trim.isEmpty()) {
            return null;
        }
        String material = trim.getString("material");
        return material.isEmpty() ? null : material;
    }

    @Override
    public Set<String> activeMaterials(LivingEntity wearer) {
        Map<String, Integer> counts = new HashMap<>();
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            String material = materialOf(wearer.getEquippedStack(slot));
            if (material != null) {
                counts.merge(material, 1, Integer::sum);
            }
        }
        Set<String> active = new HashSet<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() >= MIN_PIECES && active.size() < MAX_MATERIALS) {
                active.add(entry.getKey());
            }
        }
        return active;
    }

    @Override
    public boolean hasActive(LivingEntity wearer, String materialId) {
        return activeMaterials(wearer).contains(materialId);
    }
}
