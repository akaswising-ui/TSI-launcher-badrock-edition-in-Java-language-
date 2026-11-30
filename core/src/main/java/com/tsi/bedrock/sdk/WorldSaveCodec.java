package com.tsi.bedrock.sdk;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Versioned, validated JSON save format for local TSI Voxel worlds. */
public final class WorldSaveCodec {
    public static final int SAVE_VERSION = 5;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private WorldSaveCodec() { }

    public static final class MobRecord {
        public String type;
        public float x;
        public float y;
        public float z;
        public float health;

        public MobRecord() { }
        public MobRecord(String type, float x, float y, float z, float health) {
            this.type = type; this.x = x; this.y = y; this.z = z; this.health = health;
        }
    }

    /** Persistent state for a placed processing station. */
    public static final class StationRecord {
        public String key;
        public String station;
        public int remainingFuelTicks;
        public int brewingCharges;

        public StationRecord() { }
        public StationRecord(String key, String station, int remainingFuelTicks,
                             int brewingCharges) {
            this.key=key;
            this.station=station;
            this.remainingFuelTicks=remainingFuelTicks;
            this.brewingCharges=brewingCharges;
        }
    }

    /** Sparse player edits; untouched terrain is regenerated from worldSeed. */
    public static final class ChunkEditRecord {
        public int x;
        public int y;
        public int z;
        public int blockId;

        public ChunkEditRecord() { }
        public ChunkEditRecord(int x, int y, int z, int blockId) {
            this.x = x; this.y = y; this.z = z; this.blockId = blockId;
        }
    }

    public static final class SaveData {
        public int version = SAVE_VERSION;
        // Legacy fixed-size fields are retained only for migration from save versions 1-3.
        public int worldWidth;
        public int worldHeight;
        public int worldDepth;
        public int[] blocks;
        public long worldSeed;
        /** True when sparse block edits are stored in the external chunk snapshot backend. */
        public boolean externalChunkStorage;
        /** Canonical UUID identifying the immutable snapshot used by this world save. */
        public String chunkStorageId;
        public List<ChunkEditRecord> chunkEdits = new ArrayList<>();
        public float playerX;
        public float playerY;
        public float playerZ;
        public float health;
        public float hunger;
        public String[] inventoryIds;
        public int[] inventoryCounts;
        public int selectedSlot;
        public long totalWorldTicks;
        public String dimension = "OVERWORLD";
        public String weather = "CLEAR";
        public long weatherTicksUntilChange = 12000L;
        public long weatherTransition;
        public String gameMode = "SURVIVAL";
        public boolean hardcoreWorldLocked;
        public List<MobRecord> mobs = new ArrayList<>();
        public List<StationRecord> stations = new ArrayList<>();
        public Map<String, Boolean> booleanGameRules =
                new LinkedHashMap<>(BedrockGameRules.standard().copyBooleanValues());
        public Map<String, Integer> integerGameRules =
                new LinkedHashMap<>(BedrockGameRules.standard().copyIntegerValues());
        public String playerWaypoints = "everyone";

        public SaveData() { }
    }

    public static String encode(SaveData data) throws IOException {
        validate(data);
        return GSON.toJson(data);
    }

    public static SaveData decode(String json) throws IOException {
        if (json == null || json.trim().isEmpty() || json.length() > 64 * 1024 * 1024) {
            throw new IOException("World save is empty or exceeds 64 MiB.");
        }
        try {
            SaveData data = GSON.fromJson(json, SaveData.class);
            validate(data);
            return data;
        } catch (RuntimeException error) {
            throw new IOException("World save is invalid: " + error.getMessage(), error);
        }
    }

