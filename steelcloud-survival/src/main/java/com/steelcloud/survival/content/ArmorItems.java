package com.steelcloud.survival.content;

import com.steelcloud.core.api.SteelCloudRegistry;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroupEntries;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

/**
 * Phase A 盔甲：竹纤维、竹合金、石英、铝合金，以及两种防护服；
 * 另外在未安装 VanillaBackport 时补注册原版命名空间的铜盔甲。
 */
public final class ArmorItems {
    public static final String VANILLA_BACKPORT_ID = "vanillabackport";

    // 这些材料不能写成 static final：它们依赖 BambooMaterials 与 core 的材料物品，
    // 而模组入口的执行顺序在客户端和服务端并不一致（客户端上出现过 survival 先于 core 初始化）。
    // 在类初始化阶段构造 Ingredient 会拿到 null 物品并直接抛 NPE，
    // 因此统一推迟到 register() 里、依赖物品就绪之后再构造。
    public static ArmorMaterial BAMBOO_FIBER;
    public static ArmorMaterial BAMBOO_ALLOY;
    public static ArmorMaterial ALUMINUM_ALLOY;
    public static ArmorMaterial QUARTZ;
    public static ArmorMaterial COPPER;
    public static ArmorMaterial PROTECTION_SUIT;
    public static ArmorMaterial SCORCHED_SUIT;

    private static ArmorMaterial quartzMaterial() {
        // 石英盔甲耐久按文档给死的绝对值：头盔 180 / 胸甲 250 / 护腿 240 / 靴子 210
        EnumMap<ArmorItem.Type, Integer> exact = new EnumMap<>(ArmorItem.Type.class);
        exact.put(ArmorItem.Type.HELMET, 180);
        exact.put(ArmorItem.Type.CHESTPLATE, 250);
        exact.put(ArmorItem.Type.LEGGINGS, 240);
        exact.put(ArmorItem.Type.BOOTS, 210);
        return material("quartz", 2, 6, 5, 2, 33.0f, 9,
                SoundEvents.ITEM_ARMOR_EQUIP_GENERIC, 0.0f, Ingredient.ofItems(Items.QUARTZ), exact);
    }

    private static boolean registered;

    private static final List<Item> REGISTERED = new ArrayList<>();

    private ArmorItems() {}

