package com.steelcloud.industry.item;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import java.util.List;

/**
 * 钢云检测仪：手持并对准任意装置，HUD 上显示该装置的实时数据。
 *
 * <p>本身不存任何状态：准星每 5 tick 打一次探测请求，服务端把 {@link com.steelcloud.industry.content.DiagnosticProvider}
 * 整理好的行发回来，客户端缓存 600 ms。
 */
public class DetectorItem extends Item {
    public DetectorItem(Settings settings) {
        super(settings);
    }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("item.steelcloud-industry.detector.tooltip").formatted(Formatting.GRAY));
    }

    @Override
    public boolean hasGlint(ItemStack stack) {
        return false;
    }
}
