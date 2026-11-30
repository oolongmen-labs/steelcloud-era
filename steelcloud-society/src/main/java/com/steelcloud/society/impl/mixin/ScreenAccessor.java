package com.steelcloud.society.impl.mixin;

import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 原版 {@link Screen#addDrawableChild} 是 protected，物品栏按钮要往里加控件。 */
@Mixin(Screen.class)
public interface ScreenAccessor {
    @Invoker("addDrawableChild")
    Element steelcloud$addDrawableChild(Element element);
}
