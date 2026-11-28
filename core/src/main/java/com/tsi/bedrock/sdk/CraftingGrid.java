package com.tsi.bedrock.sdk;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Independent shaped crafting grid for TSI Voxel.
 *
 * Patterns use one character per slot. Empty spaces are real empty slots;
 * recipes may be placed at any valid offset and may be mirrored horizontally.
 * This is a core crafting primitive and does not claim parity with any other game.
 */
public final class CraftingGrid {
    public static final int PLAYER_GRID_SIZE = 2;
    public static final int TABLE_GRID_SIZE = 3;

    public static final class Output {
        private final String itemId;
        private final int count;
        private final String recipeId;

        private Output(String itemId, int count, String recipeId) {
            this.itemId = itemId;
            this.count = count;
            this.recipeId = recipeId;
        }

        public String getItemId() { return itemId; }
        public int getCount() { return count; }
        public String getRecipeId() { return recipeId; }
    }

    public static final class Recipe {
        private final String id;
        private final String[] pattern;
        private final Map<Character, String> key;
        private final String outputId;
        private final int outputCount;

        private Recipe(String id, String[] pattern, Map<Character, String> key,
                      String outputId, int outputCount) {
            this.id = id;
            this.pattern = pattern.clone();
            this.key = Collections.unmodifiableMap(new LinkedHashMap<>(key));
            this.outputId = outputId;
            this.outputCount = outputCount;
        }

        public String getId() { return id; }
        public String getOutputId() { return outputId; }
        public int getOutputCount() { return outputCount; }
        public String[] getPattern() { return pattern.clone(); }
        public Map<Character, String> getKey() { return key; }
    }

    private final int size;
    private final String[] slots;
    private final Map<String, Recipe> recipes = new LinkedHashMap<>();

    public CraftingGrid(int size) {
        if (size != PLAYER_GRID_SIZE && size != TABLE_GRID_SIZE) {
            throw new IllegalArgumentException("Crafting grid must be 2x2 or 3x3.");
        }
        this.size = size;
        this.slots = new String[size * size];
    }

    public int getSize() { return size; }

    public String getItem(int x, int y) {
        return slots[index(x, y)];
    }

    public void setItem(int x, int y, String itemId) {
        if (itemId != null && !itemId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Item IDs must be namespaced.");
        }
        slots[index(x, y)] = itemId;
    }

    public void clear() {
        for (int i = 0; i < slots.length; i++) slots[i] = null;
    }

    public void register(String id, String[] pattern, Map<Character, String> key,
                         String outputId, int outputCount) {
        requireId(id);
        requireId(outputId);
        if (pattern == null || key == null || pattern.length < 1 || pattern.length > size
                || outputCount < 1 || outputCount > 64) {
            throw new IllegalArgumentException("Invalid shaped recipe dimensions or output.");
        }
        int width = pattern[0] == null ? 0 : pattern[0].length();
        if (width < 1 || width > size) throw new IllegalArgumentException("Recipe width is invalid.");
        boolean[] used = new boolean[Character.MAX_VALUE + 1];
        for (String row : pattern) {
            if (row == null || row.length() != width) throw new IllegalArgumentException("Recipe rows must be rectangular.");
            for (int x = 0; x < row.length(); x++) {
                char symbol = row.charAt(x);
                if (symbol == ' ') continue;
                String ingredient = key.get(symbol);
                if (ingredient == null) throw new IllegalArgumentException("Recipe symbol has no ingredient: " + symbol);
                requireId(ingredient);
                used[symbol] = true;
            }
        }
        for (Map.Entry<Character, String> entry : key.entrySet()) {
            if (entry.getKey() == ' ' || entry.getValue() == null || !used[entry.getKey()]) {
                throw new IllegalArgumentException("Recipe key contains an unused or invalid symbol.");
            }
        }
        if (recipes.containsKey(id)) throw new IllegalArgumentException("Duplicate recipe ID: " + id);
        recipes.put(id, new Recipe(id, pattern, key, outputId, outputCount));
    }

    public Recipe findMatch() {
        for (Recipe recipe : recipes.values()) {
            if (matches(recipe, false) || matches(recipe, true)) return recipe;
        }
        return null;
    }

    public Output craft() {
        Recipe recipe = findMatch();
        if (recipe == null) return null;
        // A successful shaped match consumes exactly one item from each occupied slot.
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (slots[index(x, y)] != null) slots[index(x, y)] = null;
            }
        }
        return new Output(recipe.outputId, recipe.outputCount, recipe.id);
    }

    private boolean matches(Recipe recipe, boolean mirrored) {
        int height = recipe.pattern.length;
        int width = recipe.pattern[0].length();
        for (int offsetY = 0; offsetY <= size - height; offsetY++) {
            for (int offsetX = 0; offsetX <= size - width; offsetX++) {
                if (matchesAt(recipe, mirrored, offsetX, offsetY)) return true;
            }
        }
        return false;
    }

    private boolean matchesAt(Recipe recipe, boolean mirrored, int offsetX, int offsetY) {
        int height = recipe.pattern.length;
        int width = recipe.pattern[0].length();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                String expected = null;
                int localX = x - offsetX;
                int localY = y - offsetY;
                if (localX >= 0 && localX < width && localY >= 0 && localY < height) {
                    if (mirrored) localX = width - 1 - localX;
                    char symbol = recipe.pattern[localY].charAt(localX);
                    if (symbol != ' ') expected = recipe.key.get(symbol);
                }
                String actual = slots[index(x, y)];
                if (expected == null ? actual != null : !expected.equals(actual)) return false;
            }
        }
        return true;
    }

    private int index(int x, int y) {
        if (x < 0 || y < 0 || x >= size || y >= size) throw new IndexOutOfBoundsException();
        return y * size + x;
    }

    private static void requireId(String id) {
        if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Namespaced ID required.");
        }
    }

    public static CraftingGrid standardTable() {
        CraftingGrid grid = new CraftingGrid(TABLE_GRID_SIZE);
        grid.register("tsi:wooden_pickaxe", new String[]{"PPP", " S ", " S "},
                key('P', "tsi:planks", 'S', "tsi:stick"), "tsi:wooden_pickaxe", 1);
        grid.register("tsi:wooden_axe", new String[]{"PP ", "PS ", " S "},
                key('P', "tsi:planks", 'S', "tsi:stick"), "tsi:wooden_axe", 1);
        grid.register("tsi:wooden_sword", new String[]{"P", "P", "S"},
                key('P', "tsi:planks", 'S', "tsi:stick"), "tsi:wooden_sword", 1);
        grid.register("tsi:crafting_table", new String[]{"PP", "PP"},
                key('P', "tsi:planks"), "tsi:crafting_table", 1);
        grid.register("tsi:chest", new String[]{"PPP", "P P", "PPP"},
                key('P', "tsi:planks"), "tsi:chest", 1);
        grid.register("tsi:oak_door", new String[]{"PP", "PP", "PP"},
                key('P', "tsi:planks"), "tsi:oak_door", 3);
        grid.register("tsi:torch", new String[]{"C", "S"},
                key('C', "tsi:coal", 'S', "tsi:stick"), "tsi:torch", 4);
        return grid;
    }

    private static Map<Character, String> key(Object... values) {
        Map<Character, String> map = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            map.put((Character) values[i], (String) values[i + 1]);
        }
        return map;
    }
}
