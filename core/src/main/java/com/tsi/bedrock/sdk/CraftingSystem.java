package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Original, data-driven crafting engine.
 *
 * Supports 2x2 player grids and 3x3 workbench grids, shaped and shapeless recipes,
 * item tags, station tags, priority, recipe groups and atomic inventory crafting.
 * Recipe mechanics follow the public Bedrock recipe concepts, but this is TSI code
 * and uses TSI item identifiers and original data.
 */
public final class CraftingSystem {
    public static final String INVENTORY_STATION = "inventory";
    public static final String TABLE_STATION = "crafting_table";

    public static final class Stack {
        private String itemId;
        private int count;

        public Stack(String itemId, int count) {
            if (count < 0 || count > 64 || (count > 0 && (itemId == null || !validId(itemId)))) {
                throw new IllegalArgumentException("Invalid crafting stack.");
            }
            this.itemId = count == 0 ? null : itemId;
            this.count = count;
        }
        public String getItemId() { return itemId; }
        public int getCount() { return count; }
    }

    public static final class Grid {
        private final int size;
        private final Stack[] slots;

        public Grid(int size) {
            if (size != 2 && size != 3) throw new IllegalArgumentException("Crafting grid must be 2x2 or 3x3.");
            this.size = size;
            this.slots = new Stack[size * size];
        }
        public int getSize() { return size; }
        public int getSlotCount() { return slots.length; }
        public Stack get(int slot) { checkSlot(slot); return slots[slot]; }
        public void set(int slot, String itemId, int count) {
            checkSlot(slot);
            slots[slot] = count == 0 ? null : new Stack(itemId, count);
        }
        public void clear() { Arrays.fill(slots, null); }
        private void checkSlot(int slot) {
            if (slot < 0 || slot >= slots.length) throw new IndexOutOfBoundsException("Crafting slot " + slot);
        }
    }

    public static final class Ingredient {
        private final String itemId;
        private final String tag;
        private final int count;

        private Ingredient(String itemId, String tag, int count) {
            if ((itemId == null) == (tag == null) || count < 1 || count > 64) {
                throw new IllegalArgumentException("Ingredient must have exactly one item or tag and a valid count.");
            }
            if (itemId != null && !validId(itemId)) throw new IllegalArgumentException("Invalid ingredient ID.");
            if (tag != null && !tag.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("Invalid item tag.");
            this.itemId = itemId;
            this.tag = tag;
            this.count = count;
        }
        public static Ingredient item(String itemId) { return new Ingredient(itemId, null, 1); }
        public static Ingredient item(String itemId, int count) { return new Ingredient(itemId, null, count); }
        public static Ingredient tag(String tag) { return new Ingredient(null, tag, 1); }
        public static Ingredient tag(String tag, int count) { return new Ingredient(null, tag, count); }
        public String getItemId() { return itemId; }
        public String getTag() { return tag; }
        public int getCount() { return count; }
        public boolean matches(String candidate, Map<String, Set<String>> tags) {
            if (candidate == null) return false;
            if (itemId != null) return itemId.equals(candidate);
            Set<String> values = tags.get(tag);
            return values != null && values.contains(candidate);
        }
        String displayKey() { return itemId != null ? itemId : "#" + tag; }
    }

    public static final class Recipe {
        public enum Type { SHAPED, SHAPELESS }

        private final String id;
        private final Type type;
        private final String[] pattern;
        private final Map<Character, Ingredient> keys;
        private final List<Ingredient> ingredients;
        private final String outputId;
        private final int outputCount;
        private final Set<String> stationTags;
        private final int priority;
        private final String group;

