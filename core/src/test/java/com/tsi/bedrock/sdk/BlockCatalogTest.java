package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class BlockCatalogTest {
    @Test public void catalogueContainsMoreThanEightHundredDistinctBlocks() {
        assertTrue("Expected more than 800 independently addressable block IDs",
                BlockCatalog.size() >= 800);
        assertEquals(BlockCatalog.size(), BlockCatalog.all().stream()
                .map(BlockCatalog.BlockDefinition::getId).distinct().count());
    }

    @Test public void woodColorAndStoneVariantsHaveStableNamespacedIds() {
        assertNotNull(BlockCatalog.get("tsi:cherry_planks"));
        assertNotNull(BlockCatalog.get("tsi:stripped_mangrove_log"));
        assertNotNull(BlockCatalog.get("tsi:blue_wool"));
        assertNotNull(BlockCatalog.get("tsi:red_concrete"));
        assertNotNull(BlockCatalog.get("tsi:deepslate_diamond_ore"));
        assertNotNull(BlockCatalog.get("tsi:sticky_piston"));
        assertNotNull(BlockCatalog.get("tsi:trial_spawner"));
    }
}
