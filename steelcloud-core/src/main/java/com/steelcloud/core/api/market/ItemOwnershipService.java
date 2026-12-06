package com.steelcloud.core.api.market;

import net.minecraft.item.Item;

/**
 * 「曾经拥有过」记录：与 {@link ItemKnowledgeService} 分开。
 *
 * <p>知识库会把配方书里见过的产物也算进去（用于上架解锁）；但收购要求的是
 * <b>真的在背包里出现过</b>，所以这里单独记一笔，单调只增。
 */
public interface ItemOwnershipService {
    boolean wasOwned(Item item);

    void markOwned(Item item);

    int ownedCount();
}