        private Recipe(String id, Type type, String[] pattern, Map<Character, Ingredient> keys,
                       List<Ingredient> ingredients, String outputId, int outputCount,
                       Set<String> stationTags, int priority, String group) {
            this.id = id;
            this.type = type;
            this.pattern = pattern == null ? new String[0] : pattern.clone();
            this.keys = Collections.unmodifiableMap(new LinkedHashMap<>(keys));
            this.ingredients = Collections.unmodifiableList(new ArrayList<>(ingredients));
            this.outputId = outputId;
            this.outputCount = outputCount;
            this.stationTags = Collections.unmodifiableSet(new LinkedHashSet<>(stationTags));
            this.priority = priority;
            this.group = group == null ? "" : group;
        }
        public String getId() { return id; }
        public Type getType() { return type; }
        public String[] getPattern() { return pattern.clone(); }
        public Map<Character, Ingredient> getKeys() { return keys; }
        public List<Ingredient> getIngredientList() { return ingredients; }
        public String getOutputId() { return outputId; }
        public int getOutputCount() { return outputCount; }
        public Set<String> getStationTags() { return stationTags; }
        public int getPriority() { return priority; }
        public String getGroup() { return group; }
        public Map<String, Integer> getIngredients() {
            Map<String, Integer> result = new LinkedHashMap<>();
            if (type == Type.SHAPED) {
                for (String row : pattern) for (int i=0;i<row.length();i++) {
                    char symbol = row.charAt(i);
                    if (symbol == ' ') continue;
                    Ingredient ingredient = keys.get(symbol);
                    result.put(ingredient.displayKey(),
                            result.getOrDefault(ingredient.displayKey(), 0) + ingredient.count);
                }
            } else {
                for (Ingredient ingredient : ingredients) {
                    result.put(ingredient.displayKey(),
                            result.getOrDefault(ingredient.displayKey(), 0) + ingredient.count);
                }
            }
            return Collections.unmodifiableMap(result);
        }
    }

    public static final class Match {
        private final Recipe recipe;
        private final int[] consumed;
        private Match(Recipe recipe, int[] consumed) { this.recipe = recipe; this.consumed = consumed; }
        public Recipe getRecipe() { return recipe; }
        public int getConsumedCount(int slot) { return consumed[slot]; }
        public int[] copyConsumedCounts() { return consumed.clone(); }
    }

    public static final class CraftResult {
        private final String itemId;
        private final int count;
        private final Recipe recipe;
        private CraftResult(Recipe recipe) {
            this.recipe = recipe;
            this.itemId = recipe.outputId;
            this.count = recipe.outputCount;
        }
        public String getItemId() { return itemId; }
        public int getCount() { return count; }
        public Recipe getRecipe() { return recipe; }
    }

    private final Map<String, Recipe> recipes = new LinkedHashMap<>();
    private final Map<String, Set<String>> itemTags = new LinkedHashMap<>();

    public CraftingSystem() { }

    public static CraftingSystem standard() {
        CraftingSystem system = new CraftingSystem();
        system.registerStandardTags();
        system.registerStandardRecipes();
        return system;
    }

    public void registerItemTag(String tag, Set<String> ids) {
        if (tag == null || !tag.matches("[a-z0-9_.-]+") || ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException("Tag and at least one item ID are required.");
        }
        Set<String> validated = new LinkedHashSet<>();
        for (String id : ids) {
            if (!validId(id)) throw new IllegalArgumentException("Invalid tag member: " + id);
            validated.add(id);
        }
        itemTags.put(tag, Collections.unmodifiableSet(validated));
    }

    public void registerShaped(String id, String outputId, int outputCount, String[] pattern,
                               Map<Character, Ingredient> keys, Set<String> stations,
                               int priority, String group) {
        validateRecipe(id, outputId, outputCount, stations);
        if (pattern == null || pattern.length < 1 || pattern.length > 3 || keys == null || keys.isEmpty()) {
            throw new IllegalArgumentException("Shaped recipe pattern must be 1x1 through 3x3.");
        }
        int width = pattern[0].length();
        if (width < 1 || width > 3) throw new IllegalArgumentException("Recipe pattern width must be 1..3.");
        Set<Character> used = new LinkedHashSet<>();
        for (String row : pattern) {
            if (row == null || row.length() != width) throw new IllegalArgumentException("Recipe pattern rows must have equal width.");
            for (int i = 0; i < row.length(); i++) {
                char symbol = row.charAt(i);
                if (symbol != ' ') used.add(symbol);
            }
        }
        if (used.isEmpty() || !keys.keySet().containsAll(used)) {
            throw new IllegalArgumentException("Every pattern symbol must map to an ingredient.");
        }
        for (char symbol : keys.keySet()) {
            if (!used.contains(symbol) || keys.get(symbol) == null) {
                throw new IllegalArgumentException("Recipe key is unused or has no ingredient.");
            }
        }
        put(new Recipe(id, Recipe.Type.SHAPED, pattern, keys,
                Collections.emptyList(), outputId, outputCount, stations, priority, group));
    }

