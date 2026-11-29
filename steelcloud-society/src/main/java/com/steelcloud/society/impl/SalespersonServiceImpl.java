package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.society.SalespersonService;
import com.steelcloud.core.api.society.SalespersonSnapshot;
import com.steelcloud.society.entity.SalespersonEntity;
import com.steelcloud.society.entity.SalespersonRegistry;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 售货员管理：生成、移除、查询、立即补货。 */
public class SalespersonServiceImpl implements SalespersonService {
    @Override
    public UUID spawn(ServerWorld world, BlockPos workstation, BlockPos counter,
                      String department, UUID companyId) {
        SalespersonEntity entity = SalespersonRegistry.TYPE.create(world);
        if (entity == null) {
            return null;
        }
        entity.refreshPositionAndAngles(workstation.getX() + 0.5, workstation.getY() + 1.0,
                workstation.getZ() + 0.5, 0f, 0f);
        entity.setDepartment(department);
        entity.setCompanyId(companyId);
        entity.bindWorkstation(workstation);
        entity.bindCounter(counter);
        world.spawnEntity(entity);
        return entity.getUuid();
    }

    @Override
    public boolean remove(UUID salespersonId) {
        SalespersonEntity entity = findEntity(salespersonId);
        if (entity == null) {
            return false;
        }
        entity.discard();
        return true;
    }

    @Override
    public Optional<SalespersonSnapshot> find(UUID salespersonId) {
        SalespersonEntity entity = findEntity(salespersonId);
        return entity == null ? Optional.empty() : Optional.of(snapshot(entity));
    }

    @Override
    public List<SalespersonSnapshot> list() {
        List<SalespersonSnapshot> out = new ArrayList<>();
        for (ServerWorld world : SocietyRuntime.server().getWorlds()) {
            for (Entity e : world.iterateEntities()) {
                if (e instanceof SalespersonEntity s) {
                    out.add(snapshot(s));
                }
            }
        }
        return out;
    }

    @Override
    public boolean restockNow(UUID salespersonId) {
        SalespersonEntity entity = findEntity(salespersonId);
        if (entity == null) {
            return false;
        }
        ClerkSchedule.restock(entity);
        return true;
    }

    private static SalespersonEntity findEntity(UUID id) {
        for (ServerWorld world : SocietyRuntime.server().getWorlds()) {
            for (Entity e : world.iterateEntities()) {
                if (e instanceof SalespersonEntity s && s.getUuid().equals(id)) {
                    return s;
                }
            }
        }
        return null;
    }

    private static SalespersonSnapshot snapshot(SalespersonEntity e) {
        return new SalespersonSnapshot(e.getUuid(), e.department(), e.companyId().orElse(null),
                e.workstation(), e.counter(), e.isRestocking(), e.cashValue(), e.stock().size());
    }
}
