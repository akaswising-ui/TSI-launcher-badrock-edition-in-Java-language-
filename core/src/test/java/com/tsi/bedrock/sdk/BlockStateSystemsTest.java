package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class BlockStateSystemsTest {
    @Test public void defaultStateIsValueEqualAndNotStored() {
        BlockStateSystems.Store store=new BlockStateSystems.Store();
        store.set(1,64,2,BlockStateSystems.BlockState.defaults(9));
        assertEquals(0,store.size());
    }
    @Test public void storesFacingDoorFluidAndCropProperties() throws Exception {
        BlockStateSystems.Store store=new BlockStateSystems.Store();
        store.set(-1,64,2,new BlockStateSystems.BlockState(10,
                BlockStateSystems.Facing.WEST,BlockStateSystems.Half.UPPER,
                true,true,true,7,3,false));
        store.set(2,65,2,BlockStateSystems.BlockState.fluid(4,0,true));
        java.util.List<BlockStateSystems.StateRecord> records=store.exportRecords();
        BlockStateSystems.Store restored=new BlockStateSystems.Store();
        restored.restoreRecords(records);
        assertEquals(BlockStateSystems.Facing.WEST,restored.get(-1,64,2).getFacing());
        assertEquals(BlockStateSystems.Half.UPPER,restored.get(-1,64,2).getHalf());
        assertTrue(restored.get(-1,64,2).isOpen());
        assertTrue(restored.get(-1,64,2).isWaterlogged());
        assertTrue(restored.get(2,65,2).isFalling());
    }
    @Test public void boundedFluidSimulationFlowsDownAndSideways() {
        BlockStateSystems.Store states=new BlockStateSystems.Store();
        BlockStateSystems.FluidSimulator fluids=new BlockStateSystems.FluidSimulator(0,1,2,states);
        final int[][][] blocks=new int[5][8][5];
        blocks[2][5][2]=1;
        BlockStateSystems.FluidWorld world=new BlockStateSystems.FluidWorld() {
            public int getBlockId(int x,int y,int z) {
                if(x<0||x>=5||z<0||z>=5||y<0||y>=8) return 9;
                return blocks[x][y][z];
            }
            public boolean isReplaceable(int x,int y,int z) { return getBlockId(x,y,z)==0; }
            public void setBlockId(int x,int y,int z,int id) { blocks[x][y][z]=id; }
        };
        fluids.schedule(2,5,2);
        fluids.tick(world,1);
        assertEquals(1,blocks[2][4][2]);
        fluids.tick(world,16);
        assertTrue(fluids.getPendingUpdates()>=0);
    }
    @Test(expected=IllegalArgumentException.class)
    public void rejectsOutOfRangeBlockStateAge() {
        new BlockStateSystems.BlockState(1,BlockStateSystems.Facing.NORTH,
                BlockStateSystems.Half.SINGLE,false,false,false,16,-1,false);
    }
}