    public void registerShapeless(String id, String outputId, int outputCount,
                                  List<Ingredient> ingredients, Set<String> stations,
                                  int priority, String group) {
        validateRecipe(id, outputId, outputCount, stations);
        if (ingredients == null || ingredients.isEmpty() || ingredients.size() > 9) {
            throw new IllegalArgumentException("Shapeless recipes require 1..9 ingredient entries.");
        }
        for (Ingredient ingredient : ingredients) if (ingredient == null) {
            throw new IllegalArgumentException("Shapeless ingredient cannot be null.");
        }
        put(new Recipe(id, Recipe.Type.SHAPELESS, null, Collections.emptyMap(),
                ingredients, outputId, outputCount, stations, priority, group));
    }

    private void put(Recipe recipe) {
        if (recipes.containsKey(recipe.id)) throw new IllegalArgumentException("Duplicate recipe ID: " + recipe.id);
        recipes.put(recipe.id, recipe);
    }

    private static void validateRecipe(String id, String outputId, int outputCount, Set<String> stations) {
        if (!validId(id) || !validId(outputId) || outputCount < 1 || outputCount > 64
                || stations == null || stations.isEmpty()) {
            throw new IllegalArgumentException("Recipe identifier, result, count and station tags are required.");
        }
        for (String station : stations) {
            if (station == null || !station.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("Invalid station tag.");
        }
    }

    public List<Recipe> getRecipes() {
        List<Recipe> result = new ArrayList<>(recipes.values());
        result.sort(Comparator.comparingInt(Recipe::getPriority));
        return Collections.unmodifiableList(result);
    }

    public Recipe getRecipe(String outputId) {
        for (Recipe recipe : recipes.values()) if (recipe.outputId.equals(outputId)) return recipe;
        return recipes.get(outputId);
    }

    public boolean canCraft(Grid grid, String stationTag) { return findMatch(grid, stationTag) != null; }

    public Match findMatch(Grid grid, String stationTag) {
        if (grid == null || stationTag == null) return null;
        Match best = null;
        for (Recipe recipe : recipes.values()) {
            if (!recipe.stationTags.contains(stationTag)) continue;
            Match candidate = recipe.type == Recipe.Type.SHAPED
                    ? matchShaped(grid, recipe) : matchShapeless(grid, recipe);
            if (candidate != null && (best == null || recipe.priority < best.recipe.priority)) best = candidate;
        }
        return best;
    }

    public CraftResult craft(Grid grid, String stationTag) {
        Match match = findMatch(grid, stationTag);
        if (match == null) return null;
        for (int slot = 0; slot < grid.slots.length; slot++) {
            int consume = match.consumed[slot];
            if (consume <= 0) continue;
            Stack stack = grid.slots[slot];
            stack.count -= consume;
            if (stack.count == 0) grid.slots[slot] = null;
        }
        return new CraftResult(match.recipe);
    }

    public boolean canCraft(SurvivalSystems.Inventory inventory, String outputId, int gridSize) {
        if (inventory == null || outputId == null || (gridSize != 2 && gridSize != 3)) return false;
        String station = gridSize == 2 ? INVENTORY_STATION : TABLE_STATION;
        for (Recipe recipe : recipes.values()) {
            if (!recipe.outputId.equals(outputId) || !recipe.stationTags.contains(station)) continue;
            if (prepareGrid(inventory, recipe, gridSize) != null) return true;
        }
        return false;
    }

    public boolean craft(SurvivalSystems.Inventory inventory, String outputId, int gridSize) {
        if (inventory == null || outputId == null || (gridSize != 2 && gridSize != 3)) return false;
        String station = gridSize == 2 ? INVENTORY_STATION : TABLE_STATION;
        for (Recipe recipe : recipes.values()) {
            if (!recipe.outputId.equals(outputId) || !recipe.stationTags.contains(station)) continue;
            Grid prepared = prepareGrid(inventory, recipe, gridSize);
            if (prepared == null) continue;
            Match match = recipe.type == Recipe.Type.SHAPED
                    ? matchShaped(prepared, recipe) : matchShapeless(prepared, recipe);
            if (match == null) continue;

            SurvivalSystems.Inventory simulation = copyInventory(inventory);
            boolean valid = true;
            for (int slot = 0; slot < prepared.slots.length; slot++) {
                int amount = match.consumed[slot];
                Stack stack = prepared.slots[slot];
                if (amount > 0 && (stack == null || !simulation.remove(stack.itemId, amount))) {
                    valid = false;
                    break;
                }
            }
            if (!valid || simulation.add(recipe.outputId, recipe.outputCount) != recipe.outputCount) {
                continue;
            }

            for (int slot = 0; slot < prepared.slots.length; slot++) {
                int amount = match.consumed[slot];
                Stack stack = prepared.slots[slot];
                if (amount > 0 && !inventory.remove(stack.itemId, amount)) {
                    throw new IllegalStateException("Crafting inventory changed during a validated transaction.");
                }
            }
            return inventory.add(recipe.outputId, recipe.outputCount) == recipe.outputCount;
        }
        return false;
    }

    private Grid prepareGrid(SurvivalSystems.Inventory inventory, Recipe recipe, int size) {
        if (inventory == null || (size != 2 && size != 3)) return null;
        if (size == 2 && recipe.type == Recipe.Type.SHAPED
                && (recipe.pattern.length > 2 || recipe.pattern[0].length() > 2)) return null;
        int[] remaining = inventory.copyCounts();
        String[] ids = inventory.copyItemIds();
        Grid grid = new Grid(size);
        if (recipe.type == Recipe.Type.SHAPED) {
            int height = recipe.pattern.length, width = recipe.pattern[0].length();
            int offsetX = 0, offsetY = 0;
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                char symbol = recipe.pattern[y].charAt(x);
                if (symbol == ' ') continue;
                Ingredient ingredient = recipe.keys.get(symbol);
                int source = findInventoryItem(ids, remaining, ingredient);
                if (source < 0 || remaining[source] < ingredient.count) return null;
                int slot = (offsetY + y) * size + offsetX + x;
                remaining[source] -= ingredient.count;
                grid.set(slot, ids[source], ingredient.count);
            }
        } else {
            if (recipe.ingredients.size() > size * size) return null;
            int slot = 0;
            for (Ingredient ingredient : recipe.ingredients) {
                int source = findInventoryItem(ids, remaining, ingredient);
                if (source < 0 || remaining[source] < ingredient.count) return null;
                remaining[source] -= ingredient.count;
                grid.set(slot++, ids[source], ingredient.count);
            }
        }
        Match match = recipe.type == Recipe.Type.SHAPED
                ? matchShaped(grid, recipe) : matchShapeless(grid, recipe);
        return match == null ? null : grid;
    }

