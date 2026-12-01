package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.PaymentResult;
import com.steelcloud.core.api.currency.PaymentService;
import com.steelcloud.core.api.society.CompanyRecord;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.content.BusinessLicenseItem;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Optional;
import java.util.UUID;

/**
 * 社会用例层：一个玩家意图只有这一份实现，命令与 GUI 包都是它的“壳”。
 *
 * <p>命令（OP 入口）与客户端包（玩家入口）在权限上不同，但**行为必须完全一致**：
 * 同样的校验、同样的扣款与退款、同样的产出物、同样的失败文案。把实现收在这里，
 * 两边只做参数解析与结果回显，就不会再出现“命令不扣钱、按钮扣钱”这种漂移。
 *
 * <p>两条纪律：
 * <ul>
 *   <li>这里只放“玩家真的会做”的用例；凭空改资产、生成实体这类运维动作留在命令层，不进本类。</li>
 *   <li>返回值自带文案，调用方只负责决定发到聊天栏还是发给 GUI，不要各自造句。</li>
 * </ul>
 */
public final class SocietyActions {
    /** 用例结果：成功与否 + 给玩家看的文案。 */
    public record Result(boolean ok, String message) {
        public static Result ok(String message) {
            return new Result(true, message);
        }

        public static Result fail(String message) {
            return new Result(false, message);
        }
    }

    private SocietyActions() {}

    /**
     * 创建企业。
     *
     * @param charge 是否从玩家身上收取起始资金。GUI 恒为 true；命令另给一个 {@code create-free}
     *               形态供管理员造测试企业，除“是否扣钱”外其余校验完全一致。
     */
    public static Result createCompany(ServerPlayerEntity player, String rawName, long capital,
                                       boolean charge) {
        SocietyConfig cfg = SocietyConfig.get();
        String name = rawName == null ? "" : rawName.trim();
        if (name.length() < cfg.companyNameMinLength || name.length() > cfg.companyNameMaxLength) {
            return Result.fail("企业名需 " + cfg.companyNameMinLength + "-" + cfg.companyNameMaxLength + " 个字符");
        }
        if (capital < cfg.companyMinCapital) {
            return Result.fail("起始资金不能低于 " + cfg.companyMinCapital);
        }
        CompanyService companies = SteelCloudServices.get(CompanyService.class);
        if (companies.nameTaken(name)) {
            return Result.fail("企业名「" + name + "」已被占用");
        }

        PaymentService payments = SteelCloudServices.get(PaymentService.class);
        if (charge) {
            // 用精确支付：起始资金必须由玩家如实付清，不牵扯找零
            PaymentResult paid = payments.payToVoid(player, SocietyIds.CURRENCY, capital, "company-create");
            if (!(paid instanceof PaymentResult.Success)) {
                return Result.fail(describePaymentFailure(paid, capital));
            }
        }

        try {
            UUID id = companies.create(player.getUuid(), name, "", capital);
            player.getInventory().offerOrDrop(BusinessLicenseItem.forCompany(id, name));
            return Result.ok("企业「" + name + "」已创建，营业执照已发放");
        } catch (IllegalArgumentException e) {
            if (charge) {
                // 建号失败就把钱退回去，别让玩家的钱凭空消失
                payments.refund(player, SocietyIds.CURRENCY, capital, "company-create-refund");
                return Result.fail("创建失败：" + e.getMessage() + "（资金已退还）");
            }
            return Result.fail("创建失败：" + e.getMessage());
        }
    }

    /** 给自己发一张营业执照：要求对目标企业有操作权（所有者本人，或 TEST 对 OP）。 */
    public static Result issueLicense(ServerPlayerEntity player, UUID companyId) {
        Optional<CompanyRecord> found = SteelCloudServices.get(CompanyService.class).get(companyId);
        if (found.isEmpty()) {
            return Result.fail("该企业不存在");
        }
        CompanyRecord record = found.get();
        if (!CompanyAccess.canOperate(player, record)) {
            return Result.fail("你不是「" + record.name() + "」的创建者");
        }
        player.getInventory().offerOrDrop(BusinessLicenseItem.forCompany(record.id(), record.name()));
        return Result.ok("已发放「" + record.name() + "」的营业执照");
    }

    /** 把支付失败翻成一句话；命令与 GUI 共用，保证两边说的一样。 */
    public static String describePaymentFailure(PaymentResult result, long amount) {
        if (result instanceof PaymentResult.InsufficientFunds f) {
            return "现金不够：需要 " + f.required() + "，身上只有 " + f.available();
        }
        if (result instanceof PaymentResult.CannotMakeChange c) {
            return "零钱凑不开：" + c.amount() + "（当前最多付 " + c.maxPayable() + "）";
        }
        if (result instanceof PaymentResult.AmountTooLarge l) {
            return "单笔超过上限 " + l.limit();
        }
        if (result instanceof PaymentResult.InvalidAmount i) {
            return "金额无效：" + i.amount();
        }
        return "支付失败（应付 " + amount + "）";
    }
}
