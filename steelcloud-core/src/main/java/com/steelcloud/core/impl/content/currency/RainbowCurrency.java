package com.steelcloud.core.impl.content.currency;

import com.steelcloud.core.api.NbtKeys;
import com.steelcloud.core.api.SteelCloudRegistry;
import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.compat.ModCompatService;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import com.steelcloud.core.api.currency.Denomination;
import com.steelcloud.core.impl.SteelCloudCore;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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
 * </ul>
 *
 * <p><b>初始化顺序</b>：Fabric 不保证模组初始化顺序。如果钢云纪元先初始化，此时
 * 彩虹市的 {@code caihongcity:chb} 还没注册，{@code Registries.ITEM.get} 会返回 AIR。
 * 旧实现在这里直接 {@code return}，会把钱包注册、物品组注册和 {@code CurrencySpec}
 * 一起吞掉（钱包没了、彩虹币在钢云经济里恒为 0）。现在改为：
 * <ul>
 *   <li>钱包与物品组无论顺序都在本方法内照常注册；</li>
 *   <li>物品暂时取不到时，把「绑定彩虹币物品 + 注册 CurrencySpec」推迟到
 *       {@code SERVER_STARTING}（此时所有模组的 {@code onInitialize} 都已完成）。</li>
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

        // 钱包总是注册钢云纪元自己的版本：id 不同，允许与彩虹市钱包并存。
        // 它不依赖彩虹币物品，无论初始化顺序如何都必须注册。
        WALLET = SteelCloudRegistry.register(Registries.ITEM, "wallet",
                new SteelWalletItem(new Item.Settings().maxCount(1)));

        if (rainbowCityLoaded) {
            CHB = Registries.ITEM.get(CHB_ID);
            chbFromRainbowCity = true;
            if (CHB != Items.AIR) {
                SteelCloudCore.LOGGER.info("彩虹市已安装：复用 {} / {}，钢云纪元不重复注册彩虹币",
                        CHB_ID, RAINBOW_WALLET_ID);
                registerSpec(CHB);
            } else {
                // 顺序倒置：彩虹市还没跑到注册物品这一步。物品归彩虹市注册，
                // 这里把绑定与 CurrencySpec 注册推迟到 SERVER_STARTING，绝不提前 return。
                SteelCloudCore.LOGGER.info(
                        "彩虹市已安装但 {} 尚未注册（初始化顺序倒置），延迟到服务端启动再绑定货币",
                        CHB_ID);
                ServerLifecycleEvents.SERVER_STARTING.register(server -> bindDeferredRainbowCityItem());
            }
        } else {
            CHB = Registry.register(Registries.ITEM, CHB_ID, new Item(new Item.Settings()));
            chbFromRainbowCity = false;
            SteelCloudCore.LOGGER.info("彩虹市未安装：钢云纪元自行注册 {} 作为兜底", CHB_ID);
            registerSpec(CHB);
        }

        registerItemGroup();
    }

    /** 是否复用了彩虹市的彩虹币物品。 */
    public static boolean isChbFromRainbowCity() {
        return chbFromRainbowCity;
    }

    /**
     * 初始化顺序倒置时的补绑定：此时所有模组都已初始化完，较晚注册的 {@code caihongcity:chb}
     * 一定已经进了注册表。物品本身不能在这里补注册（注册表已冻结），只能复用。
     */
    private static void bindDeferredRainbowCityItem() {
        if (CHB != null && CHB != Items.AIR) {
            return;
        }
        Item item = Registries.ITEM.get(CHB_ID);
        if (item == Items.AIR) {
            SteelCloudCore.LOGGER.error(
                    "彩虹市已加载，但服务端启动时仍找不到物品 {}，彩虹币不可用（请检查彩虹市是否加载失败）",
                    CHB_ID);
            return;
        }
        CHB = item;
        registerSpec(item);
        SteelCloudCore.LOGGER.info("已绑定彩虹市提供的 {}，并补注册货币定义", CHB_ID);
    }

    /**
     * 注册彩虹币的 {@link CurrencySpec}。已注册过（例如彩虹市在它自己的
     * {@code SERVER_STARTING} 兜底里先补了）就不重复注册，也不打噪音日志。
     */
    private static void registerSpec(Item item) {
        CurrencyService service = SteelCloudServices.get(CurrencyService.class);
        if (service.getCurrency(CHB_ID).isPresent()) {
            return;
        }
        CurrencySpec spec = new CurrencySpec(
                CHB_ID,
                Text.translatable("item.caihongcity.chb"),
                "CHB",
                denominations(item),
                NbtKeys.DENOMINATION);
        try {
            service.registerCurrency(spec);
        } catch (IllegalStateException e) {
            SteelCloudCore.LOGGER.warn("彩虹币 CurrencySpec 已存在，跳过重复注册：{}", e.getMessage());
        }
    }

    private static List<Denomination> denominations(Item item) {
        List<Denomination> list = new ArrayList<>();
        for (int value : LADDER) {
            list.add(new Denomination(value, item));
        }
        return list;
    }

    /**
     * 物品组里的“一张默认面额彩虹币”。必须带 NBT 面额：直接 {@code entries.add(CHB)}
     * 得到的是没有 {@code Denomination} 的物品栈，按 0 面额处理，等于摆了个废币。
     */
    private static ItemStack coinStack() {
        if (CHB == null || CHB == Items.AIR) {
            return ItemStack.EMPTY;
        }
        CurrencySpec spec = SteelCloudServices.find(CurrencyService.class)
                .flatMap(service -> service.getCurrency(CHB_ID))
                .orElse(null);
        if (spec == null) {
            return new ItemStack(CHB);
        }
        return spec.createStack(LADDER[0], 1);
    }

    private static ItemStack iconStack() {
        ItemStack coin = coinStack();
        return coin.isEmpty() ? new ItemStack(WALLET) : coin;
    }

    private static void registerItemGroup() {
        ItemGroup group = FabricItemGroup.builder()
                .displayName(Text.translatable("itemGroup.steelcloud.currency"))
                .icon(RainbowCurrency::iconStack)
                .entries((context, entries) -> {
                    ItemStack coin = coinStack();
                    if (!coin.isEmpty()) {
                        entries.add(coin);
                    }
                    entries.add(WALLET);
                })
                .build();
        Registry.register(Registries.ITEM_GROUP, CURRENCY_GROUP_KEY, group);
    }
}