    private int findInventoryItem(String[] ids, int[] counts, Ingredient ingredient) {
        int best = -1;
        for (int i = 0; i < ids.length; i++) {
            if (counts[i] < ingredient.count || !ingredient.matches(ids[i], itemTags)) continue;
            if (best < 0 || counts[i] > counts[best]) best = i;
        }
        return best;
    }

    private Match matchShaped(Grid grid, Recipe recipe) {
        int patternHeight = recipe.pattern.length;
        int patternWidth = recipe.pattern[0].length();
        if (patternHeight > grid.size || patternWidth > grid.size) return null;
        for (int offsetY = 0; offsetY <= grid.size - patternHeight; offsetY++) {
            for (int offsetX = 0; offsetX <= grid.size - patternWidth; offsetX++) {
                int[] consumed = new int[grid.slots.length];
                boolean matches = true;
                for (int gy = 0; gy < grid.size && matches; gy++) {
                    for (int gx = 0; gx < grid.size; gx++) {
                        int localX = gx - offsetX, localY = gy - offsetY;
                        char symbol = localX >= 0 && localX < patternWidth && localY >= 0 && localY < patternHeight
                                ? recipe.pattern[localY].charAt(localX) : ' ';
                        Stack stack = grid.slots[gy * grid.size + gx];
                        if (symbol == ' ') {
                            if (stack != null && stack.count > 0) { matches = false; break; }
                        } else {
                            Ingredient ingredient = recipe.keys.get(symbol);
                            if (stack == null || stack.count < ingredient.count
                                    || !ingredient.matches(stack.itemId, itemTags)) {
                                matches = false; break;
                            }
                            consumed[gy * grid.size + gx] = ingredient.count;
                        }
                    }
                }
                if (matches) return new Match(recipe, consumed);
            }
        }
        return null;
    }

