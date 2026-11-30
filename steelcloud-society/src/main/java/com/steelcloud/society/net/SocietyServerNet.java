package com.steelcloud.society.net;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.PaymentResult;
import com.steelcloud.core.api.currency.PaymentService;
import com.steelcloud.core.api.society.CompanyRecord;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.content.BusinessLicenseItem;
import com.steelcloud.society.impl.CompanyAccess;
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
        SocietyConfig cfg = SocietyConfig.get();
        String name = rawName == null ? "" : rawName.trim();
        if (name.length() < cfg.companyNameMinLength || name.length() > cfg.companyNameMaxLength) {
            SocietyNet.sendResult(player, false,
                    "企业名需 " + cfg.companyNameMinLength + "-" + cfg.companyNameMaxLength + " 个字符");
            return;
        }
        if (capital < cfg.companyMinCapital) {
            SocietyNet.sendResult(player, false, "起始资金不能低于 " + cfg.companyMinCapital);
            return;
        }
        CompanyService companies = SteelCloudServices.get(CompanyService.class);
        if (companies.nameTaken(name)) {
            SocietyNet.sendResult(player, false, "企业名「" + name + "」已被占用");
            return;
        }

        PaymentService payments = SteelCloudServices.get(PaymentService.class);
        PaymentResult paid = payments.payToVoid(player, SocietyIds.CURRENCY, capital, "company-create");
        if (!(paid instanceof PaymentResult.Success)) {
            SocietyNet.sendResult(player, false, describePaymentFailure(paid, capital));
            return;
        }

        try {
            UUID id = companies.create(player.getUuid(), name, "", capital);
            player.getInventory().offerOrDrop(BusinessLicenseItem.forCompany(id, name));
            SocietyNet.sendResult(player, true, "企业「" + name + "」已创建，营业执照已发放");
        } catch (IllegalArgumentException e) {
            // 建号失败就把钱退回去，别让玩家的钱凭空消失
            payments.refund(player, SocietyIds.CURRENCY, capital, "company-create-refund");
            SocietyNet.sendResult(player, false, "创建失败：" + e.getMessage() + "（资金已退还）");
        }
    }

    private static void issueLicense(ServerPlayerEntity player, UUID companyId) {
        CompanyRecord record = SteelCloudServices.get(CompanyService.class).get(companyId).orElse(null);
        if (record == null) {
            SocietyNet.sendResult(player, false, "该企业不存在");
            return;
        }
        if (!CompanyAccess.canOperate(player, record)) {
            SocietyNet.sendResult(player, false, "你不是「" + record.name() + "」的创建者");
            return;
        }
        player.getInventory().offerOrDrop(BusinessLicenseItem.forCompany(record.id(), record.name()));
        SocietyNet.sendResult(player, true, "已发放「" + record.name() + "」的营业执照");
    }

    private static String describePaymentFailure(PaymentResult result, long amount) {
        if (result instanceof PaymentResult.InsufficientFunds f) {
            return "现金不够：需要 " + f.required() + "，身上只有 " + f.available();
        }
        if (result instanceof PaymentResult.CannotMakeChange c) {
            return "找零找不开（最多能付 " + c.maxPayable() + "）";
        }
        if (result instanceof PaymentResult.AmountTooLarge t) {
            return "金额超过单次上限 " + t.limit();
        }
        return "支付失败（" + amount + " CHB）";
    }
}
