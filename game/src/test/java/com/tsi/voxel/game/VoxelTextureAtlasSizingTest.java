package com.tsi.voxel.game;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class VoxelTextureAtlasSizingTest {
    @Test
    public void usesThirtyTwoPixelTilesOnTwoKMaxTextureGpu() {
        assertEquals(32, VoxelTextureAtlas.chooseTileSize(2048));
    }

    @Test
    public void usesSixtyFourPixelTilesWhenFourKTexturesAreSupported() {
        assertEquals(64, VoxelTextureAtlas.chooseTileSize(4096));
    }

    @Test
    public void usesSixteenPixelTilesOnOneKMaxTextureGpu() {
        assertEquals(16, VoxelTextureAtlas.chooseTileSize(1024));
    }

    @Test
    public void neverCreatesAnAtlasLargerThanTheReportedGpuLimit() {
        for (int limit : new int[]{1024, 1536, 2048, 3072, 4096, 8192}) {
            int tile = VoxelTextureAtlas.chooseTileSize(limit);
            assertTrue(tile * VoxelTextureAtlas.TILE_ROWS <= limit);
            assertTrue(tile * VoxelTextureAtlas.TILES_PER_ROW <= limit);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsGpuLimitTooSmallForAllRegisteredBlocks() {
        VoxelTextureAtlas.chooseTileSize(512);
    }
}
