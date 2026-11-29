package com.steelcloud.core.impl.content.currency;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * 钢云纪元的钱包（{@code steelcloud:wallet}）：容量无限的货币容器。
 *
 * <p>与彩虹市的 {@code caihongcity:wallet} 功能相同、NBT 格式相同，
 * 所以两个钱包可以同时存在，里面的东西语义一致：
 * <pre>
 * Contents: [ { currency: "caihongcity:chb", id: "caihongcity:chb", denom: 100, count: 50 } ]
 * </pre>
 *
 * <p>交互：
 * <ul>
 *   <li>另一只手拿着货币 → 全部存入。</li>
 *   <li>潜行 + 右键（另一只手空着）→ 取出面额最大的一叠（最多 64 张）。</li>
 *   <li>普通右键（另一只手空着）→ 聊天栏列出钱包内容与总余额。</li>
 * </ul>
 * 三栏 GUI（存入 / 余额 / 按面额取出）留到界面批次。
 */
public class SteelWalletItem extends net.minecraft.item.Item {
    public static final String CONTENTS = "Contents";
    public static final String CURRENCY = "currency";
    public static final String ID = "id";
    public static final String DENOMINATION = "denom";
    public static final String COUNT = "count";

    public SteelWalletItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack wallet = user.getStackInHand(hand);
        if (world.isClient) {
            return TypedActionResult.success(wallet);
        }

        CurrencyService currencyService = SteelCloudServices.get(CurrencyService.class);
        Hand other = hand == Hand.MAIN_HAND ? Hand.OFF_HAND : Hand.MAIN_HAND;
        ItemStack otherStack = user.getStackInHand(other);

        int deposited = deposit(wallet, otherStack, currencyService);
        if (deposited > 0) {
            user.setStackInHand(other, new ItemStack(Items.AIR));
            user.sendMessage(Text.translatable("item.steelcloud.wallet.deposited", deposited), true);
            return TypedActionResult.success(wallet);
        }

        if (user.isSneaking()) {
            int[] withdrawn = withdrawLargest(wallet, user, other, currencyService);
            if (withdrawn == null) {
                user.sendMessage(Text.translatable("item.steelcloud.wallet.empty"), true);
            } else {
                user.sendMessage(Text.translatable("item.steelcloud.wallet.withdrawn",
                        withdrawn[0], withdrawn[1]), true);
            }
            return TypedActionResult.success(wallet);
        }

