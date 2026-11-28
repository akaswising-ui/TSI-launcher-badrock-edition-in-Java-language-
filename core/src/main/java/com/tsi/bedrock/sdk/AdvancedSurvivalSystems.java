package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Portable equipment, durability, furnace, brewing, enchanting and XP rules. */
public final class AdvancedSurvivalSystems {
    private AdvancedSurvivalSystems() { }

    public static final class DamageResult {
        private final float incoming;
        private final float applied;
        private final int armorPoints;
        private final List<String> brokenArmor;

        private DamageResult(float incoming, float applied, int armorPoints, List<String> brokenArmor) {
            this.incoming = incoming;
            this.applied = applied;
            this.armorPoints = armorPoints;
            this.brokenArmor = Collections.unmodifiableList(new ArrayList<>(brokenArmor));
        }
        public float getIncoming() { return incoming; }
        public float getApplied() { return applied; }
        public int getArmorPoints() { return armorPoints; }
        public List<String> getBrokenArmor() { return brokenArmor; }
    }

    public static final class Equipment {
        private final ItemCatalog catalog;
        private final EnumMap<ItemCatalog.ArmorSlot, DurableItem> armor =
                new EnumMap<>(ItemCatalog.ArmorSlot.class);

        public Equipment() { this(ItemCatalog.standard()); }
        public Equipment(ItemCatalog catalog) {
            if (catalog == null) throw new IllegalArgumentException("Item catalog is required.");
            this.catalog = catalog;
        }

        public boolean equip(String itemId) {
            ItemCatalog.ItemDefinition item = catalog.get(itemId);
            if (item == null || !item.isEquippable()) return false;
            armor.put(item.getArmorSlot(), new DurableItem(itemId, catalog));
            return true;
        }

        public String unequip(ItemCatalog.ArmorSlot slot) {
            DurableItem removed = armor.remove(slot);
            return removed == null ? null : removed.getItemId();
        }

        public String getEquipped(ItemCatalog.ArmorSlot slot) {
            DurableItem item = armor.get(slot);
            return item == null ? null : item.getItemId();
        }

        public int getRemainingDurability(ItemCatalog.ArmorSlot slot) {
            DurableItem item = armor.get(slot);
            return item == null ? 0 : item.getRemainingDurability();
        }

        public int getArmorPoints() {
            int points = 0;
            for (DurableItem item : armor.values()) {
                ItemCatalog.ItemDefinition definition = catalog.get(item.getItemId());
                if (definition != null) points += definition.getArmorPoints();
            }
            return points;
        }

        public DamageResult absorbDamage(float rawDamage) {
            if (!isFinite(rawDamage) || rawDamage <= 0f) {
                return new DamageResult(Math.max(0f, rawDamage), 0f, getArmorPoints(),
                        Collections.<String>emptyList());
            }
            int armorPoints = getArmorPoints();
            float reduction = Math.min(0.80f, armorPoints * 0.04f);
            float applied = rawDamage * (1f - reduction);
            List<String> broken = new ArrayList<>();
            for (Map.Entry<ItemCatalog.ArmorSlot, DurableItem> entry
                    : new ArrayList<>(armor.entrySet())) {
                DurableItem piece = entry.getValue();
                piece.damage(1);
                if (piece.isBroken()) {
                    broken.add(piece.getItemId());
                    armor.remove(entry.getKey());
                }
            }
            return new DamageResult(rawDamage, applied, armorPoints, broken);
        }
    }

    public static final class DurableItem {
        private final String itemId;
        private final ItemCatalog catalog;
        private final int maximumDurability;
        private final EnumMap<Enchantment, Integer> enchantments =
                new EnumMap<>(Enchantment.class);
        private int remainingDurability;
        private int useCounter;

        public DurableItem(String itemId) { this(itemId, ItemCatalog.standard()); }
        public DurableItem(String itemId, ItemCatalog catalog) {
            if (catalog == null) throw new IllegalArgumentException("Item catalog is required.");
            ItemCatalog.ItemDefinition definition = catalog.get(itemId);
            if (definition == null || !definition.isDamageable()) {
                throw new IllegalArgumentException("Item is not damageable: " + itemId);
            }
            this.itemId = itemId;
            this.catalog = catalog;
            maximumDurability = definition.getDurability();
            remainingDurability = maximumDurability;
        }

        public String getItemId() { return itemId; }
        public int getMaximumDurability() { return maximumDurability; }
        public int getRemainingDurability() { return remainingDurability; }
        public boolean isBroken() { return remainingDurability <= 0; }
        public int getEnchantmentLevel(Enchantment enchantment) {
            Integer level = enchantments.get(enchantment);
            return level == null ? 0 : level;
        }