    private Match matchShapeless(Grid grid, Recipe recipe) {
        List<Integer> occupied = new ArrayList<>();
        for (int slot = 0; slot < grid.slots.length; slot++) {
            Stack stack = grid.slots[slot];
            if (stack != null && stack.count > 0) occupied.add(slot);
        }
        if (occupied.size() != recipe.ingredients.size()) return null;
        List<Integer> ingredientOrder = new ArrayList<>();
        for (int i = 0; i < recipe.ingredients.size(); i++) ingredientOrder.add(i);
        ingredientOrder.sort((a,b) -> {
            Ingredient left=recipe.ingredients.get(a), right=recipe.ingredients.get(b);
            int specificityLeft = left.itemId != null ? 1 : 0;
            int specificityRight = right.itemId != null ? 1 : 0;
            return Integer.compare(specificityRight, specificityLeft);
        });
        int[] consumed = new int[grid.slots.length];
        boolean[] used = new boolean[occupied.size()];
        if (!assignShapeless(grid, recipe, ingredientOrder, 0, occupied, used, consumed)) return null;
        return new Match(recipe, consumed);
    }

    private boolean assignShapeless(Grid grid, Recipe recipe, List<Integer> order, int index,
                                    List<Integer> occupied, boolean[] used, int[] consumed) {
        if (index == order.size()) return true;
        Ingredient ingredient = recipe.ingredients.get(order.get(index));
        for (int i = 0; i < occupied.size(); i++) {
            if (used[i]) continue;
            int slot = occupied.get(i);
            Stack stack = grid.slots[slot];
            if (stack.count < ingredient.count || !ingredient.matches(stack.itemId, itemTags)) continue;
            used[i] = true;
            consumed[slot] = ingredient.count;
            if (assignShapeless(grid, recipe, order, index + 1, occupied, used, consumed)) return true;
            used[i] = false;
            consumed[slot] = 0;
        }
        return false;
    }

