package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class ChunkSystemsTest {
    private static ChunkSystems.Generator generator(long seed, WorldSystems.Dimension dimension) {
        Map<String, Integer> ids = new HashMap<>();
        ids.put("tsi:air", 0);
        ids.put("tsi:bedrock", 1);
        ids.put("tsi:grass", 2);
        ids.put("tsi:dirt", 3);
        ids.put("tsi:stone", 4);
        ids.put("tsi:deepslate", 5);
        ids.put("tsi:sand", 6);
        ids.put("tsi:snow", 7);
        ids.put("tsi:mud", 8);
        ids.put("tsi:netherrack", 9);
        ids.put("tsi:lava", 10);
        ids.put("tsi:quartz_ore", 11);
        ids.put("tsi:end_stone", 12);
        ids.put("tsi:water", 13);
        ids.put("tsi:wood", 14);
        ids.put("tsi:leaves", 15);
        ids.put("tsi:coal_ore", 16);
        ids.put("tsi:iron_ore", 17);
        ids.put("tsi:gold_ore", 18);
        ids.put("tsi:diamond_ore", 19);
        return new ChunkSystems.Generator(seed, dimension, id -> ids.getOrDefault(id, 0));
    }

    @Test public void chunkDimensionsMatchTheExpandedVerticalRange() {
        assertEquals(384, ChunkSystems.WORLD_HEIGHT);
        assertEquals(-64, ChunkSystems.MIN_Y);
        assertEquals(319, ChunkSystems.MAX_Y);
        ChunkSystems.Chunk chunk = generator(44L, WorldSystems.Dimension.OVERWORLD)
                .generate(new ChunkSystems.ChunkPos(0, 0));
        assertEquals(0, chunk.getBlock(0, -65, 0));
        assertEquals(0, chunk.getBlock(0, 320, 0));
        assertTrue(chunk.getBlock(0, -64, 0) > 0);
    }

    @Test public void generationIsStableAcrossChunkLoadOrderAndNegativeCoordinates() {
        ChunkSystems.Generator generator = generator(0x1234L, WorldSystems.Dimension.OVERWORLD);
        ChunkSystems.Chunk negative = generator.generate(new ChunkSystems.ChunkPos(-1, -2));
        ChunkSystems.Chunk positive = generator.generate(new ChunkSystems.ChunkPos(2, 1));
        ChunkSystems.Chunk positiveAgain = generator.generate(new ChunkSystems.ChunkPos(2, 1));
        for (int x = 0; x < ChunkSystems.CHUNK_SIZE; x += 3) {
            for (int z = 0; z < ChunkSystems.CHUNK_SIZE; z += 3) {
                for (int y = -64; y <= 319; y += 19) {
                    assertEquals(positive.getBlock(x, y, z), positiveAgain.getBlock(x, y, z));
                }
            }
        }
        assertEquals(-1, ChunkSystems.ChunkPos.fromBlock(-1, -17).x);
        assertEquals(-2, ChunkSystems.ChunkPos.fromBlock(-1, -17).z);
        assertNotNull(negative);
    }

    @Test public void differentSeedsCanProduceDifferentSurfaceBlocks() {
        ChunkSystems.Chunk a = generator(100L, WorldSystems.Dimension.OVERWORLD)
                .generate(new ChunkSystems.ChunkPos(4, 6));
        ChunkSystems.Chunk b = generator(200L, WorldSystems.Dimension.OVERWORLD)
                .generate(new ChunkSystems.ChunkPos(4, 6));
        boolean different = false;
        for (int x = 0; x < 16 && !different; x++) {
            for (int z = 0; z < 16 && !different; z++) {
                for (int y = -20; y < 150; y += 4) {
                    if (a.getBlock(x, y, z) != b.getBlock(x, y, z)) {
                        different = true;
                        break;
                    }
                }
            }
        }
        assertTrue("Changing the seed should change at least some generated terrain.", different);
    }

    @Test public void eachDimensionHasItsOwnTerrainGenerator() {
        ChunkSystems.Chunk nether = generator(7L, WorldSystems.Dimension.NETHER)
                .generate(new ChunkSystems.ChunkPos(0, 0));
        ChunkSystems.Chunk end = generator(7L, WorldSystems.Dimension.END)
                .generate(new ChunkSystems.ChunkPos(0, 0));
        assertEquals(1, nether.getBlock(0, ChunkSystems.MIN_Y, 0));
        assertTrue(end.getBlock(0, -60, 0) == 0 || end.getBlock(0, -60, 0) == 12);
        assertEquals(WorldSystems.Biome.BADLANDS, nether.getBiome(0, 0));
    }

    @Test public void streamManagerLoadsAroundPlayerAndRestoresEdits() {
        ChunkSystems.ChunkManager first = new ChunkSystems.ChunkManager(
                generator(12L, WorldSystems.Dimension.OVERWORLD), 1);
        first.streamAround(-1, -1);
        assertTrue(first.getLoadedChunkCount() >= 9);
        first.setBlock(-1, 80, -1, 77);
        assertEquals(77, first.getBlock(-1, 80, -1));
        java.util.List<ChunkSystems.BlockEdit> edits = first.exportEdits();

        ChunkSystems.ChunkManager restored = new ChunkSystems.ChunkManager(
                generator(12L, WorldSystems.Dimension.OVERWORLD), 1);
        restored.restoreEdits(edits);
        assertEquals(77, restored.getBlock(-1, 80, -1));
        restored.streamAround(4096, 4096);
        assertTrue(restored.getLoadedChunkCount() <= 49);
    }
    @Test public void editsSurviveChunkUnloadAndReload() {
        ChunkSystems.ChunkManager manager = new ChunkSystems.ChunkManager(
                generator(123L, WorldSystems.Dimension.OVERWORLD), 1);
        manager.streamAround(0, 0);
        manager.setBlock(2, 90, 3, 77);
        manager.streamAround(4096, 4096);
        assertTrue(manager.getLoadedChunkCount() <= 49);
        manager.streamAround(0, 0);
        assertEquals(77, manager.getBlock(2, 90, 3));
    }

    @Test public void restoredEditsAreIndexedPerChunkAndLatestDuplicateWins() {
        ChunkSystems.ChunkManager manager = new ChunkSystems.ChunkManager(
                generator(77L, WorldSystems.Dimension.OVERWORLD), 1);
        java.util.List<ChunkSystems.BlockEdit> edits = java.util.Arrays.asList(
                new ChunkSystems.BlockEdit(-1, 90, -1, 4),
                new ChunkSystems.BlockEdit(-1, 90, -1, 8),
                new ChunkSystems.BlockEdit(33, 91, 31, 9),
                new ChunkSystems.BlockEdit(-33, 92, 17, 10));
        manager.restoreEdits(edits);
        assertEquals(8, manager.getBlock(-1, 90, -1));
        assertEquals(9, manager.getBlock(33, 91, 31));
        assertEquals(10, manager.getBlock(-33, 92, 17));

        manager.streamAround(4096, 4096);
        manager.streamAround(-1, -1);
        assertEquals(8, manager.getBlock(-1, 90, -1));
        assertEquals(10, manager.getBlock(-33, 92, 17));
    }

}
