package com.steelcloud.industry.content;

import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.RecipeType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/** 工业模块的配方类型注册。 */
public final class IndustryRecipes {
    public static final RecipeType<PressingRecipe> PRESSING = Registry.register(
            Registries.RECIPE_TYPE, IndustryContent.id("pressing"),
            new RecipeType<PressingRecipe>() {
                @Override
                public String toString() {
                    return "steelcloud-industry:pressing";
                }
            });

    public static final RecipeSerializer<PressingRecipe> PRESSING_SERIALIZER = Registry.register(
            Registries.RECIPE_SERIALIZER, IndustryContent.id("pressing"),
            new PressingRecipe.Serializer());

    private IndustryRecipes() {}

    public static void register() {
        // 触类初始化：注册发生在字段初始化里
    }
}
