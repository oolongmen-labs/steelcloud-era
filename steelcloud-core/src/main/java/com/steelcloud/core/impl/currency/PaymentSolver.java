package com.steelcloud.core.impl.currency;

import java.util.ArrayList;
import java.util.List;

/**
 * 有限硬币找零 DP。
 *
 * <p>实现方式是“前缀可达性 + 回溯重建”：对每个面额按张数做一次 0/1 背包（二进制拆分 + long
 * 位图），得到 prefix[i] = 只用前 i 种面额能凑出的金额集合；再从金额往回逐面额定张数，
 * 每步都用 prefix 精确校验剩余金额是否仍可凑出。
 *
 * <p>这样重建出的方案**一定满足张数约束**。早期版本直接沿 dp 父指针回溯，父指针可能被后续
 * 面额覆盖，导致同一张钱被算两次（玩家少付钱），这套写法没有这个问题。
 */
final class PaymentSolver {
    private PaymentSolver() {}

    /** prefix[i] = 只用 denominations[0..i-1] 能凑出的金额位图，金额上界 upper。 */
    private static long[][] buildPrefix(int[] denominations, int[] stock, int upper) {
        int words = (upper >>> 6) + 1;
        long[][] prefix = new long[denominations.length + 1][];
        prefix[0] = new long[words];
        prefix[0][0] = 1L;
        for (int i = 0; i < denominations.length; i++) {
            long[] current = prefix[i].clone();
            int remaining = stock[i];
            int chunk = 1;
            while (remaining > 0) {
                int take = Math.min(chunk, remaining);
                shiftOr(current, denominations[i] * take, upper);
                remaining -= take;
                chunk <<= 1;
            }
            prefix[i + 1] = current;
        }
        return prefix;
    }

    /** reach |= reach << bits（丢弃超出 upper 的位）。 */
    private static void shiftOr(long[] reach, int bits, int upper) {
        if (bits <= 0 || bits > upper) {
            return;
        }
        int wordShift = bits >>> 6;
        int bitShift = bits & 63;
        int limitWord = upper >>> 6;
        for (int i = limitWord; i >= wordShift; i--) {
            int src = i - wordShift;
            long moved = reach[src] << bitShift;
            if (bitShift != 0 && src - 1 >= 0) {
                moved |= reach[src - 1] >>> (64 - bitShift);
            }
            reach[i] |= moved;
        }
        int tailBits = upper & 63;
        if (tailBits != 63) {
            reach[limitWord] &= (1L << (tailBits + 1)) - 1;
        }
    }

    private static boolean reachable(long[][] prefix, int index, int amount, int upper) {
        if (amount < 0 || amount > upper) {
            return false;
        }
        return (prefix[index][amount >>> 6] & (1L << (amount & 63))) != 0;
    }

    /** 从 target 往回定张数；每步都校验剩余金额在更小面额里仍可凑出。 */
    private static int[] reconstruct(long[][] prefix, int[] denominations, int[] stock,
                                     int target, int upper) {
        int[] plan = new int[denominations.length];
        int remaining = target;
        for (int i = denominations.length - 1; i >= 0; i--) {
            int value = denominations[i];
            if (value <= 0) {
                continue;
            }
            int maxTake = Math.min(stock[i], remaining / value);
            boolean placed = false;
            for (int take = maxTake; take >= 0; take--) {
                if (reachable(prefix, i, remaining - take * value, upper)) {
                    plan[i] = take;
                    remaining -= take * value;
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                return null;
            }
        }
        return remaining == 0 ? plan : null;
    }

    /** 恰好凑出 target；返回每种面额使用张数，无解返回 null。 */
    static int[] solveExact(int target, int[] denominations, int[] stock) {
        if (target < 0) return null;
        if (target == 0) return new int[denominations.length];

        int upper = target;
        long[][] prefix = buildPrefix(denominations, stock, upper);
        if (!reachable(prefix, denominations.length, target, upper)) {
            return null;
        }
        return reconstruct(prefix, denominations, stock, target, upper);
    }

    /** 返回 [min, max] 区间内所有可达金额（升序）。 */
    static List<Integer> reachableAmounts(int min, int max, int[] denominations, int[] stock) {
        if (max < 0) return List.of();
        long[][] prefix = buildPrefix(denominations, stock, max);
        List<Integer> result = new ArrayList<>();
        int low = Math.max(0, min);
        for (int amount = low; amount <= max; amount++) {
            if (reachable(prefix, denominations.length, amount, max)) {
                result.add(amount);
            }
        }
        return result;
    }

    /** {@link #solveAtLeast} 的结果：凑出的总额与对应的张数计划。 */
    static final class AtLeast {
        final int amount;
        final int[] plan;

        AtLeast(int amount, int[] plan) {
            this.amount = amount;
            this.plan = plan;
        }
    }

    /**
     * 求“用 stock 能凑出的最小金额 v ≥ target”，再对 v 解一次方案。
     *
     * <p>找零由系统凭空铸造，所以不需要对手方库存；只要 v 可达就算成功。
     * 位图一次移位覆盖 64 个金额，10 万上限下也只有二十来次移位。
     */
    static AtLeast solveAtLeast(int target, int[] denominations, int[] stock, int maxTotal) {
        if (target < 0) return null;
        if (target == 0) return new AtLeast(0, new int[denominations.length]);

        long total = 0;
        for (int i = 0; i < denominations.length; i++) {
            total += (long) denominations[i] * stock[i];
        }
        int upper = (int) Math.min(total, maxTotal);
        if (upper < target) return null;

        long[][] prefix = buildPrefix(denominations, stock, upper);
        for (int amount = target; amount <= upper; amount++) {
            if (!reachable(prefix, denominations.length, amount, upper)) {
                continue;
            }
            int[] plan = reconstruct(prefix, denominations, stock, amount, upper);
            if (plan != null) {
                return new AtLeast(amount, plan);
            }
        }
        return null;
    }

    /**
     * 无库存限制时，金额能否用给定（降序）面额阶梯表示。
     *
     * <p>阶梯含 1 时恒为真；不含 1 时用贪心做保守判断——对规范阶梯是精确的，
     * 非规范阶梯可能把“其实可表示”判成不可表示，宁可拒绝交易也不铸造错误零钱。
     */
    static boolean canMint(int amount, List<Integer> ladder) {
        if (amount <= 0) return true;
        int remaining = amount;
        for (int value : ladder) {
            if (value <= 0) continue;
            remaining -= (remaining / value) * value;
            if (remaining == 0) return true;
        }
        return remaining == 0;
    }
}
