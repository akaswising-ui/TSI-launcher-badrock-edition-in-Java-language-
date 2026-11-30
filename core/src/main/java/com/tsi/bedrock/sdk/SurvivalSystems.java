package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Portable survival, inventory, crafting and creature simulation primitives. */
public final class SurvivalSystems {
    private SurvivalSystems() { }

    public static final class PlayerStats {
        private float health = 20f;
        private float hunger = 20f;
        private float foodTimer;
        private float regenTimer;
        private float starvationTimer;

        public float getHealth() { return health; }
        public float getHunger() { return hunger; }
        public boolean isAlive() { return health > 0f; }

        public void damage(float amount) {
            if (amount <= 0f || !isFinite(amount)) return;
            health = Math.max(0f, health - amount);
        }

        public void heal(float amount) {
            if (amount <= 0f || !isFinite(amount) || !isAlive()) return;
            health = Math.min(20f, health + amount);
        }

        public boolean consumeFood(float hungerPoints) {
            if (hungerPoints <= 0f || hunger >= 20f) return false;
            hunger = Math.min(20f, hunger + hungerPoints);
            return true;
        }

        public void addExhaustion(float amount) {
            if (amount <= 0f || !isFinite(amount)) return;
            foodTimer += amount;
            while (foodTimer >= 4f) {
                foodTimer -= 4f;
                hunger = Math.max(0f, hunger - 1f);
            }
        }

        public void tick(float deltaSeconds) {
            tick(deltaSeconds, true);
        }

        /** Applies the Bedrock naturalregeneration gamerule without disabling starvation. */
        public void tick(float deltaSeconds, boolean naturalRegeneration) {
            if (deltaSeconds <= 0f || !isFinite(deltaSeconds) || !isAlive()) return;
            if (naturalRegeneration && hunger >= 18f && health < 20f) {
                regenTimer += deltaSeconds;
                if (regenTimer >= 4f) {
                    regenTimer -= 4f;
                    heal(1f);
                    hunger = Math.max(0f, hunger - 1f);
                }
            } else {
                regenTimer = 0f;
            }

            if (hunger <= 0f) {
                starvationTimer += deltaSeconds;
                if (starvationTimer >= 4f) {
                    starvationTimer -= 4f;
                    damage(1f);
                }
            } else {
                starvationTimer = 0f;
            }
        }

        public void restore(float savedHealth, float savedHunger) {
            health = clamp(savedHealth, 0f, 20f);
            hunger = clamp(savedHunger, 0f, 20f);
            foodTimer = 0f;
            regenTimer = 0f;
            starvationTimer = 0f;
        }

        private static float clamp(float value, float minimum, float maximum) {
            if (!isFinite(value)) return maximum;
            return Math.max(minimum, Math.min(maximum, value));
        }
    }

    public static final class Inventory {
        public static final int SIZE = 36;
        public static final int HOTBAR_SIZE = 9;
        public static final int MAX_STACK = 64;

        private final String[] itemIds = new String[SIZE];
        private final int[] counts = new int[SIZE];
        private final ItemStackData[] detailedStacks = new ItemStackData[SIZE];
        private int selectedSlot;

        public int getSelectedSlot() { return selectedSlot; }
        public void selectSlot(int slot) {
            if (slot < 0 || slot >= HOTBAR_SIZE) throw new IllegalArgumentException("Hotbar slot must be 0..8.");
            selectedSlot = slot;
        }

        public String getItemId(int slot) { checkSlot(slot); return itemIds[slot]; }
        public int getCount(int slot) { checkSlot(slot); return counts[slot]; }
        public String getSelectedItemId() { return itemIds[selectedSlot]; }
        public int getSelectedCount() { return counts[selectedSlot]; }

        /** Returns a detached stack snapshot so callers cannot mutate inventory internals. */
        public ItemStackData getStack(int slot) {
            checkSlot(slot);
            return detailedStacks[slot]==null?null:detailedStacks[slot].copy();
        }

