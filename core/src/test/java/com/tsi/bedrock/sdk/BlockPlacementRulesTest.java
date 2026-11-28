package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class BlockPlacementRulesTest {
    private static final class FakeWorld implements BlockPlacementRules.World {
        private final Map<String, String> blocks = new HashMap<>();
        private String key(int x, int y, int z) { return x + ":" + y + ":" + z; }
        void set(int x, int y, int z, String id) { blocks.put(key(x,y,z), id); }
        @Override public boolean isSolid(int x, int y, int z) {
            String id = blocks.get(key(x,y,z));
            return id != null && !id.endsWith(":water") && !id.endsWith(":lava");
        }
        @Override public String getBlockId(int x, int y, int z) {
            return blocks.get(key(x,y,z));
        }
    }

    @Test public void doorsNeedTwoAirSpacesAndAFloor() {
        FakeWorld world = new FakeWorld();
        world.set(0, 0, 0, "tsi:stone");
        BlockPlacementRules.Result valid = BlockPlacementRules.validate("tsi:oak_door",
                0, 1, 0, BlockPlacementRules.Face.UP, 0, 31, world);
        assertTrue(valid.isAllowed());
        assertTrue(valid.requiresUpperBlock());

        world.set(0, 2, 0, "tsi:stone");
        assertFalse(BlockPlacementRules.validate("tsi:oak_door",
                0, 1, 0, BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());
    }

    @Test public void cropsNeedSoilAndCactusNeedsSand() {
        FakeWorld world = new FakeWorld();
        world.set(1, 0, 1, "tsi:stone");
        assertFalse(BlockPlacementRules.validate("tsi:wheat_crop", 1, 1, 1,
                BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());

        world.set(1, 0, 1, "tsi:farmland");
        assertTrue(BlockPlacementRules.validate("tsi:wheat_crop", 1, 1, 1,
                BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());

        world.set(2, 0, 2, "tsi:dirt");
        assertFalse(BlockPlacementRules.validate("tsi:cactus", 2, 1, 2,
                BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());
        world.set(2, 0, 2, "tsi:sand");
        assertTrue(BlockPlacementRules.validate("tsi:cactus", 2, 1, 2,
                BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());
    }

    @Test public void attachedBlocksNeedASolidClickedFace() {
        FakeWorld world = new FakeWorld();
        assertFalse(BlockPlacementRules.validate("tsi:ladder", 3, 4, 5,
                BlockPlacementRules.Face.SOUTH, 0, 31, world).isAllowed());
        world.set(3, 4, 4, "tsi:stone");
        assertTrue(BlockPlacementRules.validate("tsi:ladder", 3, 4, 5,
                BlockPlacementRules.Face.SOUTH, 0, 31, world).isAllowed());
        assertFalse(BlockPlacementRules.validate("tsi:wall_torch", 3, 4, 5,
                BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());
    }

    @Test public void gravityBlocksNeedSupportAndTargetsMustBeEmpty() {
        FakeWorld world = new FakeWorld();
        assertFalse(BlockPlacementRules.validate("tsi:sand", 0, 1, 0,
                BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());
        world.set(0, 0, 0, "tsi:stone");
        assertTrue(BlockPlacementRules.validate("tsi:sand", 0, 1, 0,
                BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());
        world.set(0, 1, 0, "tsi:dirt");
        assertFalse(BlockPlacementRules.validate("tsi:sand", 0, 1, 0,
                BlockPlacementRules.Face.UP, 0, 31, world).isAllowed());
    }

    @Test public void faceDirectionUsesThePlacementOffset() {
        assertEquals(BlockPlacementRules.Face.EAST,
                BlockPlacementRules.Face.fromOffset(1, 0, 0));
        assertEquals(BlockPlacementRules.Face.UP,
                BlockPlacementRules.Face.fromOffset(0, 1, 0));
        assertEquals(BlockPlacementRules.Face.UNKNOWN,
                BlockPlacementRules.Face.fromOffset(1, 1, 0));
    }
}
