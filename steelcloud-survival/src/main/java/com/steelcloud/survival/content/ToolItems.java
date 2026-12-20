package com.steelcloud.survival.content;

import com.steelcloud.core.api.SteelCloudRegistry;
import com.steelcloud.core.impl.content.materials.AluminumMaterials;
import com.steelcloud.core.impl.content.materials.SteelCloudMaterials;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroupEntries;
import net.minecraft.item.AxeItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ShovelItem;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterial;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;

import java.util.ArrayList;
import java.util.List;

/**
 * 六套原材料的武器与工具：竹纤维、竹合金、铝合金、石英、钢、烧钢。
 *
 * <p>0.1.0 只做了盔甲，材料拿到手却没有能用的家伙（问题⑨）。这里按「材质越硬，
 * 挖掘等级越高、越耐用」的思路补齐剑、镐、斧、锹、锄，数值见下表：
 *
 * <pre>
 * 材质          耐久   速度  攻击加成  挖掘等级  附魔  修理材料
 * 竹纤维         120   2.5     +0.0       0(木)     15   bamboo_fiber
 * 竹合金         320   6.5     +1.5       2(铁)     14   bamboo_alloy_ingot
 * 铝合金         260   7.0     +1.0       2(铁)     16   aluminum_alloy_ingot
 * 石英           190   7.5     +2.0       2(铁)     20   minecraft:quartz
 * 钢             780   8.0     +2.5       3(钻)     12   steel_ingot
 * 烧钢          1500   8.5     +3.0       4(下界)   12   scorched_steel_ingot
 * </pre>
 *
 * <p>和盔甲一样，材质对象要等到 {@link #register()} 里、依赖物品就绪之后再构造：
 * 入口执行顺序在客户端和服务端并不一致，静态初始化阶段拿 Ingredient 会拿到 null。
 */
public final class ToolItems {
    /** 五个工具后缀，顺序也是创造栏里的展示顺序：剑、镐、斧、锹、锄。 */
    public static final String[] KINDS = {"sword", "pickaxe", "axe", "shovel", "hoe"};

    public static final List<Item> REGISTERED = new ArrayList<>();

    private static boolean registered;

    private ToolItems() {}

    public static void addToGroup(FabricItemGroupEntries entries) {
        REGISTERED.forEach(entries::add);
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        com.steelcloud.core.impl.content.materials.SteelCloudMaterials.register();
        com.steelcloud.core.impl.content.materials.AluminumMaterials.register();
        BambooMaterials.register();

        set("bamboo_fiber", material("bamboo_fiber", 120, 2.5f, 0.0f, 0, 15,
                Ingredient.ofItems(BambooMaterials.BAMBOO_FIBER)));
        set("bamboo_alloy", material("bamboo_alloy", 320, 6.5f, 1.5f, 2, 14,
                Ingredient.ofItems(BambooMaterials.BAMBOO_ALLOY_INGOT)));
        set("aluminum_alloy", material("aluminum_alloy", 260, 7.0f, 1.0f, 2, 16,
                Ingredient.ofItems(AluminumMaterials.ALUMINUM_ALLOY_INGOT)));
        set("quartz", material("quartz", 190, 7.5f, 2.0f, 2, 20,
                Ingredient.ofItems(Items.QUARTZ)));
        set("steel", material("steel", 780, 8.0f, 2.5f, 3, 12,
                Ingredient.ofItems(SteelCloudMaterials.STEEL_INGOT)));
        set("scorched_steel", material("scorched_steel", 1500, 8.5f, 3.0f, 4, 12,
                Ingredient.ofItems(SteelCloudMaterials.SCORCHED_STEEL_INGOT)));
    }

    private static void set(String materialName, ToolMaterial material) {
        register("sword", materialName, new SwordItem(material, 3, -2.4f, new Item.Settings()));
        register("pickaxe", materialName, new PickaxeItem(material, 1, -2.8f, new Item.Settings()));
        register("axe", materialName, new AxeItem(material, 6.0f, -3.2f, new Item.Settings()));
        register("shovel", materialName, new ShovelItem(material, 1.5f, -3.0f, new Item.Settings()));
        register("hoe", materialName, new HoeItem(material, -1, -2.0f, new Item.Settings()));
    }

    private static void register(String kind, String materialName, Item item) {
        REGISTERED.add(SteelCloudRegistry.register(Registries.ITEM, materialName + "_" + kind, item));
    }

    private static ToolMaterial material(String name, int durability, float miningSpeed, float attackDamage,
                                         int miningLevel, int enchantability, Ingredient repair) {
        return new SimpleToolMaterial(name, durability, miningSpeed, attackDamage, miningLevel,
                enchantability, repair);
    }

    /** 一套通用工具材质；修理材料由调用方给（与原版「用自身锭修」的习惯一致）。 */
    static final class SimpleToolMaterial implements ToolMaterial {
        private final String name;
        private final int durability;
        private final float miningSpeed;
        private final float attackDamage;
        private final int miningLevel;
        private final int enchantability;
        private final Ingredient repair;

        SimpleToolMaterial(String name, int durability, float miningSpeed, float attackDamage,
                           int miningLevel, int enchantability, Ingredient repair) {
            this.name = name;
            this.durability = durability;
            this.miningSpeed = miningSpeed;
            this.attackDamage = attackDamage;
            this.miningLevel = miningLevel;
            this.enchantability = enchantability;
            this.repair = repair;
        }

        @Override
        public int getDurability() {
            return durability;
        }

        @Override
        public float getMiningSpeedMultiplier() {
            return miningSpeed;
        }

        @Override
        public float getAttackDamage() {
            return attackDamage;
        }

        @Override
        public int getMiningLevel() {
            return miningLevel;
        }

        @Override
        public int getEnchantability() {
            return enchantability;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return repair;
        }

        @Override
        public String toString() {
            return "steelcloud:" + name;
        }
    }

    /** 方便外部（创造栏、测试）按名字取物品。 */
    public static Item get(String materialName, String kind) {
        var id = SteelCloudRegistry.id(materialName + "_" + kind);
        return Registries.ITEM.containsId(id) ? Registries.ITEM.get(id) : Items.AIR;
    }

    public static ItemStack stack(String materialName, String kind) {
        return new ItemStack(get(materialName, kind));
    }
}
