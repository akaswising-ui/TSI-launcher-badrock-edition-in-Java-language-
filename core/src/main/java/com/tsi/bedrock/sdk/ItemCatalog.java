package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Data-driven catalogue for stack limits, item roles and survival attributes. */
public final class ItemCatalog {
    public enum Category {
        BLOCK, FLUID, ORE, CROP, DOOR, CONTAINER, CRAFTING_STATION, REDSTONE,
        TOOL, WEAPON, ARMOR, FOOD, MATERIAL, POTION, UTILITY
    }

    public enum ArmorSlot { HEAD, CHEST, LEGS, FEET }

    public static final class ItemDefinition {
        private final String id;
        private final String displayName;
        private final Category category;
        private final int maxStack;
        private final int durability;
        private final int armorPoints;
        private final float attackDamage;
        private final int foodRestore;
        private final int fuelTicks;
        private final float miningSpeed;
        private final ArmorSlot armorSlot;

        private ItemDefinition(String id, String displayName, Category category, int maxStack,
                               int durability, int armorPoints, float attackDamage,
                               int foodRestore, int fuelTicks, float miningSpeed,
                               ArmorSlot armorSlot) {
            this.id = id;
            this.displayName = displayName;
            this.category = category;
            this.maxStack = maxStack;
            this.durability = durability;
            this.armorPoints = armorPoints;
            this.attackDamage = attackDamage;
            this.foodRestore = foodRestore;
            this.fuelTicks = fuelTicks;
            this.miningSpeed = miningSpeed;
            this.armorSlot = armorSlot;
        }

        public String getId() { return id; }
        public String getDisplayName() { return displayName; }
        public Category getCategory() { return category; }
        public int getMaxStack() { return maxStack; }
        public int getDurability() { return durability; }
        public int getArmorPoints() { return armorPoints; }
        public float getAttackDamage() { return attackDamage; }
        public int getFoodRestore() { return foodRestore; }
        public int getFuelTicks() { return fuelTicks; }
        public float getMiningSpeed() { return miningSpeed; }
        public ArmorSlot getArmorSlot() { return armorSlot; }
        public boolean isDamageable() { return durability > 0; }
        public boolean isEdible() { return foodRestore > 0; }
        public boolean isEquippable() { return category == Category.ARMOR && armorSlot != null; }
    }

    private static final ItemCatalog STANDARD = createStandard();
    private final Map<String, ItemDefinition> items = new LinkedHashMap<>();

    public ItemCatalog() { }

    public static ItemCatalog standard() { return STANDARD; }

    public void register(ItemDefinition definition) {
        if (definition == null) throw new IllegalArgumentException("Item definition is required.");
        if (!definition.id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Item IDs must be namespaced.");
        }
        if (definition.maxStack < 1 || definition.maxStack > 64 || definition.durability < 0
                || definition.armorPoints < 0 || definition.foodRestore < 0
                || definition.fuelTicks < 0 || !isFinite(definition.attackDamage)
                || !isFinite(definition.miningSpeed) || definition.attackDamage < 0f
                || definition.miningSpeed < 0f) {
            throw new IllegalArgumentException("Item attributes are outside supported limits.");
        }
        if (items.containsKey(definition.id)) {
            throw new IllegalArgumentException("Duplicate item ID: " + definition.id);
        }
        items.put(definition.id, definition);
    }

    public ItemDefinition get(String id) { return items.get(id); }

    public int getMaxStack(String id) {
        ItemDefinition definition = get(id);
        return definition == null ? 64 : definition.getMaxStack();
    }

    public List<ItemDefinition> all() {
        return Collections.unmodifiableList(new ArrayList<>(items.values()));
    }

    public List<ItemDefinition> byCategory(Category category) {
        List<ItemDefinition> result = new ArrayList<>();
        for (ItemDefinition item : items.values()) {
            if (item.category == category) result.add(item);
        }
        return Collections.unmodifiableList(result);
    }

    private static ItemCatalog createStandard() {
        ItemCatalog catalog = new ItemCatalog();
        addBlocks(catalog);
        addToolsAndWeapons(catalog);
        addArmor(catalog);
        addFoodAndMaterials(catalog);
        addMissingCraftingMaterials(catalog);
        addGeneratedBlockItems(catalog);
        return catalog;
    }

