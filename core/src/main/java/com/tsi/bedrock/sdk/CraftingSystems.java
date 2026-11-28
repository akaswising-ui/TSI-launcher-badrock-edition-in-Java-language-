package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Original data-driven crafting engine for TSI Voxel.
 *
 * Supports the 2x2 player grid, 3x3 crafting-table grid, shaped and shapeless
 * recipes, recipe-book crafting, atomic inventory transactions and grid crafting.
 */
public final class CraftingSystems {
    public enum Station { PLAYER, CRAFTING_TABLE }
    public enum Kind { SHAPED, SHAPELESS }

    private static final CraftingSystems STANDARD = createStandard();

    public static CraftingSystems standard() { return STANDARD; }

    public static final class Recipe {
        private final String id;
        private final String outputId;
        private final int outputCount;
        private final Station station;
        private final Kind kind;
        private final String[] pattern;
        private final Map<Character, String> key;
        private final Map<String, Integer> ingredients;

        private Recipe(String id, String outputId, int outputCount, Station station,
                       Kind kind, String[] pattern, Map<Character, String> key,
                       Map<String, Integer> ingredients) {
            this.id = id;
            this.outputId = outputId;
            this.outputCount = outputCount;
            this.station = station;
            this.kind = kind;
            this.pattern = pattern == null ? new String[0] : pattern.clone();
            this.key = Collections.unmodifiableMap(new LinkedHashMap<>(key));
            this.ingredients = Collections.unmodifiableMap(new LinkedHashMap<>(ingredients));
        }

        public String getId() { return id; }
        public String getOutputId() { return outputId; }
        public int getOutputCount() { return outputCount; }
        public Station getStation() { return station; }
        public Kind getKind() { return kind; }
        public List<String> getPattern() {
            List<String> result = new ArrayList<>();
            Collections.addAll(result, pattern);
            return Collections.unmodifiableList(result);
        }
        public Map<Character, String> getKey() { return key; }
        public Map<String, Integer> getIngredients() { return ingredients; }
    }

    /** Mutable 2x2 or 3x3 crafting grid. Each occupied cell holds one item stack. */
    public static final class CraftingGrid {
        private final int width;
        private final int height;
        private final String[] itemIds;
        private final int[] counts;

        public CraftingGrid(int width, int height) {
            if ((width != 2 && width != 3) || (height != 2 && height != 3)
                    || width * height > 9) {
                throw new IllegalArgumentException("Crafting grid must be 2x2 or 3x3.");
            }
            this.width = width;
            this.height = height;
            this.itemIds = new String[width * height];
            this.counts = new int[width * height];
        }

        public int getWidth() { return width; }
        public int getHeight() { return height; }
        public int size() { return itemIds.length; }
        public String getItemId(int slot) { check(slot); return itemIds[slot]; }
        public int getCount(int slot) { check(slot); return counts[slot]; }

        public void setSlot(int slot, String itemId, int count) {
            check(slot);
            if (count < 0 || count > 64 || (count > 0 && itemId == null)) {
                throw new IllegalArgumentException("Invalid crafting-grid slot.");
            }
            if (count == 0) {
                itemIds[slot] = null;
                counts[slot] = 0;
                return;
            }
            if (!itemId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException("Crafting ingredients must use namespaced IDs.");
            }
            itemIds[slot] = itemId;
            counts[slot] = count;
        }

        public void clear() {
            for (int i = 0; i < itemIds.length; i++) {
                itemIds[i] = null;
                counts[i] = 0;
            }
        }

        private void consume(int slot, int amount) {
            if (amount < 0 || counts[slot] < amount) {
                throw new IllegalStateException("Crafting grid changed during a recipe transaction.");
            }
            counts[slot] -= amount;
            if (counts[slot] == 0) itemIds[slot] = null;
        }

        private void check(int slot) {
            if (slot < 0 || slot >= itemIds.length) {
                throw new IndexOutOfBoundsException("Crafting grid slot: " + slot);
            }
        }
    }

