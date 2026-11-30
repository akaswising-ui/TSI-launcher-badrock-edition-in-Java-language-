package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Original station-processing engine for TSI Voxel.
 *
 * Recipes are data driven and scoped to a station. Fuel and brewing charges are
 * tracked by StationSession, and inventory mutation is committed only after all
 * input, fuel and output-capacity checks succeed.
 */
public final class StationRecipeSystem {
    public enum Station {
        FURNACE("tsi:furnace", true),
        BLAST_FURNACE("tsi:blast_furnace", true),
        SMOKER("tsi:smoker", true),
        CAMPFIRE("tsi:campfire", false),
        STONECUTTER("tsi:stonecutter", false),
        BREWING_STAND("tsi:brewing_stand", false),
        SMITHING_TABLE("tsi:smithing_table", false);

        private final String blockId;
        private final boolean fuelled;
        Station(String blockId, boolean fuelled) {
            this.blockId = blockId;
            this.fuelled = fuelled;
        }
        public String getBlockId() { return blockId; }
        public boolean usesFuel() { return fuelled; }
    }

    public static final class Recipe {
        private final String id;
        private final Station station;
        private final Map<String, Integer> ingredients;
        private final String outputId;
        private final int outputCount;
        private final int cookTicks;
        private final float experience;

        private Recipe(String id, Station station, Map<String, Integer> ingredients,
                       String outputId, int outputCount, int cookTicks, float experience) {
            this.id = id;
            this.station = station;
            this.ingredients = Collections.unmodifiableMap(new LinkedHashMap<>(ingredients));
            this.outputId = outputId;
            this.outputCount = outputCount;
            this.cookTicks = cookTicks;
            this.experience = experience;
        }
        public String getId() { return id; }
        public Station getStation() { return station; }
        public Map<String, Integer> getIngredients() { return ingredients; }
        public String getOutputId() { return outputId; }
        public int getOutputCount() { return outputCount; }
        public int getCookTicks() { return cookTicks; }
        public float getExperience() { return experience; }
    }

    /** Runtime state that belongs to one placed processing station. */
    public static final class StationSession {
        private final Station station;
        private int remainingFuelTicks;
        private int brewingCharges;

        public StationSession(Station station) {
            if (station == null) throw new IllegalArgumentException("Station is required.");
            this.station = station;
        }
        public Station getStation() { return station; }
        public int getRemainingFuelTicks() { return remainingFuelTicks; }
        public int getBrewingCharges() { return brewingCharges; }
        public void restoreState(int fuelTicks, int charges) {
            if (fuelTicks < 0 || fuelTicks > 100000 || charges < 0 || charges > 20) {
                throw new IllegalArgumentException("Invalid station session state.");
            }
            if (station != Station.BREWING_STAND && charges != 0) {
                throw new IllegalArgumentException("Only brewing stands use brew charges.");
            }
            if (!station.usesFuel() && fuelTicks != 0) {
                throw new IllegalArgumentException("This station does not store fuel ticks.");
            }
            remainingFuelTicks = fuelTicks;
            brewingCharges = charges;
        }
    }

    public static final class ProcessResult {
        private final Recipe recipe;
        private final int fuelConsumed;
        private final int fuelRemaining;
        private final int brewingChargesRemaining;

        private ProcessResult(Recipe recipe, int fuelConsumed, int fuelRemaining, int charges) {
            this.recipe = recipe;
            this.fuelConsumed = fuelConsumed;
            this.fuelRemaining = fuelRemaining;
            this.brewingChargesRemaining = charges;
        }
        public Recipe getRecipe() { return recipe; }
        public String getOutputId() { return recipe.outputId; }
        public int getOutputCount() { return recipe.outputCount; }
        public int getFuelConsumed() { return fuelConsumed; }
        public int getFuelRemainingTicks() { return fuelRemaining; }
        public int getBrewingChargesRemaining() { return brewingChargesRemaining; }
    }

    private final Map<Station, List<Recipe>> recipes = new LinkedHashMap<>();

    public StationRecipeSystem() {
        for (Station station : Station.values()) recipes.put(station, new ArrayList<>());
    }

    public static StationRecipeSystem standard() {
        StationRecipeSystem system = new StationRecipeSystem();
        system.registerStandardRecipes();
        return system;
    }

    public List<Recipe> getRecipes(Station station) {
        List<Recipe> result = recipes.get(station);
        if (result == null) return Collections.emptyList();
        return Collections.unmodifiableList(new ArrayList<>(result));
    }

    public int getRecipeCount(Station station) { return getRecipes(station).size(); }

