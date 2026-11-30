package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class MobVisualCatalogTest {
    @Test public void everyCreatureHasAStableProceduralModel() {
        assertEquals(CreatureSystems.MobKind.values().length,
                MobVisualCatalog.allModels().size());
        for(CreatureSystems.MobKind kind:CreatureSystems.MobKind.values()) {
            MobVisualCatalog.Model first=MobVisualCatalog.modelFor(kind);
            MobVisualCatalog.Model second=MobVisualCatalog.modelFor(kind);
            assertSame(first,second);
            assertEquals(kind,first.getKind());
            assertTrue(first.getWidth()>0f);
            assertTrue(first.getHeight()>0f);
            assertTrue(first.getBodyLength()>0f);
        }
    }
    @Test public void speciesHaveDifferentShapesAndAnimationFamilies() {
        assertNotEquals(MobVisualCatalog.modelFor(CreatureSystems.MobKind.SPIDER).getBodyType(),
                MobVisualCatalog.modelFor(CreatureSystems.MobKind.COW).getBodyType());
        assertEquals(MobVisualCatalog.BodyType.AQUATIC,
                MobVisualCatalog.modelFor(CreatureSystems.MobKind.COD).getBodyType());
        assertEquals(MobVisualCatalog.Animation.FLAP,
                MobVisualCatalog.modelFor(CreatureSystems.MobKind.BAT).getAnimation());
        assertEquals(MobVisualCatalog.BodyType.BOSS,
                MobVisualCatalog.modelFor(CreatureSystems.MobKind.ENDER_DRAGON).getBodyType());
    }
}
