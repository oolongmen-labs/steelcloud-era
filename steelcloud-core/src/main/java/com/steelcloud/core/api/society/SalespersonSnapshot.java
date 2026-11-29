package com.steelcloud.core.api.society;

import net.minecraft.util.math.BlockPos;

import java.util.UUID;

public record SalespersonSnapshot(UUID id, String department, UUID companyId, BlockPos workstation,
                                  BlockPos counter, boolean restocking, long cashValue, int stockKinds) {
}
