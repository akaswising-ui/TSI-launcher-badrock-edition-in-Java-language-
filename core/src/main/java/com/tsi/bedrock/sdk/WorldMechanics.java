package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Original simulation primitives for farming, containers, redstone and creature interaction. */
public final class WorldMechanics {
    private WorldMechanics() { }

    public static final class CropPlot {
        public static final int MAX_STAGE = 7;
        private int stage;
        private int growthProgress;
        private int moisture;
        private int moistureDecayTicks;
        private boolean farmland;

        public CropPlot(boolean farmland, int initialMoisture) {
            this.farmland = farmland;
            setMoisture(initialMoisture);
        }

        public int getStage() { return stage; }
        public int getMoisture() { return moisture; }
        public boolean isFarmland() { return farmland; }
        public boolean isMature() { return stage >= MAX_STAGE; }

        public void setFarmland(boolean value) {
            farmland = value;
            if (!farmland) moisture = 0;
        }

        public void setMoisture(int value) {
            moisture = clamp(value, 0, 7);
            moistureDecayTicks = 0;
        }

        /** Water refreshes soil moisture; crops grow only with light and farmland. */
        public int tick(int ticks, int lightLevel, boolean adjacentToWater, long randomSeed) {
            if (ticks <= 0) return 0;
            if (adjacentToWater) { moisture = 7; moistureDecayTicks = 0; }
            else if (moisture > 0) {
                moistureDecayTicks += ticks;
                if (moistureDecayTicks >= 200) {
                    int decay = moistureDecayTicks / 200;
                    moisture = Math.max(0, moisture - decay);
                    moistureDecayTicks %= 200;
                }
            }
            if (!farmland || lightLevel < 9 || isMature()) return 0;
            int oldStage = stage;
            long progress = (long) growthProgress + (long) ticks * (moisture > 0 ? 2L : 1L);
            while (progress >= 24000L && stage < MAX_STAGE) {
                progress -= 24000L;
                stage++;
            }
            growthProgress = (int) Math.min(Integer.MAX_VALUE, progress);
            return stage - oldStage;
        }

        public HarvestResult harvest() {
            if (!isMature()) return new HarvestResult(0, 0);
            stage = 0;
            growthProgress = 0;
            return new HarvestResult(1, 1 + (int) (positiveHash(moisture, 7, 3) % 3L));
        }

        public static final class HarvestResult {
            private final int cropCount;
            private final int seedCount;
            private HarvestResult(int cropCount, int seedCount) {
                this.cropCount = cropCount; this.seedCount = seedCount;
            }
            public int getCropCount() { return cropCount; }
            public int getSeedCount() { return seedCount; }
        }
    }

    public static final class Container {
        public static final int CHEST_SLOTS = 27;
        private final String[] ids;
        private final int[] counts;
        private final ItemCatalog catalog;

        public Container() { this(CHEST_SLOTS, ItemCatalog.standard()); }
        public Container(int slots, ItemCatalog catalog) {
            if (slots < 1 || slots > 54 || catalog == null) {
                throw new IllegalArgumentException("Container size or item catalog is invalid.");
            }
            this.ids = new String[slots];
            this.counts = new int[slots];
            this.catalog = catalog;
        }

        public int size() { return ids.length; }
        public String getItemId(int slot) { checkSlot(slot); return ids[slot]; }
        public int getCount(int slot) { checkSlot(slot); return counts[slot]; }

        /**
         * Restores or replaces one container slot. This is a storage primitive;
         * it does not move items or change any world/gameplay rules.
         */
        public void setSlot(int slot, String itemId, int amount) {
            checkSlot(slot);
            if (amount < 0) throw new IllegalArgumentException("Container stack cannot be negative.");
            if (amount == 0) {
                ids[slot] = null;
                counts[slot] = 0;
                return;
            }
            ItemCatalog.ItemDefinition definition = catalog.get(itemId);
            if (definition == null || amount > definition.getMaxStack()) {
                throw new IllegalArgumentException("Invalid item or stack size for container slot.");
            }
            ids[slot] = itemId;
            counts[slot] = amount;
        }

