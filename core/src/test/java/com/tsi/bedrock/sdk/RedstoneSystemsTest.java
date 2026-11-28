package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class RedstoneSystemsTest {
    @Test public void wireSignalAttenuatesAndPowersLampAndDoor() {
        RedstoneSystems.Network network=new RedstoneSystems.Network();
        network.place(0,0,0,RedstoneSystems.Component.SOURCE);
        network.place(1,0,0,RedstoneSystems.Component.WIRE);
        network.place(2,0,0,RedstoneSystems.Component.WIRE);
        network.place(3,0,0,RedstoneSystems.Component.LAMP);
        network.place(2,1,0,RedstoneSystems.Component.DOOR);
        network.setSourcePower(0,0,0,15);
        network.tick(1);
        assertEquals(14,network.getPower(1,0,0));
        assertEquals(13,network.getPower(2,0,0));
        assertTrue(network.isLit(3,0,0));
        assertTrue(network.isOpen(2,1,0));
    }

    @Test public void repeaterDelaysSignalAndComparatorCanSubtract() {
        RedstoneSystems.Network network=new RedstoneSystems.Network();
        network.place(0,0,0,RedstoneSystems.Component.SOURCE);
        network.place(1,0,0,RedstoneSystems.Component.REPEATER);
        network.place(2,0,0,RedstoneSystems.Component.LAMP);
        network.setSourcePower(0,0,0,15);
        network.setRepeaterDelay(1,0,0,2);
        network.tick(4);
        assertFalse(network.isLit(2,0,0));
        network.tick(1);
        assertTrue(network.isLit(2,0,0));

        network.place(5,0,0,RedstoneSystems.Component.COMPARATOR);
        network.setAnalogInput(5,0,0,12);
        network.setComparatorSideInput(5,0,0,5);
        network.setComparatorMode(5,0,0,RedstoneSystems.ComparatorMode.SUBTRACT);
        network.tick(1);
        assertEquals(7,network.getPower(5,0,0));
    }

    @Test public void observerPulsesAndDispensersActivateOnRisingEdge() {
        RedstoneSystems.Network network=new RedstoneSystems.Network();
        network.place(0,0,0,RedstoneSystems.Component.OBSERVER);
        network.place(1,0,0,RedstoneSystems.Component.DISPENSER);
        network.notifyBlockChanged(1,0,0);
        network.tick(1);
        assertEquals(15,network.getPower(0,0,0));
        assertEquals(1,network.getActivationCount(1,0,0));
        network.tick(1);
        assertEquals(1,network.getActivationCount(1,0,0));
    }

    @Test public void poweredPistonAndHopperChangeState() {
        RedstoneSystems.Network network=new RedstoneSystems.Network();
        network.place(0,0,0,RedstoneSystems.Component.SOURCE);
        network.place(1,0,0,RedstoneSystems.Component.PISTON);
        network.place(-1,0,0,RedstoneSystems.Component.HOPPER);
        network.setSourcePower(0,0,0,15);
        network.tick(1);
        assertTrue(network.isExtended(1,0,0));
        assertFalse(network.isHopperEnabled(-1,0,0));
    }

    @Test public void targetCanPulseCropHarvesterAndElevator() {
        RedstoneSystems.Network network=new RedstoneSystems.Network();
        network.place(0,0,0,RedstoneSystems.Component.TARGET);
        network.place(1,0,0,RedstoneSystems.Component.CROP_HARVESTER);
        network.place(0,1,0,RedstoneSystems.Component.ELEVATOR);
        network.hitTarget(0,0,0,11);
        network.tick(1);
        assertEquals(1,network.getHarvestPulseCount(1,0,0));
        assertEquals(1,network.getElevatorStepCount(0,1,0));
    }
}
