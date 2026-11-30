package com.tsi.bedrock.sdk;

import org.junit.Test;

import static org.junit.Assert.*;

public class AsyncChunkPipelineTest {
    @Test
    public void generatesAndInstallsChunksThroughWorkerPipeline() throws Exception {
        ChunkSystems.Generator generator=new ChunkSystems.Generator(
                1234L,WorldSystems.Dimension.END,id->1);
        ChunkSystems.ChunkManager manager=new ChunkSystems.ChunkManager(generator,1);
        try(AsyncChunkPipeline pipeline=new AsyncChunkPipeline(generator,manager,1,2)) {
            assertEquals(0,manager.getLoadedChunkCount());
            pipeline.updateAround(0,0,0);
            assertTrue(pipeline.getPendingCount()>0);
            assertTrue(pipeline.awaitChunk(new ChunkSystems.ChunkPos(0,0),15000L));
            assertTrue(manager.isChunkLoaded(new ChunkSystems.ChunkPos(0,0)));
            assertTrue(manager.getLoadedChunkCount()>0);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnboundedWorkerPool() {
        ChunkSystems.Generator generator=new ChunkSystems.Generator(
                1L,WorldSystems.Dimension.END,id->1);
        ChunkSystems.ChunkManager manager=new ChunkSystems.ChunkManager(generator,1);
        new AsyncChunkPipeline(generator,manager,1,12);
    }

    @Test
    public void pipelineCloseIsIdempotent() {
        ChunkSystems.Generator generator=new ChunkSystems.Generator(
                1L,WorldSystems.Dimension.END,id->1);
        ChunkSystems.ChunkManager manager=new ChunkSystems.ChunkManager(generator,1);
        AsyncChunkPipeline pipeline=new AsyncChunkPipeline(generator,manager,1,1);
        pipeline.close();
        pipeline.close();
    }
}
