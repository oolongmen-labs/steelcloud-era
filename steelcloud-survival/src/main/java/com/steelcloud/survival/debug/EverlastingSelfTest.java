package com.steelcloud.survival.debug;

import com.steelcloud.survival.SteelCloudSurvival;

import com.steelcloud.survival.enchant.EverlastingState;
import com.steelcloud.survival.enchant.SteelCloudEnchantments;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * 「永存」的服务端自检：`-Dsteelcloud.selftest=true` 打开，起服后跑一遍再关服。
 *
 * <p>只验证服务端就能验证的部分（注册、诅咒/宝藏标记、耐久打光不销毁、锁定后的属性与挖掘速度、
 * 耐久条颜色、说明行、修到 1/3 解锁）。客户端侧的视觉效果仍需实机确认。
 */
public final class EverlastingSelfTest {

    private static final List<String> RESULTS = new ArrayList<>();
    private static int failures;

    private EverlastingSelfTest() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(EverlastingSelfTest::run);
    }

    private static void run(MinecraftServer server) {
        SteelCloudSurvival.LOGGER.info("[selftest] starting everlasting checks");
        try {
            checkEnchantment();
            checkBreakSuppressed(server);
            checkUnlock();
        } catch (Throwable t) {
            SteelCloudSurvival.LOGGER.error("[selftest] everlasting crashed", t);
            failures++;
        }
        for (String line : RESULTS) {
            SteelCloudSurvival.LOGGER.info("[selftest] {}", line);
        }
        SteelCloudSurvival.LOGGER.info("[selftest] everlasting done, failures={}", failures);
        server.stop(false);
    }

    private static void checkEnchantment() {
        Enchantment ench = SteelCloudEnchantments.everlasting();
        expect("registered", ench != null);
        if (ench == null) {
            return;
        }
        expect("id=bottlecapmod:everlasting", ench.getTranslationKey().equals("enchantment.bottlecapmod.everlasting"));
        expect("curse", ench.isCursed());
        expect("treasure", ench.isTreasure());
        expect("maxLevel=1", ench.getMaxLevel() == 1);
        expect("cost 25/75", ench.getMinPower(1) == 25 && ench.getMaxPower(1) == 75);
        expect("sword acceptable", ench.isAcceptableItem(new ItemStack(Items.DIAMOND_SWORD)));
        expect("elytra rejected", !ench.isAcceptableItem(new ItemStack(Items.ELYTRA)));
    }

    private static void checkBreakSuppressed(MinecraftServer server) {
        Enchantment ench = SteelCloudEnchantments.everlasting();
        if (ench == null) {
            return;
        }
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.addEnchantment(ench, 1);
        int max = stack.getMaxDamage();
        stack.setDamage(max - 1);
        boolean broke;
        try {
            broke = stack.damage(1, server.getOverworld().getRandom(), null);
        } catch (Throwable t) {
            SteelCloudSurvival.LOGGER.error("[selftest] damage() threw", t);
            expect("damage() throws", false);
            return;
        }
        expect("not destroyed", !broke && !stack.isEmpty());
        expect("pinned at 1", stack.getMaxDamage() - stack.getDamage() == 1);
        expect("locked", EverlastingState.isLocked(stack));
        expect("no attributes", stack.getAttributeModifiers(EquipmentSlot.MAINHAND).isEmpty());
        expect("hand speed", stack.getMiningSpeedMultiplier(Blocks.STONE.getDefaultState()) == 1.0F);
        expect("grey bar", stack.getItemBarColor() == 0x555555);
        List<Text> tooltip = stack.getTooltip(null, TooltipContext.BASIC);
        boolean hasLine = tooltip.stream()
                .anyMatch(t -> t.getString().contains("Everlasting") || t.getString().contains("永存"));
        expect("tooltip line", hasLine);
        expect("use blocked", stack.use(server.getOverworld(), null, net.minecraft.util.Hand.MAIN_HAND).getResult()
                == net.minecraft.util.ActionResult.PASS);
    }

    private static void checkUnlock() {
        Enchantment ench = SteelCloudEnchantments.everlasting();
        if (ench == null) {
            return;
        }
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.addEnchantment(ench, 1);
        int max = stack.getMaxDamage();
        EverlastingState.trigger(stack);
        expect("triggered locked", EverlastingState.isLocked(stack));
        // 修到刚好 1/3：应当解锁
        stack.setDamage(max - EverlastingState.unlockAt(max));
        expect("unlocked at 1/3", !EverlastingState.isLocked(stack));
        expect("tag cleared", stack.getNbt() == null || !stack.getNbt().getBoolean(EverlastingState.TAG_LOCK));
    }

    private static void expect(String what, boolean ok) {
        RESULTS.add((ok ? "OK   " : "FAIL ") + what);
        if (!ok) {
            failures++;
        }
    }
}