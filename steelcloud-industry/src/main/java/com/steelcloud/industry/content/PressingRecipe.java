package com.steelcloud.industry.content;

import com.google.gson.JsonObject;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.JsonHelper;
import net.minecraft.world.World;

/**
 * 液压机配方：{@code steelcloud-industry:pressing}。
 *
 * <pre>
 * {
 *   "type": "steelcloud-industry:pressing",
 *   "ingredient": { "item": "minecraft:iron_ingot" },
 *   "result": { "item": "steelcloud-core:steel_plate" },
 *   "energy_kj": 50,
 *   "ticks": 20
 * }
 * </pre>
 */
public class PressingRecipe implements Recipe<SimpleInventory> {
    private final Identifier id;
    private final Ingredient ingredient;
    private final ItemStack result;
    private final int energyKj;
    private final int ticks;

    public PressingRecipe(Identifier id, Ingredient ingredient, ItemStack result, int energyKj, int ticks) {
        this.id = id;
        this.ingredient = ingredient;
        this.result = result;
        this.energyKj = Math.max(1, energyKj);
        this.ticks = Math.max(1, ticks);
    }

    public Ingredient getIngredient() {
        return ingredient;
    }

    public int getEnergyKj() {
        return energyKj;
    }

    public int getTicks() {
        return ticks;
    }

    @Override
    public boolean matches(SimpleInventory inventory, World world) {
        return ingredient.test(inventory.getStack(0));
    }

    @Override
    public ItemStack craft(SimpleInventory inventory, DynamicRegistryManager registryManager) {
        return result.copy();
    }

    @Override
    public boolean fits(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getOutput(DynamicRegistryManager registryManager) {
        return result;
    }

    @Override
    public Identifier getId() {
        return id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return IndustryRecipes.PRESSING_SERIALIZER;
    }

    @Override
    public RecipeType<?> getType() {
        return IndustryRecipes.PRESSING;
    }

    public static class Serializer implements RecipeSerializer<PressingRecipe> {
        @Override
        public PressingRecipe read(Identifier id, JsonObject json) {
            Ingredient ingredient = Ingredient.fromJson(JsonHelper.getObject(json, "ingredient"));
            ItemStack result = ShapedRecipe.outputFromJson(JsonHelper.getObject(json, "result"));
            int energy = JsonHelper.getInt(json, "energy_kj", 50);
            int ticks = JsonHelper.getInt(json, "ticks", 20);
            return new PressingRecipe(id, ingredient, result, energy, ticks);
        }

        @Override
        public PressingRecipe read(Identifier id, PacketByteBuf buf) {
            Ingredient ingredient = Ingredient.fromPacket(buf);
            ItemStack result = buf.readItemStack();
            int energy = buf.readVarInt();
            int ticks = buf.readVarInt();
            return new PressingRecipe(id, ingredient, result, energy, ticks);
        }

        @Override
        public void write(PacketByteBuf buf, PressingRecipe recipe) {
            recipe.ingredient.write(buf);
            buf.writeItemStack(recipe.result);
            buf.writeVarInt(recipe.energyKj);
            buf.writeVarInt(recipe.ticks);
        }
    }
}
