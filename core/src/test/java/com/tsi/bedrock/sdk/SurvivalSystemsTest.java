package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class SurvivalSystemsTest {
    @Test
    public void inventoryStacksAndRemovesItems() {
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        assertEquals(70, inventory.add("tsi:wood", 70));
        assertEquals(70, inventory.count("tsi:wood"));
        assertTrue(inventory.remove("tsi:wood", 65));
        assertEquals(5, inventory.count("tsi:wood"));
    }

    @Test
    public void inventoryItemsCanBeMovedIntoHotbar() {
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.add("tsi:wood", 64 * 9);
        inventory.add("tsi:stone", 5);
        inventory.swapSlots(0, 9);
        assertEquals("tsi:stone", inventory.getItemId(0));
        assertEquals(5, inventory.getCount(0));
        assertEquals("tsi:wood", inventory.getItemId(9));
        assertEquals(64, inventory.getCount(9));
    }

    @Test
    public void craftingConsumesInputsAndProducesOutput() {
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        SurvivalSystems.CraftingManager crafting = new SurvivalSystems.CraftingManager();
        inventory.add("tsi:wood", 1);
        assertTrue(crafting.craft(inventory, "tsi:planks"));
        assertEquals(0, inventory.count("tsi:wood"));
        assertEquals(4, inventory.count("tsi:planks"));
        assertTrue(crafting.craft(inventory, "tsi:stick"));
        assertEquals(4, inventory.count("tsi:stick"));
    }

    @Test
    public void statsHandleDamageFoodAndStarvation() {
        SurvivalSystems.PlayerStats stats = new SurvivalSystems.PlayerStats();
        stats.damage(5f);
        assertEquals(15f, stats.getHealth(), 0.001f);
        stats.restore(15f, 15f);
        assertTrue(stats.consumeFood(3f));
        assertEquals(18f, stats.getHunger(), 0.001f);
        stats.restore(20f, 0f);
        stats.tick(4.1f);
        assertEquals(19f, stats.getHealth(), 0.001f);
    }

    @Test
    public void hostileMobMovesTowardPlayerAndCanBeDamaged() {
        SurvivalSystems.Mob zombie = new SurvivalSystems.Mob("zombie", 5f, 0f, 5f);
        zombie.tick(1f, 0f, 0f, 0f);
        assertTrue(zombie.getX() < 5f);
        zombie.damage(20f);
        assertFalse(zombie.isAlive());
    }
}
