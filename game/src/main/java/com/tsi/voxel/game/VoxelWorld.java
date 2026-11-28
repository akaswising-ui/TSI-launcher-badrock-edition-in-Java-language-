package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.ShortArray;

import java.util.ArrayList;
import java.util.List;

/**
 * Small local prototype world. Chunks are rendered as exposed faces only;
 * later work will replace this simple mesher with greedy meshing and streaming.
 */
public final class VoxelWorld implements Disposable {
    public static final int WIDTH = 32;
    public static final int HEIGHT = 16;
    public static final int DEPTH = 32;
    private static final int CHUNK_SIZE = 16;

    private static final float[][][] FACE = {
        {{0,0,0},{0,1,0},{1,1,0},{1,0,0}}, // -Z
        {{0,0,1},{1,0,1},{1,1,1},{0,1,1}}, // +Z
        {{0,1,0},{0,1,1},{1,1,1},{1,1,0}}, // +Y
        {{0,0,0},{1,0,0},{1,0,1},{0,0,1}}, // -Y
        {{0,0,0},{0,0,1},{0,1,1},{0,1,0}}, // -X
        {{1,0,0},{1,1,0},{1,1,1},{1,0,1}}  // +X
    };
    private static final int[][] NORMAL = {
        {0,0,-1},{0,0,1},{0,1,0},{0,-1,0},{-1,0,0},{1,0,0}
    };
    private static final float[] SHADE = {0.82f, 0.90f, 1.0f, 0.55f, 0.72f, 0.78f};

    public static final class RayHit {
        public final int x, y, z;
        public final int previousX, previousY, previousZ;

        private RayHit(int x, int y, int z, int previousX, int previousY, int previousZ) {
            this.x = x; this.y = y; this.z = z;
            this.previousX = previousX; this.previousY = previousY; this.previousZ = previousZ;
        }
    }

    private final BlockRegistry registry;
    private final int[][][] blocks = new int[WIDTH][HEIGHT][DEPTH];
    private final ChunkMesh[][] chunks = new ChunkMesh[WIDTH / CHUNK_SIZE][DEPTH / CHUNK_SIZE];

    public VoxelWorld(BlockRegistry registry) {
        this.registry = registry;
        generateTerrain();
        rebuildAllChunks();
    }

