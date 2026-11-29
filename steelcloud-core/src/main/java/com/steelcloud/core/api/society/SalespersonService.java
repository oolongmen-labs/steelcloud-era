package com.steelcloud.core.api.society;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 售货员管理入口；实体实现属于社会模块。 */
public interface SalespersonService {
    UUID spawn(ServerWorld world, BlockPos workstation, BlockPos counter,
               String department, UUID companyId);

    boolean remove(UUID salespersonId);

    Optional<SalespersonSnapshot> find(UUID salespersonId);

    List<SalespersonSnapshot> list();

    boolean restockNow(UUID salespersonId);
}