    private void registerStandardTags() {
        Set<String> logs = new LinkedHashSet<>(Arrays.asList("tsi:wood"));
        Set<String> planks = new LinkedHashSet<>(Arrays.asList("tsi:planks"));
        Set<String> stones = new LinkedHashSet<>(Arrays.asList("tsi:cobblestone", "tsi:stone"));
        for (BlockCatalog.BlockDefinition block : BlockCatalog.all()) {
            String id = block.getId();
            if (id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_stem")) logs.add(id);
            if (id.endsWith("_planks")) planks.add(id);
            if (id.endsWith("_cobblestone") || id.endsWith("_stone")) stones.add(id);
        }
        registerItemTag("logs", logs);
        registerItemTag("planks", planks);
        registerItemTag("stone", stones);
        registerItemTag("coals", new LinkedHashSet<>(Arrays.asList("tsi:coal", "tsi:charcoal")));
    }

    private void registerStandardRecipes() {
        Set<String> table = new LinkedHashSet<>(Arrays.asList(TABLE_STATION, INVENTORY_STATION));
        Ingredient P = Ingredient.tag("planks"), S = Ingredient.item("tsi:stick");
        Ingredient C = Ingredient.tag("stone"), I = Ingredient.item("tsi:iron_ingot");
        Ingredient D = Ingredient.item("tsi:diamond"), G = Ingredient.item("tsi:gold_ingot");
        Ingredient L = Ingredient.item("tsi:leather"), W = Ingredient.item("tsi:wool");
        Ingredient R = Ingredient.item("tsi:string"), COAL = Ingredient.tag("coals");
        shaped("planks", "tsi:planks", 4, new String[]{"L"}, key('L', Ingredient.tag("logs")), table);
        shaped("sticks", "tsi:stick", 4, new String[]{"P","P"}, key('P', P), table);
        shaped("crafting_table", "tsi:crafting_table", 1, new String[]{"PP","PP"}, key('P', P), table);

        for (String tier : new String[]{"wooden","stone","iron","diamond"}) {
            Ingredient material = tier.equals("wooden") ? P : tier.equals("stone") ? C
                    : tier.equals("iron") ? I : D;
            String materialName = tier.equals("wooden") ? "planks"
                    : tier.equals("stone") ? "cobblestone" : tier.equals("iron") ? "iron_ingot" : "diamond";
            shaped(tier+"_pickaxe","tsi:"+tier+"_pickaxe",1,new String[]{"MMM"," S "," S "},key('M',material,'S',S),table);
            shaped(tier+"_sword","tsi:"+tier+"_sword",1,new String[]{"M","M","S"},key('M',material,'S',S),table);
            shaped(tier+"_axe","tsi:"+tier+"_axe",1,new String[]{"MM","MS"," S"},key('M',material,'S',S),table);
            shaped(tier+"_shovel","tsi:"+tier+"_shovel",1,new String[]{"M","S","S"},key('M',material,'S',S),table);
            shaped(tier+"_hoe","tsi:"+tier+"_hoe",1,new String[]{"MM"," S"," S"},key('M',material,'S',S),table);
        }

        shaped("furnace","tsi:furnace",1,new String[]{"CCC","C C","CCC"},key('C',C),table);
        shaped("chest","tsi:chest",1,new String[]{"PPP","P P","PPP"},key('P',P),table);
        shaped("button","tsi:stone_button",1,new String[]{"C"},key('C',C),table);
        shaped("torch","tsi:torch",4,new String[]{"C","S"},key('C',COAL,'S',S),table);
        shaped("lever","tsi:lever",1,new String[]{"S","C"},key('S',S,'C',C),table);
        shaped("redstone_torch","tsi:redstone_torch",1,new String[]{"R","S"},key('R',Ingredient.item("tsi:redstone_dust"),'S',S),table);
        shaped("bow","tsi:bow",1,new String[]{" SR","S R"," SR"},key('S',S,'R',Ingredient.item("tsi:string")),table);
        shaped("shield","tsi:shield",1,new String[]{"PIP","PPP"," P "},key('P',P,'I',I),table);
        shaped("bucket","tsi:bucket",1,new String[]{"I I"," I "},key('I',I),table);
        shaped("shears","tsi:shears",1,new String[]{" I","I "},key('I',I),table);
        shaped("ladder","tsi:ladder",3,new String[]{"S S","SSS","S S"},key('S',S),table);
        shaped("rail","tsi:rail",16,new String[]{"I I","ISI","I I"},key('I',I,'S',S),table);
        shaped("minecart","tsi:minecart",1,new String[]{"I I","III"},key('I',I),table);
        shaped("tnt","tsi:tnt",1,new String[]{"GCG","CGC","GCG"},key('G',Ingredient.item("tsi:sand"),'C',Ingredient.item("tsi:gunpowder")),table);
        shaped("bread","tsi:bread",1,new String[]{"WWW"},key('W',Ingredient.item("tsi:wheat")),table);
        shaped("redstone_block","tsi:redstone_block",1,new String[]{"RRR","RRR","RRR"},
                key('R',Ingredient.item("tsi:redstone_dust")),table);
        shaped("iron_block","tsi:iron_block",1,new String[]{"III","III","III"},key('I',I),table);
        shaped("gold_block","tsi:gold_block",1,new String[]{"GGG","GGG","GGG"},key('G',G),table);
        shaped("diamond_block","tsi:diamond_block",1,new String[]{"DDD","DDD","DDD"},key('D',D),table);
        shaped("emerald_block","tsi:emerald_block",1,new String[]{"EEE","EEE","EEE"},
                key('E',Ingredient.item("tsi:emerald")),table);
        shaped("lapis_block","tsi:lapis_block",1,new String[]{"LLL","LLL","LLL"},
                key('L',Ingredient.item("tsi:lapis_lazuli")),table);
        shaped("iron_ingot_from_nuggets","tsi:iron_ingot",1,new String[]{"NNN","NNN","NNN"},
                key('N',Ingredient.item("tsi:iron_nugget")),table);
        shaped("gold_ingot_from_nuggets","tsi:gold_ingot",1,new String[]{"NNN","NNN","NNN"},
                key('N',Ingredient.item("tsi:gold_nugget")),table);
        shapeless("iron_nuggets","tsi:iron_nugget",9,Collections.singletonList(I),table);
        shapeless("gold_nuggets","tsi:gold_nugget",9,Collections.singletonList(G),table);
        shaped("paper","tsi:paper",3,new String[]{"CCC"},
                key('C',Ingredient.item("tsi:sugar_cane")),table);
        shapeless("sugar","tsi:sugar",1,Collections.singletonList(Ingredient.item("tsi:sugar_cane")),table);
        shapeless("book","tsi:book",1,Arrays.asList(Ingredient.item("tsi:paper"),
                Ingredient.item("tsi:paper"),Ingredient.item("tsi:paper"),L),table);
        shaped("white_bed","tsi:white_bed",1,new String[]{"WWW","PPP","PPP"},
                key('W',Ingredient.item("tsi:wool"),'P',P),table);
        shaped("white_carpet","tsi:white_carpet",3,new String[]{"WW"},
                key('W',Ingredient.item("tsi:wool")),table);

        shaped("leather_helmet","tsi:leather_helmet",1,new String[]{"LLL","L L"},key('L',L),table);
        shaped("leather_chestplate","tsi:leather_chestplate",1,new String[]{"L L","LLL","LLL"},key('L',L),table);
        shaped("leather_leggings","tsi:leather_leggings",1,new String[]{"LLL","L L","L L"},key('L',L),table);
        shaped("leather_boots","tsi:leather_boots",1,new String[]{"L L","L L"},key('L',L),table);
        armor("iron",I,table);
        armor("diamond",D,table);
        armor("gold",G,table);

        // Species-preserving wood construction recipes. Every family is registered
        // independently so spruce inputs do not silently produce oak outputs.
        String[] woodFamilies={"oak","spruce","birch","jungle","acacia","dark_oak",
                "mangrove","cherry","bamboo","crimson","warped","pale_oak"};
        for(String wood:woodFamilies) {
            Ingredient planks=Ingredient.item("tsi:"+wood+"_planks");
            shaped("wood_planks_from_log_"+wood,"tsi:"+wood+"_planks",4,
                    new String[]{"L"},key('L',Ingredient.item("tsi:"+wood+"_log")),table);
            shaped("wood_planks_from_wood_"+wood,"tsi:"+wood+"_planks",4,
                    new String[]{"L"},key('L',Ingredient.item("tsi:"+wood+"_wood")),table);
            shaped("wood_planks_from_stripped_log_"+wood,"tsi:"+wood+"_planks",4,
                    new String[]{"L"},key('L',Ingredient.item("tsi:"+wood+"_stripped_log")),table);
            shaped("wood_planks_from_stripped_wood_"+wood,"tsi:"+wood+"_planks",4,
                    new String[]{"L"},key('L',Ingredient.item("tsi:"+wood+"_stripped_wood")),table);
            shaped("wood_stairs_"+wood,"tsi:"+wood+"_stairs",4,
                    new String[]{"P  ","PP ","PPP"},key('P',planks),table);
            shaped("wood_slab_"+wood,"tsi:"+wood+"_slab",6,
                    new String[]{"PPP"},key('P',planks),table);
            shaped("wood_door_"+wood,"tsi:"+wood+"_door",3,
                    new String[]{"PP","PP","PP"},key('P',planks),table);
            shaped("wood_trapdoor_"+wood,"tsi:"+wood+"_trapdoor",2,
                    new String[]{"PPP","PPP"},key('P',planks),table);
            shaped("wood_fence_"+wood,"tsi:"+wood+"_fence",3,
                    new String[]{"PSP","PSP"},key('P',planks,'S',S),table);
            shaped("wood_fence_gate_"+wood,"tsi:"+wood+"_fence_gate",1,
                    new String[]{"SPS","SPS"},key('P',planks,'S',S),table);
            shaped("wood_pressure_plate_"+wood,"tsi:"+wood+"_pressure_plate",1,
                    new String[]{"PP"},key('P',planks),table);
            shaped("wood_button_"+wood,"tsi:"+wood+"_button",1,
                    new String[]{"P"},key('P',planks),table);
            shaped("wood_sign_"+wood,"tsi:"+wood+"_sign",3,
                    new String[]{"PPP","PPP"," S "},key('P',planks,'S',S),table);
            shaped("wood_hanging_sign_"+wood,"tsi:"+wood+"_hanging_sign",6,
                    new String[]{"C C","LLL","LLL"},
                    key('C',Ingredient.item("tsi:chain"),'L',Ingredient.item("tsi:"+wood+"_stripped_log")),table);
        }

        // Common stone and masonry variants.
        String[] stoneFamilies={"stone","cobblestone","mossy_cobblestone","stone_bricks",
                "mossy_stone_bricks","granite","diorite","andesite","deepslate","cobbled_deepslate",
                "polished_deepslate","tuff","calcite","sandstone","red_sandstone","prismarine",
                "blackstone","end_stone","nether_bricks","quartz","purpur"};
        for(String stone:stoneFamilies) {
            Ingredient material=Ingredient.item("tsi:"+stone);
            shaped("stone_stairs_"+stone,"tsi:"+stone+"_stairs",4,
                    new String[]{"M  ","MM ","MMM"},key('M',material),table);
            shaped("stone_slab_"+stone,"tsi:"+stone+"_slab",6,
                    new String[]{"MMM"},key('M',material),table);
            shaped("stone_wall_"+stone,"tsi:"+stone+"_wall",6,
                    new String[]{"MMM","MMM"},key('M',material),table);
        }

    }

    private void armor(String tier, Ingredient material, Set<String> table) {
        shaped(tier+"_helmet","tsi:"+tier+"_helmet",1,new String[]{"MMM","M M"},key('M',material),table);
        shaped(tier+"_chestplate","tsi:"+tier+"_chestplate",1,new String[]{"M M","MMM","MMM"},key('M',material),table);
        shaped(tier+"_leggings","tsi:"+tier+"_leggings",1,new String[]{"MMM","M M","M M"},key('M',material),table);
        shaped(tier+"_boots","tsi:"+tier+"_boots",1,new String[]{"M M","M M"},key('M',material),table);
    }

    private void shaped(String name,String output,int count,String[] pattern,Map<Character,Ingredient> keys,Set<String> stations) {
        registerShaped("tsi:recipe/"+name,output,count,pattern,keys,stations,0,"");
    }
    private void shapeless(String name,String output,int count,List<Ingredient> ingredients,Set<String> stations) {
        registerShapeless("tsi:recipe/"+name,output,count,ingredients,stations,0,"");
    }

    private static Map<Character,Ingredient> key(char symbol,Ingredient ingredient) {
        Map<Character,Ingredient> map=new LinkedHashMap<>(); map.put(symbol,ingredient); return map;
    }
    private static Map<Character,Ingredient> key(char first,Ingredient a,char second,Ingredient b) {
        Map<Character,Ingredient> map=new LinkedHashMap<>(); map.put(first,a); map.put(second,b); return map;
    }

    private static Set<Character> patternSymbols(String[] pattern) {
        Set<Character> result = new LinkedHashSet<>();
        for (String row : pattern) for (int i=0;i<row.length();i++) if (row.charAt(i)!=' ') result.add(row.charAt(i));
        return result;
    }

    private static boolean validId(String id) {
        return id != null && id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }

    private static SurvivalSystems.Inventory copyInventory(SurvivalSystems.Inventory original) {
        SurvivalSystems.Inventory copy = new SurvivalSystems.Inventory();
        copy.restore(original.copyItemIds(), original.copyCounts(), original.getSelectedSlot());
        return copy;
    }
}
