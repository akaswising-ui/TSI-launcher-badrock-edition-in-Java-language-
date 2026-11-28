package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class WorldSystemsTest {
    @Test public void terrainSamplingIsDeterministic() {
        WorldSystems.TerrainColumn a = WorldSystems.sampleColumn(1234L, -18, 42, 128, 32);
        WorldSystems.TerrainColumn b = WorldSystems.sampleColumn(1234L, -18, 42, 128, 32);
        assertEquals(a.getBiome(), b.getBiome());
        assertEquals(a.getSurfaceY(), b.getSurfaceY());
        assertEquals(a.getTopBlock(), b.getTopBlock());
    }

    @Test public void dimensionProfilesAreDistinct() {
        assertTrue(WorldSystems.dimension(WorldSystems.Dimension.OVERWORLD).allowsNaturalRespawn());
        assertFalse(WorldSystems.dimension(WorldSystems.Dimension.NETHER).allowsNaturalRespawn());
        assertFalse(WorldSystems.dimension(WorldSystems.Dimension.END).allowsNaturalRespawn());
        assertEquals(32, WorldSystems.dimension(WorldSystems.Dimension.NETHER).getSeaLevel());
    }

    @Test public void clockWrapsDaysAndFindsNight() {
        WorldSystems.WorldClock clock = new WorldSystems.WorldClock(13000L);
        assertTrue(clock.isNight());
        assertEquals(0L, clock.getDay());
        clock.advance(11000L);
        assertEquals(1L, clock.getDay());
        assertEquals(0, clock.getTimeOfDay());
    }

    @Test public void weatherIsSeededAndCanBeSaved() {
        WorldSystems.WeatherCycle first = new WorldSystems.WeatherCycle(99L);
        WorldSystems.WeatherCycle second = new WorldSystems.WeatherCycle(99L);
        first.tick(12000L);
        second.tick(12000L);
        assertEquals(first.getWeather(), second.getWeather());
        assertEquals(first.getTransitionCount(), second.getTransitionCount());

        WorldSystems.WeatherCycle restored = new WorldSystems.WeatherCycle(99L);
        restored.restore(first.getWeather(), first.getTicksUntilChange(), first.getTransitionCount());
        assertEquals(first.getWeather(), restored.getWeather());
        assertEquals(first.getTicksUntilChange(), restored.getTicksUntilChange());
    }

    @Test public void extendedBiomeAndCaveCataloguesAreAvailable() {
        assertTrue(WorldSystems.Biome.values().length >= 30);
        assertEquals(WorldSystems.CaveBiome.values().length, 4);
        WorldSystems.CaveBiome first=WorldSystems.sampleCaveBiome(99L,12,6,-4);
        WorldSystems.CaveBiome second=WorldSystems.sampleCaveBiome(99L,12,6,-4);
        assertEquals(first,second);
    }

    @Test public void netherAndEndHaveTheirOwnStructureTemplates() {
        assertFalse(WorldSystems.generateDimensionStructures(123L,64,64,64,
                WorldSystems.Dimension.NETHER).isEmpty());
        assertFalse(WorldSystems.generateDimensionStructures(123L,64,64,64,
                WorldSystems.Dimension.END).isEmpty());
    }

    @Test public void structureGenerationIsRepeatable() {
        assertEquals(
            WorldSystems.generateStructures(55L, 64, 64, 128, 32).size(),
            WorldSystems.generateStructures(55L, 64, 64, 128, 32).size()
        );
    }
}
