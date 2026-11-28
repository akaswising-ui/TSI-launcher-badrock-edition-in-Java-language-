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
        assertNotNull(items.get("tsi:oak_planks"));
        assertNotNull(items.get("tsi:pale_oak_stairs"));
        assertNotNull(items.get("tsi:blue_wool"));
        assertNotNull(items.get("tsi:paper"));
        assertNotNull(items.get("tsi:redstone_dust"));
        for (BlockCatalog.BlockDefinition block : BlockCatalog.all()) {
            assertNotNull("Missing block item: " + block.getId(), items.get(block.getId()));
        }
        for (CraftingSystems.Recipe recipe : CraftingSystems.standard().getRecipes()) {
            assertNotNull("Missing recipe output: " + recipe.getOutputId(),
                    items.get(recipe.getOutputId()));
            for (String ingredient : recipe.getIngredients().keySet()) {
                assertNotNull("Missing recipe ingredient: " + ingredient, items.get(ingredient));
            }
        }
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
