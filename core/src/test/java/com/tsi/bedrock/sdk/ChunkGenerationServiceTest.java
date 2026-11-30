package com.tsi.bedrock.sdk;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.List;

import static org.junit.Assert.*;

public class ChunkGenerationServiceTest {
    private static ChunkSystems.Generator generator() {
        Map<String, Integer> ids = new HashMap<>();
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
        return new ChunkSystems.Generator(91L, WorldSystems.Dimension.OVERWORLD,
                id -> ids.getOrDefault(id, 0));
    }

    @Test
    public void workerGeneratesChunksAndPublishesCpuResults() throws Exception {
        ChunkSystems.Generator generator = generator();
        ChunkSystems.ChunkPos position = new ChunkSystems.ChunkPos(-3, 5);
        try (ChunkGenerationService service = new ChunkGenerationService(1, 4)) {
            assertTrue(service.request(generator, position));
            assertFalse(service.request(generator, position));
            assertTrue(service.isPending(position) || service.getPendingCount() == 0);
            List<ChunkSystems.Chunk> result = awaitResult(service);
            assertEquals(1, result.size());
            assertEquals(position, result.get(0).getPosition());
            assertEquals(generator.generate(position).getBlock(0, -64, 0),
                    result.get(0).getBlock(0, -64, 0));
            assertEquals(0, service.getPendingCount());
        }
    }

    @Test
    public void generatedChunksCanBeInstalledWithoutSynchronousGeneration() throws Exception {
        ChunkSystems.Generator generator = generator();
        ChunkSystems.ChunkManager manager =
                new ChunkSystems.ChunkManager(generator, 1);
        ChunkSystems.ChunkPos target = new ChunkSystems.ChunkPos(-4, 2);
        try (ChunkGenerationService service = new ChunkGenerationService(1, 4)) {
            assertTrue(service.request(generator, target));
            List<ChunkSystems.Chunk> result = awaitResult(service);
            assertEquals(1, result.size());
            assertTrue(manager.installGeneratedChunk(result.get(0)));
            assertFalse(manager.installGeneratedChunk(result.get(0)));
            assertTrue(manager.isChunkLoaded(target));
        }
    }

    @Test
    public void closeStopsRequestsAndDiscardsCompletedResults() {
        ChunkGenerationService service = new ChunkGenerationService(1, 2);
        service.close();
        assertFalse(service.request(generator(), new ChunkSystems.ChunkPos(0, 0)));
        assertTrue(service.drainCompleted().isEmpty());
    }

    private static List<ChunkSystems.Chunk> awaitResult(ChunkGenerationService service)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000L;
        List<ChunkSystems.Chunk> result;
        do {
            result = service.drainCompleted();
            if (!result.isEmpty()) return result;
            Thread.sleep(10L);
        } while (System.currentTimeMillis() < deadline);
        fail("Timed out waiting for worker chunk generation.");
        return service.drainCompleted();
    }
}