        public int add(String itemId, int amount) {
            ItemCatalog.ItemDefinition definition = catalog.get(itemId);
            if (definition == null || amount <= 0) return 0;
            int maxStack = definition.getMaxStack();
            int remaining = amount;
            for (int i = 0; i < ids.length && remaining > 0; i++) {
                if (itemId.equals(ids[i]) && counts[i] < maxStack) {
                    int moved = Math.min(remaining, maxStack - counts[i]);
                    counts[i] += moved;
                    remaining -= moved;
                }
            }
            for (int i = 0; i < ids.length && remaining > 0; i++) {
                if (ids[i] == null) {
                    int moved = Math.min(remaining, maxStack);
                    ids[i] = itemId;
                    counts[i] = moved;
                    remaining -= moved;
                }
            }
            return amount - remaining;
        }

        public boolean remove(String itemId, int amount) {
            if (amount <= 0) return true;
            if (count(itemId) < amount) return false;
            int remaining = amount;
            for (int i = ids.length - 1; i >= 0 && remaining > 0; i--) {
                if (itemId.equals(ids[i])) {
                    int removed = Math.min(remaining, counts[i]);
                    counts[i] -= removed;
                    remaining -= removed;
                    if (counts[i] == 0) ids[i] = null;
                }
            }
            return true;
        }

        public int count(String itemId) {
            int total = 0;
            for (int i = 0; i < ids.length; i++) if (itemId.equals(ids[i])) total += counts[i];
            return total;
        }

        public boolean moveTo(Container destination, int sourceSlot, int destinationAmount) {
            if (destination == null || destination == this || destinationAmount <= 0) return false;
            checkSlot(sourceSlot);
            String itemId = ids[sourceSlot];
            if (itemId == null) return false;
            int requested = Math.min(destinationAmount, counts[sourceSlot]);
            int moved = destination.add(itemId, requested);
            if (moved <= 0) return false;
            counts[sourceSlot] -= moved;
            if (counts[sourceSlot] == 0) ids[sourceSlot] = null;
            return true;
        }

        private void checkSlot(int slot) {
            if (slot < 0 || slot >= ids.length) throw new IndexOutOfBoundsException("Container slot: " + slot);
        }
    }

    public static final class DoorState {
        private boolean open;
        private boolean powered;
        public boolean isOpen() { return open; }
        public boolean isPowered() { return powered; }
        public void setPowered(boolean value) {
            if (powered == value) return;
            powered = value;
            open = value;
        }
        public void interact() {
            if (!powered) open = !open;
        }
    }

    /** Small-grid redstone evaluator with attenuation and powered device outputs. */
    public static final class RedstoneGrid {
        public static final int MAX_POWER = 15;
        private final int width;
        private final int depth;
        private final int[][] sourcePower;
        private final int[][] wirePower;
        private final boolean[][] opaque;
        private final Map<Integer, Device> devices = new HashMap<>();

        public RedstoneGrid(int width, int depth) {
            if (width < 1 || depth < 1 || width > 256 || depth > 256) {
                throw new IllegalArgumentException("Redstone grid dimensions are invalid.");
            }
            this.width = width;
            this.depth = depth;
            sourcePower = new int[width][depth];
            wirePower = new int[width][depth];
            opaque = new boolean[width][depth];
        }

        public void setOpaque(int x, int z, boolean value) { check(x, z); opaque[x][z] = value; }
        public void setSource(int x, int z, int power) {
            check(x, z);
            sourcePower[x][z] = clamp(power, 0, MAX_POWER);
        }
        public int getWirePower(int x, int z) { check(x, z); return wirePower[x][z]; }
        public void registerLamp(int x, int z) { check(x, z); devices.put(key(x, z), new Device(false)); }
        public boolean isLampLit(int x, int z) {
            Device device = devices.get(key(x, z));
            return device != null && device.lit;
        }

