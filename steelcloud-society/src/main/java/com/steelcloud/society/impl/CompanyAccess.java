package com.steelcloud.society.impl;

import com.steelcloud.core.api.society.CompanyRecord;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * 企业操作权限判定。
 *
 * <p>只有所有者本人能操作（改名、定价、取钱、发执照）。没有“内置测试企业”这种后门：
 * 要试功能就用 {@code /steelcloud society company create <名称> <注册资金>} 自己建一家。
 */
public final class CompanyAccess {
    private CompanyAccess() {}

    /** 是否把该玩家当作这个企业的创建者。 */
    public static boolean canOperate(ServerPlayerEntity player, CompanyRecord company) {
        if (company == null || player == null) {
            return false;
        }
        return company.owner().equals(player.getUuid());
    }
}
