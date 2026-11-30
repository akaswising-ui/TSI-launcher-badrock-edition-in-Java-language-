package com.tsi.bedrock.sdk;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class ChunkRegionStoreTest {
    @Test
    public void storesNegativeAndPositiveChunksAcrossRegionBoundaries() throws Exception {
        Path directory=Files.createTempDirectory("tsi-regions");
        try(ChunkRegionStore store=new ChunkRegionStore(directory)) {
            byte[] westNorth=new byte[]{1,2,3,4,5};
            byte[] eastSouth=new byte[]{9,8,7,6};
            store.writeChunk(-1,-33,westNorth);
            store.writeChunk(32,32,eastSouth);

            assertArrayEquals(westNorth,store.readChunk(-1,-33));
            assertArrayEquals(eastSouth,store.readChunk(32,32));
            assertNull(store.readChunk(0,0));
            assertEquals(2,store.listStoredChunks().size());
        }
    }

    @Test
    public void keepsPreviousGenerationWhenNewChunkIndexIsReplaced() throws Exception {
        Path directory=Files.createTempDirectory("tsi-region-replace");
        try(ChunkRegionStore store=new ChunkRegionStore(directory)) {
            byte[] first=new byte[1024];
            byte[] second=new byte[2048];
            Arrays.fill(first,(byte)0x21);
            Arrays.fill(second,(byte)0x42);
            store.writeChunk(4,7,first);
            store.writeChunk(4,7,second);
            assertArrayEquals(second,store.readChunk(4,7));
        }
    }

    @Test
    public void tombstoneRemovesChunkAndCompactionReclaimsAppendOnlyRecords() throws Exception {
        Path directory=Files.createTempDirectory("tsi-region-compact");
        Path region=directory.resolve("r.0.0.treg");
        try(ChunkRegionStore store=new ChunkRegionStore(directory)) {
            byte[] bytes=new byte[32768];
            Arrays.fill(bytes,(byte)7);
            store.writeChunk(2,3,bytes);
            long before=Files.size(region);
            store.writeChunk(2,3,new byte[]{1,2,3});
            store.removeChunk(2,3);
            assertNull(store.readChunk(2,3));
            assertTrue(store.listStoredChunks().isEmpty());
            store.writeChunk(2,3,new byte[]{4,5});
            store.compactRegion(0,0);
            assertArrayEquals(new byte[]{4,5},store.readChunk(2,3));
            assertTrue(Files.size(region)<before+32768L);
        }
    }

    @Test(expected = IOException.class)
    public void rejectsPayloadCorruptionWithCrcMismatch() throws Exception {
        Path directory=Files.createTempDirectory("tsi-region-crc");
        Path region=directory.resolve("r.0.0.treg");
        try(ChunkRegionStore store=new ChunkRegionStore(directory)) {
            store.writeChunk(0,0,new byte[]{1,2,3,4,5,6,7});
        }
        byte[] bytes=Files.readAllBytes(region);
        bytes[bytes.length-1]^=0x40;
        Files.write(region,bytes);
        try(ChunkRegionStore store=new ChunkRegionStore(directory)) {
            store.readChunk(0,0);
        }
    }

    @Test
    public void readsAllChunksWithCoordinatesAndCopiesPayloads() throws Exception {
        Path directory=Files.createTempDirectory("tsi-region-all");
        try(ChunkRegionStore store=new ChunkRegionStore(directory)) {
            store.writeChunk(-32,31,new byte[]{11});
            store.writeChunk(63,-65,new byte[]{12,13});
            List<ChunkRegionStore.StoredChunk> entries=store.readAllChunks();
            assertEquals(2,entries.size());
            assertArrayEquals(new byte[]{11},entries.get(0).getData());
            byte[] copy=entries.get(0).getData();
            copy[0]=99;
            assertArrayEquals(new byte[]{11},store.readChunk(-32,31));
        }
    }
}
