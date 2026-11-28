package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Placement validation and block-state planning for original TSI voxel worlds.
 * The world adapter controls collision, replacement and support queries.
 */
public final class BlockBuildingSystem {
    public enum Facing {
        NORTH(0,-1), SOUTH(0,1), WEST(-1,0), EAST(1,0);
        private final int dx, dz;
        Facing(int dx, int dz) { this.dx=dx; this.dz=dz; }
        public int getDx() { return dx; }
        public int getDz() { return dz; }
        public Facing opposite() {
            switch(this) {
                case NORTH: return SOUTH;
                case SOUTH: return NORTH;
                case WEST: return EAST;
                default: return WEST;
            }
        }
        public static Facing fromDirection(float x, float z) {
            if (Math.abs(x) > Math.abs(z)) return x < 0f ? WEST : EAST;
            return z < 0f ? NORTH : SOUTH;
        }
    }

    public enum Half { SINGLE, LOWER, UPPER, FOOT, HEAD, DOUBLE }

    public static final class BlockPart {
        private final int x,y,z;
        private final String blockId;
        private final Facing facing;
        private final Half half;
        private BlockPart(int x,int y,int z,String blockId,Facing facing,Half half) {
            this.x=x;this.y=y;this.z=z;this.blockId=blockId;this.facing=facing;this.half=half;
        }
        public int getX(){return x;}
        public int getY(){return y;}
        public int getZ(){return z;}
        public String getBlockId(){return blockId;}
        public Facing getFacing(){return facing;}
        public Half getHalf(){return half;}
    }

    public interface WorldAccess {
        int getMinY();
        int getMaxY();
        int getBlock(int x,int y,int z);
        boolean isReplaceable(int x,int y,int z);
        boolean isSolid(int x,int y,int z);
        boolean canOccupy(int x,int y,int z);
        void setBlock(int x,int y,int z,String blockId);
    }

    public static final class PlacementPlan {
        private final String blockId;
        private final Facing facing;
        private final List<BlockPart> parts;
        private PlacementPlan(String blockId,Facing facing,List<BlockPart> parts) {
            this.blockId=blockId;this.facing=facing;
            this.parts=Collections.unmodifiableList(new ArrayList<>(parts));
        }
        public String getBlockId(){return blockId;}
        public Facing getFacing(){return facing;}
        public List<BlockPart> getParts(){return parts;}
        public boolean commit(WorldAccess world) {
            if (world==null) return false;
            for (BlockPart part:parts) {
                if (part.y<world.getMinY()||part.y>world.getMaxY()
                        ||!world.isReplaceable(part.x,part.y,part.z)
                        ||!world.canOccupy(part.x,part.y,part.z)) return false;
            }
            for (BlockPart part:parts) world.setBlock(part.x,part.y,part.z,part.blockId);
            return true;
        }
    }

    private BlockBuildingSystem() { }

    public static PlacementPlan plan(WorldAccess world,String blockId,int x,int y,int z,Facing facing) {
        if(world==null||!validId(blockId)||facing==null||y<world.getMinY()||y>world.getMaxY()) return null;
        if(!world.isReplaceable(x,y,z)||!world.canOccupy(x,y,z)) return null;

        List<BlockPart> parts=new ArrayList<>();
        if(isDoor(blockId)) {
            if(y+1>world.getMaxY()||!world.isReplaceable(x,y+1,z)||!world.canOccupy(x,y+1,z)
                    ||!hasFloorSupport(world,x,y,z)) return null;
            parts.add(new BlockPart(x,y,z,blockId,facing,Half.LOWER));
            parts.add(new BlockPart(x,y+1,z,blockId,facing,Half.UPPER));
        } else if(isBed(blockId)) {
            int hx=x+facing.dx,hz=z+facing.dz;
            if(!hasFloorSupport(world,x,y,z)||!hasFloorSupport(world,hx,y,hz)
                    ||!world.isReplaceable(hx,y,z)||!world.canOccupy(hx,y,z)) return null;
            parts.add(new BlockPart(x,y,z,blockId,facing,Half.FOOT));
            parts.add(new BlockPart(hx,y,hz,blockId,facing,Half.HEAD));
        } else if(isTallPlant(blockId)) {
            if(y+1>world.getMaxY()||!world.isReplaceable(x,y+1,z)||!world.canOccupy(x,y+1,z)
                    ||!hasFloorSupport(world,x,y,z)) return null;
            parts.add(new BlockPart(x,y,z,blockId,facing,Half.LOWER));
            parts.add(new BlockPart(x,y+1,z,blockId,facing,Half.UPPER));
        } else {
            if(needsFloorSupport(blockId)&&!hasFloorSupport(world,x,y,z)) return null;
            if(needsWallSupport(blockId)&&!hasWallSupport(world,x,y,z,facing)) return null;
            if(isTorch(blockId)&&!hasFloorSupport(world,x,y,z)&&!hasAnySideSupport(world,x,y,z)) return null;
            parts.add(new BlockPart(x,y,z,blockId,facing,Half.SINGLE));
        }
        return new PlacementPlan(blockId,facing,parts);
    }

    public static boolean place(WorldAccess world,String blockId,int x,int y,int z,Facing facing) {
        PlacementPlan plan=plan(world,blockId,x,y,z,facing);
        return plan!=null&&plan.commit(world);
    }

    private static boolean isDoor(String id) {
        return id.endsWith("_door")&&!id.endsWith("_trapdoor")&&!id.contains("door_item");
    }
    private static boolean isBed(String id) { return id.endsWith("_bed"); }
    private static boolean isTorch(String id) { return id.endsWith("_torch"); }
    private static boolean isTallPlant(String id) {
        return id.endsWith("sunflower")||id.endsWith("lilac")||id.endsWith("rose_bush")
                ||id.endsWith("peony")||id.endsWith("large_fern")||id.endsWith("tall_grass")
                ||id.endsWith("large_dripleaf");
    }
    private static boolean needsFloorSupport(String id) {
        return id.contains("pressure_plate")||id.contains("carpet")||id.contains("crop")
                ||id.contains("sapling")||id.contains("rail")||id.contains("redstone_wire")
                ||id.contains("flower")||id.contains("mushroom")||id.contains("fungus")
                ||id.contains("candle")||id.contains("coral")||id.endsWith("_sign")
                ||id.endsWith("_hanging_sign");
    }
    private static boolean needsWallSupport(String id) {
        return id.contains("button")||id.endsWith("_lever")||id.contains("ladder")
                ||id.contains("wall_sign")||id.contains("wall_banner");
    }
    private static boolean hasFloorSupport(WorldAccess world,int x,int y,int z) {
        return y>world.getMinY() && world.isSolid(x,y-1,z);
    }
    private static boolean hasWallSupport(WorldAccess world,int x,int y,int z,Facing facing) {
        return world.isSolid(x-facing.dx,y,z-facing.dz)
                ||world.isSolid(x+1,y,z)||world.isSolid(x-1,y,z)
                ||world.isSolid(x,y,z+1)||world.isSolid(x,y,z-1);
    }
    private static boolean hasAnySideSupport(WorldAccess world,int x,int y,int z) {
        return world.isSolid(x+1,y,z)||world.isSolid(x-1,y,z)
                ||world.isSolid(x,y,z+1)||world.isSolid(x,y,z-1);
    }
    private static boolean validId(String value) {
        return value!=null&&value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }
}