    private static void addBlocks(ItemCatalog c) {
        block(c, "tsi:grass", "Grass");
        block(c, "tsi:dirt", "Dirt");
        block(c, "tsi:stone", "Stone");
        block(c, "tsi:sand", "Sand");
        block(c, "tsi:wood", "Wood");
        block(c, "tsi:leaves", "Leaves");
        block(c, "tsi:planks", "Planks");
        block(c, "tsi:cobblestone", "Cobblestone");
        block(c, "tsi:wool", "Wool");
        block(c, "tsi:bricks", "Bricks");
        block(c, "tsi:obsidian", "Obsidian");
        block(c, "tsi:bedrock", "Bedrock");
        block(c, "tsi:gravel", "Gravel");
        block(c, "tsi:sandstone", "Sandstone");
        block(c, "tsi:snow", "Snow");
        block(c, "tsi:ice", "Ice");
        block(c, "tsi:cactus", "Cactus");
        block(c, "tsi:mud", "Mud");
        block(c, "tsi:clay", "Clay");
        block(c, "tsi:deepslate", "Deepslate");
        block(c, "tsi:netherrack", "Netherrack");
        block(c, "tsi:soul_sand", "Soul Sand");
        block(c, "tsi:end_stone", "End Stone");
        block(c, "tsi:glowstone", "Glowstone");
        block(c, "tsi:glass", "Glass");
        block(c, "tsi:redstone_block", "Redstone Block");
        block(c, "tsi:farmland", "Farmland");
        block(c, "tsi:nether_portal", "Nether Portal");
        register(c, "tsi:water", "Water", Category.FLUID, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:lava", "Lava", Category.FLUID, 1, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:coal_ore", "Coal Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:iron_ore", "Iron Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:gold_ore", "Gold Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:redstone_ore", "Redstone Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:lapis_ore", "Lapis Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:diamond_ore", "Diamond Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:emerald_ore", "Emerald Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:copper_ore", "Copper Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:quartz_ore", "Quartz Ore", Category.ORE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:wheat_crop", "Wheat Crop", Category.CROP, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:oak_door", "Oak Door", Category.DOOR, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:chest", "Chest", Category.CONTAINER, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:furnace", "Furnace", Category.CRAFTING_STATION, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:crafting_table", "Crafting Table", Category.CRAFTING_STATION, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:redstone_wire", "Redstone Wire", Category.REDSTONE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:lever", "Lever", Category.REDSTONE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:stone_button", "Stone Button", Category.REDSTONE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:pressure_plate", "Pressure Plate", Category.REDSTONE, 64, 0, 0, 0, 0, 0, 0f, null);
        register(c, "tsi:torch", "Torch", Category.UTILITY, 64, 0, 0, 0, 0, 0, 0f, null);
    }

    private static void addToolsAndWeapons(ItemCatalog c) {
        register(c, "tsi:wooden_pickaxe", "Wooden Pickaxe", Category.TOOL, 1, 59, 0, 2f, 0, 0, 2f, null);
        register(c, "tsi:stone_pickaxe", "Stone Pickaxe", Category.TOOL, 1, 131, 0, 3f, 0, 0, 4f, null);
        register(c, "tsi:iron_pickaxe", "Iron Pickaxe", Category.TOOL, 1, 250, 0, 4f, 0, 0, 6f, null);
        register(c, "tsi:diamond_pickaxe", "Diamond Pickaxe", Category.TOOL, 1, 1561, 0, 5f, 0, 0, 8f, null);
        register(c, "tsi:netherite_pickaxe", "Netherite Pickaxe", Category.TOOL, 1, 2031, 0, 6f, 0, 0, 9f, null);
        register(c, "tsi:wooden_axe", "Wooden Axe", Category.TOOL, 1, 59, 0, 4f, 0, 0, 3f, null);
        register(c, "tsi:stone_axe", "Stone Axe", Category.TOOL, 1, 131, 0, 5f, 0, 0, 4f, null);
        register(c, "tsi:iron_axe", "Iron Axe", Category.TOOL, 1, 250, 0, 6f, 0, 0, 6f, null);
        register(c, "tsi:diamond_axe", "Diamond Axe", Category.TOOL, 1, 1561, 0, 7f, 0, 0, 8f, null);
        register(c, "tsi:netherite_axe", "Netherite Axe", Category.TOOL, 1, 2031, 0, 8f, 0, 0, 9f, null);
        register(c, "tsi:wooden_shovel", "Wooden Shovel", Category.TOOL, 1, 59, 0, 2f, 0, 0, 2f, null);
        register(c, "tsi:stone_shovel", "Stone Shovel", Category.TOOL, 1, 131, 0, 3f, 0, 0, 4f, null);
        register(c, "tsi:iron_shovel", "Iron Shovel", Category.TOOL, 1, 250, 0, 4f, 0, 0, 6f, null);
        register(c, "tsi:diamond_shovel", "Diamond Shovel", Category.TOOL, 1, 1561, 0, 5f, 0, 0, 8f, null);
        register(c, "tsi:netherite_shovel", "Netherite Shovel", Category.TOOL, 1, 2031, 0, 6f, 0, 0, 9f, null);
        register(c, "tsi:wooden_hoe", "Wooden Hoe", Category.TOOL, 1, 59, 0, 1f, 0, 0, 2f, null);
        register(c, "tsi:stone_hoe", "Stone Hoe", Category.TOOL, 1, 131, 0, 1f, 0, 0, 4f, null);
        register(c, "tsi:iron_hoe", "Iron Hoe", Category.TOOL, 1, 250, 0, 1f, 0, 0, 6f, null);
        register(c, "tsi:diamond_hoe", "Diamond Hoe", Category.TOOL, 1, 1561, 0, 1f, 0, 0, 8f, null);
        register(c, "tsi:netherite_hoe", "Netherite Hoe", Category.TOOL, 1, 2031, 0, 1f, 0, 0, 9f, null);
        register(c, "tsi:wooden_sword", "Wooden Sword", Category.WEAPON, 1, 59, 0, 4f, 0, 0, 1f, null);
        register(c, "tsi:stone_sword", "Stone Sword", Category.WEAPON, 1, 131, 0, 5f, 0, 0, 1f, null);
        register(c, "tsi:iron_sword", "Iron Sword", Category.WEAPON, 1, 250, 0, 6f, 0, 0, 1f, null);
        register(c, "tsi:diamond_sword", "Diamond Sword", Category.WEAPON, 1, 1561, 0, 7f, 0, 0, 1f, null);
        register(c, "tsi:netherite_sword", "Netherite Sword", Category.WEAPON, 1, 2031, 0, 8f, 0, 0, 1f, null);
        register(c, "tsi:fishing_rod", "Fishing Rod", Category.TOOL, 1, 64, 0, 0f, 0, 0, 1f, null);
        register(c, "tsi:shears", "Shears", Category.TOOL, 1, 238, 0, 1f, 0, 0, 4f, null);
        register(c, "tsi:bow", "Bow", Category.WEAPON, 1, 384, 0, 6f, 0, 0, 1f, null);
        register(c, "tsi:crossbow", "Crossbow", Category.WEAPON, 1, 465, 0, 6f, 0, 0, 1f, null);
        register(c, "tsi:shield", "Shield", Category.ARMOR, 1, 336, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:trident", "Trident", Category.WEAPON, 1, 250, 0, 9f, 0, 0, 1f, null);
        register(c, "tsi:flint_and_steel", "Flint and Steel", Category.TOOL, 1, 64, 0, 0f, 0, 0, 1f, null);
        register(c, "tsi:elytra", "Elytra", Category.ARMOR, 1, 432, 0, 0f, 0, 0, 0f, ArmorSlot.CHEST);
    }

    private static void addArmor(ItemCatalog c) {
        register(c, "tsi:leather_helmet", "Leather Helmet", Category.ARMOR, 1, 55, 1, 0f, 0, 0, 0f, ArmorSlot.HEAD);
        register(c, "tsi:leather_chestplate", "Leather Tunic", Category.ARMOR, 1, 80, 3, 0f, 0, 0, 0f, ArmorSlot.CHEST);
        register(c, "tsi:leather_leggings", "Leather Pants", Category.ARMOR, 1, 75, 2, 0f, 0, 0, 0f, ArmorSlot.LEGS);
        register(c, "tsi:leather_boots", "Leather Boots", Category.ARMOR, 1, 65, 1, 0f, 0, 0, 0f, ArmorSlot.FEET);
        register(c, "tsi:iron_helmet", "Iron Helmet", Category.ARMOR, 1, 165, 2, 0f, 0, 0, 0f, ArmorSlot.HEAD);
        register(c, "tsi:iron_chestplate", "Iron Chestplate", Category.ARMOR, 1, 240, 6, 0f, 0, 0, 0f, ArmorSlot.CHEST);
        register(c, "tsi:iron_leggings", "Iron Leggings", Category.ARMOR, 1, 225, 5, 0f, 0, 0, 0f, ArmorSlot.LEGS);
        register(c, "tsi:iron_boots", "Iron Boots", Category.ARMOR, 1, 195, 2, 0f, 0, 0, 0f, ArmorSlot.FEET);
        register(c, "tsi:diamond_helmet", "Diamond Helmet", Category.ARMOR, 1, 363, 3, 0f, 0, 0, 0f, ArmorSlot.HEAD);
        register(c, "tsi:diamond_chestplate", "Diamond Chestplate", Category.ARMOR, 1, 528, 8, 0f, 0, 0, 0f, ArmorSlot.CHEST);
        register(c, "tsi:diamond_leggings", "Diamond Leggings", Category.ARMOR, 1, 495, 6, 0f, 0, 0, 0f, ArmorSlot.LEGS);
        register(c, "tsi:diamond_boots", "Diamond Boots", Category.ARMOR, 1, 429, 3, 0f, 0, 0, 0f, ArmorSlot.FEET);
        register(c, "tsi:gold_helmet", "Golden Helmet", Category.ARMOR, 1, 77, 2, 0f, 0, 0, 0f, ArmorSlot.HEAD);
        register(c, "tsi:gold_chestplate", "Golden Chestplate", Category.ARMOR, 1, 112, 5, 0f, 0, 0, 0f, ArmorSlot.CHEST);
        register(c, "tsi:gold_leggings", "Golden Leggings", Category.ARMOR, 1, 105, 3, 0f, 0, 0, 0f, ArmorSlot.LEGS);
        register(c, "tsi:gold_boots", "Golden Boots", Category.ARMOR, 1, 91, 1, 0f, 0, 0, 0f, ArmorSlot.FEET);
        register(c, "tsi:netherite_helmet", "Netherite Helmet", Category.ARMOR, 1, 407, 3, 0f, 0, 0, 0f, ArmorSlot.HEAD);
        register(c, "tsi:netherite_chestplate", "Netherite Chestplate", Category.ARMOR, 1, 592, 8, 0f, 0, 0, 0f, ArmorSlot.CHEST);
        register(c, "tsi:netherite_leggings", "Netherite Leggings", Category.ARMOR, 1, 555, 6, 0f, 0, 0, 0f, ArmorSlot.LEGS);
        register(c, "tsi:netherite_boots", "Netherite Boots", Category.ARMOR, 1, 481, 3, 0f, 0, 0, 0f, ArmorSlot.FEET);
    }

    private static void addFoodAndMaterials(ItemCatalog c) {
        register(c, "tsi:beef", "Raw Beef", Category.FOOD, 64, 0, 0, 0f, 3, 0, 0f, null);
        register(c, "tsi:cooked_beef", "Cooked Beef", Category.FOOD, 64, 0, 0, 0f, 8, 0, 0f, null);
        register(c, "tsi:rotten_flesh", "Rotten Flesh", Category.FOOD, 64, 0, 0, 0f, 4, 0, 0f, null);
        register(c, "tsi:bread", "Bread", Category.FOOD, 64, 0, 0, 0f, 5, 0, 0f, null);
        register(c, "tsi:apple", "Apple", Category.FOOD, 64, 0, 0, 0f, 4, 0, 0f, null);
        register(c, "tsi:golden_apple", "Golden Apple", Category.FOOD, 64, 0, 0, 0f, 4, 0, 0f, null);
        register(c, "tsi:enchanted_golden_apple", "Enchanted Golden Apple", Category.FOOD, 64, 0, 0, 0f, 4, 0, 0f, null);
        register(c, "tsi:raw_fish", "Raw Cod", Category.FOOD, 64, 0, 0, 0f, 2, 0, 0f, null);
        register(c, "tsi:salmon", "Raw Salmon", Category.FOOD, 64, 0, 0, 0f, 2, 0, 0f, null);
        register(c, "tsi:tropical_fish", "Tropical Fish", Category.FOOD, 64, 0, 0, 0f, 1, 0, 0f, null);
        register(c, "tsi:pufferfish", "Pufferfish", Category.FOOD, 64, 0, 0, 0f, 1, 0, 0f, null);
        register(c, "tsi:cooked_fish", "Cooked Cod", Category.FOOD, 64, 0, 0, 0f, 5, 0, 0f, null);
        register(c, "tsi:cooked_salmon", "Cooked Salmon", Category.FOOD, 64, 0, 0, 0f, 6, 0, 0f, null);
        register(c, "tsi:coal", "Coal", Category.MATERIAL, 64, 0, 0, 0f, 0, 1600, 0f, null);
        register(c, "tsi:charcoal", "Charcoal", Category.MATERIAL, 64, 0, 0, 0f, 0, 1600, 0f, null);
        register(c, "tsi:iron_ingot", "Iron Ingot", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:gold_ingot", "Gold Ingot", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:diamond", "Diamond", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:emerald", "Emerald", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:stick", "Stick", Category.MATERIAL, 64, 0, 0, 0f, 0, 100, 0f, null);
        register(c, "tsi:leather", "Leather", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:wheat", "Wheat", Category.CROP, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:glass_bottle", "Glass Bottle", Category.UTILITY, 16, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:bucket", "Bucket", Category.UTILITY, 16, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:awkward_potion", "Awkward Potion", Category.POTION, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:healing_potion", "Healing Potion", Category.POTION, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:strength_potion", "Strength Potion", Category.POTION, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:swiftness_potion", "Swiftness Potion", Category.POTION, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:water_bucket", "Water Bucket", Category.FLUID, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:lava_bucket", "Lava Bucket", Category.FLUID, 1, 0, 0, 0f, 0, 20000, 0f, null);
        register(c, "tsi:milk_bucket", "Milk Bucket", Category.FLUID, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:ender_pearl", "Ender Pearl", Category.UTILITY, 16, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:ender_eye", "Eye of Ender", Category.UTILITY, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:arrow", "Arrow", Category.UTILITY, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:snowball", "Snowball", Category.UTILITY, 16, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:egg", "Egg", Category.UTILITY, 16, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:saddle", "Saddle", Category.UTILITY, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:name_tag", "Name Tag", Category.UTILITY, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:book", "Book", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:enchanted_book", "Enchanted Book", Category.POTION, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:blaze_rod", "Blaze Rod", Category.MATERIAL, 64, 0, 0, 0f, 0, 2400, 0f, null);
        register(c, "tsi:blaze_powder", "Blaze Powder", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:nether_wart", "Nether Wart", Category.CROP, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:glistering_melon", "Glistering Melon", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:sugar", "Sugar", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:spider_eye", "Spider Eye", Category.FOOD, 64, 0, 0, 0f, 2, 0, 0f, null);
        register(c, "tsi:raw_mutton", "Raw Mutton", Category.FOOD, 64, 0, 0, 0f, 2, 0, 0f, null);
        register(c, "tsi:carrot", "Carrot", Category.FOOD, 64, 0, 0, 0f, 3, 0, 0f, null);
        register(c, "tsi:seeds", "Seeds", Category.CROP, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:raw_chicken", "Raw Chicken", Category.FOOD, 64, 0, 0, 0f, 2, 0, 0f, null);
        register(c, "tsi:bone", "Bone", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:meat", "Meat", Category.FOOD, 64, 0, 0, 0f, 3, 0, 0f, null);
        register(c, "tsi:string", "String", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:seagrass", "Seagrass", Category.CROP, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:scute", "Scute", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:ghast_tear", "Ghast Tear", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:sculk_catalyst", "Sculk Catalyst", Category.BLOCK, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:nether_star", "Nether Star", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:dragon_egg", "Dragon Egg", Category.BLOCK, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:porkchop", "Raw Porkchop", Category.FOOD, 64, 0, 0, 0f, 3, 0, 0f, null);
        register(c, "tsi:feather", "Feather", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:gunpowder", "Gunpowder", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:netherite_scrap", "Netherite Scrap", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:netherite_ingot", "Netherite Ingot", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:ancient_debris", "Ancient Debris", Category.ORE, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:sweet_berries", "Sweet Berries", Category.FOOD, 64, 0, 0, 0f, 2, 0, 0f, null);
        register(c, "tsi:bamboo", "Bamboo", Category.CROP, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:flower", "Flower", Category.CROP, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:slimeball", "Slimeball", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:torchflower_seeds", "Torchflower Seeds", Category.CROP, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:phantom_membrane", "Phantom Membrane", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:ink_sac", "Ink Sac", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:glow_ink_sac", "Glow Ink Sac", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:prismarine_shard", "Prismarine Shard", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:prismarine_crystals", "Prismarine Crystals", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:nautilus_shell", "Nautilus Shell", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:heart_of_the_sea", "Heart of the Sea", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:totem_of_undying", "Totem of Undying", Category.UTILITY, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:map", "Map", Category.UTILITY, 1, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:wind_charge", "Wind Charge", Category.UTILITY, 64, 0, 0, 0f, 0, 0, 0f, null);
        register(c, "tsi:breeze_rod", "Breeze Rod", Category.MATERIAL, 64, 0, 0, 0f, 0, 0, 0f, null);
    }


    private static void addMissingCraftingMaterials(ItemCatalog c) {
        registerIfMissing(c, "tsi:raw_iron", "Raw Iron", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:raw_gold", "Raw Gold", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:raw_copper", "Raw Copper", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:iron_nugget", "Iron Nugget", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:gold_nugget", "Gold Nugget", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:lapis_lazuli", "Lapis Lazuli", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:redstone_dust", "Redstone Dust", Category.REDSTONE, 64);
        registerIfMissing(c, "tsi:quartz", "Nether Quartz", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:paper", "Paper", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:sugar_cane", "Sugar Cane", Category.CROP, 64);
        registerIfMissing(c, "tsi:flint", "Flint", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:chain", "Chain", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:minecart", "Minecart", Category.UTILITY, 1);
        registerIfMissing(c, "tsi:copper_ingot", "Copper Ingot", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:clay_ball", "Clay Ball", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:brick", "Brick", Category.MATERIAL, 64);
        registerIfMissing(c, "tsi:water_bottle", "Water Bottle", Category.POTION, 1);
        registerIfMissing(c, "tsi:netherite_upgrade_template", "Netherite Upgrade Template", Category.UTILITY, 64);
        registerIfMissing(c, "tsi:cooked_porkchop", "Cooked Porkchop", Category.FOOD, 64);
        registerIfMissing(c, "tsi:cooked_mutton", "Cooked Mutton", Category.FOOD, 64);
        registerIfMissing(c, "tsi:cooked_chicken", "Cooked Chicken", Category.FOOD, 64);
    }

    private static void addGeneratedBlockItems(ItemCatalog c) {
        for (BlockCatalog.BlockDefinition block : BlockCatalog.all()) {
            if (c.get(block.getId()) != null) continue;
            Category category;
            switch (block.getCategory()) {
                case FLUID: category = Category.FLUID; break;
                case ORE: category = Category.ORE; break;
                case CROP: category = Category.CROP; break;
                case REDSTONE: category = Category.REDSTONE; break;
                case FUNCTIONAL: category = Category.CRAFTING_STATION; break;
                default: category = Category.BLOCK; break;
            }
            register(c, block.getId(), block.getDisplayName(), category,
                    block.isFluid() ? 1 : 64, 0, 0, 0f, 0, 0, 0f, null);
        }
    }

    private static void registerIfMissing(ItemCatalog c, String id, String name,
                                          Category category, int maxStack) {
        if (c.get(id) == null) {
            register(c, id, name, category, maxStack, 0, 0, 0f, 0, 0, 0f, null);
        }
    }

    private static void block(ItemCatalog c, String id, String name) {
        register(c, id, name, Category.BLOCK, 64, 0, 0, 0f, 0, 0, 0f, null);
    }

    private static void register(ItemCatalog c, String id, String name, Category category,
                                 int maxStack, int durability, int armorPoints,
                                 float attackDamage, int foodRestore, int fuelTicks,
                                 float miningSpeed, ArmorSlot armorSlot) {
        c.register(new ItemDefinition(id, name, category, maxStack, durability, armorPoints,
                attackDamage, foodRestore, fuelTicks, miningSpeed, armorSlot));
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
}
