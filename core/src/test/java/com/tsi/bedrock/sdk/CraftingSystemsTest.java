package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class CraftingSystemsTest {
    @Test public void playerGridSupportsTwoByTwoRecipes() {
        CraftingSystems book = CraftingSystems.standard();
        CraftingSystems.CraftingGrid grid = new CraftingSystems.CraftingGrid(2, 2);
        SurvivalSystems.Inventory output = new SurvivalSystems.Inventory();
        grid.setSlot(0, "tsi:planks", 1);
        grid.setSlot(2, "tsi:planks", 1);

        CraftingSystems.Recipe match = book.findMatch(grid, CraftingSystems.Station.PLAYER);
        assertNotNull(match);
        assertEquals("tsi:stick", match.getOutputId());
        assertTrue(book.craft(grid, output, CraftingSystems.Station.PLAYER));
        assertEquals(4, output.count("tsi:stick"));
        assertEquals(0, grid.getCount(0));
        assertEquals(0, grid.getCount(2));
    }

    @Test public void shapedRecipeCanBeOffsetInsideTheGrid() {
        CraftingSystems book = CraftingSystems.standard();
        CraftingSystems.CraftingGrid grid = new CraftingSystems.CraftingGrid(2, 2);
        grid.setSlot(1, "tsi:coal", 1);
        grid.setSlot(3, "tsi:stick", 1);
        assertEquals("tsi:torch",
                book.findMatch(grid, CraftingSystems.Station.PLAYER).getOutputId());
    }

    @Test public void threeByThreeToolRecipeRequiresCraftingTable() {
        CraftingSystems book = CraftingSystems.standard();
        CraftingSystems.CraftingGrid grid = new CraftingSystems.CraftingGrid(3, 3);
        grid.setSlot(0, "tsi:cobblestone", 1);
        grid.setSlot(1, "tsi:cobblestone", 1);
        grid.setSlot(2, "tsi:cobblestone", 1);
        grid.setSlot(4, "tsi:stick", 1);
        grid.setSlot(7, "tsi:stick", 1);

        assertNull(book.findMatch(grid, CraftingSystems.Station.PLAYER));
        assertEquals("tsi:stone_pickaxe",
                book.findMatch(grid, CraftingSystems.Station.CRAFTING_TABLE).getOutputId());
        SurvivalSystems.Inventory output = new SurvivalSystems.Inventory();
        assertTrue(book.craft(grid, output, CraftingSystems.Station.CRAFTING_TABLE));
        assertEquals(1, output.count("tsi:stone_pickaxe"));
        for (int slot = 0; slot < grid.size(); slot++) assertEquals(0, grid.getCount(slot));
    }

    @Test public void shapelessRecipeMatchesIngredientsInAnySlots() {
        CraftingSystems book = CraftingSystems.standard();
        CraftingSystems.CraftingGrid grid = new CraftingSystems.CraftingGrid(3, 3);
        grid.setSlot(0, "tsi:gold_ingot", 4);
        grid.setSlot(8, "tsi:netherite_scrap", 4);
        assertEquals("tsi:netherite_ingot",
                book.findMatch(grid, CraftingSystems.Station.CRAFTING_TABLE).getOutputId());
    }

    @Test public void recipeBookCraftingConsumesInputsOnlyAfterOutputIsAccepted() {
        CraftingSystems book = CraftingSystems.standard();
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:oak_log", 1);
        assertTrue(book.canCraft(inventory, "tsi:oak_planks", CraftingSystems.Station.PLAYER));
        assertTrue(book.craft(inventory, "tsi:oak_planks", CraftingSystems.Station.PLAYER));
        assertEquals(0, inventory.count("tsi:oak_log"));
        assertEquals(4, inventory.count("tsi:oak_planks"));
    }

    @Test public void recipeBookContainsBroadBuildingAndUtilityCoverage() {
        CraftingSystems book = CraftingSystems.standard();
        assertTrue(book.getRecipeCount(CraftingSystems.Station.CRAFTING_TABLE) >= 140);
        assertTrue(book.getRecipeCount(CraftingSystems.Station.PLAYER) >= 15);
        assertNotNull(ItemCatalog.standard().get("tsi:oak_stairs"));
        assertNotNull(ItemCatalog.standard().get("tsi:pale_oak_fence"));
        assertNotNull(ItemCatalog.standard().get("tsi:iron_nugget"));
    }
}
