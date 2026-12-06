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
        ServerPlayNetworking.registerGlobalReceiver(SocietyNet.TRADE_ACTION,
                (server, player, handler, buf, responseSender) -> {
                    int clerkId = buf.readVarInt();
                    String itemId = buf.readString(128);
                    int count = buf.readVarInt();
                    boolean buyingFromClerk = buf.readBoolean();
                    server.execute(() -> tradeAction(player, clerkId, itemId, count, buyingFromClerk));
                });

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

    /** 买卖都走与命令、GUI 同一条服务端路径；成功后回推最新货架，界面不用重开。 */
    private static void tradeAction(ServerPlayerEntity player, int clerkId, String itemId,
                                    int count, boolean buyingFromClerk) {
        var entity = player.getServerWorld().getEntityById(clerkId);
        if (!(entity instanceof com.steelcloud.society.entity.SalespersonEntity clerk)) {
            SocietyNet.sendResult(player, false,
                    net.minecraft.text.Text.translatable("steelcloud.trade.clerk_gone"));
            return;
        }
        if (clerk.squaredDistanceTo(player) > 64.0D) {
            SocietyNet.sendResult(player, false,
                    net.minecraft.text.Text.translatable("steelcloud.trade.too_far"));
            return;
        }
        var id = net.minecraft.util.Identifier.tryParse(itemId);
        var item = id == null ? net.minecraft.item.Items.AIR
                : net.minecraft.registry.Registries.ITEM.get(id);
        if (item == net.minecraft.item.Items.AIR) {
            SocietyNet.sendResult(player, false,
                    net.minecraft.text.Text.translatable("steelcloud.trade.unknown_item"));
            return;
        }
        var trade = SteelCloudServices.get(com.steelcloud.core.api.trade.TradeService.class);
        var outcome = buyingFromClerk
                ? trade.buy(player, clerk, item, Math.max(1, Math.min(count, 4096)))
                : trade.sell(player, clerk, item, Math.max(1, Math.min(count, 4096)));
        if (outcome.ok()) {
            SocietyNet.sendResult(player, true, net.minecraft.text.Text.translatable(
                    buyingFromClerk ? "steelcloud.trade.buy_done" : "steelcloud.trade.sell_done",
                    item.getName(), outcome.count(), outcome.total()));
        } else {
            SocietyNet.sendResult(player, false, outcome.detail());
        }
        SocietyNet.sendOpenTrade(player, clerk);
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
        SocietyNet.sendResult(player, result.ok(), result.text());
    }

    private static void issueLicense(ServerPlayerEntity player, UUID companyId) {
        SocietyActions.Result result = SocietyActions.issueLicense(player, companyId);
        SocietyNet.sendResult(player, result.ok(), result.text());
    }

}
