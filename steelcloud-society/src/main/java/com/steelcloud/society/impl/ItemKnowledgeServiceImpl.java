package com.steelcloud.society.impl;

import com.steelcloud.core.api.market.ItemKnowledgeService;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;

/** 探索知识：落在统一存档，单调只增。 */
public class ItemKnowledgeServiceImpl implements ItemKnowledgeService {
    @Override
    public boolean isKnown(Item item) {
        return SocietyRuntime.ledger().isKnown(Registries.ITEM.getId(item));
    }

    @Override
    public void markKnown(Item item) {
        SocietyRuntime.ledger().markKnown(Registries.ITEM.getId(item));
    }

    @Override
    public int knownCount() {
        return SocietyRuntime.ledger().known().getKeys().size();
    }
}
