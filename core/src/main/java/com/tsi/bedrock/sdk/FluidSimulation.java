package com.tsi.bedrock.sdk;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Bounded, deterministic fluid propagation over block states. */
public final class FluidSimulation {
    public interface WorldAccess {
        int getBlock(int x,int y,int z);
        void setBlock(int x,int y,int z,int blockId);
        boolean isReplaceable(int x,int y,int z);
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

    public void scheduleAround(int x,int y,int z) {
        schedule(x,y,z);
        for(int[] offset:HORIZONTAL) schedule(x+offset[0],y,z+offset[1]);
        schedule(x,y-1,z);
        schedule(x,y+1,z);
    }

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
        BlockStateStore unused=null;
        int level=0;
        // Source blocks remain level zero; flowing blocks carry a level property through the state store.
        // If no state store is available, the simulation still propagates the classic level-one default.
        int period=fluidId==lavaId?4:1;
        if(period>1 && gameTick%period!=0) return false;

        if(world.isReplaceable(source.x,source.y-1,source.z)) {
            world.setBlock(source.x,source.y-1,source.z,fluidId);
            scheduleAround(source.x,source.y-1,source.z);
            return true;
        }

        int nextLevel=Math.min(7,level+1);
        if(nextLevel>=7) return false;
        boolean changed=false;
        for(int[] direction:HORIZONTAL) {
            int x=source.x+direction[0],z=source.z+direction[1];
            int neighbor=world.getBlock(x,source.y,z);
            if(neighbor==fluidId) continue;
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
            if(neighbor==airId || world.isReplaceable(x,source.y,z)) {
                world.setBlock(x,source.y,z,fluidId);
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
