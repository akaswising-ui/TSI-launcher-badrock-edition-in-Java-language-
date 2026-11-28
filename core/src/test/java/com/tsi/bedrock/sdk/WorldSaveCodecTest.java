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
        data.worldWidth=2; data.worldHeight=2; data.worldDepth=2;
        data.blocks=new int[8];
        data.inventoryIds=new String[36]; data.inventoryCounts=new int[36];
        data.gameMode="CREATIVE";
        data.hardcoreWorldLocked=true;
        WorldSaveCodec.encode(data);
    }

    @Test(expected = java.io.IOException.class)
    public void invalidDimensionsAreRejected() throws Exception {
        WorldSaveCodec.SaveData data = new WorldSaveCodec.SaveData();
        data.worldWidth = 2;
        data.worldHeight = 2;
        data.worldDepth = 2;
        data.blocks = new int[7];
        data.inventoryIds = new String[36];
        data.inventoryCounts = new int[36];
        WorldSaveCodec.encode(data);
    }
}