        public void setStack(int slot,ItemStackData stack) {
            checkSlot(slot);
            if(stack==null) {
                itemIds[slot]=null;
                counts[slot]=0;
                detailedStacks[slot]=null;
                return;
            }
            itemIds[slot]=stack.getItemId();
            counts[slot]=stack.getCount();
            detailedStacks[slot]=stack.copy();
        }

        public List<ItemStackData.Snapshot> copyStackSnapshots() {
            List<ItemStackData.Snapshot> result=new ArrayList<>();
            for(int slot=0;slot<SIZE;slot++) {
                if(detailedStacks[slot]!=null) result.add(detailedStacks[slot].snapshot(slot));
            }
            return Collections.unmodifiableList(result);
        }

        public void restoreStackSnapshots(List<ItemStackData.Snapshot> snapshots) {
            if(snapshots==null || snapshots.size()>SIZE) {
                throw new IllegalArgumentException("Inventory metadata snapshot list is invalid.");
            }
            for(ItemStackData.Snapshot snapshot:snapshots) {
                if(snapshot==null || snapshot.slot<0 || snapshot.slot>=SIZE) {
                    throw new IllegalArgumentException("Inventory metadata slot is invalid.");
                }
                ItemStackData stack=ItemStackData.fromSnapshot(snapshot);
                if(!stack.getItemId().equals(itemIds[snapshot.slot])
                        || stack.getCount()!=counts[snapshot.slot]) {
                    throw new IllegalArgumentException("Inventory metadata does not match its item stack.");
                }
                detailedStacks[snapshot.slot]=stack;
            }
        }

        /** Replaces one inventory slot after validating the namespaced item ID and stack size. */
        public void setSlot(int slot,String itemId,int amount) {
            checkSlot(slot);
            if (amount<0 || amount>MAX_STACK || (amount>0 && itemId==null)) {
                throw new IllegalArgumentException("Invalid inventory slot content.");
            }
            if (amount==0) { itemIds[slot]=null; counts[slot]=0; detailedStacks[slot]=null; return; }
            requireItemId(itemId);
            if(amount>ItemCatalog.standard().getMaxStack(itemId)) {
                throw new IllegalArgumentException("Item exceeds its catalogue stack limit.");
            }
            if(itemIds[slot]==null || !itemId.equals(itemIds[slot]) || detailedStacks[slot]==null) {
                detailedStacks[slot]=ItemStackData.plain(itemId,amount);
            } else {
                detailedStacks[slot].setCount(amount);
            }
            itemIds[slot]=itemId;
            counts[slot]=amount;
        }

        public void clear() {
            for(int i=0;i<SIZE;i++) { itemIds[i]=null; counts[i]=0; detailedStacks[i]=null; }
            selectedSlot=0;
        }

        public int count(String itemId) {
            int total = 0;
            for (int i = 0; i < SIZE; i++) {
                if (itemId.equals(itemIds[i])) total += counts[i];
            }
            return total;
        }

        public int add(String itemId, int amount) {
            requireItemId(itemId);
            if (amount <= 0) return 0;
            int remaining = amount;
            int stackLimit=ItemCatalog.standard().getMaxStack(itemId);
            for (int i = 0; i < SIZE && remaining > 0; i++) {
                if (itemId.equals(itemIds[i]) && detailedStacks[i]!=null
                        && detailedStacks[i].isStackCompatible(ItemStackData.plain(itemId,1))
                        && counts[i] < stackLimit) {
                    int moved = Math.min(remaining, stackLimit - counts[i]);
                    counts[i] += moved;
                    detailedStacks[i].addCount(moved);
                    remaining -= moved;
                }
            }
            for (int i = 0; i < SIZE && remaining > 0; i++) {
                if (itemIds[i] == null || counts[i] <= 0) {
                    int moved = Math.min(remaining, stackLimit);
                    itemIds[i] = itemId;
                    counts[i] = moved;
                    detailedStacks[i]=ItemStackData.plain(itemId,moved);
                    remaining -= moved;
                }
            }
            return amount - remaining;
        }