    private static boolean isKnownMob(String type) {
        try {
            CreatureSystems.MobKind.valueOf(type.toUpperCase(java.util.Locale.ROOT));
            return true;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static void validate(SaveData data) throws IOException {
        if (data == null) throw new IOException("World save data is missing.");
        if (data.version < 1 || data.version > SAVE_VERSION) {
            throw new IOException("Unsupported world save version: " + data.version);
        }
        if (data.version < 4) {
            if (data.worldWidth <= 0 || data.worldHeight <= 0 || data.worldDepth <= 0
                    || data.worldWidth > 512 || data.worldHeight > 256 || data.worldDepth > 512) {
                throw new IOException("World dimensions are outside safe limits.");
            }
            long expected = (long) data.worldWidth * data.worldHeight * data.worldDepth;
            if (expected > 8_000_000L || data.blocks == null || data.blocks.length != (int) expected) {
                throw new IOException("World block array does not match its dimensions.");
            }
        } else if (data.version >= 5 && data.externalChunkStorage) {
            if (data.chunkEdits != null && !data.chunkEdits.isEmpty()) {
                throw new IOException("External chunk snapshots cannot also embed chunk edits.");
            }
            if (data.chunkStorageId == null
                    || !data.chunkStorageId.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                throw new IOException("World save contains an invalid chunk snapshot identifier.");
            }
        } else {
            if (data.chunkEdits == null || data.chunkEdits.size() > 1_000_000) {
                throw new IOException("Legacy JSON chunk edits are missing or exceed one million edits.");
            }
            for (ChunkEditRecord edit : data.chunkEdits) {
                if (edit == null || edit.x < -30_000_000 || edit.x > 30_000_000
                        || edit.z < -30_000_000 || edit.z > 30_000_000
                        || edit.y < ChunkSystems.MIN_Y || edit.y > ChunkSystems.MAX_Y
                        || edit.blockId < 0) {
                    throw new IOException("World save contains an invalid chunk edit.");
                }
            }
        }
        if (!isFinite(data.playerX) || !isFinite(data.playerY) || !isFinite(data.playerZ)
                || !isFinite(data.health) || !isFinite(data.hunger)
                || data.health < 0f || data.health > 20f || data.hunger < 0f || data.hunger > 20f
                || Math.abs(data.playerX) > 30_000_000f || Math.abs(data.playerZ) > 30_000_000f
                || data.playerY < ChunkSystems.MIN_Y - 128f || data.playerY > ChunkSystems.MAX_Y + 128f) {
            throw new IOException("Player state in world save is invalid.");
        }
        if (data.inventoryIds == null || data.inventoryCounts == null
                || data.inventoryIds.length != SurvivalSystems.Inventory.SIZE
                || data.inventoryCounts.length != SurvivalSystems.Inventory.SIZE
                || data.selectedSlot < 0 || data.selectedSlot >= SurvivalSystems.Inventory.HOTBAR_SIZE) {
            throw new IOException("Inventory data in world save is invalid.");
        }
        for (int i = 0; i < data.inventoryCounts.length; i++) {
            int count = data.inventoryCounts[i];
            if (count < 0 || count > SurvivalSystems.Inventory.MAX_STACK) {
                throw new IOException("World save contains an invalid item stack count.");
            }
            if (count > 0 && (data.inventoryIds[i] == null
                    || !data.inventoryIds[i].matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))) {
                throw new IOException("World save contains an invalid item identifier.");
            }
        }
        if (data.version >= 2) {
            if (data.totalWorldTicks < 0L || data.weatherTransition < 0L
                    || data.weatherTicksUntilChange < 1L || data.weatherTicksUntilChange > 24000L
                    || !("CLEAR".equals(data.weather) || "RAIN".equals(data.weather)
                    || "THUNDER".equals(data.weather))
                    || !("OVERWORLD".equals(data.dimension) || "NETHER".equals(data.dimension)
                    || "END".equals(data.dimension))) {
                throw new IOException("World environment state is invalid.");
            }
        }
        if (data.version >= 3) {
            if (data.gameMode == null) {
                throw new IOException("World save game mode is missing.");
            }
            try {
                GameplayModes.Mode mode = GameplayModes.Mode.valueOf(data.gameMode);
                if (data.hardcoreWorldLocked && mode != GameplayModes.Mode.HARDCORE) {
                    throw new IOException("Only a hardcore world can have a permanent death lock.");
                }
            } catch (IllegalArgumentException error) {
                throw new IOException("World save contains an unknown game mode.", error);
            }
        }
        if (data.version >= 4) {
            try {
                BedrockGameRules.standard().restore(data.booleanGameRules,
                        data.integerGameRules, data.playerWaypoints);
            } catch (RuntimeException error) {
                throw new IOException("World save contains invalid Bedrock gamerules.", error);
            }
        }
        if (data.stations != null && data.stations.size() > 65536) {
            throw new IOException("World save has too many station records.");
        }
        if (data.stations != null) for (StationRecord station : data.stations) {
            if (station == null || station.key == null || station.station == null
                    || !station.key.matches("(FURNACE|BLAST_FURNACE|SMOKER|CAMPFIRE|STONECUTTER|BREWING_STAND|SMITHING_TABLE):-?[0-9]+:-?[0-9]+:-?[0-9]+")
                    || !station.key.startsWith(station.station + ":")
                    || station.remainingFuelTicks < 0 || station.remainingFuelTicks > 100000
                    || station.brewingCharges < 0 || station.brewingCharges > 20) {
                throw new IOException("World save contains an invalid station state.");
            }
            try {
                StationRecipeSystem.Station kind = StationRecipeSystem.Station.valueOf(station.station);
                if (!kind.usesFuel() && station.remainingFuelTicks != 0) {
                    throw new IOException("Non-fuel station contains fuel ticks.");
                }
                if (kind != StationRecipeSystem.Station.BREWING_STAND
                        && station.brewingCharges != 0) {
                    throw new IOException("Non-brewing station contains brewing charges.");
                }
            } catch (IllegalArgumentException error) {
                throw new IOException("World save contains an unknown station type.", error);
            }
        }
        if (data.mobs == null || data.mobs.size() > 2048) {
            throw new IOException("World save has too many mobs.");
        }
        for (MobRecord mob : data.mobs) {
            if (mob == null || mob.type == null || !isKnownMob(mob.type)
                    || !isFinite(mob.x) || !isFinite(mob.y) || !isFinite(mob.z)
                    || !isFinite(mob.health) || mob.health < 0f || mob.health > 1000f) {
                throw new IOException("World save contains an invalid mob record.");
            }
        }
    }
}