    public static void addToGroup(FabricItemGroupEntries entries) {
        REGISTERED.forEach(entries::add);
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 入口顺序不可依赖：先确保 core 的共享材料与本地竹系材料已注册。
        // 两边的 register() 都有幂等保护，重复调用是安全的。
        com.steelcloud.core.impl.content.materials.SteelCloudMaterials.register();
        BambooMaterials.register();

        BAMBOO_FIBER = material("bamboo_fiber", 2, 4, 3, 1, 11.0f * 0.9f, 8,
                SoundEvents.ITEM_ARMOR_EQUIP_GENERIC, 0.0f, Ingredient.ofItems(BambooMaterials.BAMBOO_FIBER));
        BAMBOO_ALLOY = material("bamboo_alloy", 3, 8, 6, 3, 33.0f * 1.15f, 10,
                SoundEvents.ITEM_ARMOR_EQUIP_DIAMOND, 12.0f, Ingredient.ofItems(BambooMaterials.BAMBOO_ALLOY_INGOT));
        ALUMINUM_ALLOY = material("aluminum_alloy", 3, 8, 6, 3, 33.0f, 10,
                SoundEvents.ITEM_ARMOR_EQUIP_DIAMOND, 0.0f,
                Ingredient.ofItems(com.steelcloud.core.impl.content.materials.AluminumMaterials.ALUMINUM_ALLOY_INGOT));
        QUARTZ = quartzMaterial();
        COPPER = material("copper", 2, 4, 3, 1, 11.0f, 8,
                SoundEvents.ITEM_ARMOR_EQUIP_GENERIC, 0.0f, Ingredient.ofItems(Items.COPPER_INGOT));
        PROTECTION_SUIT = material("protection_suit", 0, 8, 0, 0, 15.0f, 8,
                SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 1.0f,
                Ingredient.ofItems(com.steelcloud.core.impl.content.materials.SteelCloudMaterials.HARDENED_COPPER_MESH));
        SCORCHED_SUIT = material("scorched_suit", 0, 6, 0, 0, 15.0f, 8,
                SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 0.0f, Ingredient.EMPTY);

        set("bamboo_fiber_helmet", "bamboo_fiber_chestplate", "bamboo_fiber_leggings", "bamboo_fiber_boots", BAMBOO_FIBER, false);
        set("bamboo_alloy_helmet", "bamboo_alloy_chestplate", "bamboo_alloy_leggings", "bamboo_alloy_boots", BAMBOO_ALLOY, false);
        set("aluminum_alloy_helmet", "aluminum_alloy_chestplate", "aluminum_alloy_leggings", "aluminum_alloy_boots", ALUMINUM_ALLOY, false);
        set("quartz_helmet", "quartz_chestplate", "quartz_leggings", null, QUARTZ, false);
        // 石英靴子自带灵魂疾行 II（可移除、可正常附魔）
        registerArmor("quartz_boots", ArmorItem.Type.BOOTS, QUARTZ, Map.of(Enchantments.SOUL_SPEED, 2));

        REGISTERED.add(SteelCloudRegistry.register(Registries.ITEM, "protection_suit", new ArmorItem(PROTECTION_SUIT, ArmorItem.Type.CHESTPLATE, new Item.Settings())));
        REGISTERED.add(SteelCloudRegistry.register(Registries.ITEM, "scorched_suit", new UnrepairableArmorItem(SCORCHED_SUIT, ArmorItem.Type.CHESTPLATE, new Item.Settings())));

        registerCopperArmorIfMissing();

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 20 != 0) {
                return;
            }
            for (PlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (hasFullSet(player, BAMBOO_ALLOY)) {
                    // 竹合金套装：速度 I
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 40, 0, true, false, true));
                }
            }
        });
    }

    /**
     * 新版铜盔甲：用原版命名空间与 ID 注册，数据与 1.21 铜盔甲一致
     * （防御 2/4/3/1，耐久倍率 11，附魔能力 8，韧性 0）。
     * 装了 VanillaBackport 就不注册，否则会 ID 冲突。
     */
    private static void registerCopperArmorIfMissing() {
        if (FabricLoader.getInstance().isModLoaded(VANILLA_BACKPORT_ID)) {
            return;
        }
        registerVanilla("copper_helmet", ArmorItem.Type.HELMET);
        registerVanilla("copper_chestplate", ArmorItem.Type.CHESTPLATE);
        registerVanilla("copper_leggings", ArmorItem.Type.LEGGINGS);
        registerVanilla("copper_boots", ArmorItem.Type.BOOTS);
    }

    private static void registerVanilla(String path, ArmorItem.Type type) {
        Identifier id = new Identifier(Identifier.DEFAULT_NAMESPACE, path);
        if (Registries.ITEM.containsId(id)) {
            return;
        }
        Item item = Registry.register(Registries.ITEM, id, new ArmorItem(COPPER, type, new Item.Settings()));
        REGISTERED.add(item);
    }

    private static void set(String helmet, String chestplate, String leggings, String boots, ArmorMaterial material, boolean enchanted) {
        registerArmor(helmet, ArmorItem.Type.HELMET, material, Map.of());
        registerArmor(chestplate, ArmorItem.Type.CHESTPLATE, material, Map.of());
        registerArmor(leggings, ArmorItem.Type.LEGGINGS, material, Map.of());
        if (boots != null) {
            registerArmor(boots, ArmorItem.Type.BOOTS, material, Map.of());
        }
    }

    private static void registerArmor(String path, ArmorItem.Type type, ArmorMaterial material, Map<net.minecraft.enchantment.Enchantment, Integer> defaults) {
        Item item = SteelCloudRegistry.register(
                Registries.ITEM,
                path,
                defaults.isEmpty()
                        ? new ArmorItem(material, type, new Item.Settings())
                        : new EnchantedArmorItem(material, type, new Item.Settings(), defaults));
        REGISTERED.add(item);
    }

    private static boolean hasFullSet(PlayerEntity player, ArmorMaterial material) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = player.getEquippedStack(slot);
            if (!(stack.getItem() instanceof ArmorItem armor) || armor.getMaterial() != material) {
                return false;
            }
        }
        return true;
    }

    private static ArmorMaterial material(String name, int helmet, int chest, int legs, int boots,
                                          float durabilityMultiplier, int enchantmentValue,
                                          SoundEvent equipSound, float toughness, Ingredient repairIngredient) {
        return material(name, helmet, chest, legs, boots, durabilityMultiplier, enchantmentValue, equipSound, toughness, repairIngredient, null);
    }

    private static ArmorMaterial material(String name, int helmet, int chest, int legs, int boots,
                                          float durabilityMultiplier, int enchantmentValue,
                                          SoundEvent equipSound, float toughness, Ingredient repairIngredient,
                                          EnumMap<ArmorItem.Type, Integer> exactDurability) {
        EnumMap<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
        defense.put(ArmorItem.Type.HELMET, helmet);
        defense.put(ArmorItem.Type.CHESTPLATE, chest);
        defense.put(ArmorItem.Type.LEGGINGS, legs);
        defense.put(ArmorItem.Type.BOOTS, boots);
        SimpleArmorMaterial material = new SimpleArmorMaterial(name, defense, durabilityMultiplier, enchantmentValue, equipSound, toughness, repairIngredient);
        material.exactDurability = exactDurability;
        return material;
    }

    /** 一套通用盔甲材质；耐久倍率用浮点，才能表达「比铜盔甲低 10%」「钻石 +15%」。 */
    static final class SimpleArmorMaterial implements ArmorMaterial {
        private final String name;
        private final EnumMap<ArmorItem.Type, Integer> defense;
        private final float durabilityMultiplier;
        private final int enchantmentValue;
        private final SoundEvent equipSound;
        private final float toughness;
        private final Ingredient repairIngredient;
        EnumMap<ArmorItem.Type, Integer> exactDurability;

        SimpleArmorMaterial(String name, EnumMap<ArmorItem.Type, Integer> defense, float durabilityMultiplier,
                            int enchantmentValue, SoundEvent equipSound, float toughness, Ingredient repairIngredient) {
            this.name = name;
            this.defense = defense;
            this.durabilityMultiplier = durabilityMultiplier;
            this.enchantmentValue = enchantmentValue;
            this.equipSound = equipSound;
            this.toughness = toughness;
            this.repairIngredient = repairIngredient;
        }

        @Override
        public int getDurability(ArmorItem.Type type) {
            if (exactDurability != null && exactDurability.containsKey(type)) {
                return exactDurability.get(type);
            }
            int base = switch (type) {
                case HELMET -> 11;
                case CHESTPLATE -> 16;
                case LEGGINGS -> 15;
                case BOOTS -> 13;
            };
            return Math.round(base * durabilityMultiplier);
        }

        @Override
        public int getProtection(ArmorItem.Type type) {
            return defense.getOrDefault(type, 0);
        }

        @Override
        public int getEnchantability() {
            return enchantmentValue;
        }

        @Override
        public SoundEvent getEquipSound() {
            return equipSound;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return repairIngredient;
        }

        @Override
        public String getName() {
            return "steelcloud-survival:" + name;
        }

        @Override
        public float getToughness() {
            return toughness;
        }

        @Override
        public float getKnockbackResistance() {
            return 0.0f;
        }
    }

    /** 生成即带附魔（石英靴子的灵魂疾行 II）。 */
    static final class EnchantedArmorItem extends ArmorItem {
        private final Map<net.minecraft.enchantment.Enchantment, Integer> defaults;

        EnchantedArmorItem(ArmorMaterial material, ArmorItem.Type type, Item.Settings settings, Map<net.minecraft.enchantment.Enchantment, Integer> defaults) {
            super(material, type, settings);
            this.defaults = defaults;
        }

        @Override
        public ItemStack getDefaultStack() {
            ItemStack stack = super.getDefaultStack();
            defaults.forEach((enchantment, level) -> stack.addEnchantment(enchantment, level));
            return stack;
        }
    }

    /** 烧钢防护服：耐久归零即消失，铁砧修不了、经验修补也无效。 */
    static final class UnrepairableArmorItem extends ArmorItem {
        UnrepairableArmorItem(ArmorMaterial material, ArmorItem.Type type, Item.Settings settings) {
            super(material, type, settings);
        }

        @Override
        public boolean canRepair(ItemStack stack, ItemStack ingredient) {
            return false;
        }

        @Override
        public boolean isEnchantable(ItemStack stack) {
            return false;
        }
    }
}