        /** Adds a metadata-bearing stack without merging it into incompatible damaged/enhanted stacks. */
        public int add(ItemStackData offered) {
            if(offered==null) return 0;
            int remaining=offered.getCount();
            for(int i=0;i<SIZE && remaining>0;i++) {
                ItemStackData current=detailedStacks[i];
                if(current==null || !current.isStackCompatible(offered)
                        || current.getCount()>=current.getMaxStack()) continue;
                int moved=current.addCount(remaining);
                counts[i]=current.getCount();
                remaining-=moved;
            }
            for(int i=0;i<SIZE && remaining>0;i++) {
                if(itemIds[i]!=null && counts[i]>0) continue;
                int moved=Math.min(remaining,offered.getMaxStack());
                ItemStackData inserted=offered.copy();
                inserted.setCount(moved);
                detailedStacks[i]=inserted;
                itemIds[i]=inserted.getItemId();
                counts[i]=moved;
                remaining-=moved;
            }
            return offered.getCount()-remaining;
        }

        public boolean remove(String itemId, int amount) {
            requireItemId(itemId);
            if (amount <= 0) return true;
            if (count(itemId) < amount) return false;
            int remaining = amount;
            for (int i = SIZE - 1; i >= 0 && remaining > 0; i--) {
                if (itemId.equals(itemIds[i])) {
                    int removed = Math.min(remaining, counts[i]);
                    counts[i] -= removed;
                    remaining -= removed;
                    if (counts[i] == 0) { itemIds[i] = null; detailedStacks[i]=null; }
                    else if(detailedStacks[i]!=null) detailedStacks[i].removeCount(removed);
                }
            }
            return true;
        }

        public boolean removeSelected(int amount) {
            if (amount <= 0) return true;
            if (counts[selectedSlot] < amount) return false;
            counts[selectedSlot] -= amount;
            if (counts[selectedSlot] == 0) { itemIds[selectedSlot] = null; detailedStacks[selectedSlot]=null; }
            else if(detailedStacks[selectedSlot]!=null) detailedStacks[selectedSlot].removeCount(amount);
            return true;
        }

        public void swapSlots(int first,int second) {
            checkSlot(first);
            checkSlot(second);
            String id=itemIds[first]; itemIds[first]=itemIds[second]; itemIds[second]=id;
            int count=counts[first]; counts[first]=counts[second]; counts[second]=count;
            ItemStackData stack=detailedStacks[first]; detailedStacks[first]=detailedStacks[second]; detailedStacks[second]=stack;
        }

        public String[] copyItemIds() { return itemIds.clone(); }
        public int[] copyCounts() { return counts.clone(); }

        public void restore(String[] ids, int[] amounts, int selected) {
            if (ids == null || amounts == null || ids.length != SIZE || amounts.length != SIZE) {
                throw new IllegalArgumentException("Saved inventory must contain exactly 36 slots.");
            }
            if (selected < 0 || selected >= HOTBAR_SIZE) {
                throw new IllegalArgumentException("Saved hotbar selection is invalid.");
            }
            for (int i = 0; i < SIZE; i++) {
                int amount = amounts[i];
                if (amount < 0 || amount > MAX_STACK) throw new IllegalArgumentException("Invalid item count.");
                if (amount == 0) {
                    itemIds[i] = null;
                    counts[i] = 0;
                    detailedStacks[i] = null;
                } else {
                    requireItemId(ids[i]);
                    itemIds[i] = ids[i];
                    counts[i] = amount;
                    detailedStacks[i] = ItemStackData.plain(ids[i],amount);
                }
            }
            selectedSlot = selected;
        }

        private static void requireItemId(String itemId) {
            if (itemId == null || !itemId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException("Item IDs must be namespaced, e.g. tsi:grass.");
            }
        }
        private static void checkSlot(int slot) {
            if (slot < 0 || slot >= SIZE) throw new IndexOutOfBoundsException("Inventory slot: " + slot);
        }
    }