        public void addEnchantment(Enchantment enchantment, int level) {
            if (enchantment == null || level < 1 || level > enchantment.maximumLevel) {
                throw new IllegalArgumentException("Invalid enchantment or level.");
            }
            ItemCatalog.ItemDefinition definition = catalog.get(itemId);
            if (!enchantment.supports(definition)) {
                throw new IllegalArgumentException("This enchantment is not valid for " + itemId);
            }
            enchantments.put(enchantment, Math.max(level, getEnchantmentLevel(enchantment)));
        }

        public void damage(int amount) {
            if (amount <= 0 || isBroken()) return;
            useCounter++;
            int unbreaking = getEnchantmentLevel(Enchantment.UNBREAKING);
            if (unbreaking > 0 && useCounter % (unbreaking + 1) != 0) return;
            remainingDurability = Math.max(0, remainingDurability - amount);
        }
    }

    public enum Enchantment {
        SHARPNESS(5), EFFICIENCY(5), PROTECTION(4), UNBREAKING(3), FORTUNE(3);

        private final int maximumLevel;
        Enchantment(int maximumLevel) { this.maximumLevel = maximumLevel; }
        public int getMaximumLevel() { return maximumLevel; }

        private boolean supports(ItemCatalog.ItemDefinition item) {
            if (item == null || !item.isDamageable()) return false;
            switch (this) {
                case SHARPNESS: return item.getCategory() == ItemCatalog.Category.WEAPON;
                case EFFICIENCY:
                case FORTUNE: return item.getCategory() == ItemCatalog.Category.TOOL;
                case PROTECTION: return item.getCategory() == ItemCatalog.Category.ARMOR;
                case UNBREAKING: return true;
                default: return false;
            }
        }
    }

    public static final class Experience {
        private int totalPoints;

        public int getTotalPoints() { return totalPoints; }
        public int getLevel() {
            int level = 0;
            int remaining = totalPoints;
            while (remaining >= pointsToNextLevel(level)) {
                remaining -= pointsToNextLevel(level);
                level++;
            }
            return level;
        }
        public int getProgressPoints() {
            int remaining = totalPoints;
            int level = 0;
            while (remaining >= pointsToNextLevel(level)) {
                remaining -= pointsToNextLevel(level);
                level++;
            }
            return remaining;
        }
        public int getPointsToNextLevel() { return pointsToNextLevel(getLevel()); }

        public int addPoints(int amount) {
            if (amount <= 0) return 0;
            int oldLevel = getLevel();
            totalPoints = amount > Integer.MAX_VALUE - totalPoints
                    ? Integer.MAX_VALUE : totalPoints + amount;
            return getLevel() - oldLevel;
        }

        public boolean spendLevels(int levels) {
            int currentLevel = getLevel();
            if (levels < 0 || currentLevel < levels) return false;
            int progress = getProgressPoints();
            int targetLevel = currentLevel - levels;
            totalPoints = totalPointsForLevel(targetLevel) + progress;
            return true;
        }

        public void restorePoints(int points) {
            if (points < 0) throw new IllegalArgumentException("Experience cannot be negative.");
            totalPoints = points;
        }

        private static int pointsToNextLevel(int level) {
            if (level < 16) return 2 * level + 7;
            if (level < 31) return 5 * level - 38;
            return 9 * level - 158;
        }

        private static int totalPointsForLevel(int level) {
            int total = 0;
            for (int i = 0; i < level; i++) {
                int next = pointsToNextLevel(i);
                if (Integer.MAX_VALUE - total < next) return Integer.MAX_VALUE;
                total += next;
            }
            return total;
        }

    }

    public static final class Furnace {
        public static final class SmeltingRecipe {
            private final String inputId;
            private final String outputId;
            private final int outputCount;
            private final int cookTicks;

            private SmeltingRecipe(String inputId, String outputId, int outputCount, int cookTicks) {
                this.inputId = inputId; this.outputId = outputId;
                this.outputCount = outputCount; this.cookTicks = cookTicks;
            }
            public String getInputId() { return inputId; }
            public String getOutputId() { return outputId; }
            public int getOutputCount() { return outputCount; }
            public int getCookTicks() { return cookTicks; }
        }

        private final ItemCatalog catalog;
        private final Map<String, SmeltingRecipe> recipes = new LinkedHashMap<>();
        private String inputId;
        private int inputCount;
        private String outputId;
        private int outputCount;
        private int fuelTicks;
        private int cookProgress;

        public Furnace() { this(ItemCatalog.standard()); }
        public Furnace(ItemCatalog catalog) {
            if (catalog == null) throw new IllegalArgumentException("Item catalog is required.");
            this.catalog = catalog;
            registerSmelting("tsi:iron_ore", "tsi:iron_ingot", 1, 200);
            registerSmelting("tsi:gold_ore", "tsi:gold_ingot", 1, 200);
            registerSmelting("tsi:beef", "tsi:cooked_beef", 1, 200);
            registerSmelting("tsi:sand", "tsi:glass", 1, 200);
        }

