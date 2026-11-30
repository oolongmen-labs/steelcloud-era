package com.steelcloud.society.content;

import com.steelcloud.core.api.society.CompanyService;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import java.util.List;

import java.util.UUID;

/**
 * 营业执照：NBT 只有 CompanyId，右键打开公司设置面板（当前为占位提示）；
 * 只有所有者能进设置，非所有者只读展示。
 */
public class BusinessLicenseItem extends Item {
    public static final String COMPANY_ID = "CompanyId";
    /** 冗余存一份企业名：客户端拿不到服务端账本，提示框只能读物品自己的 NBT。 */
    public static final String COMPANY_NAME = "CompanyName";

    public BusinessLicenseItem(Settings settings) {
        super(settings);
    }

    public static ItemStack forCompany(UUID companyId) {
        return forCompany(companyId, null);
    }

    public static ItemStack forCompany(UUID companyId, String companyName) {
        ItemStack stack = new ItemStack(SocietyContent.BUSINESS_LICENSE);
        stack.getOrCreateNbt().putString(COMPANY_ID, companyId.toString());
        if (companyName != null && !companyName.isEmpty()) {
            stack.getOrCreateNbt().putString(COMPANY_NAME, companyName);
        }
        return stack;
    }

    public static String companyNameOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) {
            return null;
        }
        String name = stack.getNbt().getString(COMPANY_NAME);
        return name.isEmpty() ? null : name;
    }

    /** 把 NBT 里的企业名刷新成账本里的最新名字（服务端调用，改名后旧执照不会一直显示老名字）。 */
    public static void refreshCompanyName(ServerPlayerEntity player, ItemStack stack, String currentName) {
        if (currentName == null || currentName.equals(companyNameOf(stack))) {
            return;
        }
        stack.getOrCreateNbt().putString(COMPANY_NAME, currentName);
        player.getInventory().markDirty();
        player.playerScreenHandler.syncState();
    }

    /** 提示框：显示归属企业名 + 企业 ID。 */
    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context) {
        UUID id = companyIdOf(stack);
        if (id == null) {
            tooltip.add(Text.translatable("item.steelcloud-society.business_license.none")
                    .formatted(Formatting.DARK_GRAY));
            return;
        }
        String name = companyNameOf(stack);
        tooltip.add(Text.translatable("item.steelcloud-society.business_license.company",
                name == null ? id.toString() : name).formatted(Formatting.GOLD));
        tooltip.add(Text.translatable("item.steelcloud-society.business_license.id", id.toString())
                .formatted(Formatting.DARK_GRAY));
    }

    public static UUID companyIdOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) {
            return null;
        }
        try {
            return UUID.fromString(stack.getNbt().getString(COMPANY_ID));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            return TypedActionResult.success(stack);
        }
        openPanel((ServerPlayerEntity) user, stack);
        return TypedActionResult.success(stack);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        if (context.getPlayer() instanceof ServerPlayerEntity player) {
            openPanel(player, context.getStack());
            return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    private static void openPanel(ServerPlayerEntity player, ItemStack stack) {
        UUID companyId = companyIdOf(stack);
        if (companyId == null) {
            player.sendMessage(Text.translatable("item.steelcloud-society.business_license.invalid"), true);
            return;
        }
        CompanyService companies = com.steelcloud.core.api.SteelCloudServices.get(CompanyService.class);
        var record = companies.get(companyId).orElse(null);
        if (record == null) {
            player.sendMessage(Text.translatable("item.steelcloud-society.business_license.invalid"), true);
            return;
        }
        refreshCompanyName(player, stack, record.name());
        // 面板交给客户端渲染（服务端只发数据，不信任客户端）
        com.steelcloud.society.net.SocietyNet.sendOpenLicense(player, record.id(), record.name(),
                record.assets(), com.steelcloud.society.impl.CompanyAccess.canOperate(player, record));
    }

    public static boolean isLicenseOf(ItemStack stack, UUID companyId) {
        return companyId.equals(companyIdOf(stack));
    }

    public static Identifier itemId() {
        return new Identifier("steelcloud-society", "business_license");
    }
}
