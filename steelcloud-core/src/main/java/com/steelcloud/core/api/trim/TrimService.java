package com.steelcloud.core.api.trim;

import java.util.Set;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;

/**
 * 盔甲纹饰查询：只看纹饰材料，不看纹饰图案。
 *
 * <p>1.20.1 的纹饰存在物品 NBT 的 {@code Trim.material}，形如 {@code minecraft:netherite}。
 * 同一材料斆 2 件即视为激活，同时最多结算 2 种材料。
 */
public interface TrimService {
    /** 取该物品的纹饰材料 id；无纹饰返回 null。 */
    String materialOf(ItemStack stack);

    /** 该穿戴者身上已激活（≥2 件同材料）的纹饰材料。 */
    Set<String> activeMaterials(LivingEntity wearer);

    /** 指定材料是否已激活。 */
    boolean hasActive(LivingEntity wearer, String materialId);
}
