package com.steelcloud.core.api.currency;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/**
 * 物理货币支付核心入口。采用净转移模型：对每种面额计算净转移量，
 * 一次性完成双方物品栏变更，不采用"先付再找"的迭代流程。
 */
public interface PaymentService {
    /** 玩家 ↔ 玩家。 */
    PaymentResult pay(ServerPlayerEntity payer, ServerPlayerEntity payee,
                      Identifier currencyId, long amount);

    /** 玩家 ↔ 任意物品栏（NPC、交易站职员、虚拟商人）。 */
    PaymentResult payToInventory(ServerPlayerEntity payer, PlayerInventory payeeInv,
                                 Vec3d payeeDropPos, Identifier currencyId, long amount);

    /**
     * 玩家 ↔ 任意 {@link Inventory}（售货员现金盒、公司现钞箱等非玩家持有者）。
     * 与 {@link #payToInventory} 语义相同，只是收款方不要求是玩家物品栏。
     */
    PaymentResult payToInventory(ServerPlayerEntity payer, Inventory payeeInv,
                                 Vec3d payeeDropPos, Identifier currencyId, long amount);

    /** 玩家 → 系统（钱消失）。要求精确支付，凑不出恰好 amount 视为失败。 */
    PaymentResult payToVoid(ServerPlayerEntity payer, Identifier currencyId,
                            long amount, String reason);

    /**
     * 玩家 → 系统（钱消失），允许多付找零。
     *
     * <p>与 {@link #payToVoid} 的区别：玩家凑不出恰好 {@code amount} 时，取“能凑出的最小金额
     * v ≥ amount”，收走 v、再由系统凭空铸造 (v - amount) 作为找零还给玩家。
     * 净收恒为 {@code amount}，因此调用方不需要关心 v 与找零的中间值。
     *
     * <p>用于售货员这类没有实体钱箱的收款方：钱不留存在任何人手里，直接熔毁，
     * 营业收入另行记入账本。若面额阶梯不含 1 且差额不可表示，返回 {@code CannotMakeChange}。
     */
    PaymentResult payToVoidWithChange(ServerPlayerEntity payer, Identifier currencyId,
                                      long amount, String reason);

    /** 系统 → 玩家（凭空生成）。 */
    PaymentResult refund(ServerPlayerEntity payee, Identifier currencyId,
                         long amount, String reason);

    boolean canPay(ServerPlayerEntity payer, Identifier currencyId, long amount);
}
