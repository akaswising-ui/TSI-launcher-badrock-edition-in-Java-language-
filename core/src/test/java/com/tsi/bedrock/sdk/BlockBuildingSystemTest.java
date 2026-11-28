package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class BlockBuildingSystemTest {
    private static final class World implements BlockBuildingSystem.WorldAccess {
        final Map<String,String> blocks=new HashMap<>();
        boolean collision;
        public int getMinY(){return 0;}
        public int getMaxY(){return 319;}
        public int getBlock(int x,int y,int z){return blocks.containsKey(pos(x,y,z))?1:0;}
        public boolean isReplaceable(int x,int y,int z){return y>=0&&y<=319&&!blocks.containsKey(pos(x,y,z));}
        public boolean isSolid(int x,int y,int z){return blocks.containsKey(pos(x,y,z));}
        public boolean canOccupy(int x,int y,int z){return !collision;}
        public void setBlock(int x,int y,int z,String id){blocks.put(pos(x,y,z),id);}
        void support(int x,int y,int z){blocks.put(pos(x,y,z),"tsi:stone");}
        private static String pos(int x,int y,int z){return x+":"+y+":"+z;}
    }

    @Test public void doorPlanCreatesLowerAndUpperPartsAndCommitsTogether() {
        World world=new World(); world.support(4,9,4);
        BlockBuildingSystem.PlacementPlan plan=BlockBuildingSystem.plan(world,"tsi:oak_door",
                4,10,4,BlockBuildingSystem.Facing.NORTH);
        assertNotNull(plan);
        assertEquals(2,plan.getParts().size());
        assertEquals(BlockBuildingSystem.Half.LOWER,plan.getParts().get(0).getHalf());
        assertEquals(BlockBuildingSystem.Half.UPPER,plan.getParts().get(1).getHalf());
        assertTrue(plan.commit(world));
        assertEquals("tsi:oak_door",world.blocks.get("4:10:4"));
        assertEquals("tsi:oak_door",world.blocks.get("4:11:4"));
    }

    @Test public void doorPlacementFailsWhenUpperCellIsBlocked() {
        World world=new World(); world.support(1,9,1); world.support(1,11,1);
        assertNull(BlockBuildingSystem.plan(world,"tsi:oak_door",1,10,1,
                BlockBuildingSystem.Facing.EAST));
    }

    @Test public void cropsAndPressurePlatesRequireFloorSupport() {
        World world=new World();
        assertNull(BlockBuildingSystem.plan(world,"tsi:wheat_crop",2,10,2,
                BlockBuildingSystem.Facing.NORTH));
        assertNull(BlockBuildingSystem.plan(world,"tsi:oak_pressure_plate",2,10,2,
                BlockBuildingSystem.Facing.NORTH));
        world.support(2,9,2);
        assertNotNull(BlockBuildingSystem.plan(world,"tsi:wheat_crop",2,10,2,
                BlockBuildingSystem.Facing.NORTH));
    }

    @Test public void twoBlockBedUsesFacingToPlanHeadPart() {
        World world=new World(); world.support(5,9,5); world.support(5,9,4);
        BlockBuildingSystem.PlacementPlan plan=BlockBuildingSystem.plan(world,"tsi:red_bed",
                5,10,5,BlockBuildingSystem.Facing.NORTH);
        assertNotNull(plan);
        assertEquals(BlockBuildingSystem.Half.FOOT,plan.getParts().get(0).getHalf());
        assertEquals(BlockBuildingSystem.Half.HEAD,plan.getParts().get(1).getHalf());
        assertEquals(4,plan.getParts().get(1).getZ());
    }

    @Test public void playerCollisionPreventsPlacementAndNoPartialDoorIsWritten() {
        World world=new World(); world.support(3,9,3); world.collision=true;
        BlockBuildingSystem.PlacementPlan plan=BlockBuildingSystem.plan(world,"tsi:oak_door",
                3,10,3,BlockBuildingSystem.Facing.SOUTH);
        assertNull(plan);
        assertFalse(world.blocks.containsKey("3:10:3"));
        assertFalse(world.blocks.containsKey("3:11:3"));
    }
}
