package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class ItemCatalogTest {
    @Test public void catalogueHasCoreGameCategories() {
        ItemCatalog items = ItemCatalog.standard();
        assertNotNull(items.get("tsi:diamond_pickaxe"));
        assertNotNull(items.get("tsi:iron_chestplate"));
        assertNotNull(items.get("tsi:bow"));
        assertNotNull(items.get("tsi:raw_fish"));
        assertNotNull(items.get("tsi:nether_wart"));
        assertNotNull(items.get("tsi:netherite_pickaxe"));
        assertNotNull(items.get("tsi:netherite_sword"));
        assertNotNull(items.get("tsi:netherite_chestplate"));
        assertNotNull(items.get("tsi:diamond_shovel"));
        assertNotNull(items.get("tsi:diamond_hoe"));
        assertEquals(16, items.getMaxStack("tsi:bucket"));
        assertEquals(64, items.getMaxStack("tsi:stone"));
    }

    @Test public void categoryQueriesReturnImmutableResults() {
        assertFalse(ItemCatalog.standard().byCategory(ItemCatalog.Category.ARMOR).isEmpty());
        try {
            ItemCatalog.standard().byCategory(ItemCatalog.Category.ARMOR).clear();
            fail("Expected an immutable item list.");
        } catch (UnsupportedOperationException expected) {
            assertTrue(true);
        }
    }
}