    private static final class Match {
        private final Recipe recipe;
        private final int offsetX;
        private final int offsetY;
        private Match(Recipe recipe, int offsetX, int offsetY) {
            this.recipe = recipe; this.offsetX = offsetX; this.offsetY = offsetY;
        }
    }

    private final Map<String, Recipe> byId = new LinkedHashMap<>();
    private final Map<String, List<Recipe>> byOutput = new LinkedHashMap<>();

    private CraftingSystems() { }

    public List<Recipe> getRecipes() {
        return Collections.unmodifiableList(new ArrayList<>(byId.values()));
    }

    /** Player recipes are available at both stations; table recipes require a 3x3 table. */
    public List<Recipe> getRecipes(Station station) {
        if (station == null) throw new IllegalArgumentException("Crafting station is required.");
        List<Recipe> result = new ArrayList<>();
        for (Recipe recipe : byId.values()) {
            if (recipe.station == Station.PLAYER || station == Station.CRAFTING_TABLE) {
                result.add(recipe);
            }
        }
        return Collections.unmodifiableList(result);
    }

    public int getRecipeCount(Station station) { return getRecipes(station).size(); }

    public boolean canCraft(SurvivalSystems.Inventory inventory, String outputId) {
        return canCraft(inventory, outputId, Station.PLAYER);
    }

    public boolean canCraft(SurvivalSystems.Inventory inventory, String outputId, Station station) {
        if (inventory == null || outputId == null || station == null) return false;
        List<Recipe> recipes = byOutput.get(outputId);
        if (recipes == null) return false;
        for (Recipe recipe : recipes) {
            if (!stationAllows(recipe, station)) continue;
            if (hasIngredients(inventory, recipe.ingredients)) return true;
        }
        return false;
    }

    /**
     * Recipe-book crafting from inventory. The book selects a matching registered
     * recipe and performs the same ingredient/output-capacity transaction as a grid.
     */
    public boolean craft(SurvivalSystems.Inventory inventory, String outputId) {
        return craft(inventory, outputId, Station.PLAYER);
    }

    public boolean craft(SurvivalSystems.Inventory inventory, String outputId, Station station) {
        if (!canCraft(inventory, outputId, station)) return false;
        List<Recipe> recipes = byOutput.get(outputId);
        for (Recipe recipe : recipes) {
            if (!stationAllows(recipe, station) || !hasIngredients(inventory, recipe.ingredients)) continue;
            return commitInventoryCraft(inventory, recipe);
        }
        return false;
    }

    public Recipe findMatch(CraftingGrid grid, Station station) {
        if (grid == null || station == null) return null;
        Match match = findMatchInternal(grid, station);
        return match == null ? null : match.recipe;
    }

    public boolean craft(CraftingGrid grid, SurvivalSystems.Inventory inventory, Station station) {
        if (grid == null || inventory == null || station == null) return false;
        Match match = findMatchInternal(grid, station);
        if (match == null) return false;

        SurvivalSystems.Inventory simulated = copyInventory(inventory);
        if (simulated.add(match.recipe.outputId, match.recipe.outputCount) != match.recipe.outputCount) {
            return false;
        }

        if (match.recipe.kind == Kind.SHAPED) {
            for (int row = 0; row < match.recipe.pattern.length; row++) {
                String line = match.recipe.pattern[row];
                for (int col = 0; col < line.length(); col++) {
                    if (line.charAt(col) == ' ') continue;
                    int slot = (match.offsetY + row) * grid.width + match.offsetX + col;
                    grid.consume(slot, 1);
                }
            }
        } else {
            Map<String, Integer> remaining = new LinkedHashMap<>(match.recipe.ingredients);
            for (int slot = 0; slot < grid.size() && !remaining.isEmpty(); slot++) {
                String itemId = grid.itemIds[slot];
                if (itemId == null || !remaining.containsKey(itemId)) continue;
                int take = Math.min(grid.counts[slot], remaining.get(itemId));
                grid.consume(slot, take);
                int left = remaining.get(itemId) - take;
                if (left == 0) remaining.remove(itemId);
                else remaining.put(itemId, left);
            }
            if (!remaining.isEmpty()) throw new IllegalStateException("Matched shapeless recipe lost its ingredients.");
        }

        inventory.restore(simulated.copyItemIds(), simulated.copyCounts(), simulated.getSelectedSlot());
        return true;
    }

