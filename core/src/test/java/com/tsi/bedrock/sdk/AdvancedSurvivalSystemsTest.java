package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class AdvancedSurvivalSystemsTest {
    @Test public void armorReducesDamageAndWearsDown() {
        AdvancedSurvivalSystems.Equipment equipment = new AdvancedSurvivalSystems.Equipment();
        assertTrue(equipment.equip("tsi:iron_chestplate"));
        AdvancedSurvivalSystems.DamageResult result = equipment.absorbDamage(10f);
        assertEquals(6, result.getArmorPoints());
        assertEquals(7.6f, result.getApplied(), 0.001f);
        assertEquals(239, equipment.getRemainingDurability(ItemCatalog.ArmorSlot.CHEST));
    }

    @Test public void experienceLevelsCanBeSpentOnEnchanting() {
        AdvancedSurvivalSystems.Experience xp = new AdvancedSurvivalSystems.Experience();
        xp.restorePoints(220);
        AdvancedSurvivalSystems.DurableItem pickaxe =
                new AdvancedSurvivalSystems.DurableItem("tsi:iron_pickaxe");
        AdvancedSurvivalSystems.EnchantingTable table = new AdvancedSurvivalSystems.EnchantingTable();
        int oldLevel = xp.getLevel();
        assertTrue(table.enchant(pickaxe, AdvancedSurvivalSystems.Enchantment.EFFICIENCY, 3, xp));
        assertEquals(3, pickaxe.getEnchantmentLevel(AdvancedSurvivalSystems.Enchantment.EFFICIENCY));
        assertEquals(oldLevel - 9, xp.getLevel());
    }

    @Test public void furnaceConsumesFuelAndSmelts() {
        AdvancedSurvivalSystems.Furnace furnace = new AdvancedSurvivalSystems.Furnace();
        assertEquals(1, furnace.addInput("tsi:iron_ore", 1));
        assertTrue(furnace.addFuel("tsi:coal"));
        furnace.tick(200);
        assertEquals("tsi:iron_ingot", furnace.getOutputId());
        assertEquals(1, furnace.takeOutput(1));
        assertNull(furnace.getOutputId());
    }

    @Test public void brewingRequiresCompleteBrewTime() {
        AdvancedSurvivalSystems.BrewingStand stand = new AdvancedSurvivalSystems.BrewingStand();
        assertTrue(stand.start("tsi:awkward_potion", "tsi:blaze_powder"));
        stand.tick(399);
        assertFalse(stand.isReady());
        stand.tick(1);
        assertTrue(stand.isReady());
        assertEquals("tsi:strength_potion", stand.takeResult());
    }

    @Test public void unbreakingSlowsDurabilityLoss() {
        AdvancedSurvivalSystems.DurableItem pickaxe =
                new AdvancedSurvivalSystems.DurableItem("tsi:iron_pickaxe");
        pickaxe.addEnchantment(AdvancedSurvivalSystems.Enchantment.UNBREAKING, 2);
        int before = pickaxe.getRemainingDurability();
        pickaxe.damage(1);
        assertEquals(before, pickaxe.getRemainingDurability());
        pickaxe.damage(1);
        assertEquals(before, pickaxe.getRemainingDurability());
        pickaxe.damage(1);
        assertEquals(before - 1, pickaxe.getRemainingDurability());
    }
}
