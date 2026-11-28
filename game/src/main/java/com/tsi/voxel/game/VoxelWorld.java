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

public final class VoxelWorld implements Disposable {
    public static final int WIDTH = 32;
    public static final int HEIGHT = 32;
    public static final int DEPTH = 32;
    private static final int CHUNK_SIZE = 16;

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
    private final int[][][] blocks = new int[WIDTH][HEIGHT][DEPTH];
    private final ChunkMesh[][] chunks = new ChunkMesh[WIDTH/CHUNK_SIZE][DEPTH/CHUNK_SIZE];

    public VoxelWorld(BlockRegistry registry) {
        this.registry = registry;
        generateTerrain();
        rebuildAllChunks();
    }

    private void generateTerrain() {
        for (int x=0;x<WIDTH;x++) {
            for (int z=0;z<DEPTH;z++) {
                double wave = Math.sin(x*0.32)*1.35 + Math.cos(z*0.27)*1.15
                        + Math.sin((x+z)*0.18)*0.7;
                int surface = MathUtils.clamp(7 + Math.round((float)wave), 4, 11);
                for (int y=0;y<=surface;y++) {
                    int id=y==surface?1:(y>=surface-2?2:3);
                    if (y>=2 && y<surface-3) {
                        int cave=terrainHash(x*734287+y*912931+z*438289);
                        if ((cave&63)<5) continue;
                        int ore=terrainHash(x*19349663+y*83492791+z*297121507);
                        if (y<surface-4 && (ore&255)<5) id=11;
                        else if (y<surface-5 && (ore&511)<4) id=12;
                        else if (y<surface-7 && (ore&1023)<3) id=13;
                    }
                    blocks[x][y][z]=id;
                }
            }
        }
        for (int x=5;x<WIDTH-4;x+=9) {
            for (int z=5;z<DEPTH-4;z+=10) {
                int ground=getTopSolidY(x,z);
                if (ground<1 || x==WIDTH/2 || z==DEPTH/2) continue;
                for (int y=ground+1;y<=Math.min(ground+4,HEIGHT-1);y++) blocks[x][y][z]=5;
                int leafY=Math.min(ground+4,HEIGHT-2);
                for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) for (int dy=0;dy<=2;dy++) {
                    if (Math.abs(dx)+Math.abs(dz)+dy>4) continue;
                    int px=x+dx,py=leafY+dy,pz=z+dz;
                    if (inside(px,py,pz) && blocks[px][py][pz]==0) blocks[px][py][pz]=6;
                }
            }
        }
        int modId=7;
        for (BlockRegistry.BlockType block:registry.all()) {
            if (!block.isModded()) continue;
            int px=14+(modId-7)%4, pz=13+(modId-7)/4;
            int py=Math.min(HEIGHT-1,getTopSolidY(px,pz)+1);
            if (inside(px,py,pz)) blocks[px][py][pz]=modId;
            modId++;
        }
    }

    private static int terrainHash(int value) {
        value^=value>>>16; value*=0x7feb352d;
        value^=value>>>15; value*=0x846ca68b;
        value^=value>>>16;
        return value;
    }

    private boolean inside(int x,int y,int z) {
        return x>=0 && x<WIDTH && y>=0 && y<HEIGHT && z>=0 && z<DEPTH;
    }

    public int getBlock(int x,int y,int z) {
        return inside(x,y,z) ? blocks[x][y][z] : 0;
    }

    public BlockRegistry.BlockType getBlockType(int x,int y,int z) {
        return registry.get(getBlock(x,y,z));
    }

    public boolean isSolid(int x,int y,int z) {
        if (x<0 || x>=WIDTH || z<0 || z>=DEPTH || y<0) return true;
        int id=getBlock(x,y,z);
        BlockRegistry.BlockType type=registry.get(id);
        return id!=0 && (type==null || !"tsi:water".equals(type.getId()));
    }

    public int getTopSolidY(int x,int z) {
        if (x<0 || x>=WIDTH || z<0 || z>=DEPTH) return 0;
        for (int y=HEIGHT-1;y>=0;y--) if (blocks[x][y][z]!=0) return y;
        return 0;
    }

    public void setBlock(int x,int y,int z,int blockId) {
        if (!inside(x,y,z)) return;
        blocks[x][y][z]=blockId;
        rebuildAllChunks();
    }

    public int[] exportBlockData() {
        int[] result=new int[WIDTH*HEIGHT*DEPTH];
        for (int x=0;x<WIDTH;x++) for (int y=0;y<HEIGHT;y++) for (int z=0;z<DEPTH;z++) {
            result[x*HEIGHT*DEPTH + y*DEPTH + z]=blocks[x][y][z];
        }
        return result;
    }

    public void restoreBlockData(int[] data) {
        if (data==null || data.length!=WIDTH*HEIGHT*DEPTH) {
            throw new IllegalArgumentException("Saved block data does not match this world size.");
        }
        for (int x=0;x<WIDTH;x++) for (int y=0;y<HEIGHT;y++) for (int z=0;z<DEPTH;z++) {
            int id=data[x*HEIGHT*DEPTH + y*DEPTH + z];
            blocks[x][y][z]=(registry.get(id)==null) ? 0 : id;
        }
        rebuildAllChunks();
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
        for (ChunkMesh[] column:chunks) for (ChunkMesh chunk:column) {
            if (chunk!=null && chunk.mesh!=null) chunk.mesh.render(shader,GL20.GL_TRIANGLES);
        }
    }

    private void rebuildAllChunks() {
        for (int cx=0;cx<chunks.length;cx++) for (int cz=0;cz<chunks[cx].length;cz++) {
            if (chunks[cx][cz]!=null && chunks[cx][cz].mesh!=null) chunks[cx][cz].mesh.dispose();
            chunks[cx][cz]=buildChunk(cx,cz);
        }
    }

    private ChunkMesh buildChunk(int chunkX,int chunkZ) {
        int startX=chunkX*CHUNK_SIZE, startZ=chunkZ*CHUNK_SIZE;
        FloatArray vertices=new FloatArray();
        ShortArray indices=new ShortArray();
        for (int x=startX;x<startX+CHUNK_SIZE;x++) for (int z=startZ;z<startZ+CHUNK_SIZE;z++) {
            for (int y=0;y<HEIGHT;y++) {
                int blockId=blocks[x][y][z];
                if (blockId==0) continue;
                BlockRegistry.BlockType block=registry.get(blockId);
                if (block==null) continue;
                for (int face=0;face<FACE.length;face++) {
                    int[] normal=NORMAL[face];
                    if (getBlock(x+normal[0],y+normal[1],z+normal[2])!=0) continue;
                    addFace(vertices,indices,x,y,z,face,block.getColor(),SHADE[face],block.getTextureTile(face));
                }
            }
        }
        if (vertices.size==0) return new ChunkMesh(null);
        Mesh mesh=new Mesh(true,vertices.size/9,indices.size,
                new VertexAttribute(VertexAttributes.Usage.Position,3,ShaderProgram.POSITION_ATTRIBUTE),
                new VertexAttribute(VertexAttributes.Usage.ColorUnpacked,4,ShaderProgram.COLOR_ATTRIBUTE),
                new VertexAttribute(VertexAttributes.Usage.TextureCoordinates,2,"a_texCoord0"));
        mesh.setVertices(vertices.toArray());
        mesh.setIndices(indices.toArray());
        return new ChunkMesh(mesh);
    }

    private void addFace(FloatArray vertices,ShortArray indices,int x,int y,int z,
                         int face,com.badlogic.gdx.graphics.Color color,float shade,int tile) {
        short base=(short)(vertices.size/9);
        float u0=tile/(float)VoxelTextureAtlas.TILE_COUNT;
        float u1=(tile+1)/(float)VoxelTextureAtlas.TILE_COUNT;
        float[][] uv={{u0,0f},{u0,1f},{u1,1f},{u1,0f}};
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

    @Override public void dispose() {
        for (ChunkMesh[] column:chunks) for (ChunkMesh chunk:column) {
            if (chunk!=null && chunk.mesh!=null) chunk.mesh.dispose();
        }
    }

    private static final class ChunkMesh {
        private final Mesh mesh;
        private ChunkMesh(Mesh mesh) { this.mesh=mesh; }
    }
}