    public static final class CraftingManager {
        public static final class Recipe {
            private final String outputId;
            private final int outputCount;
            private final Map<String, Integer> ingredients;

            private Recipe(String outputId, int outputCount, Map<String, Integer> ingredients) {
                this.outputId = outputId;
                this.outputCount = outputCount;
                this.ingredients = Collections.unmodifiableMap(new LinkedHashMap<>(ingredients));
            }
            public String getOutputId() { return outputId; }
            public int getOutputCount() { return outputCount; }
            public Map<String, Integer> getIngredients() { return ingredients; }
        }

        private final Map<String, Recipe> recipes = new LinkedHashMap<>();

        public CraftingManager() {
            register("tsi:planks", 4, ingredient("tsi:wood", 1));
            register("tsi:stick", 4, ingredient("tsi:planks", 2));
            register("tsi:crafting_table", 1, ingredient("tsi:planks", 4));
            register("tsi:wooden_pickaxe", 1, ingredients(
                    "tsi:planks", 3, "tsi:stick", 2));
            register("tsi:wooden_sword", 1, ingredients(
                    "tsi:planks", 2, "tsi:stick", 1));
            register("tsi:wooden_axe",1,ingredients("tsi:planks",3,"tsi:stick",2));
            register("tsi:wooden_shovel",1,ingredients("tsi:planks",1,"tsi:stick",2));
            register("tsi:wooden_hoe",1,ingredients("tsi:planks",2,"tsi:stick",2));
            register("tsi:stone_pickaxe",1,ingredients("tsi:cobblestone",3,"tsi:stick",2));
            register("tsi:stone_sword",1,ingredients("tsi:cobblestone",2,"tsi:stick",1));
            register("tsi:stone_axe",1,ingredients("tsi:cobblestone",3,"tsi:stick",2));
            register("tsi:stone_shovel",1,ingredients("tsi:cobblestone",1,"tsi:stick",2));
            register("tsi:stone_hoe",1,ingredients("tsi:cobblestone",2,"tsi:stick",2));
            register("tsi:iron_pickaxe",1,ingredients("tsi:iron_ingot",3,"tsi:stick",2));
            register("tsi:iron_sword",1,ingredients("tsi:iron_ingot",2,"tsi:stick",1));
            register("tsi:iron_axe",1,ingredients("tsi:iron_ingot",3,"tsi:stick",2));
            register("tsi:iron_shovel",1,ingredients("tsi:iron_ingot",1,"tsi:stick",2));
            register("tsi:iron_hoe",1,ingredients("tsi:iron_ingot",2,"tsi:stick",2));
            register("tsi:diamond_pickaxe",1,ingredients("tsi:diamond",3,"tsi:stick",2));
            register("tsi:diamond_sword",1,ingredients("tsi:diamond",2,"tsi:stick",1));
            register("tsi:furnace",1,ingredient("tsi:cobblestone",8));
            register("tsi:chest",1,ingredient("tsi:planks",8));
            register("tsi:oak_door",3,ingredient("tsi:planks",6));
            register("tsi:torch",4,ingredients("tsi:coal",1,"tsi:stick",1));
            register("tsi:lever",1,ingredients("tsi:cobblestone",1,"tsi:stick",1));
            register("tsi:bow",1,ingredients("tsi:stick",3,"tsi:string",3));
        }

        public List<Recipe> getRecipes() {
            return Collections.unmodifiableList(new ArrayList<>(recipes.values()));
        }

        public boolean canCraft(Inventory inventory, String outputId) {
            Recipe recipe = recipes.get(outputId);
            if (recipe == null) return false;
            for (Map.Entry<String, Integer> entry : recipe.ingredients.entrySet()) {
                if (inventory.count(entry.getKey()) < entry.getValue()) return false;
            }
            return true;
        }

