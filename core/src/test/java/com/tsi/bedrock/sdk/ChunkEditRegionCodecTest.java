package com.tsi.bedrock.sdk;

import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class ChunkEditRegionCodecTest {
    @Test
    public void roundTripsEditsInNegativeChunkCoordinates() throws Exception {
        List<ChunkSystems.BlockEdit> edits=Arrays.asList(
                new ChunkSystems.BlockEdit(-1,ChunkSystems.MIN_Y,-1,5),
                new ChunkSystems.BlockEdit(-16,72,-32,9),
                new ChunkSystems.BlockEdit(-5,ChunkSystems.MAX_Y,-18,0));
        byte[] bytes=ChunkEditRegionCodec.encode(-1,-2,edits);
        List<ChunkSystems.BlockEdit> restored=ChunkEditRegionCodec.decode(-1,-2,bytes);
        assertEquals(edits.size(),restored.size());
        for(int i=0;i<edits.size();i++) {
            assertEquals(edits.get(i).x,restored.get(i).x);
            assertEquals(edits.get(i).y,restored.get(i).y);
            assertEquals(edits.get(i).z,restored.get(i).z);
            assertEquals(edits.get(i).blockId,restored.get(i).blockId);
        }
    }

    @Test(expected = IOException.class)
    public void rejectsEditFromAnotherChunk() throws Exception {
        ChunkEditRegionCodec.encode(0,0,Arrays.asList(
                new ChunkSystems.BlockEdit(16,64,0,1)));
    }

    @Test(expected = IOException.class)
    public void rejectsWrongRegionCoordinateOnDecode() throws Exception {
        byte[] bytes=ChunkEditRegionCodec.encode(-1,-1,Arrays.asList(
                new ChunkSystems.BlockEdit(-2,64,-3,1)));
        ChunkEditRegionCodec.decode(-1,0,bytes);
    }

    @Test(expected = IOException.class)
    public void rejectsTruncatedRecords() throws Exception {
        byte[] bytes=ChunkEditRegionCodec.encode(0,0,Arrays.asList(
                new ChunkSystems.BlockEdit(1,64,1,1)));
        ChunkEditRegionCodec.decode(0,0,Arrays.copyOf(bytes,bytes.length-1));
    }
}
