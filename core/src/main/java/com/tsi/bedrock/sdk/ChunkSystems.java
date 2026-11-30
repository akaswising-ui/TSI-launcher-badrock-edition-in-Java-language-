package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Seed-stable, coordinate-based chunk generation for TSI Voxel.
 *
 * Chunks are generated independently, so their result does not depend on load order.
 * Coordinates use floor division/modulo and therefore work west and north of spawn.
 */
public final class ChunkSystems {
    public static final int CHUNK_SIZE = 16;
    public static final int MIN_Y = -64;
    public static final int MAX_Y = 319;
    public static final int WORLD_HEIGHT = MAX_Y - MIN_Y + 1;
    public static final int SEA_LEVEL = 63;
    private static final int SEA_INDEX = SEA_LEVEL - MIN_Y;

    private ChunkSystems() { }

    public interface BlockLookup {
        int id(String namespacedId);
    }

    public static final class ChunkPos {
        public final int x;
        public final int z;

        public ChunkPos(int x, int z) { this.x = x; this.z = z; }

        public static ChunkPos fromBlock(int x, int z) {
            return new ChunkPos(Math.floorDiv(x, CHUNK_SIZE), Math.floorDiv(z, CHUNK_SIZE));
        }

        public int localX(int blockX) { return Math.floorMod(blockX, CHUNK_SIZE); }
        public int localZ(int blockZ) { return Math.floorMod(blockZ, CHUNK_SIZE); }

        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof ChunkPos)) return false;
            ChunkPos that = (ChunkPos) other;
            return x == that.x && z == that.z;
        }

        @Override public int hashCode() { return 31 * x + z; }
        @Override public String toString() { return x + "," + z; }
    }

    public static final class Chunk {
        private final ChunkPos position;
        private final int[] blocks = new int[CHUNK_SIZE * WORLD_HEIGHT * CHUNK_SIZE];
        private final byte[] biomes = new byte[CHUNK_SIZE * CHUNK_SIZE];

        private Chunk(ChunkPos position) { this.position = position; }

        public ChunkPos getPosition() { return position; }

        public int getBlock(int localX, int worldY, int localZ) {
            if (localX < 0 || localX >= CHUNK_SIZE || localZ < 0 || localZ >= CHUNK_SIZE
                    || worldY < MIN_Y || worldY > MAX_Y) return 0;
            return blocks[index(localX, worldY - MIN_Y, localZ)];
        }

        public WorldSystems.Biome getBiome(int localX, int localZ) {
            if (localX < 0 || localX >= CHUNK_SIZE || localZ < 0 || localZ >= CHUNK_SIZE) {
                throw new IndexOutOfBoundsException("Local chunk coordinates must be 0..15.");
            }
            int ordinal = biomes[localZ * CHUNK_SIZE + localX] & 0xff;
            WorldSystems.Biome[] values = WorldSystems.Biome.values();
            return values[Math.min(ordinal, values.length - 1)];
        }

        public int[] copyBlocks() { return blocks.clone(); }

        private void setBlock(int localX, int worldY, int localZ, int id) {
            if (localX < 0 || localX >= CHUNK_SIZE || localZ < 0 || localZ >= CHUNK_SIZE
                    || worldY < MIN_Y || worldY > MAX_Y || id < 0) {
                throw new IllegalArgumentException("Chunk block edit is outside valid bounds.");
            }
            blocks[index(localX, worldY - MIN_Y, localZ)] = id;
        }

        private void setBiome(int localX, int localZ, WorldSystems.Biome biome) {
            biomes[localZ * CHUNK_SIZE + localX] = (byte) biome.ordinal();
        }

        private static int index(int x, int yIndex, int z) {
            return (yIndex * CHUNK_SIZE + z) * CHUNK_SIZE + x;
        }
    }

    public static final class BlockEdit {
        public final int x;
        public final int y;
        public final int z;
        public final int blockId;

        public BlockEdit(int x, int y, int z, int blockId) {
            if (y < MIN_Y || y > MAX_Y || blockId < 0) {
                throw new IllegalArgumentException("Invalid persisted block edit.");
            }
            this.x = x; this.y = y; this.z = z; this.blockId = blockId;
        }
    }

    public static final class Generator {
        private final long seed;
        private final WorldSystems.Dimension dimension;
        private final BlockLookup ids;

        public Generator(long seed, WorldSystems.Dimension dimension, BlockLookup ids) {
            if (dimension == null || ids == null) {
                throw new IllegalArgumentException("Dimension and block lookup are required.");
            }
            this.seed = seed;
            this.dimension = dimension;
            this.ids = ids;
        }

        public long getSeed() { return seed; }
        public WorldSystems.Dimension getDimension() { return dimension; }

        public Chunk generate(ChunkPos position) {
            if (position == null) throw new IllegalArgumentException("Chunk position is required.");
            Chunk chunk = new Chunk(position);
            switch (dimension) {
                case NETHER: generateNether(chunk); break;
                case END: generateEnd(chunk); break;
                case OVERWORLD:
                default: generateOverworld(chunk); break;
            }
            return chunk;
        }

        private void generateOverworld(Chunk chunk) {
            int originX = chunk.position.x * CHUNK_SIZE;
            int originZ = chunk.position.z * CHUNK_SIZE;
            for (int lx = 0; lx < CHUNK_SIZE; lx++) {
                for (int lz = 0; lz < CHUNK_SIZE; lz++) {
                    int x = originX + lx;
                    int z = originZ + lz;
                    // Reuse the shared climate sampler, then expand its old prototype height
                    // range around the Bedrock-style sea level used by this chunk format.
                    WorldSystems.TerrainColumn climate =
                            WorldSystems.sampleColumn(seed, x, z, 32, 9);
                    int surface = clamp(SEA_INDEX + (climate.getSurfaceY() - 9) * 4,
                            5, WORLD_HEIGHT - 12);
                    chunk.setBiome(lx, lz, climate.getBiome());
                    int top = idOr(climate.getTopBlock(), "tsi:grass");
                    int filler = idOr(climate.getFillerBlock(), "tsi:dirt");
                    for (int yi = 0; yi <= surface; yi++) {
                        int worldY = yi + MIN_Y;
                        int id;
                        if (yi < 4) {
                            id = yi == 0 || (hash(seed ^ x, z, yi) & 3L) == 0L
                                    ? idOr("tsi:bedrock", "tsi:stone") : idOr("tsi:deepslate", "tsi:stone");
                        } else if (WorldSystems.isCave(seed, x, yi, z, surface)) {
                            continue;
                        } else if (yi == surface) {
                            id = top;
                        } else if (yi >= surface - 3) {
                            id = filler;
                        } else {
                            id = worldY < -8 ? idOr("tsi:deepslate", "tsi:stone")
                                    : idOr("tsi:stone", "tsi:dirt");
                            id = oreAt(x, worldY, z, id);
                        }
                        chunk.setBlock(lx, worldY, lz, id);
                    }
                    if (surface < SEA_INDEX) {
                        for (int yi = surface + 1; yi <= SEA_INDEX; yi++) {
                            chunk.setBlock(lx, yi + MIN_Y, lz, idOr("tsi:water", "tsi:air"));
                        }
                    }
                }
            }
            generateTrees(chunk, originX, originZ);
        }

        private int oreAt(int x, int y, int z, int fallback) {
            long value = hash(seed ^ 0x4F524553L, x, y * 31 + z);
            int depth = y - MIN_Y;
            if (y < -40 && value % 173L == 0L) return idOr("tsi:diamond_ore", fallbackId(fallback));
            if (y < -12 && value % 131L == 0L) return idOr("tsi:gold_ore", fallbackId(fallback));
            if (y < 20 && value % 83L == 0L) return idOr("tsi:iron_ore", fallbackId(fallback));
            if (y < 50 && value % 57L == 0L) return idOr("tsi:coal_ore", fallbackId(fallback));
            if (depth > WORLD_HEIGHT) return fallback;
            return fallback;
        }

        private void generateTrees(Chunk chunk, int originX, int originZ) {
            for (int ax = originX - 2; ax < originX + CHUNK_SIZE + 2; ax++) {
                for (int az = originZ - 2; az < originZ + CHUNK_SIZE + 2; az++) {
                    long roll = hash(seed ^ 0x5452454553L, ax, az);
                    if (Long.remainderUnsigned(roll, 97L) != 0L) continue;
                    WorldSystems.TerrainColumn column =
                            WorldSystems.sampleColumn(seed, ax, az, 32, 9);
                    if (!column.hasTrees() || column.isUnderwater()) continue;
                    int baseY = clamp(SEA_INDEX + (column.getSurfaceY() - 9) * 4, 5, WORLD_HEIGHT - 12);
                    int trunk = 3 + (int) (Long.remainderUnsigned(roll >>> 7, 3L));
                    for (int dy = 1; dy <= trunk; dy++) {
                        putIfInChunk(chunk, originX, originZ, ax, baseY + MIN_Y + dy, az,
                                idOr("tsi:wood", "tsi:stone"));
                    }
                    int leafY = baseY + MIN_Y + trunk - 1;
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            for (int dy = 0; dy <= 2; dy++) {
                                if (Math.abs(dx) + Math.abs(dz) + dy > 4) continue;
                                int px = ax + dx, pz = az + dz, py = leafY + dy;
                                if (py <= MAX_Y && py >= MIN_Y
                                        && readLocal(chunk, originX, originZ, px, py, pz) == 0) {
                                    putIfInChunk(chunk, originX, originZ, px, py, pz,
                                            idOr("tsi:leaves", "tsi:grass"));
                                }
                            }
                        }
                    }
                }
            }
        }

        private void generateNether(Chunk chunk) {
            int ox = chunk.position.x * CHUNK_SIZE;
            int oz = chunk.position.z * CHUNK_SIZE;
            for (int lx = 0; lx < CHUNK_SIZE; lx++) for (int lz = 0; lz < CHUNK_SIZE; lz++) {
                int x = ox + lx, z = oz + lz;
                chunk.setBiome(lx, lz, WorldSystems.Biome.BADLANDS);
                for (int yi = 0; yi < WORLD_HEIGHT; yi++) {
                    int y = yi + MIN_Y;
                    if (yi < 4 || yi > WORLD_HEIGHT - 5) {
                        chunk.setBlock(lx, y, lz, idOr("tsi:bedrock", "tsi:netherrack"));
                    } else if (WorldSystems.isCave(seed ^ 0x4E45544845524CL, x, yi, z, WORLD_HEIGHT - 6)) {
                        if (yi < 42 && (hash(seed, x + yi, z) & 31L) == 0L) {
                            chunk.setBlock(lx, y, lz, idOr("tsi:lava", "tsi:netherrack"));
                        }
                    } else {
                        long ore = hash(seed ^ 0x51554152545AL, x, yi * 17 + z);
                        int id = yi > 48 && ore % 83L == 0L
                                ? idOr("tsi:quartz_ore", "tsi:netherrack")
                                : idOr("tsi:netherrack", "tsi:stone");
                        chunk.setBlock(lx, y, lz, id);
                    }
                }
            }
        }

        private void generateEnd(Chunk chunk) {
            int ox = chunk.position.x * CHUNK_SIZE;
            int oz = chunk.position.z * CHUNK_SIZE;
            for (int lx = 0; lx < CHUNK_SIZE; lx++) for (int lz = 0; lz < CHUNK_SIZE; lz++) {
                int x = ox + lx, z = oz + lz;
                chunk.setBiome(lx, lz, WorldSystems.Biome.MOUNTAINS);
                double nearest = Math.sqrt((double) x * x + (double) z * z);
                for (int rx = Math.floorDiv(x, 128) - 1; rx <= Math.floorDiv(x, 128) + 1; rx++) {
                    for (int rz = Math.floorDiv(z, 128) - 1; rz <= Math.floorDiv(z, 128) + 1; rz++) {
                        int cx = rx * 128 + 16 + (int) Long.remainderUnsigned(hash(seed, rx, rz), 96L);
                        int cz = rz * 128 + 16 + (int) Long.remainderUnsigned(hash(seed ^ 0x454E44L, rz, rx), 96L);
                        double dx = x - cx, dz = z - cz;
                        nearest = Math.min(nearest, Math.sqrt(dx * dx + dz * dz));
                    }
                }
                double radius = x * x + z * z < 48 * 48 ? 42.0 : 19.0;
                if (nearest > radius) continue;
                int surface = 18 + (int) (Long.remainderUnsigned(hash(seed, x, z), 6L))
                        - (nearest > radius * 0.78 ? 4 : 0);
                for (int y = 4; y <= surface; y++) {
                    chunk.setBlock(lx, y + MIN_Y, lz, idOr("tsi:end_stone", "tsi:stone"));
                }
            }
        }

        private int idOr(String preferred, String fallback) {
            int value = ids.id(preferred);
            if (value > 0) return value;
            value = ids.id(fallback);
            return Math.max(0, value);
        }

        private int idOr(String preferred, int fallback) {
            int value = ids.id(preferred);
            return value > 0 ? value : fallback;
        }

        private static int fallbackId(int value) { return value; }

        private static void putIfInChunk(Chunk chunk, int originX, int originZ,
                                         int x, int y, int z, int id) {
            int lx = x - originX, lz = z - originZ;
            if (lx >= 0 && lx < CHUNK_SIZE && lz >= 0 && lz < CHUNK_SIZE
                    && y >= MIN_Y && y <= MAX_Y) {
                chunk.setBlock(lx, y, lz, id);
            }
        }

        private static int readLocal(Chunk chunk, int originX, int originZ,
                                     int x, int y, int z) {
            int lx = x - originX, lz = z - originZ;
            return lx >= 0 && lx < CHUNK_SIZE && lz >= 0 && lz < CHUNK_SIZE
                    ? chunk.getBlock(lx, y, lz) : 0;
        }
    }

    public static final class ChunkManager {
        private final Generator generator;
        private final int loadRadius;
        private final Map<ChunkPos, Chunk> loaded = new LinkedHashMap<>();
        private final Map<BlockPos, Integer> edits = new HashMap<>();
        private final Map<ChunkPos, Map<BlockPos, Integer>> editsByChunk = new HashMap<>();

        public ChunkManager(Generator generator, int loadRadius) {
            if (generator == null || loadRadius < 1 || loadRadius > 8) {
                throw new IllegalArgumentException("A generator and a load radius from 1 to 8 are required.");
            }
            this.generator = generator;
            this.loadRadius = loadRadius;
        }

        public synchronized void streamAround(int blockX, int blockZ) {
            ChunkPos center = ChunkPos.fromBlock(blockX, blockZ);
            for (int dx = -loadRadius; dx <= loadRadius; dx++) {
                for (int dz = -loadRadius; dz <= loadRadius; dz++) {
                    ChunkPos position = new ChunkPos(center.x + dx, center.z + dz);
                    getOrGenerate(position);
                }
            }
            List<ChunkPos> remove = new ArrayList<>();
            for (ChunkPos position : loaded.keySet()) {
                if (Math.abs(position.x - center.x) > loadRadius + 1
                        || Math.abs(position.z - center.z) > loadRadius + 1) remove.add(position);
            }
            for (ChunkPos position : remove) loaded.remove(position);
        }

        public synchronized Chunk getChunk(ChunkPos position) {
            return getOrGenerate(position);
        }

        /** Returns whether a chunk is already generated without triggering generation. */
        public synchronized boolean isChunkLoaded(ChunkPos position) {
            return position != null && loaded.containsKey(position);
        }

        /** Installs a chunk produced by a worker; edits are applied on the calling thread. */
        public synchronized boolean installGenerated(Chunk chunk) {
            if (chunk == null) throw new IllegalArgumentException("Generated chunk is required.");
            ChunkPos position=chunk.getPosition();
            if (loaded.containsKey(position)) return false;
            applyEdits(chunk);
            loaded.put(position,chunk);
            return true;
        }

        /** Evicts chunks outside the requested square plus one safety ring. */
        public synchronized void unloadOutside(int centerBlockX,int centerBlockZ,int extraRing) {
            if(extraRing<0 || extraRing>4) {
                throw new IllegalArgumentException("Chunk unload safety ring is invalid.");
            }
            ChunkPos center=ChunkPos.fromBlock(centerBlockX,centerBlockZ);
            List<ChunkPos> remove=new ArrayList<>();
            for(ChunkPos position:loaded.keySet()) {
                if(Math.abs(position.x-center.x)>loadRadius+extraRing
                        || Math.abs(position.z-center.z)>loadRadius+extraRing) {
                    remove.add(position);
                }
            }
            for(ChunkPos position:remove) loaded.remove(position);
        }

        public synchronized List<Chunk> getLoadedChunks() {
            return Collections.unmodifiableList(new ArrayList<>(loaded.values()));
        }

        public synchronized int getLoadedChunkCount() { return loaded.size(); }

        public synchronized int getBlock(int x, int y, int z) {
            if (y < MIN_Y || y > MAX_Y) return 0;
            Chunk chunk = getOrGenerate(ChunkPos.fromBlock(x, z));
            int value = chunk.getBlock(Math.floorMod(x, CHUNK_SIZE), y, Math.floorMod(z, CHUNK_SIZE));
            Integer edit = edits.get(new BlockPos(x, y, z));
            return edit == null ? value : edit;
        }

        public synchronized int getBlockIfLoaded(int x, int y, int z) {
            if (y < MIN_Y || y > MAX_Y) return 0;
            Chunk chunk = loaded.get(ChunkPos.fromBlock(x, z));
            if (chunk == null) return 0;
            Integer edit = edits.get(new BlockPos(x, y, z));
            if (edit != null) return edit;
            return chunk.getBlock(Math.floorMod(x, CHUNK_SIZE), y, Math.floorMod(z, CHUNK_SIZE));
        }

        public synchronized void setBlock(int x, int y, int z, int blockId) {
            if (y < MIN_Y || y > MAX_Y || blockId < 0) {
                throw new IllegalArgumentException("Block edit is outside the world height or has an invalid ID.");
            }
            Chunk chunk = getOrGenerate(ChunkPos.fromBlock(x, z));
            int lx = Math.floorMod(x, CHUNK_SIZE), lz = Math.floorMod(z, CHUNK_SIZE);
            chunk.setBlock(lx, y, lz, blockId);
            BlockPos position = new BlockPos(x, y, z);
            ChunkPos chunkPosition=ChunkPos.fromBlock(x,z);
            edits.put(position, blockId);
            editsByChunk.computeIfAbsent(chunkPosition,ignored->new HashMap<>())
                    .put(position,blockId);
        }

        public synchronized List<BlockEdit> exportEdits() {
            List<BlockEdit> result = new ArrayList<>();
            for (Map.Entry<BlockPos, Integer> entry : edits.entrySet()) {
                BlockPos p = entry.getKey();
                result.add(new BlockEdit(p.x, p.y, p.z, entry.getValue()));
            }
            result.sort((a, b) -> {
                int x = Integer.compare(a.x, b.x);
                if (x != 0) return x;
                int z = Integer.compare(a.z, b.z);
                return z != 0 ? z : Integer.compare(a.y, b.y);
            });
            return Collections.unmodifiableList(result);
        }

        public synchronized void restoreEdits(List<BlockEdit> savedEdits) {
            if (savedEdits == null || savedEdits.size() > 1_000_000) {
                throw new IllegalArgumentException("Saved chunk edits are missing or exceed the safety limit.");
            }
            edits.clear();
            editsByChunk.clear();
            for (BlockEdit edit : savedEdits) {
                if (edit == null) throw new IllegalArgumentException("Saved chunk edit is null.");
                BlockPos position=new BlockPos(edit.x,edit.y,edit.z);
                ChunkPos chunkPosition=ChunkPos.fromBlock(edit.x,edit.z);
                edits.put(position,edit.blockId);
                editsByChunk.computeIfAbsent(chunkPosition,ignored->new HashMap<>())
                        .put(position,edit.blockId);
            }
            for (Chunk chunk : loaded.values()) applyEdits(chunk);
        }

        private Chunk getOrGenerate(ChunkPos position) {
            Chunk existing = loaded.get(position);
            if (existing != null) return existing;
            Chunk created = generator.generate(position);
            loaded.put(position, created);
            applyEdits(created);
            return created;
        }

        private void applyEdits(Chunk chunk) {
            Map<BlockPos,Integer> chunkEdits=editsByChunk.get(chunk.position);
            if(chunkEdits==null || chunkEdits.isEmpty()) return;
            for(Map.Entry<BlockPos,Integer> entry:chunkEdits.entrySet()) {
                BlockPos position=entry.getKey();
                chunk.setBlock(Math.floorMod(position.x,CHUNK_SIZE),position.y,
                        Math.floorMod(position.z,CHUNK_SIZE),entry.getValue());
            }
        }
    }

    private static final class BlockPos {
        private final int x, y, z;
        private BlockPos(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        @Override public boolean equals(Object other) {
            if (!(other instanceof BlockPos)) return false;
            BlockPos p = (BlockPos) other;
            return x == p.x && y == p.y && z == p.z;
        }
        @Override public int hashCode() { return Objects.hash(x, y, z); }
    }

    private static long hash(long seed, int x, int z) {
        long value = seed ^ (long) x * 0x9E3779B97F4A7C15L ^ (long) z * 0xC2B2AE3D27D4EB4FL;
        value ^= value >>> 30; value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27; value *= 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
