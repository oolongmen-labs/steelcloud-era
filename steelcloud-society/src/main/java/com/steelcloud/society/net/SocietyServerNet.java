package com.steelcloud.society.net;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.society.CompanyRecord;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.society.impl.CompanyAccess;
import com.steelcloud.society.impl.SocietyActions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 社会模块的服务端包处理。
 *
 * <p>为什么不用命令：{@code /steelcloud} 整棵树要求权限等级 2，
 * 而“创建企业”“领执照”是普通玩家的玩法操作，不能靠命令绕。
 * 所以这两条走自定义包，校验全部放在服务端这里做（客户端只负责界面）。
 */
public final class SocietyServerNet {
    private SocietyServerNet() {}

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(SocietyNet.COMPANY_CREATE,
                (server, player, handler, buf, responseSender) -> {
                    String name = buf.readString(64);
                    long capital = buf.readLong();
                    server.execute(() -> createCompany(player, name, capital));
                });

        ServerPlayNetworking.registerGlobalReceiver(SocietyNet.COMPANY_LIST_REQ,
                (server, player, handler, buf, responseSender) ->
                        server.execute(() -> SocietyNet.sendCompanyList(player, operableCompanies(player))));

        ServerPlayNetworking.registerGlobalReceiver(SocietyNet.LICENSE_REQUEST,
                (server, player, handler, buf, responseSender) -> {
                    UUID id = buf.readUuid();
                    server.execute(() -> issueLicense(player, id));
                });
    }

    private static List<SocietyNet.CompanyEntry> operableCompanies(ServerPlayerEntity player) {
        List<SocietyNet.CompanyEntry> out = new ArrayList<>();
        for (CompanyRecord r : SteelCloudServices.get(CompanyService.class).getAll()) {
            if (CompanyAccess.canOperate(player, r)) {
                out.add(new SocietyNet.CompanyEntry(r.id(), r.name(), r.assets(), true));
            }
        }
        return out;
    }

    private static void createCompany(ServerPlayerEntity player, String rawName, long capital) {
        // 与命令共用同一个用例：校验、扣款、退款、执照文案全部一致
        SocietyActions.Result result = SocietyActions.createCompany(player, rawName, capital, true);
        SocietyNet.sendResult(player, result.ok(), result.message());
    }

    private static void issueLicense(ServerPlayerEntity player, UUID companyId) {
        SocietyActions.Result result = SocietyActions.issueLicense(player, companyId);
        SocietyNet.sendResult(player, result.ok(), result.message());
    }

}
