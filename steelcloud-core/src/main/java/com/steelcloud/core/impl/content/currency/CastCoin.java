package com.steelcloud.core.impl.content.currency;

import com.steelcloud.core.api.NbtKeys;
import com.steelcloud.core.api.SteelCloudRegistry;
import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyIds;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import com.steelcloud.core.api.currency.Denomination;
import com.steelcloud.core.impl.SteelCloudCore;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * 钢云铸币与钱包的注册点。
 *
 * <p>铸币 id 是 {@code steelcloud:cast_coin}，完全属于本模组：1.1.2 起不再与彩虹市的
 * {@code caihongcity:chb} 共用 id、也不再检测/复用彩虹市的物品，两个模组各管各的钱。
 * 好处是不再有「谁先初始化谁注册」的顺序问题，坏处是旧存档里已经存在的那批
 * {@code caihongcity:chb} 会变成未注册物品（创造模式存档本来就是拿来测试的，可以直接扔）。
 *
 * <p>面额走 NBT（{@link NbtKeys#DENOMINATION}），阶梯见 {@link #LADDER}；
 * 同面额才堆叠，靠原版 {@code ItemStack.canCombine} 比较 NBT，不需要 mixin。
 */
public final class CastCoin {
    /** 铸币物品 id。 */
    public static final Identifier COIN_ID = CurrencyIds.COIN;
    /** 钱包物品 id。 */
    public static final Identifier WALLET_ID = CurrencyIds.WALLET;
    /** 允许的面额阶梯（降序）。 */
    public static final int[] LADDER = {100, 50, 20, 10, 5, 1};
    /** 货币符号：出现在钱包合计、交易价签等纯文本里。 */
    public static final String SYMBOL = CurrencyIds.SYMBOL;

    public static final RegistryKey<ItemGroup> CURRENCY_GROUP_KEY =
            RegistryKey.of(RegistryKeys.ITEM_GROUP, WALLET_ID);

    public static Item COIN;
    public static Item WALLET;

    private CastCoin() {}

    public static void register() {
        COIN = Registry.register(Registries.ITEM, COIN_ID, new Item(new Item.Settings()));

        WALLET = SteelCloudRegistry.register(Registries.ITEM, "wallet",
                new SteelWalletItem(new Item.Settings().maxCount(1)));

        CurrencySpec spec = new CurrencySpec(
                COIN_ID,
                Text.translatable("item.steelcloud.cast_coin"),
                SYMBOL,
                denominations(COIN),
                NbtKeys.DENOMINATION);
        try {
            SteelCloudServices.get(CurrencyService.class).registerCurrency(spec);
        } catch (IllegalStateException e) {
            SteelCloudCore.LOGGER.warn("铸币 CurrencySpec 已存在，跳过重复注册：{}", e.getMessage());
        }

        registerItemGroup(spec);
        SteelCloudCore.LOGGER.info("钢云铸币已注册：{}（面额 {} 档），钱包 {}", COIN_ID, LADDER.length, WALLET_ID);
    }

    private static List<Denomination> denominations(Item item) {
        List<Denomination> list = new ArrayList<>();
        for (int value : LADDER) {
            list.add(new Denomination(value, item));
        }
        return list;
    }

    /**
     * 货币标签页：铸币按面额各放一份（每份带 CustomModelData，模型会换成对应金属色的贴图），
     * 而不是只放一个「没有面额」的物品——否则创造模式里看只有一个面值。
     */
    private static void registerItemGroup(CurrencySpec spec) {
        ItemGroup group = FabricItemGroup.builder()
                .displayName(Text.translatable("itemGroup.steelcloud.currency"))
                .icon(() -> spec.createStack(LADDER[0], 1))
                .entries((context, entries) -> {
                    for (int value : LADDER) {
                        entries.add(spec.createStack(value, 1));
                    }
                    entries.add(WALLET);
                })
                .build();
        Registry.register(Registries.ITEM_GROUP, CURRENCY_GROUP_KEY, group);
    }
}
