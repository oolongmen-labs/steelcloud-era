package com.steelcloud.survival.content;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.EnchantmentLevelEntry;
import net.minecraft.item.EnchantedBookItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 随机附魔书：右键变成一本随机附魔书，品阶决定这次“附魔等级”（附魔台的经验等级口径）。
 *
 * <ul>
 *   <li>一阶：5–19（大致等于生物自然装备上会出现的附魔等级）</li>
 *   <li>二阶：20–29</li>
 *   <li>三阶：30–39（经验修补落在这个区间，需要允许宝藏附魔）</li>
 * </ul>
 *
 * <p>等级不写死在物品 id 里，而是存在 NBT {@code Tier}（1–3），没有则按一阶处理；
 * 这样后续加掉落、合成或兑换时只要改 NBT。
 */
public class RandomEnchantBookItem extends Item {
    public static final String TIER_KEY = "Tier";
    public static final int MIN_TIER = 1;
    public static final int MAX_TIER = 3;

    public RandomEnchantBookItem(Settings settings) {
        super(settings);
    }

    public static ItemStack withTier(ItemStack stack, int tier) {
        int clamped = Math.max(MIN_TIER, Math.min(MAX_TIER, tier));
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putInt(TIER_KEY, clamped);
        return stack;
    }

    public static ItemStack create(int tier) {
        return withTier(new ItemStack(SteelCloudSurvivalItems.RANDOM_ENCHANT_BOOK), tier);
    }

    public static int tierOf(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(TIER_KEY)) {
            return MIN_TIER;
        }
        return Math.max(MIN_TIER, Math.min(MAX_TIER, nbt.getInt(TIER_KEY)));
    }

    /** 该品阶对应的附魔等级下限/上限（闭区间）。 */
    public static int minPower(int tier) {
        return switch (tier) {
            case 2 -> 20;
            case 3 -> 30;
            default -> 5;
        };
    }

    public static int maxPower(int tier) {
        return switch (tier) {
            case 2 -> 29;
            case 3 -> 39;
            default -> 19;
        };
    }

    /** 用附魔台的算法随机一本书；允许宝藏附魔，所以三阶有可能出经验修补。 */
    public static ItemStack rollBook(Random random, int tier) {
        int power = minPower(tier) + random.nextInt(maxPower(tier) - minPower(tier) + 1);
        List<EnchantmentLevelEntry> candidates = EnchantmentHelper.generateEnchantments(
                random, new ItemStack(Items.BOOK), power, true);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        if (!candidates.isEmpty()) {
            EnchantedBookItem.addEnchantment(book, candidates.get(random.nextInt(candidates.size())));
        }
        return book;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, net.minecraft.entity.player.PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            return TypedActionResult.success(stack);
        }
        int tier = tierOf(stack);
        ItemStack book = rollBook(world.getRandom(), tier);
        user.setStackInHand(hand, book);
        world.playSound(null, user.getBlockPos(), SoundEvents.ITEM_BOOK_PAGE_TURN,
                SoundCategory.PLAYERS, 0.8f, 1.0f);
        return TypedActionResult.success(book);
    }

    @Override
    public String getTranslationKey(ItemStack stack) {
        return "item.steelcloud.random_enchant_book.t" + tierOf(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        int tier = tierOf(stack);
        tooltip.add(Text.translatable("item.steelcloud.random_enchant_book.tooltip.t" + tier)
                .formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("item.steelcloud.random_enchant_book.tooltip.hint")
                .formatted(Formatting.DARK_GRAY));
    }
}
