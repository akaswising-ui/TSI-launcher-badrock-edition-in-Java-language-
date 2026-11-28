package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class CraftingCatalogCoverageTest {
    @Test public void everyGeneratedBlockIsAnInventoryItem() {
        ItemCatalog items = ItemCatalog.standard();
        for (BlockCatalog.BlockDefinition block : BlockCatalog.all()) {
            assertNotNull("Missing generated block item: " + block.getId(), items.get(block.getId()));
        }
    }

    @Test public void everyStandardRecipeOutputAndExplicitIngredientExists() {
        ItemCatalog items = ItemCatalog.standard();
        CraftingSystem system = CraftingSystem.standard();
        assertTrue("Expected a useful standard building recipe set",
                system.getRecipes().size() >= 80);
        for (CraftingSystem.Recipe recipe : system.getRecipes()) {
            assertNotNull("Missing recipe output: " + recipe.getOutputId(),
                    items.get(recipe.getOutputId()));
            for (CraftingSystem.Ingredient ingredient : recipe.getIngredientList()) {
                if (ingredient.getItemId() != null) {
                    assertNotNull("Missing recipe ingredient: " + ingredient.getItemId(),
                            items.get(ingredient.getItemId()));
                }
            }
            if (recipe.getType() == CraftingSystem.Recipe.Type.SHAPED) {
                for (CraftingSystem.Ingredient ingredient : recipe.getKeys().values()) {
                    if (ingredient.getItemId() != null) {
                        assertNotNull("Missing shaped ingredient: " + ingredient.getItemId(),
                                items.get(ingredient.getItemId()));
                    }
                }
            }
        }
    }

    @Test public void everyWoodSpeciesHasItsOwnPlanksAndBuildingRecipes() {
        CraftingSystem system = CraftingSystem.standard();
        String[] woods = {"oak","spruce","birch","jungle","acacia","dark_oak",
                "mangrove","cherry","bamboo","crimson","warped","pale_oak"};
        for (String wood : woods) {
            assertTrue("Missing planks for " + wood,
                    hasRecipe(system, "tsi:" + wood + "_planks"));
            assertTrue("Missing stairs for " + wood,
                    hasRecipe(system, "tsi:" + wood + "_stairs"));
            assertTrue("Missing slab for " + wood,
                    hasRecipe(system, "tsi:" + wood + "_slab"));
            assertTrue("Missing door for " + wood,
                    hasRecipe(system, "tsi:" + wood + "_door"));
            assertTrue("Missing trapdoor for " + wood,
                    hasRecipe(system, "tsi:" + wood + "_trapdoor"));
            assertTrue("Missing fence for " + wood,
                    hasRecipe(system, "tsi:" + wood + "_fence"));
            assertTrue("Missing fence gate for " + wood,
                    hasRecipe(system, "tsi:" + wood + "_fence_gate"));
        }
    }

    @Test public void sameOutputSupportsAlternateWoodForms() {
        CraftingSystem system = CraftingSystem.standard();
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:oak_stripped_log", 1);
        assertTrue(system.canCraft(inventory, "tsi:oak_planks", 2));
        assertTrue(system.craft(inventory, "tsi:oak_planks", 2));
        assertEquals(0, inventory.count("tsi:oak_stripped_log"));
        assertEquals(4, inventory.count("tsi:oak_planks"));
    }

    private static boolean hasRecipe(CraftingSystem system, String outputId) {
        for (CraftingSystem.Recipe recipe : system.getRecipes()) {
            if (outputId.equals(recipe.getOutputId())) return true;
        }
        return false;
    }
}