    private void generateTerrain() {
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < DEPTH; z++) {
                double wave = Math.sin(x * 0.32) * 1.35
                        + Math.cos(z * 0.27) * 1.15
                        + Math.sin((x + z) * 0.18) * 0.7;
                int surface = MathUtils.clamp(5 + Math.round((float) wave), 3, 9);
                for (int y = 0; y <= surface; y++) {
                    if (y == surface) blocks[x][y][z] = 1;
                    else if (y >= surface - 2) blocks[x][y][z] = 2;
                    else blocks[x][y][z] = 3;
                }
            }
        }

        // Simple trees made from the game's own blocks.
        for (int x = 5; x < WIDTH - 4; x += 9) {
            for (int z = 5; z < DEPTH - 4; z += 10) {
                int ground = findSurface(x, z);
                if (ground < 1 || x == WIDTH / 2 || z == DEPTH / 2) continue;
                for (int y = ground + 1; y <= Math.min(ground + 3, HEIGHT - 1); y++) {
                    blocks[x][y][z] = 5;
                }
                int leafY = Math.min(ground + 3, HEIGHT - 2);
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        for (int dy = 0; dy <= 2; dy++) {
                            if (Math.abs(dx) + Math.abs(dz) + dy > 4) continue;
                            int px = x + dx, py = leafY + dy, pz = z + dz;
                            if (inside(px, py, pz) && blocks[px][py][pz] == 0) blocks[px][py][pz] = 6;
                        }
                    }
                }
            }
        }

        // Put one sample of each installed mod block near the spawn area.
        int modNumericId = 7;
        for (BlockRegistry.BlockType block : registry.all()) {
            if (!block.isModded()) continue;
            int px = 14 + (modNumericId - 7) % 4;
            int pz = 13 + (modNumericId - 7) / 4;
            int ground = findSurface(px, pz);
            int py = Math.min(HEIGHT - 1, ground + 1);
            if (inside(px, py, pz)) blocks[px][py][pz] = modNumericId;
            modNumericId++;
        }
    }

    private int findSurface(int x, int z) {
        for (int y = HEIGHT - 1; y >= 0; y--) if (blocks[x][y][z] != 0) return y;
        return 0;
    }

    private boolean inside(int x, int y, int z) {
        return x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT && z >= 0 && z < DEPTH;
    }

    public int getBlock(int x, int y, int z) {
        return inside(x, y, z) ? blocks[x][y][z] : 0;
    }

    public void setBlock(int x, int y, int z, int blockId) {
        if (!inside(x, y, z)) return;
        blocks[x][y][z] = blockId;
        rebuildAllChunks();
    }

    public RayHit raycast(Vector3 origin, Vector3 direction, float reach) {
        int oldX = MathUtils.floor(origin.x);
        int oldY = MathUtils.floor(origin.y);
        int oldZ = MathUtils.floor(origin.z);

        Vector3 point = new Vector3();
        for (float distance = 0.08f; distance <= reach; distance += 0.08f) {
            point.set(origin).mulAdd(direction, distance);
            int x = MathUtils.floor(point.x);
            int y = MathUtils.floor(point.y);
            int z = MathUtils.floor(point.z);
            if (getBlock(x, y, z) != 0) {
                return new RayHit(x, y, z, oldX, oldY, oldZ);
            }
            oldX = x; oldY = y; oldZ = z;
        }
        return null;
    }

    public void render(ShaderProgram shader) {
        for (ChunkMesh[] column : chunks) {
            for (ChunkMesh chunk : column) {
                if (chunk != null && chunk.mesh != null) chunk.mesh.render(shader, GL20.GL_TRIANGLES);
            }
        }
    }

    private void rebuildAllChunks() {
        for (int cx = 0; cx < chunks.length; cx++) {
            for (int cz = 0; cz < chunks[cx].length; cz++) {
                if (chunks[cx][cz] != null && chunks[cx][cz].mesh != null) {
                    chunks[cx][cz].mesh.dispose();
                }
                chunks[cx][cz] = buildChunk(cx, cz);
            }
        }
    }

    private ChunkMesh buildChunk(int chunkX, int chunkZ) {
        int startX = chunkX * CHUNK_SIZE;
        int startZ = chunkZ * CHUNK_SIZE;
        FloatArray vertices = new FloatArray();
        ShortArray indices = new ShortArray();

        for (int x = startX; x < startX + CHUNK_SIZE; x++) {
            for (int z = startZ; z < startZ + CHUNK_SIZE; z++) {
                for (int y = 0; y < HEIGHT; y++) {
                    int blockId = blocks[x][y][z];
                    if (blockId == 0) continue;
                    BlockRegistry.BlockType block = registry.get(blockId);
                    if (block == null) continue;

                    for (int face = 0; face < FACE.length; face++) {
                        int[] normal = NORMAL[face];
                        if (getBlock(x + normal[0], y + normal[1], z + normal[2]) != 0) continue;
                        addFace(vertices, indices, x, y, z, face, block.getColor(), SHADE[face]);
                    }
                }
            }
        }

        if (vertices.size == 0) return new ChunkMesh(null);
        Mesh mesh = new Mesh(true, vertices.size / 7, indices.size,
                new VertexAttribute(VertexAttributes.Usage.Position, 3, ShaderProgram.POSITION_ATTRIBUTE),
                new VertexAttribute(VertexAttributes.Usage.ColorUnpacked, 4, ShaderProgram.COLOR_ATTRIBUTE));
        mesh.setVertices(vertices.toArray());
        mesh.setIndices(indices.toArray());
        return new ChunkMesh(mesh);
    }

    private void addFace(FloatArray vertices, ShortArray indices, int x, int y, int z,
                         int face, com.badlogic.gdx.graphics.Color color, float shade) {
        short base = (short) (vertices.size / 7);
        for (int corner = 0; corner < 4; corner++) {
            float[] point = FACE[face][corner];
            vertices.add(x + point[0]);
            vertices.add(y + point[1]);
            vertices.add(z + point[2]);
            vertices.add(color.r * shade);
            vertices.add(color.g * shade);
            vertices.add(color.b * shade);
            vertices.add(color.a);
        }
        indices.add(base);
        indices.add((short) (base + 1));
        indices.add((short) (base + 2));
        indices.add(base);
        indices.add((short) (base + 2));
        indices.add((short) (base + 3));
    }

    @Override
    public void dispose() {
        for (ChunkMesh[] column : chunks) {
            for (ChunkMesh chunk : column) if (chunk != null && chunk.mesh != null) chunk.mesh.dispose();
        }
    }

    private static final class ChunkMesh {
        private final Mesh mesh;
        private ChunkMesh(Mesh mesh) { this.mesh = mesh; }
    }
}