        public boolean craft(Inventory inventory, String outputId) {
            Recipe recipe = recipes.get(outputId);
            if (recipe == null || !canCraft(inventory, outputId)) return false;

            // Check output capacity before consuming ingredients.
            Inventory simulation = copyInventory(inventory);
            for (Map.Entry<String, Integer> entry : recipe.ingredients.entrySet()) {
                if (!simulation.remove(entry.getKey(), entry.getValue())) return false;
            }
            if (simulation.add(recipe.outputId, recipe.outputCount) != recipe.outputCount) return false;

            for (Map.Entry<String, Integer> entry : recipe.ingredients.entrySet()) {
                inventory.remove(entry.getKey(), entry.getValue());
            }
            return inventory.add(recipe.outputId, recipe.outputCount) == recipe.outputCount;
        }

        private void register(String outputId, int count, Map<String, Integer> inputs) {
            recipes.put(outputId, new Recipe(outputId, count, inputs));
        }

        private static Inventory copyInventory(Inventory original) {
            Inventory copy = new Inventory();
            copy.restore(original.copyItemIds(), original.copyCounts(), original.getSelectedSlot());
            return copy;
        }

        private static Map<String, Integer> ingredient(String id, int count) {
            Map<String, Integer> map = new LinkedHashMap<>();
            map.put(id, count);
            return map;
        }

        private static Map<String, Integer> ingredients(String id1, int count1, String id2, int count2) {
            Map<String, Integer> map = new LinkedHashMap<>();
            map.put(id1, count1);
            map.put(id2, count2);
            return map;
        }
    }

    public static final class Mob {
        private final String type;
        private float x;
        private float y;
        private float z;
        private float health;
        private float attackCooldown;
        private float wanderTimer;
        private float wanderX;
        private float wanderZ;

        public Mob(String type, float x, float y, float z) {
            if (!"sheep".equals(type) && !"zombie".equals(type) && !"cow".equals(type)) {
                throw new IllegalArgumentException("Unsupported mob type: " + type);
            }
            this.type = type;
            this.x = x;
            this.y = y;
            this.z = z;
            this.health = "zombie".equals(type) ? 20f : 8f;
        }

        public String getType() { return type; }
        public float getX() { return x; }
        public float getY() { return y; }
        public float getZ() { return z; }
        public float getHealth() { return health; }
        public boolean isAlive() { return health > 0f; }
        public boolean isHostile() { return "zombie".equals(type); }
        public void setPosition(float newX,float newY,float newZ) { x=newX; y=newY; z=newZ; }
        public void restoreHealth(float value) {
            float safe=Float.isNaN(value)||Float.isInfinite(value)?0f:Math.max(0f,Math.min("zombie".equals(type)?20f:8f,value));
            health=safe;
        }

        public void damage(float amount) {
            if (amount > 0f && isFinite(amount)) health = Math.max(0f, health - amount);
        }

        public float tick(float delta, float playerX, float playerY, float playerZ) {
            if (!isAlive() || delta <= 0f) return 0f;
            float dx = playerX - x;
            float dz = playerZ - z;
            float distance = (float) Math.sqrt(dx * dx + dz * dz);

            if (isHostile() && distance < 12f) {
                if (distance > 0.85f) {
                    float speed = 1.6f * delta / Math.max(0.001f, distance);
                    x += dx * speed;
                    z += dz * speed;
                } else {
                    attackCooldown -= delta;
                    if (attackCooldown <= 0f) {
                        attackCooldown = 1.5f;
                        return 2f;
                    }
                }
            } else {
                wanderTimer -= delta;
                if (wanderTimer <= 0f) {
                    wanderTimer = 2f + ((Math.abs(x * 13f + z * 7f) % 30f) / 10f);
                    wanderX = (float) Math.sin(x + z * 0.7f);
                    wanderZ = (float) Math.cos(z - x * 0.4f);
                }
                float speed = 0.35f * delta;
                x += wanderX * speed;
                z += wanderZ * speed;
            }
            return 0f;
        }
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static Map<String, Integer> mapOf(String id, int count) {
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put(id, count);
        return map;
    }
}
