package com.steelcloud.core.impl.content.currency;

import com.steelcloud.core.api.NbtKeys;
import com.steelcloud.core.api.SteelCloudRegistry;
import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.compat.ModCompatService;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import com.steelcloud.core.api.currency.Denomination;
import com.steelcloud.core.impl.SteelCloudCore;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * 彩虹币与钱包的注册点。
 *
 * <p><b>与彩虹市（{@code caihongcity-currency}）的分工</b>：
 * <ul>
 *   <li>彩虹币 id 两边完全一致：{@code caihongcity:chb}。装了彩虹市就复用它的物品，
 *       钢云纪元不再重复注册（重复 id 会直接崩 Registry）。</li>
 *   <li>钱包 id 相似但命名空间不同：钢云纪元是 {@code steelcloud:wallet}，
 *       彩虹市是 {@code caihongcity:wallet}；功能相同、NBT 格式相同，可以同时存在。</li>
 *   <li>「完全重复的部分」优先启用彩虹市：即彩虹币物品本身。</li>
 *   <li>注册与初始化顺序无关：Fabric 不保证两个模组谁先跑 {@code onInitialize}。
 *       若彩虹市已进包但还没注册 {@code caihongcity:chb}，本模组先注册该物品兜底，
 *       彩虹市随后会用 {@code registerOrReuse} 复用；钱包、CurrencySpec、物品栏
 *       无论如何都会注册，不会因为顺序问题缺失。</li>
 * </ul>
 *
 * <p>面额走 NBT（{@link NbtKeys#DENOMINATION}），阶梯见 {@link #LADDER}。
 */
public final class RainbowCurrency {
    /** 彩虹币物品 id（与彩虹市完全相同）。 */
    public static final Identifier CHB_ID = new Identifier("caihongcity", "chb");
    /** 彩虹市提供的钱包 id（只读，不注册）。 */
    public static final Identifier RAINBOW_WALLET_ID = new Identifier("caihongcity", "wallet");
    /** 钢云纪元自己的钱包 id。 */
    public static final Identifier WALLET_ID = SteelCloudRegistry.id("wallet");
    /** 允许的面额阶梯（降序）。 */
    public static final int[] LADDER = {100, 50, 20, 10, 5, 1};

    public static final RegistryKey<ItemGroup> CURRENCY_GROUP_KEY =
            RegistryKey.of(RegistryKeys.ITEM_GROUP, WALLET_ID);

    public static Item CHB;
    public static Item WALLET;
    /** true 表示彩虹币物品来自彩虹市模组。 */
    private static boolean chbFromRainbowCity;

    private RainbowCurrency() {}

    public static void register() {
        ModCompatService compat = SteelCloudServices.get(ModCompatService.class);
        boolean rainbowCityLoaded = compat.isLoaded("caihongcity-currency");

        if (rainbowCityLoaded) {
            CHB = Registries.ITEM.get(CHB_ID);
            chbFromRainbowCity = CHB != Items.AIR;
            if (chbFromRainbowCity) {
                SteelCloudCore.LOGGER.info("彩虹市已安装：复用 {} / {}，钢云纪元不重复注册彩虹币",
                        CHB_ID, RAINBOW_WALLET_ID);
            } else {
                // 彩虹市已进包但还没跑 onInitialize：这里先把物品注册上，
                // 彩虹市那边 registerOrReuse 会复用，不会重复注册崩 Registry。
                CHB = Registry.register(Registries.ITEM, CHB_ID, new Item(new Item.Settings()));
                chbFromRainbowCity = false;
                SteelCloudCore.LOGGER.info(
                        "caihongcity-currency 尚未初始化：钢云纪元先注册 {} 兜底，彩虹市随后复用", CHB_ID);
            }
        } else {
            CHB = Registry.register(Registries.ITEM, CHB_ID, new Item(new Item.Settings()));
            chbFromRainbowCity = false;
            SteelCloudCore.LOGGER.info("彩虹市未安装：钢云纪元自行注册 {} 作为兜底", CHB_ID);
        }

        // 钱包总是注册钢云纪元自己的版本：id 不同，允许与彩虹市钱包并存
        WALLET = SteelCloudRegistry.register(Registries.ITEM, "wallet",
                new SteelWalletItem(new Item.Settings().maxCount(1)));

        CurrencySpec spec = new CurrencySpec(
                CHB_ID,
                Text.translatable("item.caihongcity.chb"),
                "CHB",
                denominations(CHB),
                NbtKeys.DENOMINATION);
        try {
            SteelCloudServices.get(CurrencyService.class).registerCurrency(spec);
        } catch (IllegalStateException e) {
            SteelCloudCore.LOGGER.warn("彩虹币 CurrencySpec 已存在，跳过重复注册：{}", e.getMessage());
        }

        registerItemGroup(spec);
    }

    /** 是否复用了彩虹市的彩虹币物品。 */
    public static boolean isChbFromRainbowCity() {
        return chbFromRainbowCity;
    }

    private static List<Denomination> denominations(Item item) {
        List<Denomination> list = new ArrayList<>();
        for (int value : LADDER) {
            list.add(new Denomination(value, item));
        }
        return list;
    }

    /**
     * 货币标签页：彩虹币按面额各放一份（每份带 CustomModelData，模型会换成对应深浅的贴图），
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
