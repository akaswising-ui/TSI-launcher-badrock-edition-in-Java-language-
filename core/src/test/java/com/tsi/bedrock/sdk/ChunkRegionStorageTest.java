package com.tsi.bedrock.sdk;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class ChunkRegionStorageTest {
    @Test public void roundTripsCompressedRegionsAcrossNegativeCoordinates() throws Exception {
        File root=Files.createTempDirectory("tsi-regions").toFile();
        List<ChunkSystems.BlockEdit> edits=Arrays.asList(
                new ChunkSystems.BlockEdit(0,-64,0,1),
                new ChunkSystems.BlockEdit(15,319,15,2),
                new ChunkSystems.BlockEdit(-1,70,-1,3),
                new ChunkSystems.BlockEdit(-512,45,1024,4),
                new ChunkSystems.BlockEdit(30_000_000,0,-30_000_000,5));
        String snapshot=ChunkRegionStorage.save(root,edits);
        assertNotNull(snapshot);
        assertTrue(new File(root,snapshot).isDirectory());

        List<ChunkSystems.BlockEdit> expected=new ArrayList<>(edits);
        expected.sort(Comparator.comparingInt((ChunkSystems.BlockEdit e)->e.x)
                .thenComparingInt(e->e.z).thenComparingInt(e->e.y));
        List<ChunkSystems.BlockEdit> restored=ChunkRegionStorage.load(root);
        assertEquals(expected.size(),restored.size());
        for(int i=0;i<expected.size();i++) {
            assertEquals(expected.get(i).x,restored.get(i).x);
            assertEquals(expected.get(i).y,restored.get(i).y);
            assertEquals(expected.get(i).z,restored.get(i).z);
            assertEquals(expected.get(i).blockId,restored.get(i).blockId);
        }
    }

    @Test public void manifestSwitchRetainsPreviousSnapshotForFallback() throws Exception {
        File root=Files.createTempDirectory("tsi-region-backup").toFile();
        List<ChunkSystems.BlockEdit> first=Arrays.asList(
                new ChunkSystems.BlockEdit(2,80,4,7));
        List<ChunkSystems.BlockEdit> second=Arrays.asList(
                new ChunkSystems.BlockEdit(-19,90,-35,8));
        String firstSnapshot=ChunkRegionStorage.save(root,first);
        ChunkRegionStorage.save(root,second);
        File current=new File(root,"CURRENT");
        assertTrue(current.isFile());
        assertTrue(new File(root,"CURRENT.bak").isFile());

        byte[] corrupted="not-a-valid-region-manifest".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        try(java.io.FileOutputStream output=new java.io.FileOutputStream(current)) {
            output.write(corrupted);
        }

        assertEquals(firstSnapshot,ChunkRegionStorage.currentSnapshot(root));
        List<ChunkSystems.BlockEdit> restored=ChunkRegionStorage.load(root);
        assertEquals(1,restored.size());
        assertEquals(first.get(0).blockId,restored.get(0).blockId);
    }
}
