package com.steelcloud.core.impl.currency;

import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import com.steelcloud.core.api.currency.PaymentResult;
import com.steelcloud.core.api.currency.PaymentService;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.List;

public class PaymentServiceImpl implements PaymentService {
    /** 单笔支付金额上限，后续可改为从配置文件读取。 */
    private static final long MAX_AMOUNT = 100_000L;

    private final CurrencyService currencyService;

    public PaymentServiceImpl(CurrencyService currencyService) {
        this.currencyService = currencyService;
    }

    @Override
    public PaymentResult pay(ServerPlayerEntity payer, ServerPlayerEntity payee,
                             Identifier currencyId, long amount) {
        return doPay(payer.getInventory(), payer.getPos(), payer.getServerWorld(),
                payee.getInventory(), payee.getPos(), payee.getServerWorld(),
                currencyId, amount);
    }

    @Override
    public PaymentResult payToInventory(ServerPlayerEntity payer, PlayerInventory payeeInv,
                                        Vec3d payeeDropPos, Identifier currencyId, long amount) {
        ServerWorld payeeWorld = payer.getServerWorld();
        return doPay(payer.getInventory(), payer.getPos(), payer.getServerWorld(),
                payeeInv, payeeDropPos, payeeWorld, currencyId, amount);
    }

    @Override
    public PaymentResult payToInventory(ServerPlayerEntity payer, Inventory payeeInv,
                                        Vec3d payeeDropPos, Identifier currencyId, long amount) {
        ServerWorld payeeWorld = payer.getServerWorld();
        return doPay(payer.getInventory(), payer.getPos(), payer.getServerWorld(),
                payeeInv, payeeDropPos, payeeWorld, currencyId, amount);
    }

    @Override
    public PaymentResult payToVoid(ServerPlayerEntity payer, Identifier currencyId,
                                   long amount, String reason) {
        if (amount <= 0) return new PaymentResult.InvalidAmount(amount);
        if (amount > MAX_AMOUNT) return new PaymentResult.AmountTooLarge(amount, MAX_AMOUNT);

        CurrencySpec spec = currencyService.getCurrency(currencyId).orElse(null);
        if (spec == null) return new PaymentResult.CurrencyNotRegistered(currencyId);

        Wallet wallet = Wallet.scan(payer.getInventory(), spec);
        long total = wallet.totalValue();
        if (total < amount) return new PaymentResult.InsufficientFunds(amount, total);

        int[] plan = PaymentSolver.solveExact((int) amount, wallet.denomValues(), wallet.stocks());
        if (plan == null) {
            return new PaymentResult.CannotMakeChange(amount, total);
        }
        int[] values = wallet.denomValues();
        for (int i = 0; i < plan.length; i++) {
            if (plan[i] > 0) {
                removeStacks(payer.getInventory(), spec, values[i], plan[i]);
            }
        }
        return new PaymentResult.Success(amount);
    }

    @Override
    public PaymentResult payToVoidWithChange(ServerPlayerEntity payer, Identifier currencyId,
                                             long amount, String reason) {
        if (amount <= 0) return new PaymentResult.InvalidAmount(amount);
        if (amount > MAX_AMOUNT) return new PaymentResult.AmountTooLarge(amount, MAX_AMOUNT);

        CurrencySpec spec = currencyService.getCurrency(currencyId).orElse(null);
        if (spec == null) return new PaymentResult.CurrencyNotRegistered(currencyId);

        Wallet wallet = Wallet.scan(payer.getInventory(), spec);
        long total = wallet.totalValue();
        if (total < amount) return new PaymentResult.InsufficientFunds(amount, total);

        int[] values = wallet.denomValues();
        int[] stocks = wallet.stocks();

        // 阶段 1：恰好够，最省事
        int[] exact = PaymentSolver.solveExact((int) amount, values, stocks);
        if (exact != null) {
            for (int i = 0; i < exact.length; i++) {
                if (exact[i] > 0) removeStacks(payer.getInventory(), spec, values[i], exact[i]);
            }
            return new PaymentResult.Success(amount);
        }

        // 阶段 2：多付找零。找零凭空铸造，所以只要凑得出某个 v ≥ amount 即可
        PaymentSolver.AtLeast best = PaymentSolver.solveAtLeast((int) amount, values, stocks,
                (int) Math.min(MAX_AMOUNT, total));
        if (best == null) return new PaymentResult.CannotMakeChange(amount, total);
        int change = best.amount - (int) amount;
        if (!PaymentSolver.canMint(change, spec.denominationValues())) {
            return new PaymentResult.CannotMakeChange(amount, total);
        }

        // 原子性：全部求解通过之后才动物品栏
        for (int i = 0; i < best.plan.length; i++) {
            if (best.plan[i] > 0) removeStacks(payer.getInventory(), spec, values[i], best.plan[i]);
        }
        mintChange(payer, spec, change);
        return new PaymentResult.Success(amount);
    }

