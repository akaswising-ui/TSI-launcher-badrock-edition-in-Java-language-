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