        public void registerSmelting(String input, String output, int count, int cookTicks) {
            requireId(input); requireId(output);
            if (count < 1 || count > 64 || cookTicks < 1 || cookTicks > 12000) {
                throw new IllegalArgumentException("Invalid smelting recipe values.");
            }
            recipes.put(input, new SmeltingRecipe(input, output, count, cookTicks));
        }

        public int addInput(String itemId, int count) {
            requireId(itemId);
            if (count <= 0 || !recipes.containsKey(itemId)) return 0;
            if (inputId != null && !inputId.equals(itemId)) return 0;
            int accepted = Math.min(count, 64 - inputCount);
            inputId = accepted == 0 ? inputId : itemId;
            inputCount += accepted;
            return accepted;
        }

        /** Consumes one fuel item and adds its catalogue-defined burn time. */
        public boolean addFuel(String itemId) {
            ItemCatalog.ItemDefinition fuel = catalog.get(itemId);
            if (fuel == null || fuel.getFuelTicks() <= 0 || fuelTicks > 72000 - fuel.getFuelTicks()) {
                return false;
            }
            fuelTicks += fuel.getFuelTicks();
            return true;
        }

        public void tick(int ticks) {
            if (ticks <= 0) return;
            for (int i = 0; i < ticks; i++) {
                SmeltingRecipe recipe = inputId == null ? null : recipes.get(inputId);
                if (recipe == null || inputCount <= 0 || !canFitOutput(recipe)) {
                    cookProgress = 0;
                    break;
                }
                if (fuelTicks <= 0) break;
                fuelTicks--;
                cookProgress++;
                if (cookProgress >= recipe.cookTicks) {
                    inputCount--;
                    if (inputCount == 0) inputId = null;
                    if (outputId == null) outputId = recipe.outputId;
                    outputCount += recipe.outputCount;
                    cookProgress = 0;
                }
            }
        }

        public String getInputId() { return inputId; }
        public int getInputCount() { return inputCount; }
        public String getOutputId() { return outputId; }
        public int getOutputCount() { return outputCount; }
        public int getFuelTicks() { return fuelTicks; }
        public int getCookProgress() { return cookProgress; }

        public int takeOutput(int amount) {
            if (amount <= 0 || outputId == null) return 0;
            int taken = Math.min(amount, outputCount);
            outputCount -= taken;
            if (outputCount == 0) outputId = null;
            return taken;
        }

        private boolean canFitOutput(SmeltingRecipe recipe) {
            return outputId == null || (outputId.equals(recipe.outputId)
                    && outputCount + recipe.outputCount <= catalog.getMaxStack(recipe.outputId));
        }
    }

    public static final class BrewingStand {
        private final Map<String, String> recipes = new LinkedHashMap<>();
        private String basePotion;
        private String ingredient;
        private String result;
        private int progress;
        private boolean brewing;

        public BrewingStand() {
            register("tsi:awkward_potion", "tsi:glistering_melon", "tsi:healing_potion");
            register("tsi:awkward_potion", "tsi:blaze_powder", "tsi:strength_potion");
            register("tsi:awkward_potion", "tsi:sugar", "tsi:swiftness_potion");
        }

        public void register(String base, String ingredient, String output) {
            requireId(base); requireId(ingredient); requireId(output);
            recipes.put(base + "|" + ingredient, output);
        }

        public boolean start(String base, String reagent) {
            if (brewing || !recipes.containsKey(base + "|" + reagent)) return false;
            basePotion = base;
            ingredient = reagent;
            result = recipes.get(base + "|" + reagent);
            progress = 0;
            brewing = true;
            return true;
        }

        public void tick(int ticks) {
            if (ticks <= 0 || !brewing) return;
            progress = Math.min(400, progress + ticks);
        }

        public boolean isReady() { return brewing && progress >= 400 && result != null; }
        public String takeResult() {
            if (!isReady()) return null;
            String value = result;
            basePotion = null; ingredient = null; result = null; progress = 0; brewing = false;
            return value;
        }
        public int getProgress() { return progress; }
        public String getBasePotion() { return basePotion; }
    }

    public static final class EnchantingTable {
        public boolean enchant(DurableItem item, Enchantment enchantment,
                               int level, Experience experience) {
            if (item == null || enchantment == null || experience == null
                    || level < 1 || level > enchantment.maximumLevel) return false;
            ItemCatalog.ItemDefinition definition = item.catalog.get(item.itemId);
            if (!enchantment.supports(definition) || experience.getLevel() < level * 3) return false;
            if (!experience.spendLevels(level * 3)) return false;
            item.addEnchantment(enchantment, level);
            return true;
        }
    }

    private static void requireId(String id) {
        if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("IDs must be namespaced.");
        }
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
}
