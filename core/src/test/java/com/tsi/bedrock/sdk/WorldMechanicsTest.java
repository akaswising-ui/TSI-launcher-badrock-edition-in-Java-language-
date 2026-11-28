package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class WorldMechanicsTest {
    @Test public void matureCropCanBeHarvested() {
        WorldMechanics.CropPlot crop = new WorldMechanics.CropPlot(true, 7);
        int gained = crop.tick(84000, 15, true, 42L);
        assertEquals(7, gained);
        assertTrue(crop.isMature());
        WorldMechanics.CropPlot.HarvestResult harvest = crop.harvest();
        assertEquals(1, harvest.getCropCount());
        assertTrue(harvest.getSeedCount() >= 1);
        assertFalse(crop.isMature());
    }

    @Test public void containerStacksItemsAndMovesBetweenChests() {
        WorldMechanics.Container source = new WorldMechanics.Container();
        WorldMechanics.Container target = new WorldMechanics.Container();
        assertEquals(70, source.add("tsi:stone", 70));
        assertTrue(source.moveTo(target, 0, 20));
        assertEquals(50, source.count("tsi:stone"));
        assertEquals(20, target.count("tsi:stone"));
    }

    @Test public void redstonePowerAttenuatesAndLightsLamp() {
        WorldMechanics.RedstoneGrid grid = new WorldMechanics.RedstoneGrid(8, 2);
        grid.setSource(0, 0, 15);
        grid.registerLamp(4, 0);
        grid.recalculate();
        assertEquals(11, grid.getWirePower(4, 0));
        assertTrue(grid.isLampLit(4, 0));
    }

    @Test public void poweredDoorCannotBeManuallyToggled() {
        WorldMechanics.DoorState door = new WorldMechanics.DoorState();
        door.interact();
        assertTrue(door.isOpen());
        door.setPowered(true);
        assertTrue(door.isOpen());
        door.interact();
        assertTrue(door.isOpen());
        door.setPowered(false);
        assertFalse(door.isOpen());
    }

    @Test public void fishingReturnsASeededCatch() {
        WorldMechanics.FishingTable table = new WorldMechanics.FishingTable();
        WorldMechanics.FishingTable.Catch a = table.roll(123L, true, 2);
        WorldMechanics.FishingTable.Catch b = table.roll(123L, true, 2);
        assertEquals(a.getType(), b.getType());
        assertEquals(a.getItemId(), b.getItemId());
    }
}
