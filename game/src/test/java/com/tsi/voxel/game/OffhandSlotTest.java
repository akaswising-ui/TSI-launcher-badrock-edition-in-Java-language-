package com.tsi.voxel.game;

import com.tsi.bedrock.sdk.SurvivalSystems;
import org.junit.Test;
import static org.junit.Assert.*;

public class OffhandSlotTest {
    @Test
    public void swapsSelectedStackIntoIndependentOffhandSlot() {
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.setSlot(2, "tsi:shield", 1);
        inventory.selectSlot(2);

        OffhandSlot offhand = new OffhandSlot();
        offhand.swapWith(inventory);

        assertNull(inventory.getItemId(2));
        assertEquals("tsi:shield", offhand.getItemId());
        assertEquals(1, offhand.getCount());
    }

    @Test
    public void swapsExistingOffhandStackBackIntoSelectedHotbarSlot() {
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.setSlot(0, "tsi:shield", 1);
        inventory.selectSlot(0);

        OffhandSlot offhand = new OffhandSlot();
        offhand.restore("tsi:wood", 24);
        offhand.swapWith(inventory);

        assertEquals("tsi:wood", inventory.getItemId(0));
        assertEquals(24, inventory.getCount(0));
        assertEquals("tsi:shield", offhand.getItemId());
        assertEquals(1, offhand.getCount());
    }

    @Test
    public void anyGenericItemFromBackpackCanBeSwappedIntoOffhand() {
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.setSlot(22, "tsi:apple", 13);
        OffhandSlot offhand = new OffhandSlot();

        offhand.swapWithSlot(inventory, 22);

        assertNull(inventory.getItemId(22));
        assertEquals("tsi:apple", offhand.getItemId());
        assertEquals(13, offhand.getCount());
    }

    @Test
    public void autoEquipSelectedSupportsItemsOtherThanShieldAndTotem() {
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.setSlot(4, "tsi:torch", 32);
        inventory.selectSlot(4);
        OffhandSlot offhand = new OffhandSlot();

        offhand.autoEquipSelected(inventory);

        assertNull(inventory.getItemId(4));
        assertEquals("tsi:torch", offhand.getItemId());
        assertEquals(32, offhand.getCount());
    }

    @Test
    public void anyItemInLastBackpackSlotCanReplaceAndPreserveAnExistingOffhandStack() {
        SurvivalSystems.Inventory inventory = new SurvivalSystems.Inventory();
        inventory.setSlot(35, "tsi:apple", 13);

        OffhandSlot offhand = new OffhandSlot();
        offhand.restore("tsi:torch", 48);
        offhand.swapWithSlot(inventory, 35);

        assertEquals("tsi:apple", offhand.getItemId());
        assertEquals(13, offhand.getCount());
        assertEquals("tsi:torch", inventory.getItemId(35));
        assertEquals(48, inventory.getCount(35));
    }

    @Test
    public void consumesOneOffhandItemAndClearsEmptyStack() {
        OffhandSlot offhand = new OffhandSlot();
        offhand.restore("tsi:totem_of_undying", 1);

        assertTrue(offhand.consumeOne("tsi:totem_of_undying"));
        assertTrue(offhand.isEmpty());
        assertNull(offhand.getItemId());
        assertFalse(offhand.consumeOne("tsi:totem_of_undying"));
    }

    @Test
    public void restoresMapAndStackCount() {
        OffhandSlot offhand = new OffhandSlot();
        offhand.restore("tsi:map", 1);

        assertEquals("tsi:map", offhand.getItemId());
        assertEquals(1, offhand.getCount());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsShieldStackOverItsCatalogueLimit() {
        OffhandSlot offhand = new OffhandSlot();
        offhand.restore("tsi:shield", 2);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnnamespacedSavedIds() {
        OffhandSlot offhand = new OffhandSlot();
        offhand.restore("shield", 1);
    }
}
