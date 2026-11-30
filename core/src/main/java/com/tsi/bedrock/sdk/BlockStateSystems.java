package com.tsi.bedrock.sdk;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Persistable per-block state and bounded water/lava simulation primitives. */
public final class BlockStateSystems {
    private BlockStateSystems() { }

    public enum Facing { NORTH, SOUTH, WEST, EAST, UP, DOWN }
    public enum Half { SINGLE, LOWER, UPPER, BOTTOM, TOP }

    public static final class Position implements Comparable<Position> {
        public final int x;
        public final int y;
        public final int z;

        public Position(int x,int y,int z) {
            if(Math.abs((long)x)>30_000_000L || Math.abs((long)z)>30_000_000L
                    || y<ChunkSystems.MIN_Y || y>ChunkSystems.MAX_Y) {
                throw new IllegalArgumentException("Block-state position is outside world bounds.");
            }
            this.x=x; this.y=y; this.z=z;
        }
        @Override public boolean equals(Object other) {
            if(this==other) return true;
            if(!(other instanceof Position)) return false;
            Position value=(Position)other;
            return x==value.x && y==value.y && z==value.z;
        }
        @Override public int hashCode() {
            int result=x;
            result=31*result+y;
            result=31*result+z;
            return result;
        }
        @Override public int compareTo(Position other) {
            int result=Integer.compare(x,other.x);
            if(result!=0) return result;
            result=Integer.compare(z,other.z);
            return result!=0?result:Integer.compare(y,other.y);
        }
    }

    /** Immutable state for facing, multipart blocks, redstone, crops and fluid levels. */
    public static final class BlockState {
        private final int blockId;
        private final Facing facing;
        private final Half half;
        private final boolean open;
        private final boolean powered;
        private final boolean waterlogged;
        private final int age;
        private final int fluidLevel;
        private final boolean falling;

        public BlockState(int blockId,Facing facing,Half half,boolean open,boolean powered,
                          boolean waterlogged,int age,int fluidLevel,boolean falling) {
            if(blockId<0 || facing==null || half==null || age<0 || age>15
                    || fluidLevel < -1 || fluidLevel > 7 || (fluidLevel==-1 && falling)) {
                throw new IllegalArgumentException("Block state properties are invalid.");
            }
            this.blockId=blockId; this.facing=facing; this.half=half; this.open=open;
            this.powered=powered; this.waterlogged=waterlogged; this.age=age;
            this.fluidLevel=fluidLevel; this.falling=falling;
        }

        public static BlockState defaults(int blockId) {
            return new BlockState(blockId,Facing.NORTH,Half.SINGLE,false,false,false,0,-1,false);
        }
        public static BlockState fluid(int blockId,int level,boolean falling) {
            return new BlockState(blockId,Facing.NORTH,Half.SINGLE,false,false,false,0,level,falling);
        }
        public int getBlockId() { return blockId; }
        public Facing getFacing() { return facing; }
        public Half getHalf() { return half; }
        public boolean isOpen() { return open; }
        public boolean isPowered() { return powered; }
        public boolean isWaterlogged() { return waterlogged; }
        public int getAge() { return age; }
        public int getFluidLevel() { return fluidLevel; }
        public boolean isFalling() { return falling; }
        public boolean hasFluid() { return fluidLevel>=0 || waterlogged; }

        public BlockState withFacing(Facing value) {
            return new BlockState(blockId,value,half,open,powered,waterlogged,age,fluidLevel,falling);
        }
        public BlockState withHalf(Half value) {
            return new BlockState(blockId,facing,value,open,powered,waterlogged,age,fluidLevel,falling);
        }
        public BlockState withOpen(boolean value) {
            return new BlockState(blockId,facing,half,value,powered,waterlogged,age,fluidLevel,falling);
        }
        public BlockState withPowered(boolean value) {
            return new BlockState(blockId,facing,half,open,value,waterlogged,age,fluidLevel,falling);
        }
        public BlockState withWaterlogged(boolean value) {
            return new BlockState(blockId,facing,half,open,powered,value,age,fluidLevel,falling);
        }
        public BlockState withAge(int value) {
            return new BlockState(blockId,facing,half,open,powered,waterlogged,value,fluidLevel,falling);
        }
        public BlockState withFluid(int level,boolean isFalling) {
            return new BlockState(blockId,facing,half,open,powered,waterlogged,age,level,isFalling);
        }