    /** 凭空铸造找零（塞不下就掉在玩家脚下，带拾取延迟）。 */
    private void mintChange(ServerPlayerEntity payer, CurrencySpec spec, int change) {
        if (change <= 0) return;
        ServerWorld world = payer.getServerWorld();
        int remaining = change;
        for (int value : spec.denominationValues()) {
            if (remaining <= 0) break;
            int count = remaining / value;
            if (count <= 0) continue;
            giveStacks(payer.getInventory(), world, payer.getPos(), spec, value, count);
            remaining -= count * value;
        }
    }

    @Override
    public PaymentResult refund(ServerPlayerEntity payee, Identifier currencyId,
                                long amount, String reason) {
        if (amount <= 0) return new PaymentResult.InvalidAmount(amount);
        if (amount > MAX_AMOUNT) return new PaymentResult.AmountTooLarge(amount, MAX_AMOUNT);

        CurrencySpec spec = currencyService.getCurrency(currencyId).orElse(null);
        if (spec == null) return new PaymentResult.CurrencyNotRegistered(currencyId);

        ServerWorld world = payee.getServerWorld();
        // 用贪心生成退款方案（系统凭空生成，无找零限制）
        long remaining = amount;
        for (int value : spec.denominationValues()) {
            if (remaining <= 0) break;
            long count = remaining / value;
            if (count <= 0) continue;
            giveStacks(payee.getInventory(), world, payee.getPos(), spec, value, (int) count);
            remaining -= count * value;
        }
        if (remaining > 0) {
            return new PaymentResult.CannotMakeChange(amount, amount - remaining);
        }
        return new PaymentResult.Success(amount);
    }

    @Override
    public boolean canPay(ServerPlayerEntity payer, Identifier currencyId, long amount) {
        if (amount <= 0) return false;
        if (amount > MAX_AMOUNT) return false;
        CurrencySpec spec = currencyService.getCurrency(currencyId).orElse(null);
        if (spec == null) return false;
        Wallet wallet = Wallet.scan(payer.getInventory(), spec);
        return wallet.totalValue() >= amount;
    }

    // ---- 内部实现 ----

    private PaymentResult doPay(Inventory payerInv, Vec3d payerDrop, ServerWorld payerWorld,
                                Inventory payeeInv, Vec3d payeeDrop, ServerWorld payeeWorld,
                                Identifier currencyId, long amount) {
        if (amount <= 0) return new PaymentResult.InvalidAmount(amount);
        if (amount > MAX_AMOUNT) return new PaymentResult.AmountTooLarge(amount, MAX_AMOUNT);

        CurrencySpec spec = currencyService.getCurrency(currencyId).orElse(null);
        if (spec == null) return new PaymentResult.CurrencyNotRegistered(currencyId);

        Wallet payerW = Wallet.scan(payerInv, spec);
        Wallet payeeW = Wallet.scan(payeeInv, spec);
        int[] values = payerW.denomValues();

        long payerTotal = payerW.totalValue();
        if (payerTotal < amount) {
            return new PaymentResult.InsufficientFunds(amount, payerTotal);
        }

        // 阶段 1：精确支付
        int[] payPlan = PaymentSolver.solveExact((int) amount, values, payerW.stocks());
        if (payPlan != null) {
            execute(payerInv, payeeInv, spec, values, payPlan, new int[values.length],
                    payerWorld, payeeWorld, payerDrop, payeeDrop);
            return new PaymentResult.Success(amount);
        }

        // 阶段 2：超额找零
        long upper = Math.min(payerTotal, amount + payeeW.totalValue());
        if (upper > MAX_AMOUNT) upper = MAX_AMOUNT;
        if (upper <= amount) {
            return new PaymentResult.CannotMakeChange(amount, payerTotal);
        }
        List<Integer> candidates = PaymentSolver.reachableAmounts(
                (int) amount + 1, (int) upper, values, payerW.stocks());
        int[] payeeValues = payeeW.denomValues();
        int[] payeeStocks = payeeW.stocks();
        for (int v : candidates) {
            int[] changePlan = PaymentSolver.solveExact(v - (int) amount, payeeValues, payeeStocks);
            if (changePlan == null) continue;
            int[] payPlan2 = PaymentSolver.solveExact(v, values, payerW.stocks());
            if (payPlan2 == null) continue;
            int[] alignedChange = alignPlan(changePlan, payeeValues, values);
            if (alignedChange == null) continue;
            execute(payerInv, payeeInv, spec, values, payPlan2, alignedChange,
                    payerWorld, payeeWorld, payerDrop, payeeDrop);
            return new PaymentResult.Success(amount);
        }

        return new PaymentResult.CannotMakeChange(amount, payerTotal);
    }