    public Recipe getRecipeById(String id) {
        if(id==null) return null;
        for(List<Recipe> stationRecipes:recipes.values()) {
            for(Recipe recipe:stationRecipes) if(recipe.getId().equals(id)) return recipe;
        }
        return null;
    }

    public boolean canProcess(StationSession session, SurvivalSystems.Inventory inventory,
                              String outputId) {
        if (session == null || inventory == null || outputId == null) return false;
        StationSession probe = new StationSession(session.station);
        probe.restoreState(session.remainingFuelTicks, session.brewingCharges);
        SurvivalSystems.Inventory simulation = copyInventory(inventory);
        return processInternal(probe, simulation, outputId) != null;
    }

    public ProcessResult processOne(StationSession session, SurvivalSystems.Inventory inventory,
                                    String outputId) {
        if (session == null || inventory == null || outputId == null) return null;
        SurvivalSystems.Inventory simulation = copyInventory(inventory);
        StationSession probe = new StationSession(session.station);
        probe.restoreState(session.remainingFuelTicks, session.brewingCharges);

        ProcessResult result = processInternal(probe, simulation, outputId);
        if (result == null) return null;

        inventory.restore(simulation.copyItemIds(), simulation.copyCounts(),
                simulation.getSelectedSlot());
        session.remainingFuelTicks = probe.remainingFuelTicks;
        session.brewingCharges = probe.brewingCharges;
        return result;
    }

    private ProcessResult processInternal(StationSession session,
                                          SurvivalSystems.Inventory inventory,
                                          String outputId) {
        for (Recipe recipe : recipes.get(session.station)) {
            if (!recipe.outputId.equals(outputId)) continue;
            SurvivalSystems.Inventory trial = copyInventory(inventory);
            int fuelBefore = session.remainingFuelTicks;
            int chargesBefore = session.brewingCharges;
            int fuelConsumed = 0;

            if (session.station.usesFuel() && session.remainingFuelTicks < recipe.cookTicks) {
                String fuelId = findFuel(trial);
                if (fuelId == null) continue;
                ItemCatalog.ItemDefinition fuel = ItemCatalog.standard().get(fuelId);
                if (!trial.remove(fuelId, 1)) continue;
                session.remainingFuelTicks += fuel.getFuelTicks();
                fuelConsumed = 1;
            }

            if (session.station == Station.BREWING_STAND && session.brewingCharges == 0) {
                if (!trial.remove("tsi:blaze_powder", 1)) {
                    session.remainingFuelTicks = fuelBefore;
                    continue;
                }
                session.brewingCharges = 20;
            }

            boolean enough = true;
            for (Map.Entry<String, Integer> ingredient : recipe.ingredients.entrySet()) {
                if (!trial.remove(ingredient.getKey(), ingredient.getValue())) {
                    enough = false;
                    break;
                }
            }
            if (!enough) {
                session.remainingFuelTicks = fuelBefore;
                session.brewingCharges = chargesBefore;
                continue;
            }
            if (trial.add(recipe.outputId, recipe.outputCount) != recipe.outputCount) {
                session.remainingFuelTicks = fuelBefore;
                session.brewingCharges = chargesBefore;
                continue;
            }

            if (session.station.usesFuel()) {
                session.remainingFuelTicks -= recipe.cookTicks;
            } else if (session.station == Station.BREWING_STAND) {
                session.brewingCharges--;
            }

            inventory.restore(trial.copyItemIds(), trial.copyCounts(), trial.getSelectedSlot());
            return new ProcessResult(recipe, fuelConsumed, session.remainingFuelTicks,
                    session.brewingCharges);
        }
        return null;
    }

    private static String findFuel(SurvivalSystems.Inventory inventory) {
        String selected = null;
        int highestTicks = 0;
        for (int slot = 0; slot < SurvivalSystems.Inventory.SIZE; slot++) {
            String id = inventory.getItemId(slot);
            if (id == null || inventory.getCount(slot) <= 0) continue;
            ItemCatalog.ItemDefinition definition = ItemCatalog.standard().get(id);
            if (definition != null && definition.getFuelTicks() > highestTicks) {
                selected = id;
                highestTicks = definition.getFuelTicks();
            }
        }
        return selected;
    }

    private static SurvivalSystems.Inventory copyInventory(SurvivalSystems.Inventory original) {
        SurvivalSystems.Inventory copy = new SurvivalSystems.Inventory();
        copy.restore(original.copyItemIds(), original.copyCounts(), original.getSelectedSlot());
        return copy;
    }

