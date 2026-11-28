package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class StationRecipeSystemTest {
    @Test public void furnaceConsumesFuelAndConvertsRawIronAtomically() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession furnace =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.FURNACE);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:raw_iron", 1);
        inventory.add("tsi:coal", 1);

        assertTrue(system.canProcess(furnace, inventory, "tsi:iron_ingot"));
        StationRecipeSystem.ProcessResult result =
                system.processOne(furnace, inventory, "tsi:iron_ingot");
        assertNotNull(result);
        assertEquals(1, result.getFuelConsumed());
        assertEquals(1400, result.getFuelRemainingTicks());
        assertEquals(0, inventory.count("tsi:raw_iron"));
        assertEquals(0, inventory.count("tsi:coal"));
        assertEquals(1, inventory.count("tsi:iron_ingot"));
    }

    @Test public void furnaceCannotProcessWithoutFuelAndDoesNotConsumeInput() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession furnace =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.FURNACE);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:raw_iron", 1);

        assertFalse(system.canProcess(furnace, inventory, "tsi:iron_ingot"));
        assertNull(system.processOne(furnace, inventory, "tsi:iron_ingot"));
        assertEquals(1, inventory.count("tsi:raw_iron"));
        assertEquals(0, furnace.getRemainingFuelTicks());
    }

    @Test public void storedFuelPowersMultipleCookingOperations() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession furnace =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.FURNACE);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:raw_iron", 2);
        inventory.add("tsi:coal", 1);

        assertNotNull(system.processOne(furnace, inventory, "tsi:iron_ingot"));
        assertEquals(1400, furnace.getRemainingFuelTicks());
        StationRecipeSystem.ProcessResult second =
                system.processOne(furnace, inventory, "tsi:iron_ingot");
        assertNotNull(second);
        assertEquals(1200, furnace.getRemainingFuelTicks());
        assertEquals(2, inventory.count("tsi:iron_ingot"));
        assertEquals(0, inventory.count("tsi:coal"));
    }

    @Test public void smokerUsesFurnaceFuelButHasItsOwnFoodRecipes() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession smoker =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.SMOKER);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:beef", 1);
        inventory.add("tsi:charcoal", 1);

        StationRecipeSystem.ProcessResult result =
                system.processOne(smoker, inventory, "tsi:cooked_beef");
        assertNotNull(result);
        assertEquals(1500, smoker.getRemainingFuelTicks());
        assertEquals(1, inventory.count("tsi:cooked_beef"));
        assertEquals(0, inventory.count("tsi:beef"));
    }

    @Test public void campfireCookingDoesNotConsumeInventoryFuel() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession campfire =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.CAMPFIRE);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:salmon", 1);

        StationRecipeSystem.ProcessResult result =
                system.processOne(campfire, inventory, "tsi:cooked_salmon");
        assertNotNull(result);
        assertEquals(0, inventory.count("tsi:coal"));
        assertEquals(0, campfire.getRemainingFuelTicks());
        assertEquals(1, inventory.count("tsi:cooked_salmon"));
    }

    @Test public void brewingConsumesReagentAndUsesBlazePowderCharges() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession stand =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.BREWING_STAND);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:awkward_potion", 1);
        inventory.add("tsi:glistering_melon", 1);
        inventory.add("tsi:blaze_powder", 1);

        StationRecipeSystem.ProcessResult result =
                system.processOne(stand, inventory, "tsi:healing_potion");
        assertNotNull(result);
        assertEquals(19, stand.getBrewingCharges());
        assertEquals(1, inventory.count("tsi:healing_potion"));
        assertEquals(0, inventory.count("tsi:awkward_potion"));
        assertEquals(0, inventory.count("tsi:glistering_melon"));
        assertEquals(0, inventory.count("tsi:blaze_powder"));
    }

    @Test public void brewingDoesNotConsumeItemsWhenNoFuelChargeIsAvailable() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession stand =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.BREWING_STAND);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:awkward_potion", 1);
        inventory.add("tsi:sugar", 1);

        assertNull(system.processOne(stand, inventory, "tsi:swiftness_potion"));
        assertEquals(1, inventory.count("tsi:awkward_potion"));
        assertEquals(1, inventory.count("tsi:sugar"));
    }

    @Test public void stonecutterConvertsOneBlockIntoBuildingVariantsWithoutFuel() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession cutter =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.STONECUTTER);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:cobblestone", 1);

        StationRecipeSystem.ProcessResult result =
                system.processOne(cutter, inventory, "tsi:cobblestone_stairs");
        assertNotNull(result);
        assertEquals(0, inventory.count("tsi:coal"));
        assertEquals(1, inventory.count("tsi:cobblestone_stairs"));
    }

    @Test public void smithingTransformConsumesDiamondGearTemplateAndNetherite() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        StationRecipeSystem.StationSession smithing =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.SMITHING_TABLE);
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:diamond_pickaxe", 1);
        inventory.add("tsi:netherite_ingot", 1);
        inventory.add("tsi:netherite_upgrade_template", 1);

        StationRecipeSystem.ProcessResult result =
                system.processOne(smithing, inventory, "tsi:netherite_pickaxe");
        assertNotNull(result);
        assertEquals(1, inventory.count("tsi:netherite_pickaxe"));
        assertEquals(0, inventory.count("tsi:diamond_pickaxe"));
        assertEquals(0, inventory.count("tsi:netherite_ingot"));
        assertEquals(0, inventory.count("tsi:netherite_upgrade_template"));
    }

    @Test public void everyStationRecipeHasRegisteredInputsAndOutputs() {
        StationRecipeSystem system = StationRecipeSystem.standard();
        ItemCatalog items = ItemCatalog.standard();
        int total = 0;
        for (StationRecipeSystem.Station station : StationRecipeSystem.Station.values()) {
            assertTrue("Missing station recipes: " + station, system.getRecipeCount(station) > 0);
            for (StationRecipeSystem.Recipe recipe : system.getRecipes(station)) {
                total++;
                assertNotNull("Missing output " + recipe.getOutputId(), items.get(recipe.getOutputId()));
                for (String ingredient : recipe.getIngredients().keySet()) {
                    assertNotNull("Missing station input " + ingredient, items.get(ingredient));
                }
            }
        }
        assertTrue("Station recipe coverage should exceed a small demo", total >= 100);
    }

    @Test public void invalidStationStateCannotBeRestored() {
        StationRecipeSystem.StationSession campfire =
                new StationRecipeSystem.StationSession(StationRecipeSystem.Station.CAMPFIRE);
        try {
            campfire.restoreState(100, 0);
            fail("Campfire does not keep furnace fuel.");
        } catch (IllegalArgumentException expected) { }
    }
}
