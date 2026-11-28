package com.tsi.voxel.game;

import org.junit.Test;
import static org.junit.Assert.*;

public class BlockRegistryTest {
    @Test public void blockCatalogueIsLoadedIntoTheRendererRegistry() {
        BlockRegistry registry=new BlockRegistry();
        assertTrue(registry.getBlockCount()>=800);
        assertEquals(BlockCatalogCount.expected(),registry.getBlockCount());
        assertTrue(registry.getNumericId("tsi:cherry_planks")>0);
        assertTrue(registry.getNumericId("tsi:blue_wool")>0);
        assertTrue(registry.getNumericId("tsi:nether_brick_stairs")>0);
        assertTrue(registry.getNumericId("tsi:deepslate_diamond_ore")>0);
    }

    private static final class BlockCatalogCount {
        private static int expected() {
            return com.tsi.bedrock.sdk.BlockCatalog.size();
        }
    }
}
