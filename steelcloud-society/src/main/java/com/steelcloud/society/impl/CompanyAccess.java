package com.steelcloud.society.impl;

import com.steelcloud.core.api.society.CompanyRecord;
import com.steelcloud.society.SocietyIds;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * 企业操作权限判定。
 *
 * <p>普通企业只有所有者本人能操作（改名、定价、取钱、发执照）。
 * 内置测试企业 {@code TEST} 是例外：它的 owner 记的是政府 UUID，
 * 但**任何 OP 都按创建者对待**，这样多个管理员可以共用一个测试企业，
 * 也不会因为“新建企业”按钮失灵而卡在测试环节。
 */
public final class CompanyAccess {
    private CompanyAccess() {}

    /** 是否把该玩家当作这个企业的创建者。 */
    public static boolean canOperate(ServerPlayerEntity player, CompanyRecord company) {
        if (company == null || player == null) {
            return false;
        }
        if (company.owner().equals(player.getUuid())) {
            return true;
        }
        return SocietyIds.TEST_COMPANY.equals(company.id()) && player.hasPermissionLevel(2);
    }

    public static boolean isTest(CompanyRecord company) {
        return company != null && SocietyIds.TEST_COMPANY.equals(company.id());
    }
}