    private void register(Station station, String id, Map<String, Integer> ingredients,
                          String output, int count, int cookTicks, float experience) {
        if (station == null || id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || ingredients == null || ingredients.isEmpty()
                || output == null || !output.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || count < 1 || count > 64 || cookTicks < 0
                || Float.isNaN(experience) || Float.isInfinite(experience) || experience < 0f) {
            throw new IllegalArgumentException("Invalid station recipe.");
        }
        for (Map.Entry<String, Integer> ingredient : ingredients.entrySet()) {
            if (!ingredient.getKey().matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                    || ingredient.getValue() == null || ingredient.getValue() < 1
                    || ingredient.getValue() > 64) {
                throw new IllegalArgumentException("Invalid station recipe ingredient.");
            }
        }
        List<Recipe> list = recipes.get(station);
        for (Recipe recipe : list) if (recipe.id.equals(id)) {
            throw new IllegalArgumentException("Duplicate station recipe: " + id);
        }
        list.add(new Recipe(id, station, ingredients, output, count, cookTicks, experience));
    }

    private static Map<String, Integer> inputs(String item, int count) {
        Map<String, Integer> result = new LinkedHashMap<>();
        result.put(item, count);
        return result;
    }

    private static Map<String, Integer> inputs(String itemA, int countA,
                                                String itemB, int countB) {
        Map<String, Integer> result = inputs(itemA, countA);
        result.put(itemB, countB);
        return result;
    }

    private static Map<String, Integer> inputs(String itemA, int countA,
                                                String itemB, int countB,
                                                String itemC, int countC) {
        Map<String, Integer> result = inputs(itemA, countA, itemB, countB);
        result.put(itemC, countC);
        return result;
    }

    private void registerStandardRecipes() {
        register(Station.FURNACE, "tsi:smelt_raw_iron",
                inputs("tsi:raw_iron", 1), "tsi:iron_ingot", 1, 200, 0.7f);
        register(Station.FURNACE, "tsi:smelt_raw_gold",
                inputs("tsi:raw_gold", 1), "tsi:gold_ingot", 1, 200, 0.7f);
        register(Station.FURNACE, "tsi:smelt_raw_copper",
                inputs("tsi:raw_copper", 1), "tsi:copper_ingot", 1, 200, 0.7f);
        register(Station.FURNACE, "tsi:smelt_sand",
                inputs("tsi:sand", 1), "tsi:glass", 1, 200, 0.1f);
        register(Station.FURNACE, "tsi:smelt_cobblestone",
                inputs("tsi:cobblestone", 1), "tsi:stone", 1, 200, 0.1f);
        register(Station.FURNACE, "tsi:smelt_clay_ball",
                inputs("tsi:clay_ball", 1), "tsi:brick", 1, 200, 0.3f);
        register(Station.FURNACE, "tsi:smelt_wet_sponge",
                inputs("tsi:wet_sponge", 1), "tsi:sponge", 1, 200, 0.15f);
        register(Station.FURNACE, "tsi:charcoal_oak_log",
                inputs("tsi:oak_log", 1), "tsi:charcoal", 1, 200, 0.15f);
        String[] woods = {"spruce","birch","jungle","acacia","dark_oak","mangrove",
                "cherry","bamboo","crimson","warped","pale_oak"};
        for (String wood : woods) {
            register(Station.FURNACE, "tsi:charcoal_" + wood + "_log",
                    inputs("tsi:" + wood + "_log", 1), "tsi:charcoal", 1, 200, 0.15f);
        }

        register(Station.BLAST_FURNACE, "tsi:blast_raw_iron",
                inputs("tsi:raw_iron", 1), "tsi:iron_ingot", 1, 100, 0.7f);
        register(Station.BLAST_FURNACE, "tsi:blast_raw_gold",
                inputs("tsi:raw_gold", 1), "tsi:gold_ingot", 1, 100, 0.7f);
        register(Station.BLAST_FURNACE, "tsi:blast_raw_copper",
                inputs("tsi:raw_copper", 1), "tsi:copper_ingot", 1, 100, 0.7f);

        registerFood(Station.SMOKER, 100);
        registerFood(Station.CAMPFIRE, 600);

        register(Station.BREWING_STAND, "tsi:brew_awkward_potion",
                inputs("tsi:water_bottle", 1, "tsi:nether_wart", 1),
                "tsi:awkward_potion", 1, 0, 0f);
        register(Station.BREWING_STAND, "tsi:brew_healing_potion",
                inputs("tsi:awkward_potion", 1, "tsi:glistering_melon", 1),
                "tsi:healing_potion", 1, 0, 0f);
        register(Station.BREWING_STAND, "tsi:brew_swiftness_potion",
                inputs("tsi:awkward_potion", 1, "tsi:sugar", 1),
                "tsi:swiftness_potion", 1, 0, 0f);

        register(Station.SMITHING_TABLE, "tsi:smith_netherite_pickaxe",
                inputs("tsi:diamond_pickaxe", 1, "tsi:netherite_ingot", 1,
                        "tsi:netherite_upgrade_template", 1),
                "tsi:netherite_pickaxe", 1, 0, 0f);
        register(Station.SMITHING_TABLE, "tsi:smith_netherite_sword",
                inputs("tsi:diamond_sword", 1, "tsi:netherite_ingot", 1,
                        "tsi:netherite_upgrade_template", 1),
                "tsi:netherite_sword", 1, 0, 0f);
        register(Station.SMITHING_TABLE, "tsi:smith_netherite_axe",
                inputs("tsi:diamond_axe", 1, "tsi:netherite_ingot", 1,
                        "tsi:netherite_upgrade_template", 1),
                "tsi:netherite_axe", 1, 0, 0f);
        register(Station.SMITHING_TABLE, "tsi:smith_netherite_shovel",
                inputs("tsi:diamond_shovel", 1, "tsi:netherite_ingot", 1,
                        "tsi:netherite_upgrade_template", 1),
                "tsi:netherite_shovel", 1, 0, 0f);
        register(Station.SMITHING_TABLE, "tsi:smith_netherite_hoe",
                inputs("tsi:diamond_hoe", 1, "tsi:netherite_ingot", 1,
                        "tsi:netherite_upgrade_template", 1),
                "tsi:netherite_hoe", 1, 0, 0f);
        registerNetheriteArmor();

        registerStonecutterRecipes();
    }