        @Override public boolean equals(Object other) {
            if(this==other) return true;
            if(!(other instanceof BlockState)) return false;
            BlockState value=(BlockState)other;
            return blockId==value.blockId && facing==value.facing && half==value.half
                    && open==value.open && powered==value.powered
                    && waterlogged==value.waterlogged && age==value.age
                    && fluidLevel==value.fluidLevel && falling==value.falling;
        }

        @Override public int hashCode() {
            int result=blockId;
            result=31*result+facing.hashCode();
            result=31*result+half.hashCode();
            result=31*result+(open?1:0);
            result=31*result+(powered?1:0);
            result=31*result+(waterlogged?1:0);
            result=31*result+age;
            result=31*result+fluidLevel;
            result=31*result+(falling?1:0);
            return result;
        }

        public StateRecord toRecord(Position position) {
            StateRecord record=new StateRecord();
            record.x=position.x; record.y=position.y; record.z=position.z;
            record.blockId=blockId; record.facing=facing.name(); record.half=half.name();
            record.open=open; record.powered=powered; record.waterlogged=waterlogged;
            record.age=age; record.fluidLevel=fluidLevel; record.falling=falling;
            return record;
        }

        public static BlockState fromRecord(StateRecord record) {
            if(record==null) throw new IllegalArgumentException("Block-state record is missing.");
            try {
                return new BlockState(record.blockId,Facing.valueOf(record.facing),
                        Half.valueOf(record.half),record.open,record.powered,record.waterlogged,
                        record.age,record.fluidLevel,record.falling);
            } catch(RuntimeException error) {
                throw new IllegalArgumentException("Block-state record is invalid.",error);
            }
        }
    }

    /** Gson-friendly state record. */
    public static final class StateRecord {
        public int x;
        public int y;
        public int z;
        public int blockId;
        public String facing="NORTH";
        public String half="SINGLE";
        public boolean open;
        public boolean powered;
        public boolean waterlogged;
        public int age;
        public int fluidLevel=-1;
        public boolean falling;
        public StateRecord() { }
    }

    public static final class Store {
        private final Map<Position,BlockState> states=new HashMap<>();

        public synchronized BlockState get(int x,int y,int z) {
            return states.get(new Position(x,y,z));
        }
        public synchronized BlockState getOrDefault(int x,int y,int z,int blockId) {
            BlockState result=get(x,y,z);
            return result==null?BlockState.defaults(blockId):result;
        }
        public synchronized void set(int x,int y,int z,BlockState state) {
            if(state==null) throw new IllegalArgumentException("Block state is required.");
            Position position=new Position(x,y,z);
            if(state.equals(BlockState.defaults(state.blockId))) states.remove(position);
            else states.put(position,state);
        }
        public synchronized void remove(int x,int y,int z) {
            states.remove(new Position(x,y,z));
        }
        public synchronized int size() { return states.size(); }
        public synchronized List<StateRecord> exportRecords() {
            List<Map.Entry<Position,BlockState>> entries=new ArrayList<>(states.entrySet());
            entries.sort(Map.Entry.comparingByKey());
            List<StateRecord> result=new ArrayList<>(entries.size());
            for(Map.Entry<Position,BlockState> entry:entries) {
                result.add(entry.getValue().toRecord(entry.getKey()));
            }
            return Collections.unmodifiableList(result);
        }
        public synchronized void restoreRecords(List<StateRecord> records) throws IOException {
            if(records==null || records.size()>1_000_000) {
                throw new IOException("Block-state records are missing or exceed one million entries.");
            }
            Map<Position,BlockState> restored=new HashMap<>();
            for(StateRecord record:records) {
                try {
                    Position position=new Position(record.x,record.y,record.z);
                    BlockState value=BlockState.fromRecord(record);
                    if(restored.put(position,value)!=null) {
                        throw new IOException("Duplicate block-state position in save.");
                    }
                } catch(RuntimeException error) {
                    throw new IOException("Saved block-state record is invalid.",error);
                }
            }
            states.clear();
            states.putAll(restored);
        }
    }