        user.sendMessage(Text.translatable("item.steelcloud.wallet.hint", totalValue(wallet)), false);
        List<String> contents = describeContents(wallet);
        if (contents.isEmpty()) {
            user.sendMessage(Text.translatable("item.steelcloud.wallet.empty"), false);
        } else {
            for (String line : contents) {
                user.sendMessage(Text.literal(line), false);
            }
        }
        return TypedActionResult.success(wallet);
    }

    /** 把整叠货币存进钱包，返回实际存入张数；不是货币返回 0。 */
    public static int deposit(ItemStack wallet, ItemStack currency, CurrencyService currencyService) {
        if (wallet == null || currency == null || currency.isEmpty() || wallet == currency) {
            return 0;
        }
        for (CurrencySpec spec : currencyService.getAllCurrencies()) {
            int value = spec.denominationValueOf(currency);
            if (value <= 0) continue;
            int count = currency.getCount();
            deposit(wallet, spec.id(), Registries.ITEM.getId(currency.getItem()), value, count);
            return count;
        }
        return 0;
    }

    public static void deposit(ItemStack wallet, Identifier currencyId, Identifier itemId,
                               int denomination, int count) {
        if (count <= 0) return;
        NbtCompound nbt = wallet.getOrCreateNbt();
        NbtList list = nbt.getList(CONTENTS, NbtList.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            NbtCompound entry = list.getCompound(i);
            if (entry.getString(CURRENCY).equals(currencyId.toString())
                    && entry.getString(ID).equals(itemId.toString())
                    && entry.getInt(DENOMINATION) == denomination) {
                entry.putInt(COUNT, entry.getInt(COUNT) + count);
                nbt.put(CONTENTS, list);
                return;
            }
        }
        NbtCompound entry = new NbtCompound();
        entry.putString(CURRENCY, currencyId.toString());
        entry.putString(ID, itemId.toString());
        entry.putInt(DENOMINATION, denomination);
        entry.putInt(COUNT, count);
        list.add(entry);
        nbt.put(CONTENTS, list);
    }

    /**
     * 取出面额最大的一叠（最多 64 张），放进玩家空着的那只手，塞不下就掉在脚下。
     * 返回 {张数, 面额}，钱包为空返回 null。
     */
    public static int[] withdrawLargest(ItemStack wallet, PlayerEntity user, Hand targetHand,
                                        CurrencyService currencyService) {
        NbtCompound nbt = wallet.getNbt();
        if (nbt == null || !nbt.contains(CONTENTS)) return null;
        NbtList list = nbt.getList(CONTENTS, NbtList.COMPOUND_TYPE);

        int bestIndex = -1;
        int bestDenom = 0;
        CurrencySpec bestSpec = null;
        for (int i = 0; i < list.size(); i++) {
            NbtCompound candidate = list.getCompound(i);
            int denom = candidate.getInt(DENOMINATION);
            if (denom <= bestDenom) continue;

            // 旧数据可能没有 currency 字段：此时用 id 反查货币（彩虹币的货币 id 与物品 id 相同），
            // 绝不能拿 null 去查 CurrencyService（ConcurrentHashMap 会直接抛 NPE）。
            Identifier currencyId = Identifier.tryParse(candidate.getString(CURRENCY));
            if (currencyId == null) {
                currencyId = Identifier.tryParse(candidate.getString(ID));
            }
            if (currencyId == null) continue;

            CurrencySpec spec = currencyService.getCurrency(currencyId).orElse(null);
            // 未注册的货币、或不在该货币阶梯内的面额一律跳过：createStack 对未知面额会抛异常
            if (spec == null || spec.itemOf(denom) == null) continue;

            bestDenom = denom;
            bestIndex = i;
            bestSpec = spec;
        }
        if (bestIndex < 0 || bestSpec == null) return null;

        NbtCompound entry = list.getCompound(bestIndex);

        int available = entry.getInt(COUNT);
        int take = Math.min(available, Math.max(1, bestSpec.itemOf(bestDenom).getMaxCount()));
        if (available == take) {
            list.remove(bestIndex);
        } else {
            entry.putInt(COUNT, available - take);
        }
        nbt.put(CONTENTS, list);

        ItemStack stack = bestSpec.createStack(bestDenom, take);
        ItemStack handStack = user.getStackInHand(targetHand);
        if (handStack.isEmpty()) {
            user.setStackInHand(targetHand, stack);
        } else {
            user.getInventory().offerOrDrop(stack);
        }
        return new int[]{take, bestDenom};
    }

    public static long totalValue(ItemStack wallet) {
        long total = 0L;
        for (NbtCompound entry : entries(wallet)) {
            total += (long) entry.getInt(COUNT) * entry.getInt(DENOMINATION);
        }
        return total;
    }

    public static List<String> describeContents(ItemStack wallet) {
        List<String> lines = new ArrayList<>();
        for (NbtCompound entry : entries(wallet)) {
            lines.add(entry.getString(ID) + "  面额 " + entry.getInt(DENOMINATION)
                    + " × " + entry.getInt(COUNT) + " 张");
        }
        return lines;
    }

    public static int countOf(ItemStack wallet, Identifier currencyId, int denomination) {
        for (NbtCompound entry : entries(wallet)) {
            if (entry.getString(CURRENCY).equals(currencyId.toString())
                    && entry.getInt(DENOMINATION) == denomination) {
                return entry.getInt(COUNT);
            }
        }
        return 0;
    }

    private static List<NbtCompound> entries(ItemStack wallet) {
        List<NbtCompound> result = new ArrayList<>();
        NbtCompound nbt = wallet == null ? null : wallet.getNbt();
        if (nbt == null || !nbt.contains(CONTENTS)) return result;
        NbtList list = nbt.getList(CONTENTS, NbtList.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            result.add(list.getCompound(i));
        }
        return result;
    }
}
