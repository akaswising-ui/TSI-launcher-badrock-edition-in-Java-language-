package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.ShortArray;
import com.tsi.bedrock.sdk.ChunkSystems;
import com.tsi.bedrock.sdk.ChunkRegionStorage;
import com.tsi.bedrock.sdk.BlockState;
import com.tsi.bedrock.sdk.BlockStateStore;
import com.tsi.bedrock.sdk.BlockEntityData;
import com.tsi.bedrock.sdk.WorldSystems;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ThreadFactory;

/**
 * Chunk-backed voxel world. Terrain is generated from a stable seed; only player
 * edits are persisted, so exploring does not require serializing every terrain block.
 */
public final class VoxelWorld implements Disposable {
    /** Legacy dimensions used only when importing save versions 1-3. */
    public static final int WIDTH = 32;
    public static final int HEIGHT = 32;
    public static final int DEPTH = 32;
    public static final int SEA_LEVEL = ChunkSystems.SEA_LEVEL;
    public static final int MIN_Y = ChunkSystems.MIN_Y;
    public static final int MAX_Y = ChunkSystems.MAX_Y;
    public static final int WORLD_HEIGHT = ChunkSystems.WORLD_HEIGHT;
    public static final int WORLD_BORDER = 30_000_000;
    public static final int DEFAULT_SPAWN_X = 16;
    public static final int DEFAULT_SPAWN_Z = 16;
    public static final long DEFAULT_SEED = 0x545349564F58454CL;
    private static final int STREAM_RADIUS = 2;
    private static final int SECTION_HEIGHT = 16;
    private static final float[][][] FACE = {
        {{0,0,0},{0,1,0},{1,1,0},{1,0,0}},
        {{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
        {{0,1,0},{0,1,1},{1,1,1},{1,1,0}},
        {{0,0,0},{1,0,0},{1,0,1},{0,0,1}},
        {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},
        {{1,0,0},{1,1,0},{1,1,1},{1,0,1}}
    };
    private static final int[][] NORMAL = {
        {0,0,-1},{0,0,1},{0,1,0},{0,-1,0},{-1,0,0},{1,0,0}
    };
    private static final float[] SHADE = {0.82f,0.90f,1f,0.55f,0.72f,0.78f};

    public static final class RayHit {
        public final int x, y, z;
        public final int previousX, previousY, previousZ;
        private RayHit(int x,int y,int z,int px,int py,int pz) {
            this.x=x; this.y=y; this.z=z;
            previousX=px; previousY=py; previousZ=pz;
        }
    }

    private final BlockRegistry registry;
    private final WorldSystems.Dimension dimension;
    private final long seed;
    private final ChunkSystems.Generator generator;
    private final ChunkSystems.ChunkManager chunkManager;
    private final BlockStateStore blockData=new BlockStateStore();
    private final Map<ChunkSystems.ChunkPos, List<Mesh>> meshes = new LinkedHashMap<>();
    private final Set<ChunkSystems.ChunkPos> dirtyChunks = new HashSet<>();
    private final ExecutorService generationWorkers;
    private final Set<ChunkSystems.ChunkPos> pendingGeneration = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<ChunkSystems.Chunk> completedGeneration = new ConcurrentLinkedQueue<>();
    private volatile boolean disposed;
    private int streamedChunkX = Integer.MIN_VALUE;
    private int streamedChunkZ = Integer.MIN_VALUE;

    public VoxelWorld(BlockRegistry registry) {
        this(registry, WorldSystems.Dimension.OVERWORLD, DEFAULT_SEED);
    }

    public VoxelWorld(BlockRegistry registry, WorldSystems.Dimension dimension) {
        this(registry, dimension, DEFAULT_SEED);
    }

    public VoxelWorld(BlockRegistry registry, WorldSystems.Dimension dimension, long seed) {
        if (registry == null || dimension == null) {
            throw new IllegalArgumentException("Registry and dimension are required.");
        }
        this.registry = registry;
        this.dimension = dimension;
        this.seed = seed;
        this.generator = new ChunkSystems.Generator(seed, dimension, registry::getNumericId);
        this.chunkManager = new ChunkSystems.ChunkManager(generator, STREAM_RADIUS);
        ThreadFactory factory=task -> {
            Thread thread=new Thread(task,"tsi-chunk-generator");
            thread.setDaemon(true);
            return thread;
        };
        this.generationWorkers=new ThreadPoolExecutor(2,2,0L,TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(64),factory,new ThreadPoolExecutor.AbortPolicy());
        streamAround(DEFAULT_SPAWN_X, DEFAULT_SPAWN_Z);
    }

    public WorldSystems.Dimension getDimension() { return dimension; }
    public long getSeed() { return seed; }
    public int getLoadedChunkCount() { return chunkManager.getLoadedChunkCount(); }

    /**
     * Keeps the center chunk ready for collision and schedules the surrounding
     * 5x5 area on two daemon workers. Completed CPU chunks are installed and meshed
     * on the render thread, so OpenGL objects are never created by worker threads.
     */
    public void streamAround(int blockX, int blockZ) {
        if(disposed) return;
        drainCompletedGeneration();
        ChunkSystems.ChunkPos center=ChunkSystems.ChunkPos.fromBlock(blockX,blockZ);
        boolean moved=center.x!=streamedChunkX || center.z!=streamedChunkZ;
        if(!moved) return;
        streamedChunkX=center.x;
        streamedChunkZ=center.z;

        Set<ChunkSystems.ChunkPos> previouslyLoaded=new HashSet<>();
        for(ChunkSystems.Chunk chunk:chunkManager.getLoadedChunks()) {
            previouslyLoaded.add(chunk.getPosition());
        }
        // The center is generated synchronously to avoid a collision hole at the player.
        chunkManager.getChunk(center);
        chunkManager.unloadOutside(center,STREAM_RADIUS+1);

        for(int dx=-STREAM_RADIUS;dx<=STREAM_RADIUS;dx++) {
            for(int dz=-STREAM_RADIUS;dz<=STREAM_RADIUS;dz++) {
                ChunkSystems.ChunkPos position=new ChunkSystems.ChunkPos(center.x+dx,center.z+dz);
                if(position.equals(center) || chunkManager.isLoaded(position)
                        || !pendingGeneration.add(position)) continue;
                try {
                    generationWorkers.execute(() -> {
                        try {
                            ChunkSystems.Chunk generated=generator.generate(position);
                            if(!disposed) completedGeneration.add(generated);
                        } catch(RuntimeException generationFailure) {
                            pendingGeneration.remove(position);
                        } finally {
                            if(disposed) pendingGeneration.remove(position);
                        }
                    });
                } catch(RejectedExecutionException queueFull) {
                    pendingGeneration.remove(position);
                }
            }
        }
        markNewChunkNeighbors(previouslyLoaded,center);
        drainCompletedGeneration();
        refreshMeshes();
    }

    /** Number of chunks whose terrain generation is currently queued or running. */
    public int getPendingChunkGenerationCount() { return pendingGeneration.size(); }

    private void drainCompletedGeneration() {
        boolean installedAny=false;
        ChunkSystems.Chunk generated;
        while((generated=completedGeneration.poll())!=null) {
            ChunkSystems.ChunkPos position=generated.getPosition();
            pendingGeneration.remove(position);
            if(disposed || Math.abs(position.x-streamedChunkX)>STREAM_RADIUS+1
                    || Math.abs(position.z-streamedChunkZ)>STREAM_RADIUS+1) continue;
            if(chunkManager.installGeneratedChunk(generated)) {
                dirtyChunks.add(position);
                ChunkSystems.ChunkPos[] neighbors={
                        new ChunkSystems.ChunkPos(position.x-1,position.z),
                        new ChunkSystems.ChunkPos(position.x+1,position.z),
                        new ChunkSystems.ChunkPos(position.x,position.z-1),
                        new ChunkSystems.ChunkPos(position.x,position.z+1)
                };
                for(ChunkSystems.ChunkPos neighbor:neighbors) {
                    if(chunkManager.isLoaded(neighbor)) dirtyChunks.add(neighbor);
                }
                installedAny=true;
            }
        }
        if(installedAny) refreshMeshes();
    }

    private void markNewChunkNeighbors(Set<ChunkSystems.ChunkPos> previous,
                                       ChunkSystems.ChunkPos center) {
        for(ChunkSystems.Chunk chunk:chunkManager.getLoadedChunks()) {
            ChunkSystems.ChunkPos position=chunk.getPosition();
            if(previous.contains(position)) continue;
            ChunkSystems.ChunkPos[] neighbors={
                    new ChunkSystems.ChunkPos(position.x-1,position.z),
                    new ChunkSystems.ChunkPos(position.x+1,position.z),
                    new ChunkSystems.ChunkPos(position.x,position.z-1),
                    new ChunkSystems.ChunkPos(position.x,position.z+1)
            };
            for(ChunkSystems.ChunkPos neighbor:neighbors) {
                if(previous.contains(neighbor)) dirtyChunks.add(neighbor);
            }
        }
    }

    /** Persists all sparse edits into compressed per-region files. */
    public String saveRegionEdits(File worldDirectory) throws IOException {
        return ChunkRegionStorage.save(worldDirectory,exportChunkEdits());
    }

    /** Restores sparse edits from the last committed region snapshot. */
    public void restoreRegionEdits(File worldDirectory) throws IOException {
        restoreChunkEdits(ChunkRegionStorage.load(worldDirectory));
    }

    public int getBlock(int x,int y,int z) {
        if (y < MIN_Y || y > MAX_Y || Math.abs((long)x) > 30_000_000L
                || Math.abs((long)z) > 30_000_000L) return 0;
        return chunkManager.getBlock(x,y,z);
    }

    public BlockRegistry.BlockType getBlockType(int x,int y,int z) {
        return registry.get(getBlock(x,y,z));
    }

    public BlockState getBlockState(int x,int y,int z) {
        int numericId=getBlock(x,y,z);
        BlockRegistry.BlockType type=registry.get(numericId);
        return blockData.getState(x,y,z,type==null?"tsi:air":type.getId());
    }

    public void setBlockState(int x,int y,int z,BlockState state) {
        if(state==null) throw new IllegalArgumentException("Block state is required.");
        int numericId=registry.getNumericId(state.getBlockId());
        if(numericId<=0) throw new IllegalArgumentException("Block state references an unknown block ID.");
        if(getBlock(x,y,z)!=numericId) setBlock(x,y,z,numericId);
        blockData.setState(x,y,z,state);
    }

    public void setBlockEntity(int x,int y,int z,BlockEntityData entity) {
        blockData.putBlockEntity(x,y,z,entity);
    }

    public BlockEntityData getBlockEntity(int x,int y,int z) {
        return blockData.getBlockEntity(x,y,z);
    }

    public List<BlockStateStore.StateRecord> exportBlockStates() {
        return blockData.exportStates();
    }

    public List<BlockEntityData.Record> exportBlockEntities() {
        return blockData.exportBlockEntities();
    }

    public void restoreWorldData(List<BlockStateStore.StateRecord> states,
                                 List<BlockEntityData.Record> entities) {
        blockData.restore(states,entities);
    }

    public boolean isSolid(int x,int y,int z) {
        if (y < MIN_Y) return true;
        if (y > MAX_Y || Math.abs((long)x) > 30_000_000L
                || Math.abs((long)z) > 30_000_000L) return false;
        int id = getBlock(x,y,z);
        if (id == 0) return false;
        BlockRegistry.BlockType type = registry.get(id);
        return type == null || (!type.isFluid() && !type.isTransparent());
    }

    public int getTopSolidY(int x,int z) {
        for (int y=MAX_Y;y>=MIN_Y;y--) if (isSolid(x,y,z)) return y;
        return MIN_Y;
    }

    public WorldSystems.Biome getBiome(int x,int z) {
        ChunkSystems.Chunk chunk = chunkManager.getChunk(ChunkSystems.ChunkPos.fromBlock(x,z));
        return chunk.getBiome(Math.floorMod(x,ChunkSystems.CHUNK_SIZE),
                Math.floorMod(z,ChunkSystems.CHUNK_SIZE));
    }

    public void setBlock(int x,int y,int z,int blockId) {
        if (y < MIN_Y || y > MAX_Y || blockId < 0
                || Math.abs((long)x) > 30_000_000L || Math.abs((long)z) > 30_000_000L) return;
        if (blockId != 0 && registry.get(blockId) == null) return;
        int oldBlock=chunkManager.getBlock(x,y,z);
        chunkManager.setBlock(x,y,z,blockId);
        if(oldBlock!=blockId) blockData.removeBlock(x,y,z);
        int chunkX = Math.floorDiv(x,ChunkSystems.CHUNK_SIZE);
        int chunkZ = Math.floorDiv(z,ChunkSystems.CHUNK_SIZE);
        markDirty(chunkX,chunkZ);
        if (Math.floorMod(x,ChunkSystems.CHUNK_SIZE)==0) markDirty(chunkX-1,chunkZ);
        if (Math.floorMod(x,ChunkSystems.CHUNK_SIZE)==ChunkSystems.CHUNK_SIZE-1) markDirty(chunkX+1,chunkZ);
        if (Math.floorMod(z,ChunkSystems.CHUNK_SIZE)==0) markDirty(chunkX,chunkZ-1);
        if (Math.floorMod(z,ChunkSystems.CHUNK_SIZE)==ChunkSystems.CHUNK_SIZE-1) markDirty(chunkX,chunkZ+1);
        refreshMeshes();
    }

    public List<ChunkSystems.BlockEdit> exportChunkEdits() {
        return chunkManager.exportEdits();
    }

    public void restoreChunkEdits(List<ChunkSystems.BlockEdit> edits) {
        chunkManager.restoreEdits(edits);
        for (ChunkSystems.ChunkPos position : currentLoadedPositions()) dirtyChunks.add(position);
        refreshMeshes();
    }

    /** Legacy 32-cube export retained for migration tests and old tooling. */
    public int[] exportBlockData() {
        int[] result = new int[WIDTH*HEIGHT*DEPTH];
        for (int x=0;x<WIDTH;x++) for (int y=0;y<HEIGHT;y++) for (int z=0;z<DEPTH;z++) {
            result[x*HEIGHT*DEPTH+y*DEPTH+z] = getBlock(x,y,z);
        }
        return result;
    }

    /** Imports a version 1-3 save into the matching positive-coordinate region. */
    public void restoreBlockData(int[] data) {
        if (data == null || data.length != WIDTH*HEIGHT*DEPTH) {
            throw new IllegalArgumentException("Legacy saved block data does not match its dimensions.");
        }
        List<ChunkSystems.BlockEdit> edits = new ArrayList<>(data.length);
        for (int x=0;x<WIDTH;x++) for (int y=0;y<HEIGHT;y++) for (int z=0;z<DEPTH;z++) {
            int id = data[x*HEIGHT*DEPTH+y*DEPTH+z];
            if (id < 0) id = 0;
            if (id != 0 && registry.get(id) == null) id = 0;
            edits.add(new ChunkSystems.BlockEdit(x,y,z,id));
        }
        restoreChunkEdits(edits);
    }

    public RayHit raycast(Vector3 origin, Vector3 direction, float reach) {
        int oldX=MathUtils.floor(origin.x), oldY=MathUtils.floor(origin.y), oldZ=MathUtils.floor(origin.z);
        Vector3 point=new Vector3();
        for (float distance=0.08f;distance<=reach;distance+=0.08f) {
            point.set(origin).mulAdd(direction,distance);
            int x=MathUtils.floor(point.x), y=MathUtils.floor(point.y), z=MathUtils.floor(point.z);
            if (getBlock(x,y,z)!=0) return new RayHit(x,y,z,oldX,oldY,oldZ);
            oldX=x; oldY=y; oldZ=z;
        }
        return null;
    }

    public void render(ShaderProgram shader) {
        drainCompletedGeneration();
        for (List<Mesh> chunkMeshes : meshes.values()) {
            for (Mesh mesh : chunkMeshes) mesh.render(shader,GL20.GL_TRIANGLES);
        }
    }

    private void markDirty(int chunkX,int chunkZ) {
        ChunkSystems.ChunkPos position = new ChunkSystems.ChunkPos(chunkX,chunkZ);
        for (ChunkSystems.Chunk loaded : chunkManager.getLoadedChunks()) {
            if (loaded.getPosition().equals(position)) {
                dirtyChunks.add(position);
                return;
            }
        }
    }

    private List<ChunkSystems.ChunkPos> currentLoadedPositions() {
        List<ChunkSystems.ChunkPos> positions = new ArrayList<>();
        for (ChunkSystems.Chunk chunk : chunkManager.getLoadedChunks()) {
            positions.add(chunk.getPosition());
        }
        return positions;
    }

    private void refreshMeshes() {
        Set<ChunkSystems.ChunkPos> live = new HashSet<>();
        for (ChunkSystems.Chunk chunk : chunkManager.getLoadedChunks()) {
            ChunkSystems.ChunkPos position = chunk.getPosition();
            live.add(position);
            if (!meshes.containsKey(position) || dirtyChunks.contains(position)) {
                disposeMeshes(meshes.remove(position));
                meshes.put(position, buildChunkMeshes(chunk));
            }
        }
        Iterator<Map.Entry<ChunkSystems.ChunkPos,List<Mesh>>> iterator = meshes.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<ChunkSystems.ChunkPos,List<Mesh>> entry = iterator.next();
            if (!live.contains(entry.getKey())) {
                disposeMeshes(entry.getValue());
                iterator.remove();
            }
        }
        dirtyChunks.clear();
    }

    private List<Mesh> buildChunkMeshes(ChunkSystems.Chunk chunk) {
        List<Mesh> result = new ArrayList<>();
        int originX = chunk.getPosition().x*ChunkSystems.CHUNK_SIZE;
        int originZ = chunk.getPosition().z*ChunkSystems.CHUNK_SIZE;
        for (int section = 0; section < WORLD_HEIGHT/SECTION_HEIGHT; section++) {
            int minY = MIN_Y+section*SECTION_HEIGHT;
            int maxY = minY+SECTION_HEIGHT;
            FloatArray vertices = new FloatArray();
            ShortArray indices = new ShortArray();
            for (int x=0;x<ChunkSystems.CHUNK_SIZE;x++) {
                for (int z=0;z<ChunkSystems.CHUNK_SIZE;z++) {
                    for (int y=minY;y<maxY;y++) {
                        int blockId = chunk.getBlock(x,y,z);
                        if (blockId==0) continue;
                        BlockRegistry.BlockType block = registry.get(blockId);
                        if (block==null) continue;
                        int worldX=originX+x, worldZ=originZ+z;
                        for (int face=0;face<FACE.length;face++) {
                            int[] normal=NORMAL[face];
                            int neighborId=chunkManager.getBlockIfLoaded(
                                    worldX+normal[0],y+normal[1],worldZ+normal[2]);
                            BlockRegistry.BlockType neighbor=registry.get(neighborId);
                            if (neighborId!=0) {
                                if (block.isFluid()) continue;
                                if (neighbor==null || (!neighbor.isFluid() && !neighbor.isTransparent())) continue;
                            }
                            if (vertices.size/9+4>60000) {
                                Mesh mesh=createMesh(vertices,indices);
                                if (mesh!=null) result.add(mesh);
                                vertices.clear();
                                indices.clear();
                            }
                            addFace(vertices,indices,worldX,y,worldZ,face,
                                    block.getColor(),SHADE[face],block.getTextureTile(face));
                        }
                    }
                }
            }
            Mesh mesh=createMesh(vertices,indices);
            if (mesh!=null) result.add(mesh);
        }
        return result;
    }

    private static Mesh createMesh(FloatArray vertices,ShortArray indices) {
        if (vertices.size==0 || indices.size==0) return null;
        Mesh mesh=new Mesh(true,vertices.size/9,indices.size,
                new VertexAttribute(VertexAttributes.Usage.Position,3,ShaderProgram.POSITION_ATTRIBUTE),
                new VertexAttribute(VertexAttributes.Usage.ColorUnpacked,4,ShaderProgram.COLOR_ATTRIBUTE),
                new VertexAttribute(VertexAttributes.Usage.TextureCoordinates,2,"a_texCoord0"));
        mesh.setVertices(vertices.toArray());
        mesh.setIndices(indices.toArray());
        return mesh;
    }

    private void addFace(FloatArray vertices,ShortArray indices,int x,int y,int z,
                         int face,com.badlogic.gdx.graphics.Color color,float shade,int tile) {
        short base=(short)(vertices.size/9);
        int safeTile=Math.max(0,Math.min(VoxelTextureAtlas.TILE_COUNT-1,tile));
        float u0=(safeTile%VoxelTextureAtlas.TILES_PER_ROW)/(float)VoxelTextureAtlas.TILES_PER_ROW;
        float u1=u0+1f/VoxelTextureAtlas.TILES_PER_ROW;
        float v0=(safeTile/VoxelTextureAtlas.TILES_PER_ROW)/(float)VoxelTextureAtlas.TILE_ROWS;
        float v1=v0+1f/VoxelTextureAtlas.TILE_ROWS;
        float[][] uv={{u0,v0},{u0,v1},{u1,v1},{u1,v0}};
        for (int corner=0;corner<4;corner++) {
            float[] point=FACE[face][corner];
            vertices.add(x+point[0]); vertices.add(y+point[1]); vertices.add(z+point[2]);
            vertices.add(color.r*shade); vertices.add(color.g*shade);
            vertices.add(color.b*shade); vertices.add(color.a);
            vertices.add(uv[corner][0]); vertices.add(uv[corner][1]);
        }
        indices.add(base); indices.add((short)(base+1)); indices.add((short)(base+2));
        indices.add(base); indices.add((short)(base+2)); indices.add((short)(base+3));
    }

    private static void disposeMeshes(List<Mesh> list) {
        if (list==null) return;
        for (Mesh mesh:list) if (mesh!=null) mesh.dispose();
    }

    @Override public void dispose() {
        disposed=true;
        generationWorkers.shutdownNow();
        pendingGeneration.clear();
        completedGeneration.clear();
        for (List<Mesh> list:meshes.values()) disposeMeshes(list);
        meshes.clear();
        dirtyChunks.clear();
    }
}