    /** Adapter to the live world block ID layer; collision/replaceability stays engine-owned. */
    public interface FluidWorld {
        int getBlockId(int x,int y,int z);
        boolean isReplaceable(int x,int y,int z);
        void setBlockId(int x,int y,int z,int blockId);
    }

    /**
     * Budgeted cellular water/lava flow. Call tick repeatedly with a small budget
     * from the simulation loop; each call performs no more than maxUpdates cells.
     */
    public static final class FluidSimulator {
        private final int airId;
        private final int waterId;
        private final int lavaId;
        private final Store states;
        private final ArrayDeque<Position> queue=new ArrayDeque<>();
        private final Set<Position> queued=new HashSet<>();
        private long simulationStep;

        public FluidSimulator(int airId,int waterId,int lavaId,Store states) {
            if(airId<0 || waterId<=0 || lavaId<=0 || waterId==lavaId || states==null) {
                throw new IllegalArgumentException("Fluid block IDs and block-state store are required.");
            }
            this.airId=airId; this.waterId=waterId; this.lavaId=lavaId; this.states=states;
        }

        public synchronized void schedule(int x,int y,int z) {
            Position position=new Position(x,y,z);
            if(queued.add(position)) queue.addLast(position);
        }

        public synchronized void scheduleNeighborhood(int x,int y,int z) {
            schedule(x,y,z);
            schedule(x,y-1,z); schedule(x,y+1,z);
            schedule(x-1,y,z); schedule(x+1,y,z);
            schedule(x,y,z-1); schedule(x,y,z+1);
        }

        public synchronized int getPendingUpdates() { return queue.size(); }

        public synchronized int tick(FluidWorld world,int maxUpdates) {
            if(world==null || maxUpdates<1 || maxUpdates>8192) {
                throw new IllegalArgumentException("Fluid world or update budget is invalid.");
            }
            simulationStep++;
            int processed=0;
            while(processed<maxUpdates && !queue.isEmpty()) {
                Position position=queue.removeFirst();
                queued.remove(position);
                processed++;
                int blockId=world.getBlockId(position.x,position.y,position.z);
                if(blockId!=waterId && blockId!=lavaId) continue;
                if(blockId==lavaId && simulationStep%4L!=0L) {
                    schedule(position.x,position.y,position.z);
                    continue;
                }
                BlockState current=states.get(position.x,position.y,position.z);
                int level=current==null || current.getFluidLevel()<0?0:current.getFluidLevel();
                boolean falling=current!=null && current.isFalling();

                if(position.y>ChunkSystems.MIN_Y
                        && canFlowInto(world,position.x,position.y-1,position.z,blockId)) {
                    flow(world,position.x,position.y-1,position.z,blockId,0,true);
                    scheduleNeighborhood(position.x,position.y-1,position.z);
                    continue;
                }

                int nextLevel=level+1;
                int maximum=blockId==waterId?7:3;
                if(falling) nextLevel=Math.max(1,nextLevel);
                if(nextLevel>maximum) continue;
                int[][] directions={{-1,0},{1,0},{0,-1},{0,1}};
                for(int[] direction:directions) {
                    int x=position.x+direction[0], z=position.z+direction[1];
                    if(!canFlowInto(world,x,position.y,z,blockId)) continue;
                    flow(world,x,position.y,z,blockId,nextLevel,false);
                    scheduleNeighborhood(x,position.y,z);
                }
            }
            return processed;
        }

        private boolean canFlowInto(FluidWorld world,int x,int y,int z,int fluidId) {
            if(y<ChunkSystems.MIN_Y || y>ChunkSystems.MAX_Y
                    || Math.abs((long)x)>30_000_000L || Math.abs((long)z)>30_000_000L) return false;
            int target=world.getBlockId(x,y,z);
            if(target==fluidId) {
                BlockState state=states.get(x,y,z);
                return state!=null && !state.isFalling() && state.getFluidLevel()>0;
            }
            return target==airId || world.isReplaceable(x,y,z);
        }

        private void flow(FluidWorld world,int x,int y,int z,int fluidId,int level,boolean falling) {
            world.setBlockId(x,y,z,fluidId);
            states.set(x,y,z,BlockState.fluid(fluidId,level,falling));
        }
    }
}