        public void recalculate() {
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < depth; z++) wirePower[x][z] = sourcePower[x][z];
            }
            boolean changed = true;
            for (int pass = 0; pass < MAX_POWER && changed; pass++) {
                changed = false;
                for (int x = 0; x < width; x++) {
                    for (int z = 0; z < depth; z++) {
                        if (opaque[x][z]) continue;
                        int next = wirePower[x][z];
                        next = Math.max(next, attenuated(x - 1, z));
                        next = Math.max(next, attenuated(x + 1, z));
                        next = Math.max(next, attenuated(x, z - 1));
                        next = Math.max(next, attenuated(x, z + 1));
                        if (next > wirePower[x][z]) {
                            wirePower[x][z] = next;
                            changed = true;
                        }
                    }
                }
            }
            for (Map.Entry<Integer, Device> entry : devices.entrySet()) {
                int key = entry.getKey();
                int x = key / depth, z = key % depth;
                entry.getValue().lit = wirePower[x][z] > 0;
            }
        }

        private int attenuated(int x, int z) {
            if (x < 0 || z < 0 || x >= width || z >= depth || opaque[x][z]) return 0;
            return Math.max(0, wirePower[x][z] - 1);
        }
        private int key(int x, int z) { return x * depth + z; }
        private void check(int x, int z) {
            if (x < 0 || z < 0 || x >= width || z >= depth) {
                throw new IndexOutOfBoundsException("Redstone coordinate outside grid.");
            }
        }
        private static final class Device {
            private boolean lit;
            private Device(boolean lit) { this.lit = lit; }
        }
    }

    public static final class FishingTable {
        public enum CatchType { FISH, TREASURE, JUNK }
        public static final class Catch {
            private final CatchType type;
            private final String itemId;
            private final int amount;
            private Catch(CatchType type, String itemId, int amount) {
                this.type = type; this.itemId = itemId; this.amount = amount;
            }
            public CatchType getType() { return type; }
            public String getItemId() { return itemId; }
            public int getAmount() { return amount; }
        }

        private static final String[] FISH = {"tsi:raw_fish", "tsi:salmon", "tsi:tropical_fish", "tsi:pufferfish"};
        private static final String[] TREASURE = {"tsi:bow", "tsi:enchanted_book", "tsi:name_tag", "tsi:saddle"};
        private static final String[] JUNK = {"tsi:stick", "tsi:leather", "tsi:rotten_flesh"};

        public Catch roll(long seed, boolean raining, int luckLevel) {
            int luck = clamp(luckLevel, 0, 3);
            long roll = positiveHash(seed, (int) (seed >>> 32), luck) % 1000L;
            long treasureChance = 50L + luck * 25L + (raining ? 20L : 0L);
            if (roll < treasureChance) {
                String item = TREASURE[(int) (positiveHash(seed ^ 0xF15AL, luck, 1) % TREASURE.length)];
                return new Catch(CatchType.TREASURE, item, 1);
            }
            if (roll < 800L + luck * 20L) {
                String item = FISH[(int) (positiveHash(seed ^ 0xCA7L, luck, 2) % FISH.length)];
                return new Catch(CatchType.FISH, item, 1);
            }
            String item = JUNK[(int) (positiveHash(seed ^ 0xBADL, luck, 3) % JUNK.length)];
            return new Catch(CatchType.JUNK, item, 1);
        }
    }

    private static long positiveHash(long seed, int x, int z) {
        long value = seed ^ ((long) x * 0x9E3779B185EBCA87L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
        value ^= value >>> 30; value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27; value *= 0x94D049BB133111EBL;
        value ^= value >>> 31;
        return value & Long.MAX_VALUE;
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
