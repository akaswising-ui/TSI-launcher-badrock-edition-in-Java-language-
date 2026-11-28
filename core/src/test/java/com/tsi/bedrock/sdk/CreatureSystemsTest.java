package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class CreatureSystemsTest {
    @Test public void catalogueIncludesPassiveHostileAndBossEntities() {
        assertEquals(CreatureSystems.Temperament.PASSIVE,
                CreatureSystems.definition(CreatureSystems.MobKind.SHEEP).getTemperament());
        assertEquals(CreatureSystems.Temperament.HOSTILE,
                CreatureSystems.definition(CreatureSystems.MobKind.CREEPER).getTemperament());
        assertTrue(CreatureSystems.definition(CreatureSystems.MobKind.ENDER_DRAGON).isBoss());
        assertTrue(CreatureSystems.allDefinitions().size() >= 80);
        assertEquals(CreatureSystems.MobKind.values().length,
                CreatureSystems.allDefinitions().size());
        assertEquals(WorldSystems.Dimension.NETHER,
                CreatureSystems.definition(CreatureSystems.MobKind.BLAZE).getNaturalDimension());
        assertEquals(WorldSystems.Dimension.END,
                CreatureSystems.definition(CreatureSystems.MobKind.SHULKER).getNaturalDimension());
    }

    @Test public void passiveCreaturesCanBreedAfterFeeding() {
        CreatureSystems.Creature a = new CreatureSystems.Creature(
                CreatureSystems.MobKind.SHEEP, 1f, 2f, 1f);
        CreatureSystems.Creature b = new CreatureSystems.Creature(
                CreatureSystems.MobKind.SHEEP, 2f, 2f, 1f);
        assertTrue(a.feedForBreeding("tsi:wheat"));
        assertTrue(b.feedForBreeding("tsi:wheat"));
        CreatureSystems.Creature baby = CreatureSystems.Creature.breed(a, b, 1.5f, 2f, 1f);
        assertNotNull(baby);
        assertEquals(CreatureSystems.MobKind.SHEEP, baby.getKind());
        assertFalse(a.isInLove());
        assertFalse(b.isInLove());
    }

    @Test public void wolfCanBeTamedWithItsConfiguredItem() {
        boolean tamed = false;
        for (long seed = 0; seed < 1000L && !tamed; seed++) {
            CreatureSystems.Creature wolf = new CreatureSystems.Creature(
                    CreatureSystems.MobKind.WOLF, 0f, 0f, 0f);
            tamed = wolf.tryTame("tsi:bone", "player-one", seed);
            if (tamed) {
                assertTrue(wolf.isTamed());
                assertEquals("player-one", wolf.getOwnerId());
                wolf.setSitting(true);
                assertTrue(wolf.isSitting());
            }
        }
        assertTrue("A valid deterministic taming seed should exist", tamed);
    }

    @Test public void deadHostilesReturnTheirDropTable() {
        CreatureSystems.Creature zombie = new CreatureSystems.Creature(
                CreatureSystems.MobKind.ZOMBIE, 0f, 0f, 0f);
        zombie.damage(50f);
        assertFalse(zombie.isAlive());
        assertTrue(zombie.getDrops().contains("tsi:rotten_flesh"));
    }

    @Test public void hostileSpawnRulesRequireDarknessAndNight() {
        CreatureSystems.SpawnRule zombie = null;
        for (CreatureSystems.SpawnRule rule : CreatureSystems.overworldSpawnRules()) {
            if (rule.getKind() == CreatureSystems.MobKind.ZOMBIE) zombie = rule;
        }
        assertNotNull(zombie);
        assertFalse(zombie.allows(WorldSystems.Biome.PLAINS, 12, true));
        assertFalse(zombie.allows(WorldSystems.Biome.PLAINS, 4, false));
        assertTrue(zombie.allows(WorldSystems.Biome.PLAINS, 4, true));
    }
}
