package com.tsi.bedrock.sdk;

/**
 * Original block-placement validation used by the TSI Voxel building system.
 * It checks world bounds, support faces, soil support, gravity support and
 * the clearance required by simple two-block doors.
 */
public final class BlockPlacementRules {
    private BlockPlacementRules() { }

    public enum Face {
        UP(0, 1, 0), DOWN(0, -1, 0), NORTH(0, 0, -1), SOUTH(0, 0, 1),
        WEST(-1, 0, 0), EAST(1, 0, 0), UNKNOWN(0, 0, 0);

        public final int dx, dy, dz;
        Face(int dx, int dy, int dz) { this.dx = dx; this.dy = dy; this.dz = dz; }

        /** Returns the outward face from the clicked block toward the placement cell. */
        public static Face fromOffset(int dx, int dy, int dz) {
            if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) return UNKNOWN;
            if (dx < 0) return WEST;
            if (dx > 0) return EAST;
            if (dy < 0) return DOWN;
            if (dy > 0) return UP;
            if (dz < 0) return NORTH;
            return SOUTH;
        }
    }

    public interface World {
        boolean isSolid(int x, int y, int z);
        String getBlockId(int x, int y, int z);
    }

    public static final class Result {
        private final boolean allowed;
        private final String reason;
        private final boolean requiresUpperBlock;

        private Result(boolean allowed, String reason, boolean requiresUpperBlock) {
            this.allowed = allowed;
            this.reason = reason;
            this.requiresUpperBlock = requiresUpperBlock;
        }

        public boolean isAllowed() { return allowed; }
        public String getReason() { return reason; }
        public boolean requiresUpperBlock() { return requiresUpperBlock; }

        private static Result allow(boolean upper) {
            return new Result(true, "Placement allowed", upper);
        }
        private static Result reject(String reason) {
            return new Result(false, reason, false);
        }
    }

    public static Result validate(String blockId, int x, int y, int z, Face clickedFace,
                                  int minY, int maxY, World world) {
        if (blockId == null || !blockId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || clickedFace == null || world == null || minY > maxY) {
            return Result.reject("Invalid block placement request");
        }
        if (y < minY || y > maxY) return Result.reject("Outside build height");
        if (world.getBlockId(x, y, z) != null) return Result.reject("Target space is occupied");

        boolean door = isDoor(blockId);
        if (door) {
            if (y + 1 > maxY || world.getBlockId(x, y + 1, z) != null) {
                return Result.reject("A door needs two clear block spaces");
            }
            if (!world.isSolid(x, y - 1, z)) return Result.reject("A door needs a solid floor");
            return Result.allow(true);
        }

        if (isSoilPlant(blockId)) {
            String floor = world.getBlockId(x, y - 1, z);
            if (!supportsPlant(blockId, floor)) return Result.reject("This plant needs suitable soil below it");
            return Result.allow(false);
        }

        if (requiresFloorSupport(blockId)) {
            if (!world.isSolid(x, y - 1, z)) return Result.reject("This block needs a solid floor");
            return Result.allow(false);
        }

        if (isGravityBlock(blockId)) {
            if (!world.isSolid(x, y - 1, z)) return Result.reject("This block needs support below");
            return Result.allow(false);
        }

        if (isFaceAttached(blockId)) {
            if (clickedFace == Face.UNKNOWN) return Result.reject("Choose a supported block face");
            if (isWallOnly(blockId) && (clickedFace == Face.UP || clickedFace == Face.DOWN)) {
                return Result.reject("This block must attach to a wall");
            }
            int sx = x - clickedFace.dx;
            int sy = y - clickedFace.dy;
            int sz = z - clickedFace.dz;
            if (!world.isSolid(sx, sy, sz)) return Result.reject("No solid block supports this attachment");
        }
        return Result.allow(false);
    }

    public static boolean isDoor(String blockId) {
        return blockId != null && (blockId.endsWith("_door") || blockId.equals("tsi:door"));
    }

    private static boolean isSoilPlant(String id) {
        return id.contains("sapling") || id.endsWith("_crop") || id.endsWith("_seeds")
                || id.equals("tsi:carrots") || id.equals("tsi:potatoes")
                || id.equals("tsi:beetroots") || id.equals("tsi:nether_wart")
                || id.equals("tsi:sugar_cane") || id.equals("tsi:cactus")
                || id.equals("tsi:flower") || id.contains("torchflower")
                || id.contains("pitcher_plant") || id.contains("sweet_berry_bush")
                || id.equals("tsi:flower");
    }

    private static boolean supportsPlant(String blockId, String floorId) {
        if (floorId == null) return false;
        if (blockId.equals("tsi:nether_wart")) return floorId.equals("tsi:soul_sand");
        if (blockId.equals("tsi:cactus")) {
            return floorId.equals("tsi:sand") || floorId.equals("tsi:red_sand");
        }
        if (blockId.equals("tsi:sugar_cane")) {
            return floorId.equals("tsi:sand") || floorId.equals("tsi:dirt")
                    || floorId.equals("tsi:grass") || floorId.equals("tsi:grass_block");
        }
        return floorId.contains("dirt") || floorId.contains("grass") || floorId.contains("farmland")
                || floorId.contains("mud") || floorId.contains("podzol")
                || floorId.contains("mycelium") || floorId.equals("tsi:sand")
                || floorId.equals("tsi:red_sand") || floorId.equals("tsi:soul_sand");
    }

    private static boolean requiresFloorSupport(String id) {
        return id.endsWith("_carpet") || id.endsWith("_pressure_plate")
                || id.equals("tsi:redstone_wire") || id.equals("tsi:farmland");
    }

    private static boolean isGravityBlock(String id) {
        return id.equals("tsi:sand") || id.equals("tsi:red_sand") || id.equals("tsi:gravel")
                || id.contains("concrete_powder") || id.endsWith("_anvil")
                || id.equals("tsi:anvil");
    }

    private static boolean isFaceAttached(String id) {
        return id.equals("tsi:torch") || id.contains("wall_torch") || id.equals("tsi:lever")
                || id.endsWith("_button") || id.equals("tsi:ladder")
                || id.equals("tsi:tripwire_hook") || id.contains("wall_sign")
                || id.contains("wall_banner");
    }

    private static boolean isWallOnly(String id) {
        return id.contains("wall_torch") || id.equals("tsi:ladder")
                || id.equals("tsi:tripwire_hook") || id.contains("wall_sign")
                || id.contains("wall_banner");
    }
}
