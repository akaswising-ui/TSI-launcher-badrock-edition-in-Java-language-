package com.tsi.bedrock.sdk;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static org.junit.Assert.*;

public class ChunkRegionStorageTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void snapshotsRoundTripAcrossPositiveNegativeAndRegionBoundaryCoordinates() throws Exception {
        File root = temporary.newFolder("world-chunks");
        String id = "12345678-1234-1234-1234-123456789abc";
        List<ChunkSystems.BlockEdit> edits = Arrays.asList(
                new ChunkSystems.BlockEdit(-17, 80, 33, 42),
                new ChunkSystems.BlockEdit(-17, 80, 33, 77),
                new ChunkSystems.BlockEdit(511, -64, -513, 9),
                new ChunkSystems.BlockEdit(30_000_000, 319, -30_000_000, 3),
                new ChunkSystems.BlockEdit(-1, 120, -1, 0));

        ChunkRegionStorage.writeSnapshot(root, id, edits);
        List<ChunkSystems.BlockEdit> restored = ChunkRegionStorage.readSnapshot(root, id);

        assertEquals(4, restored.size());
        assertContains(restored, -17, 80, 33, 77);
        assertContains(restored, 511, -64, -513, 9);
        assertContains(restored, 30_000_000, 319, -30_000_000, 3);
        assertContains(restored, -1, 120, -1, 0);
        assertTrue(new File(root, id + "/region/r.-1.0/c.-2.2.vxc").isFile());
        assertTrue(new File(root, id + "/region/r.0.-2/c.31.-33.vxc").isFile());
    }

    @Test
    public void eachSnapshotIsImmutableAndCanBeRetainedIndependently() throws Exception {
        File root = temporary.newFolder("world-chunks");
        String first = "11111111-1111-1111-1111-111111111111";
        String second = "22222222-2222-2222-2222-222222222222";
        ChunkRegionStorage.writeSnapshot(root, first,
                Collections.singletonList(new ChunkSystems.BlockEdit(1, 70, 1, 5)));
        ChunkRegionStorage.writeSnapshot(root, second,
                Collections.singletonList(new ChunkSystems.BlockEdit(1, 70, 1, 8)));

        assertContains(ChunkRegionStorage.readSnapshot(root, first), 1, 70, 1, 5);
        assertContains(ChunkRegionStorage.readSnapshot(root, second), 1, 70, 1, 8);

        ChunkRegionStorage.pruneSnapshots(root, new HashSet<>(Collections.singletonList(second)));
        assertFalse(new File(root, first).exists());
        assertTrue(new File(root, second).isDirectory());
        assertContains(ChunkRegionStorage.readSnapshot(root, second), 1, 70, 1, 8);
    }

    @Test
    public void emptyWorldStillHasAValidSnapshotManifest() throws Exception {
        File root = temporary.newFolder("empty-world");
        String id = "33333333-3333-3333-3333-333333333333";
        ChunkRegionStorage.writeSnapshot(root, id, Collections.emptyList());
        assertTrue(ChunkRegionStorage.readSnapshot(root, id).isEmpty());
    }

    @Test(expected = java.io.IOException.class)
    public void corruptedChunkChecksumIsRejected() throws Exception {
        File root = temporary.newFolder("corrupt-world");
        String id = "44444444-4444-4444-4444-444444444444";
        ChunkRegionStorage.writeSnapshot(root, id,
                Collections.singletonList(new ChunkSystems.BlockEdit(-1, 80, -1, 4)));
        File chunk = new File(root, id + "/region/r.-1.-1/c.-1.-1.vxc");
        try (RandomAccessFile file = new RandomAccessFile(chunk, "rw")) {
            file.seek(file.length() - 1L);
            int original = file.read();
            file.seek(file.length() - 1L);
            file.write(original ^ 0x5A);
        }
        ChunkRegionStorage.readSnapshot(root, id);
    }

    @Test(expected = java.io.IOException.class)
    public void traversalSnapshotIdsAreRejected() throws Exception {
        ChunkRegionStorage.readSnapshot(temporary.newFolder("safe-root"), "../outside");
    }

    private static void assertContains(List<ChunkSystems.BlockEdit> edits,
                                       int x, int y, int z, int expectedId) {
        for (ChunkSystems.BlockEdit edit : edits) {
            if (edit.x == x && edit.y == y && edit.z == z) {
                assertEquals(expectedId, edit.blockId);
                return;
            }
        }
        fail("Missing edit at " + x + "," + y + "," + z);
    }
}
