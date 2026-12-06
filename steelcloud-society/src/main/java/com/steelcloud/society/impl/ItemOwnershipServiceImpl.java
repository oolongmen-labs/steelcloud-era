package com.steelcloud.society.impl;

import com.steelcloud.core.api.market.ItemOwnershipService;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;

/** 「曾经拥有过」：与知识库分开存，只有背包真的出现过才记。 */
public class ItemOwnershipServiceImpl implements ItemOwnershipService {
    @Override
    public boolean wasOwned(Item item) {
        return SocietyRuntime.ledger().wasOwned(Registries.ITEM.getId(item));
    }

    @Override
    public void markOwned(Item item) {
        SocietyRuntime.ledger().markOwned(Registries.ITEM.getId(item));
    }

    @Override
    public int ownedCount() {
        return SocietyRuntime.ledger().owned().getKeys().size();
    }
}
