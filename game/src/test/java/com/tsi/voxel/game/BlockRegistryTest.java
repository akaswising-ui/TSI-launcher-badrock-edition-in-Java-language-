package com.tsi.voxel.game;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;

public class BlockRegistryTest {
    @Test public void blockCatalogueIsLoadedIntoTheRendererRegistry() {
        BlockRegistry registry=new BlockRegistry();
        assertTrue(registry.getBlockCount()>=800);
        assertTrue(registry.getBlockCount()>=BlockCatalogCount.expected());
        assertTrue(registry.getNumericId("tsi:cherry_planks")>0);
        assertTrue(registry.getNumericId("tsi:blue_wool")>0);
        assertTrue(registry.getNumericId("tsi:nether_brick_stairs")>0);
        assertTrue(registry.getNumericId("tsi:deepslate_diamond_ore")>0);
        Set<Integer> textureTiles=new HashSet<>();
        for(BlockRegistry.BlockType block:registry.all()) {
            assertTrue(block.getTextureTile(0)>=0);
            assertTrue(block.getTextureTile(0)<VoxelTextureAtlas.TILE_COUNT);
            assertTrue("Every block needs an individual texture slot: "+block.getId(),
                    textureTiles.add(block.getTextureTile(0)));
        }
        assertEquals(registry.getBlockCount(),textureTiles.size());
    }

    private static final class BlockCatalogCount {
        private static int expected() {
            return com.tsi.bedrock.sdk.BlockCatalog.size();
        }
    }
}
