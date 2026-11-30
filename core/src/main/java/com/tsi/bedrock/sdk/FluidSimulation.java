package com.tsi.bedrock.sdk;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Bounded deterministic fluid propagation with persistent level/source block-state properties. */
public final class FluidSimulation {
    public interface WorldAccess {
        int getBlock(int x,int y,int z);
        void setBlock(int x,int y,int z,int blockId);
        boolean isReplaceable(int x,int y,int z);
        int getFluidLevel(int x,int y,int z);
        boolean isFluidSource(int x,int y,int z);
        void setFluidState(int x,int y,int z,int blockId,int level,boolean source);
    }

    private static final int[][] HORIZONTAL={{1,0},{-1,0},{0,1},{0,-1}};
    private final int waterId,lavaId,airId,stoneId,cobblestoneId;
    private final ArrayDeque<Position> scheduled=new ArrayDeque<>();
    private final Set<Position> pending=new HashSet<>();
    private long gameTick;

    public FluidSimulation(int waterId,int lavaId,int airId,int stoneId,int cobblestoneId) {
        if(waterId<=0 || lavaId<=0 || airId<0 || stoneId<=0 || cobblestoneId<=0) {
            throw new IllegalArgumentException("Fluid and solid block IDs are invalid.");
        }
        this.waterId=waterId;
        this.lavaId=lavaId;
        this.airId=airId;
        this.stoneId=stoneId;
        this.cobblestoneId=cobblestoneId;
    }

    /** Creates a true source block and queues its neighborhood for deterministic updates. */
    public void placeSource(WorldAccess world,int x,int y,int z,int fluidId) {
        requireFluid(fluidId);
        if(world==null || y<ChunkSystems.MIN_Y || y>ChunkSystems.MAX_Y) {
            throw new IllegalArgumentException("Fluid world or position is invalid.");
        }
        world.setFluidState(x,y,z,fluidId,0,true);
        scheduleAround(x,y,z);
    }

    public void scheduleAround(int x,int y,int z) {
        schedule(x,y,z);
        for(int[] offset:HORIZONTAL) schedule(x+offset[0],y,z+offset[1]);
        schedule(x,y-1,z);
        schedule(x,y+1,z);
    }

    /** Runs at most the requested number of active fluid updates, avoiding unbounded tick stalls. */
    public int tick(WorldAccess world,int maximumUpdates) {
        if(world==null || maximumUpdates<1 || maximumUpdates>65536) {
            throw new IllegalArgumentException("World access and a 1..65536 update budget are required.");
        }
        gameTick++;
        int updates=0;
        while(updates<maximumUpdates && !scheduled.isEmpty()) {
            Position position=scheduled.removeFirst();
            pending.remove(position);
            int id=world.getBlock(position.x,position.y,position.z);
            if(id!=waterId && id!=lavaId) continue;
            if(spreadFrom(world,position,id)) updates++;
        }
        return updates;
    }

    public int getScheduledCount() { return scheduled.size(); }
    public long getGameTick() { return gameTick; }

    private boolean spreadFrom(WorldAccess world,Position source,int fluidId) {
        int level=clamp(world.getFluidLevel(source.x,source.y,source.z),0,7);
        boolean sourceBlock=world.isFluidSource(source.x,source.y,source.z);
        if(level>=7) return false;
        int period=fluidId==lavaId?4:1;
        if(period>1 && gameTick%period!=0) return false;
        int nextLevel=level+1;

        int belowY=source.y-1;
        int below=world.getBlock(source.x,belowY,source.z);
        if(below==waterId && fluidId==lavaId) {
            world.setBlock(source.x,source.y,source.z,cobblestoneId);
            scheduleAround(source.x,source.y,source.z);
            return true;
        }
        if(below==lavaId && fluidId==waterId) {
            world.setBlock(source.x,belowY,source.z,stoneId);
            scheduleAround(source.x,belowY,source.z);
            return true;
        }
        if(world.isReplaceable(source.x,belowY,source.z)) {
            world.setFluidState(source.x,belowY,source.z,fluidId,nextLevel,false);
            scheduleAround(source.x,belowY,source.z);
            return true;
        }

        boolean changed=false;
        for(int[] direction:HORIZONTAL) {
            int x=source.x+direction[0],z=source.z+direction[1];
            int neighbor=world.getBlock(x,source.y,z);
            if(neighbor==fluidId) {
                int neighborLevel=world.getFluidLevel(x,source.y,z);
                if(neighborLevel>nextLevel && !world.isFluidSource(x,source.y,z)) {
                    world.setFluidState(x,source.y,z,fluidId,nextLevel,false);
                    scheduleAround(x,source.y,z);
                    changed=true;
                }
                continue;
            }
            if(neighbor==waterId && fluidId==lavaId) {
                world.setBlock(source.x,source.y,source.z,cobblestoneId);
                scheduleAround(source.x,source.y,source.z);
                return true;
            }
            if(neighbor==lavaId && fluidId==waterId) {
                world.setBlock(x,source.y,z,stoneId);
                scheduleAround(x,source.y,z);
                changed=true;
                continue;
            }
            if(world.isReplaceable(x,source.y,z)) {
                world.setFluidState(x,source.y,z,fluidId,nextLevel,false);
                scheduleAround(x,source.y,z);
                changed=true;
            }
        }
        return changed;
    }

    private void schedule(int x,int y,int z) {
        if(y<ChunkSystems.MIN_Y || y>ChunkSystems.MAX_Y
                || Math.abs((long)x)>30_000_000L || Math.abs((long)z)>30_000_000L) return;
        Position position=new Position(x,y,z);
        if(pending.add(position)) scheduled.addLast(position);
    }

    private void requireFluid(int id) {
        if(id!=waterId && id!=lavaId) throw new IllegalArgumentException("Only water and lava can be fluid sources.");
    }

    private static int clamp(int value,int min,int max) {
        return Math.max(min,Math.min(max,value));
    }

    private static final class Position {
        final int x,y,z;
        Position(int x,int y,int z) { this.x=x; this.y=y; this.z=z; }
        @Override public boolean equals(Object value) {
            if(!(value instanceof Position)) return false;
            Position other=(Position)value;
            return x==other.x && y==other.y && z==other.z;
        }
        @Override public int hashCode() {
            int result=31*x+y;
            return 31*result+z;
        }
    }
}
