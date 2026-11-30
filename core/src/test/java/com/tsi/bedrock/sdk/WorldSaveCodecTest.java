package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class WorldSaveCodecTest {
    @Test
    public void worldSaveRoundTrips() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.worldWidth = 2;
        data.worldHeight = 2;
        data.worldDepth = 2;
        data.blocks = new int[8];
        data.blocks[3] = 4;
        data.playerX = 1.5f;
        data.playerY = 4f;
        data.playerZ = 2.5f;
        data.health = 17f;
        data.hunger = 13f;
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        data.inventoryIds[0] = "tsi:wood";
        data.inventoryCounts[0] = 6;
        data.selectedSlot = 0;
        data.mobs.add(new WorldSaveCodec.MobRecord("sheep", 3f, 2f, 1f, 8f));

        WorldSaveCodec.SaveData decoded = WorldSaveCodec.decode(WorldSaveCodec.encode(data));
        assertEquals(4, decoded.blocks[3]);
        assertEquals(17f, decoded.health, 0.001f);
        assertEquals("tsi:wood", decoded.inventoryIds[0]);
        assertEquals(1, decoded.mobs.size());
    }

    @Test
    public void versionTwoPersistsTimeDimensionAndWeather() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.version = 2;
        data.worldWidth = 2; data.worldHeight = 2; data.worldDepth = 2;
        data.blocks = new int[8];
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        data.totalWorldTicks = 26000L;
        data.dimension = "NETHER";
        data.weather = "THUNDER";
        data.weatherTicksUntilChange = 900L;
        data.weatherTransition = 4L;
        WorldSaveCodec.SaveData decoded = WorldSaveCodec.decode(WorldSaveCodec.encode(data));
        assertEquals(2, decoded.version);
        assertEquals(26000L, decoded.totalWorldTicks);
        assertEquals("NETHER", decoded.dimension);
        assertEquals("THUNDER", decoded.weather);
        assertEquals(900L, decoded.weatherTicksUntilChange);
    }

    @Test
    public void versionOneSaveCanStillBeRead() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.version = 1;
        data.worldWidth = 2; data.worldHeight = 2; data.worldDepth = 2;
        data.blocks = new int[8];
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        String json = WorldSaveCodec.encode(data);
        com.google.gson.JsonObject oldSave =
                com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        oldSave.remove("totalWorldTicks");
        oldSave.remove("dimension");
        oldSave.remove("weather");
        oldSave.remove("weatherTicksUntilChange");
        oldSave.remove("weatherTransition");
        WorldSaveCodec.SaveData decoded = WorldSaveCodec.decode(oldSave.toString());
        assertEquals(1, decoded.version);
        assertEquals(0L, decoded.totalWorldTicks);
    }

    @Test
    public void versionThreePersistsGameModeAndHardcoreLock() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.version=3;
        data.worldWidth=2; data.worldHeight=2; data.worldDepth=2;
        data.blocks=new int[8];
        data.inventoryIds=new String[36]; data.inventoryCounts=new int[36];
        data.gameMode="HARDCORE";
        data.hardcoreWorldLocked=true;
        WorldSaveCodec.SaveData decoded=WorldSaveCodec.decode(WorldSaveCodec.encode(data));
        assertEquals(3,decoded.version);
        assertEquals("HARDCORE",decoded.gameMode);
        assertTrue(decoded.hardcoreWorldLocked);
    }

    @Test(expected = java.io.IOException.class)
    public void hardcoreLockCannotBeStoredOnCreativeWorld() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.version=3;
        data.worldWidth=2; data.worldHeight=2; data.worldDepth=2;
        data.blocks=new int[8];
        data.inventoryIds=new String[36]; data.inventoryCounts=new int[36];
        data.gameMode="CREATIVE";
        data.hardcoreWorldLocked=true;
        WorldSaveCodec.encode(data);
    }

    @Test
    public void versionFourPersistsWorldSeedSparseEditsAndBedrockRules() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.version = 4;
        data.worldSeed = 987654321L;
        data.playerX = -34.5f;
        data.playerY = 80f;
        data.playerZ = 512.25f;
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        data.chunkEdits.add(new WorldSaveCodec.ChunkEditRecord(-17, 80, 33, 42));
        data.booleanGameRules.put("showcoordinates", true);
        data.integerGameRules.put("randomtickspeed", 12);
        data.playerWaypoints = "off";
        WorldSaveCodec.SaveData decoded = WorldSaveCodec.decode(WorldSaveCodec.encode(data));
        assertEquals(4, decoded.version);
        assertEquals(987654321L, decoded.worldSeed);
        assertEquals(1, decoded.chunkEdits.size());
        assertEquals(-17, decoded.chunkEdits.get(0).x);
        assertEquals(42, decoded.chunkEdits.get(0).blockId);
        assertTrue(decoded.booleanGameRules.get("showcoordinates"));
        assertEquals(Integer.valueOf(12), decoded.integerGameRules.get("randomtickspeed"));
        assertEquals("off", decoded.playerWaypoints);
    }

    @Test
    public void versionFiveStoresOnlyExternalChunkSnapshotReference() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.externalChunkStorage = true;
        data.chunkStorageId = "12345678-1234-1234-1234-123456789abc";
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        data.chunkEdits.clear();
        WorldSaveCodec.SaveData decoded = WorldSaveCodec.decode(WorldSaveCodec.encode(data));
        assertEquals(5, decoded.version);
        assertTrue(decoded.externalChunkStorage);
        assertEquals(data.chunkStorageId, decoded.chunkStorageId);
        assertTrue(decoded.chunkEdits.isEmpty());
    }

    @Test
    public void stationFuelAndBrewingCountersRoundTrip() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        data.stations.add(new WorldSaveCodec.StationRecord(
                "FURNACE:-17:64:33", "FURNACE", 1200, 0));
        data.stations.add(new WorldSaveCodec.StationRecord(
                "BREWING_STAND:4:70:-9", "BREWING_STAND", 0, 13));
        WorldSaveCodec.SaveData decoded =
                WorldSaveCodec.decode(WorldSaveCodec.encode(data));
        assertEquals(2, decoded.stations.size());
        assertEquals(1200, decoded.stations.get(0).remainingFuelTicks);
        assertEquals(13, decoded.stations.get(1).brewingCharges);
    }

    @Test(expected = java.io.IOException.class)
    public void stationRecordRejectsFuelOnNonFuelStation() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.stations.add(new WorldSaveCodec.StationRecord(
                "STONECUTTER:0:0:0", "STONECUTTER", 30, 0));
        WorldSaveCodec.encode(data);
    }

    @Test(expected = java.io.IOException.class)
    public void versionFiveRequiresAValidSnapshotIdentifier() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.externalChunkStorage = true;
        data.chunkStorageId = "../invalid";
        WorldSaveCodec.encode(data);
    }

    @Test(expected = java.io.IOException.class)
    public void versionFourRejectsChunkEditsOutsideWorldHeight() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        data.chunkEdits.add(new WorldSaveCodec.ChunkEditRecord(0, 320, 0, 1));
        WorldSaveCodec.encode(data);
    }

    @Test(expected = java.io.IOException.class)
    public void versionFourRejectsUnknownGamerule() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        data.booleanGameRules.put("notarealrule", true);
        WorldSaveCodec.encode(data);
    }

    @Test(expected = java.io.IOException.class)
    public void invalidDimensionsAreRejected() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.version = 3;
        data.worldWidth = 2;
        data.worldHeight = 2;
        data.worldDepth = 2;
        data.blocks = new int[7];
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        WorldSaveCodec.encode(data);
    }
}
