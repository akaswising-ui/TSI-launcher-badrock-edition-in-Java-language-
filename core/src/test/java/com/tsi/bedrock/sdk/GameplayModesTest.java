package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameplayModesTest {
    @Test public void survivalUsesHealthHungerAndHostiles() {
        GameplayModes.Session mode = new GameplayModes.Session(GameplayModes.Mode.SURVIVAL);
        assertTrue(mode.usesHunger());
        assertTrue(mode.spawnsHostileMobs());
        assertFalse(mode.canFly());
        assertTrue(mode.canBreakBlock(true));
        assertTrue(mode.canPlaceBlock(true));
    }

    @Test public void creativeHasFlightNoDamageAndNoBlockConsumption() {
        GameplayModes.Session mode = new GameplayModes.Session(GameplayModes.Mode.CREATIVE);
        assertTrue(mode.canFly());
        assertTrue(mode.isInvulnerable());
        assertFalse(mode.usesHunger());
        assertFalse(mode.spawnsHostileMobs());
        assertFalse(mode.consumesPlacedBlocks());
    }

    @Test public void adventureNeedsToolsAndSpectatorCannotInteract() {
        GameplayModes.Session adventure = new GameplayModes.Session(GameplayModes.Mode.ADVENTURE);
        assertFalse(adventure.canBreakBlock(false));
        assertTrue(adventure.canBreakBlock(true));
        GameplayModes.Session spectator = new GameplayModes.Session(GameplayModes.Mode.SPECTATOR);
        assertFalse(spectator.canBreakBlock(true));
        assertFalse(spectator.canPlaceBlock(true));
        assertTrue(spectator.isInvulnerable());
    }

    @Test public void hardcoreDeathPermanentlyLocksThatSession() {
        GameplayModes.Session hardcore = new GameplayModes.Session(GameplayModes.Mode.HARDCORE);
        assertFalse(hardcore.recordPlayerDeath());
        assertTrue(hardcore.isHardcoreWorldLocked());
        assertFalse(hardcore.canEnterWorld());
        try {
            hardcore.changeMode(GameplayModes.Mode.CREATIVE);
            fail("Hardcore death must keep the world locked.");
        } catch (IllegalStateException expected) {
            assertTrue(true);
        }
    }
}
