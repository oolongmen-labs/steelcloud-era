package com.steelcloud.core.api.market;

import net.minecraft.item.Item;

/** 探索进度知识库，单调只增。 */
public interface ItemKnowledgeService {
    boolean isKnown(Item item);

    void markKnown(Item item);

    int knownCount();
}