    private Match findMatchInternal(CraftingGrid grid, Station station) {
        for (Recipe recipe : byId.values()) {
            if (!stationAllows(recipe, station)) continue;
            if (recipe.kind == Kind.SHAPED) {
                if (recipe.pattern.length > grid.height || recipe.pattern[0].length() > grid.width) continue;
                for (int y = 0; y <= grid.height - recipe.pattern.length; y++) {
                    for (int x = 0; x <= grid.width - recipe.pattern[0].length(); x++) {
                        if (matchesShaped(grid, recipe, x, y)) return new Match(recipe, x, y);
                    }
                }
            } else if (matchesShapeless(grid, recipe)) {
                return new Match(recipe, 0, 0);
            }
        }
        return null;
    }

    private boolean matchesShaped(CraftingGrid grid, Recipe recipe, int offsetX, int offsetY) {
        int patternHeight = recipe.pattern.length;
        int patternWidth = recipe.pattern[0].length();
        for (int y = 0; y < grid.height; y++) {
            for (int x = 0; x < grid.width; x++) {
                int slot = y * grid.width + x;
                int px = x - offsetX, py = y - offsetY;
                char symbol = (px >= 0 && py >= 0 && py < patternHeight && px < patternWidth)
                        ? recipe.pattern[py].charAt(px) : ' ';
                String expected = symbol == ' ' ? null : recipe.key.get(symbol);
                if (expected == null) {
                    if (grid.itemIds[slot] != null || grid.counts[slot] != 0) return false;
                } else if (!expected.equals(grid.itemIds[slot]) || grid.counts[slot] < 1) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean matchesShapeless(CraftingGrid grid, Recipe recipe) {
        Map<String, Integer> actual = new LinkedHashMap<>();
        for (int slot = 0; slot < grid.size(); slot++) {
            String id = grid.itemIds[slot];
            if (id == null) continue;
            actual.put(id, actual.getOrDefault(id, 0) + grid.counts[slot]);
        }
        return actual.equals(recipe.ingredients);
    }

    private boolean commitInventoryCraft(SurvivalSystems.Inventory inventory, Recipe recipe) {
        SurvivalSystems.Inventory simulated = copyInventory(inventory);
        for (Map.Entry<String, Integer> ingredient : recipe.ingredients.entrySet()) {
            if (!simulated.remove(ingredient.getKey(), ingredient.getValue())) return false;
        }
        if (simulated.add(recipe.outputId, recipe.outputCount) != recipe.outputCount) return false;
        inventory.restore(simulated.copyItemIds(), simulated.copyCounts(), simulated.getSelectedSlot());
        return true;
    }

    private static boolean hasIngredients(SurvivalSystems.Inventory inventory,
                                          Map<String, Integer> ingredients) {
        for (Map.Entry<String, Integer> entry : ingredients.entrySet()) {
            if (inventory.count(entry.getKey()) < entry.getValue()) return false;
        }
        return true;
    }

    private static boolean stationAllows(Recipe recipe, Station station) {
        return recipe.station == Station.PLAYER || station == Station.CRAFTING_TABLE;
    }

    private static SurvivalSystems.Inventory copyInventory(SurvivalSystems.Inventory original) {
        SurvivalSystems.Inventory copy = new SurvivalSystems.Inventory();
        copy.restore(original.copyItemIds(), original.copyCounts(), original.getSelectedSlot());
        return copy;
    }

    private void addShaped(String id, String output, int count, Station station,
                           String[] pattern, Map<Character, String> key) {
        if (id == null || output == null || count < 1 || station == null
                || pattern == null || pattern.length < 1 || pattern.length > 3
                || key == null || key.isEmpty()) {
            throw new IllegalArgumentException("Invalid shaped recipe definition.");
        }
        int width = pattern[0].length();
        if (width < 1 || width > 3) throw new IllegalArgumentException("Recipe width must be 1..3.");
        Map<String, Integer> ingredients = new LinkedHashMap<>();
        for (String row : pattern) {
            if (row == null || row.length() != width) throw new IllegalArgumentException("Shaped recipe rows must have equal width.");
            for (int i = 0; i < row.length(); i++) {
                char symbol = row.charAt(i);
                if (symbol == ' ') continue;
                String item = key.get(symbol);
                if (item == null) throw new IllegalArgumentException("Recipe pattern symbol has no ingredient: " + symbol);
                ingredients.put(item, ingredients.getOrDefault(item, 0) + 1);
            }
        }
        if (ingredients.isEmpty()) throw new IllegalArgumentException("Shaped recipe cannot be empty.");
        register(new Recipe(id, output, count, station, Kind.SHAPED, pattern, key, ingredients));
    }

    private void addShapeless(String id, String output, int count, Station station,
                              Map<String, Integer> ingredients) {
        if (ingredients == null || ingredients.isEmpty()) throw new IllegalArgumentException("Shapeless recipe cannot be empty.");
        register(new Recipe(id, output, count, station, Kind.SHAPELESS,
                null, Collections.emptyMap(), ingredients));
    }

    private void register(Recipe recipe) {
        if (byId.containsKey(recipe.id)) throw new IllegalArgumentException("Duplicate recipe ID: " + recipe.id);
        if (!recipe.outputId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Recipe output must use a namespaced ID.");
        }
        byId.put(recipe.id, recipe);
        byOutput.computeIfAbsent(recipe.outputId, ignored -> new ArrayList<>()).add(recipe);
    }

    private static Map<Character, String> key(char symbol, String itemId) {
        Map<Character, String> result = new LinkedHashMap<>();
        result.put(symbol, itemId);
        return result;
    }

    private static Map<Character, String> key(char a, String itemA, char b, String itemB) {
        Map<Character, String> result = key(a, itemA);
        result.put(b, itemB);
        return result;
    }

    private static Map<Character, String> key(char a, String itemA, char b, String itemB,
                                               char c, String itemC) {
        Map<Character, String> result = key(a, itemA, b, itemB);
        result.put(c, itemC);
        return result;
    }

    private static CraftingSystems createStandard() {
        CraftingSystems book = new CraftingSystems();
        book.addShaped("planks_generic", "tsi:planks", 4, Station.PLAYER,
                new String[]{"W"}, key('W', "tsi:wood"));
        book.addShaped("sticks", "tsi:stick", 4, Station.PLAYER,
                new String[]{"P", "P"}, key('P', "tsi:planks"));
        book.addShaped("crafting_table", "tsi:crafting_table", 1, Station.PLAYER,
                new String[]{"PP", "PP"}, key('P', "tsi:planks"));
        book.addShaped("wooden_button", "tsi:oak_button", 1, Station.PLAYER,
                new String[]{"P"}, key('P', "tsi:oak_planks"));
        book.addShaped("wooden_pressure_plate", "tsi:oak_pressure_plate", 1, Station.PLAYER,
                new String[]{"PP"}, key('P', "tsi:oak_planks"));
        book.addShaped("torch", "tsi:torch", 4, Station.PLAYER,
                new String[]{"C", "S"}, key('C', "tsi:coal", 'S', "tsi:stick"));
        book.addShaped("flint_and_steel", "tsi:flint_and_steel", 1, Station.PLAYER,
                new String[]{"I", "F"}, key('I', "tsi:iron_ingot", 'F', "tsi:flint"));
        book.addShaped("shears", "tsi:shears", 1, Station.PLAYER,
                new String[]{" I", "I "}, key('I', "tsi:iron_ingot"));
        book.addShaped("iron_nuggets_from_ingot", "tsi:iron_nugget", 9, Station.PLAYER,
                new String[]{"I"}, key('I', "tsi:iron_ingot"));

        // Wood families: every species gets its own planks, slabs, stairs, doors and storage pieces.
        String[] woods = {"oak","spruce","birch","jungle","acacia","dark_oak","mangrove",
                "cherry","bamboo","crimson","warped","pale_oak"};
        for (String wood : woods) {
            String log = "tsi:" + wood + "_log";
            String stripped = "tsi:stripped_" + wood + "_log";
            String planks = "tsi:" + wood + "_planks";
            String slab = "tsi:" + wood + "_slab";
            String stairs = "tsi:" + wood + "_stairs";
            String door = "tsi:" + wood + "_door";
            String trapdoor = "tsi:" + wood + "_trapdoor";
            String fence = "tsi:" + wood + "_fence";
            String gate = "tsi:" + wood + "_fence_gate";
            String sign = "tsi:" + wood + "_sign";
            book.addShaped(wood + "_planks_from_log", planks, 4, Station.PLAYER,
                    new String[]{"L"}, key('L', log));
            book.addShaped(wood + "_planks_from_stripped_log", planks, 4, Station.PLAYER,
                    new String[]{"L"}, key('L', stripped));
            book.addShaped(wood + "_slab", slab, 6, Station.CRAFTING_TABLE,
                    new String[]{"PPP"}, key('P', planks));
            book.addShaped(wood + "_stairs", stairs, 4, Station.CRAFTING_TABLE,
                    new String[]{"P  ", "PP ", "PPP"}, key('P', planks));
            book.addShaped(wood + "_door", door, 3, Station.CRAFTING_TABLE,
                    new String[]{"PP", "PP", "PP"}, key('P', planks));
            book.addShaped(wood + "_trapdoor", trapdoor, 2, Station.CRAFTING_TABLE,
                    new String[]{"PPP", "PPP"}, key('P', planks));
            book.addShaped(wood + "_fence", fence, 3, Station.CRAFTING_TABLE,
                    new String[]{"PSP", "PSP"}, key('P', planks, 'S', "tsi:stick"));
            book.addShaped(wood + "_fence_gate", gate, 1, Station.CRAFTING_TABLE,
                    new String[]{"SPS", "SPS"}, key('P', planks, 'S', "tsi:stick"));
            book.addShaped(wood + "_sign", sign, 3, Station.CRAFTING_TABLE,
                    new String[]{"PPP", "PPP", " S "}, key('P', planks, 'S', "tsi:stick"));
        }

        // Core 3x3 building, storage and workstation recipes.
        book.addShaped("furnace", "tsi:furnace", 1, Station.CRAFTING_TABLE,
                new String[]{"CCC", "C C", "CCC"}, key('C', "tsi:cobblestone"));
        book.addShaped("chest", "tsi:chest", 1, Station.CRAFTING_TABLE,
                new String[]{"PPP", "P P", "PPP"}, key('P', "tsi:planks"));
        book.addShaped("oak_door", "tsi:oak_door", 3, Station.CRAFTING_TABLE,
                new String[]{"PP", "PP", "PP"}, key('P', "tsi:planks"));
        book.addShaped("oak_trapdoor", "tsi:oak_trapdoor", 2, Station.CRAFTING_TABLE,
                new String[]{"PPP", "PPP"}, key('P', "tsi:planks"));
        book.addShaped("stone_bricks", "tsi:stone_bricks", 4, Station.PLAYER,
                new String[]{"SS", "SS"}, key('S', "tsi:stone"));
        book.addShaped("stone_slab", "tsi:stone_slab", 6, Station.CRAFTING_TABLE,
                new String[]{"SSS"}, key('S', "tsi:stone"));
        book.addShaped("stone_stairs", "tsi:stone_stairs", 4, Station.CRAFTING_TABLE,
                new String[]{"S  ", "SS ", "SSS"}, key('S', "tsi:stone"));
        book.addShaped("glass_panes", "tsi:glass_pane", 16, Station.CRAFTING_TABLE,
                new String[]{"GGG", "GGG"}, key('G', "tsi:glass"));
        book.addShaped("ladder", "tsi:ladder", 3, Station.CRAFTING_TABLE,
                new String[]{"S S", "SSS", "S S"}, key('S', "tsi:stick"));
        book.addShaped("bookshelf", "tsi:bookshelf", 1, Station.CRAFTING_TABLE,
                new String[]{"PPP", "BBB", "PPP"}, key('P', "tsi:planks", 'B', "tsi:book"));
        book.addShaped("paper", "tsi:paper", 3, Station.CRAFTING_TABLE,
                new String[]{"CCC"}, key('C', "tsi:sugar_cane"));
        book.addShaped("book", "tsi:book", 1, Station.PLAYER,
                new String[]{"PL", "P ", "P "}, key('P', "tsi:paper", 'L', "tsi:leather"));
        book.addShaped("brick_block", "tsi:bricks", 1, Station.PLAYER,
                new String[]{"BB", "BB"}, key('B', "tsi:brick"));
        book.addShaped("bow", "tsi:bow", 1, Station.CRAFTING_TABLE,
                new String[]{" BS", "B S", " BS"}, key('B', "tsi:stick", 'S', "tsi:string"));
        book.addShaped("arrows", "tsi:arrow", 4, Station.CRAFTING_TABLE,
                new String[]{"F", "S", "P"}, key('F', "tsi:flint", 'S', "tsi:stick", 'P', "tsi:feather"));
        book.addShaped("bucket", "tsi:bucket", 1, Station.CRAFTING_TABLE,
                new String[]{"I I", " I "}, key('I', "tsi:iron_ingot"));
        book.addShaped("netherite_ingot", "tsi:netherite_ingot", 1, Station.CRAFTING_TABLE,
                new String[]{"SGS", "GSG", "SGS"}, key('S', "tsi:netherite_scrap", 'G', "tsi:gold_ingot"));
        book.addShaped("bread", "tsi:bread", 1, Station.CRAFTING_TABLE,
                new String[]{"WWW"}, key('W', "tsi:wheat"));
        book.addShaped("golden_apple", "tsi:golden_apple", 1, Station.CRAFTING_TABLE,
                new String[]{"GGG", "GAG", "GGG"}, key('G', "tsi:gold_ingot", 'A', "tsi:apple"));
        book.addShaped("redstone_block", "tsi:redstone_block", 1, Station.CRAFTING_TABLE,
                new String[]{"RRR", "RRR", "RRR"}, key('R', "tsi:redstone_dust"));
        book.addShaped("iron_block", "tsi:iron_block", 1, Station.CRAFTING_TABLE,
                new String[]{"III", "III", "III"}, key('I', "tsi:iron_ingot"));
        book.addShaped("gold_block", "tsi:gold_block", 1, Station.CRAFTING_TABLE,
                new String[]{"GGG", "GGG", "GGG"}, key('G', "tsi:gold_ingot"));
        book.addShaped("diamond_block", "tsi:diamond_block", 1, Station.CRAFTING_TABLE,
                new String[]{"DDD", "DDD", "DDD"}, key('D', "tsi:diamond"));
        book.addShaped("emerald_block", "tsi:emerald_block", 1, Station.CRAFTING_TABLE,
                new String[]{"EEE", "EEE", "EEE"}, key('E', "tsi:emerald"));
        book.addShaped("lever", "tsi:lever", 1, Station.PLAYER,
                new String[]{"S", "C"}, key('S', "tsi:stick", 'C', "tsi:cobblestone"));
        book.addShaped("stone_button", "tsi:stone_button", 1, Station.PLAYER,
                new String[]{"S"}, key('S', "tsi:stone"));
        book.addShaped("redstone_torch", "tsi:redstone_torch", 1, Station.PLAYER,
                new String[]{"R", "S"}, key('R', "tsi:redstone_dust", 'S', "tsi:stick"));
        book.addShaped("repeater", "tsi:repeater", 1, Station.CRAFTING_TABLE,
                new String[]{"TRT", "SSS"}, key('T', "tsi:redstone_torch", 'R', "tsi:redstone_dust",
                        'S', "tsi:stone"));
        book.addShaped("comparator", "tsi:comparator", 1, Station.CRAFTING_TABLE,
                new String[]{" T ", "TQT", "SSS"}, key('T', "tsi:redstone_torch", 'Q', "tsi:quartz",
                        'S', "tsi:stone"));
        book.addShaped("tnt", "tsi:tnt", 1, Station.CRAFTING_TABLE,
                new String[]{"GSG", "SGS", "GSG"}, key('G', "tsi:gunpowder", 'S', "tsi:sand"));

        // Tool and weapon families.
        registerToolSet(book, "wooden", "tsi:planks");
        registerToolSet(book, "stone", "tsi:cobblestone");
        registerToolSet(book, "iron", "tsi:iron_ingot");
        registerToolSet(book, "diamond", "tsi:diamond");
        book.addShaped("fishing_rod", "tsi:fishing_rod", 1, Station.CRAFTING_TABLE,
                new String[]{"  S", " ST", "S T"}, key('S', "tsi:stick", 'T', "tsi:string"));
        book.addShaped("shield", "tsi:shield", 1, Station.CRAFTING_TABLE,
                new String[]{"PIP", "PPP", " P "}, key('P', "tsi:planks", 'I', "tsi:iron_ingot"));

        // Armor patterns.
        registerArmorSet(book, "leather", "tsi:leather");
        registerArmorSet(book, "iron", "tsi:iron_ingot");
        registerArmorSet(book, "diamond", "tsi:diamond");

        return book;
    }

    private static void registerToolSet(CraftingSystems book, String tier, String material) {
        String outputPrefix = "tsi:" + tier + "_";
        String stem = material.equals("tsi:planks") ? "P"
                : material.equals("tsi:cobblestone") ? "C"
                : material.equals("tsi:iron_ingot") ? "I" : "D";
        char m = stem.charAt(0);
        Map<Character, String> key = key(m, material, 'S', "tsi:stick");
        book.addShaped(tier + "_pickaxe", outputPrefix + "pickaxe", 1, Station.CRAFTING_TABLE,
                new String[]{"" + m + m + m, " S ", " S "}, key);
        book.addShaped(tier + "_axe", outputPrefix + "axe", 1, Station.CRAFTING_TABLE,
                new String[]{"" + m + m + " ", "" + m + "S ", " S "}, key);
        book.addShaped(tier + "_shovel", outputPrefix + "shovel", 1, Station.CRAFTING_TABLE,
                new String[]{"" + m, "S", "S"}, key);
        book.addShaped(tier + "_hoe", outputPrefix + "hoe", 1, Station.CRAFTING_TABLE,
                new String[]{"" + m + m + " ", " S ", " S "}, key);
        book.addShaped(tier + "_sword", outputPrefix + "sword", 1, Station.CRAFTING_TABLE,
                new String[]{"" + m, "S", "S"}, key);
    }

    private static void registerArmorSet(CraftingSystems book, String tier, String material) {
        String prefix = "tsi:" + tier + "_";
        Map<Character, String> key = key('M', material);
        book.addShaped(tier + "_helmet", prefix + "helmet", 1, Station.CRAFTING_TABLE,
                new String[]{"MMM", "M M"}, key);
        book.addShaped(tier + "_chestplate", prefix + "chestplate", 1, Station.CRAFTING_TABLE,
                new String[]{"M M", "MMM", "MMM"}, key);
        book.addShaped(tier + "_leggings", prefix + "leggings", 1, Station.CRAFTING_TABLE,
                new String[]{"MMM", "M M", "M M"}, key);
        book.addShaped(tier + "_boots", prefix + "boots", 1, Station.CRAFTING_TABLE,
                new String[]{"M M", "M M"}, key);
    }

    private static Map<String, Integer> ingredients(String id1, int count1) {
        Map<String, Integer> result = new LinkedHashMap<>();
        result.put(id1, count1);
        return result;
    }
    private static Map<String, Integer> ingredients(String id1, int count1,
                                                     String id2, int count2) {
        Map<String, Integer> result = ingredients(id1, count1);
        result.put(id2, count2);
        return result;
    }
}
