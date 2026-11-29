package com.steelcloud.society.content;

import com.steelcloud.core.api.society.CompanyService;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * 营业执照：NBT 只有 CompanyId，右键打开公司设置面板（当前为占位提示）；
 * 只有所有者能进设置，非所有者只读展示。
 */
public class BusinessLicenseItem extends Item {
    public static final String COMPANY_ID = "CompanyId";

    public BusinessLicenseItem(Settings settings) {
        super(settings);
    }

    public static ItemStack forCompany(UUID companyId) {
        ItemStack stack = new ItemStack(SocietyContent.BUSINESS_LICENSE);
        stack.getOrCreateNbt().putString(COMPANY_ID, companyId.toString());
        return stack;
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
        if (!record.owner().equals(player.getUuid())) {
            player.sendMessage(Text.translatable("item.steelcloud-society.business_license.readonly",
                    record.name(), record.assets()), false);
            return;
        }
        player.sendMessage(Text.translatable("item.steelcloud-society.business_license.panel",
                record.name(), record.assets()), false);
    }

    public static boolean isLicenseOf(ItemStack stack, UUID companyId) {
        return companyId.equals(companyIdOf(stack));
    }

    public static Identifier itemId() {
        return new Identifier("steelcloud-society", "business_license");
    }
}