    private void registerFood(Station station, int ticks) {
        register(station, "tsi:" + station.name().toLowerCase() + "_beef",
                inputs("tsi:beef", 1), "tsi:cooked_beef", 1, ticks, 0.35f);
        register(station, "tsi:" + station.name().toLowerCase() + "_porkchop",
                inputs("tsi:porkchop", 1), "tsi:cooked_porkchop", 1, ticks, 0.35f);
        register(station, "tsi:" + station.name().toLowerCase() + "_chicken",
                inputs("tsi:raw_chicken", 1), "tsi:cooked_chicken", 1, ticks, 0.35f);
        register(station, "tsi:" + station.name().toLowerCase() + "_mutton",
                inputs("tsi:raw_mutton", 1), "tsi:cooked_mutton", 1, ticks, 0.35f);
        register(station, "tsi:" + station.name().toLowerCase() + "_cod",
                inputs("tsi:raw_fish", 1), "tsi:cooked_fish", 1, ticks, 0.35f);
        register(station, "tsi:" + station.name().toLowerCase() + "_salmon",
                inputs("tsi:salmon", 1), "tsi:cooked_salmon", 1, ticks, 0.35f);
    }

    private void registerNetheriteArmor() {
        String[] armor = {"helmet","chestplate","leggings","boots"};
        for (String part : armor) {
            register(Station.SMITHING_TABLE, "tsi:smith_netherite_" + part,
                    inputs("tsi:diamond_" + part, 1, "tsi:netherite_ingot", 1,
                            "tsi:netherite_upgrade_template", 1),
                    "tsi:netherite_" + part, 1, 0, 0f);
        }
    }

    private void registerStonecutterRecipes() {
        String[] stones = {"stone","cobblestone","mossy_cobblestone","stone_bricks",
                "mossy_stone_bricks","granite","diorite","andesite","deepslate",
                "cobbled_deepslate","polished_deepslate","tuff","calcite","sandstone",
                "red_sandstone","prismarine","blackstone","end_stone","nether_bricks",
                "quartz","purpur"};
        for (String stone : stones) {
            register(Station.STONECUTTER, "tsi:cut_" + stone + "_stairs",
                    inputs("tsi:" + stone, 1), "tsi:" + stone + "_stairs", 1, 0, 0f);
            register(Station.STONECUTTER, "tsi:cut_" + stone + "_slab",
                    inputs("tsi:" + stone, 1), "tsi:" + stone + "_slab", 2, 0, 0f);
            register(Station.STONECUTTER, "tsi:cut_" + stone + "_wall",
                    inputs("tsi:" + stone, 1), "tsi:" + stone + "_wall", 1, 0, 0f);
        }
    }
}