    /** 把按 fromValues 排列的张数计划，转成按 toValues 排列；缺面额则无法对齐。 */
    private static int[] alignPlan(int[] plan, int[] fromValues, int[] toValues) {
        int[] result = new int[toValues.length];
        for (int i = 0; i < fromValues.length; i++) {
            if (plan[i] == 0) continue;
            int idx = -1;
            for (int j = 0; j < toValues.length; j++) {
                if (toValues[j] == fromValues[i]) { idx = j; break; }
            }
            if (idx < 0) return null;
            result[idx] += plan[i];
        }
        return result;
    }

    private void execute(Inventory payerInv, Inventory payeeInv, CurrencySpec spec, int[] values,
                         int[] payPlan, int[] changePlan,
                         ServerWorld payerWorld, ServerWorld payeeWorld,
                         Vec3d payerDrop, Vec3d payeeDrop) {
        // 顺序：先扣买家，再扣卖家，再给卖家，再给买家
        for (int i = 0; i < values.length; i++) {
            int value = values[i];
            if (payPlan[i] > 0) removeStacks(payerInv, spec, value, payPlan[i]);
            if (changePlan[i] > 0) removeStacks(payeeInv, spec, value, changePlan[i]);
            if (payPlan[i] > 0) giveStacks(payeeInv, payeeWorld, payeeDrop, spec, value, payPlan[i]);
            if (changePlan[i] > 0) giveStacks(payerInv, payerWorld, payerDrop, spec, value, changePlan[i]);
        }
    }

    /** 按“物品 + 实际面额”从物品栏扣除，兼容一物品多面额。 */
    private static void removeStacks(Inventory inv, CurrencySpec spec, int value, int count) {
        for (int slot = 0; slot < inv.size() && count > 0; slot++) {
            ItemStack stack = inv.getStack(slot);
            if (stack.isEmpty()) continue;
            if (spec.denominationValueOf(stack) != value) continue;
            int take = Math.min(count, stack.getCount());
            stack.decrement(take);
            if (stack.isEmpty()) inv.setStack(slot, ItemStack.EMPTY);
            count -= take;
        }
    }

    /** 按面额凭空造物品并塞入物品栏，塞不下就掉在接收方位置。 */
    private static void giveStacks(Inventory inv, ServerWorld world, Vec3d dropPos,
                                   CurrencySpec spec, int value, int count) {
        Item item = spec.itemOf(value);
        int maxStack = item == null ? 64 : item.getMaxCount();
        while (count > 0) {
            int chunk = Math.min(count, maxStack);
            insertToInventory(inv, world, dropPos, spec.createStack(value, chunk));
            count -= chunk;
        }
    }

    private static void insertToInventory(Inventory inv, ServerWorld world,
                                          Vec3d dropPos, ItemStack stack) {
        // 先试合并到已有非满堆（areEqual 含 NBT，所以不同面额不会合并）
        for (int slot = 0; slot < inv.size() && !stack.isEmpty(); slot++) {
            ItemStack existing = inv.getStack(slot);
            if (existing.isEmpty()) continue;
            if (!ItemStack.areEqual(existing, stack)) continue;
            int space = existing.getMaxCount() - existing.getCount();
            if (space <= 0) continue;
            int take = Math.min(space, stack.getCount());
            existing.increment(take);
            stack.decrement(take);
        }
        // 再试放入空槽
        for (int slot = 0; slot < inv.size() && !stack.isEmpty(); slot++) {
            if (inv.getStack(slot).isEmpty()) {
                inv.setStack(slot, stack.copy());
                stack.setCount(0);
            }
        }
        // 剩余掉落
        if (!stack.isEmpty()) {
            ItemEntity entity = new ItemEntity(world, dropPos.x, dropPos.y, dropPos.z, stack);
            entity.setPickupDelay(10);
            world.spawnEntity(entity);
        }
    }
}
