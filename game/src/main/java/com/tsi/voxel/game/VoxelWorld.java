package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.Color;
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
import com.tsi.bedrock.sdk.WorldSystems;

public final class VoxelWorld implements Disposable {
    public static final int WIDTH = 32;
    public static final int HEIGHT = 32;
    public static final int DEPTH = 32;
    public static final int SEA_LEVEL = WorldSystems.DEFAULT_SEA_LEVEL;
    public static final long DEFAULT_SEED = 0x545349564F58454CL;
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
    private final WorldSystems.Dimension dimension;
    private final int[][][] blocks = new int[WIDTH][HEIGHT][DEPTH];
    private final ChunkMesh[][] chunks = new ChunkMesh[WIDTH/CHUNK_SIZE][DEPTH/CHUNK_SIZE];

    public VoxelWorld(BlockRegistry registry) {
        this(registry, WorldSystems.Dimension.OVERWORLD);
    }

    public VoxelWorld(BlockRegistry registry, WorldSystems.Dimension dimension) {
        if (registry == null || dimension == null) throw new IllegalArgumentException("Registry and dimension are required.");
        this.registry = registry;
        this.dimension = dimension;
        if (dimension == WorldSystems.Dimension.OVERWORLD) generateTerrain();
        else generateDimensionTerrain();
        rebuildAllChunks();
    }

    public WorldSystems.Dimension getDimension() { return dimension; }

    private void generateDimensionTerrain() {
        if (dimension == WorldSystems.Dimension.NETHER) generateNetherTerrain();
        else generateEndTerrain();
    }

    private void generateNetherTerrain() {
        int bedrock=registry.getNumericId("tsi:bedrock");
        int netherrack=registry.getNumericId("tsi:netherrack");
        int quartz=registry.getNumericId("tsi:quartz_ore");
        int lava=registry.getNumericId("tsi:lava");
        int soulSand=registry.getNumericId("tsi:soul_sand");
        int glowstone=registry.getNumericId("tsi:glowstone");
        for (int x=0;x<WIDTH;x++) for (int z=0;z<DEPTH;z++) {
            blocks[x][0][z]=bedrock;
            for (int y=1;y<HEIGHT-4;y++) {
                int hash=terrainHash(x*19349663+y*83492791+z*297121507);
                if (y>3 && y<HEIGHT-7 && WorldSystems.isCave(DEFAULT_SEED^0x4E45544845524CL,x,y,z,HEIGHT-2)) {
                    continue;
                }
                int id=netherrack;
                if (y>5 && (hash&255)<7) id=quartz;
                if (y==3 && (hash&31)<5) id=lava;
                if (y==2 && (hash&127)<4) id=soulSand;
                if (y==HEIGHT-8 && (hash&63)<4) id=glowstone;
                blocks[x][y][z]=id;
            }
        }
        generateNetherStructures();
    }

    private void generateEndTerrain() {
        int endStone=registry.getNumericId("tsi:end_stone");
        int obsidian=registry.getNumericId("tsi:obsidian");
        int[][] centers={{16,16,10},{4,6,4},{27,5,4},{5,27,3},{28,27,4}};
        for (int x=0;x<WIDTH;x++) for (int z=0;z<DEPTH;z++) {
            for (int[] center:centers) {
                int dx=x-center[0],dz=z-center[1];
                int distanceSquared=dx*dx+dz*dz;
                if (distanceSquared>center[2]*center[2]) continue;
                int variation=terrainHash(x*73+z*193)&3;
                int surface=12+variation-(distanceSquared>center[2]*center[2]*3/4?2:0);
                for (int y=5;y<=surface;y++) blocks[x][y][z]=endStone;
            }
        }
        int[][] pillars={{10,10},{22,10},{10,22},{22,22}};
        for (int[] pillar:pillars) {
            int x=pillar[0],z=pillar[1];
            int ground=blocks[x][13][z]==0?12:13;
            for (int y=ground+1;y<Math.min(HEIGHT-4,ground+8);y++) blocks[x][y][z]=obsidian;
        }
        generateEndStructures();
    }

    private void generateTerrain() {
        int grass = registry.getNumericId("tsi:grass");
        int dirt = registry.getNumericId("tsi:dirt");
        int stone = registry.getNumericId("tsi:stone");
        int water = registry.getNumericId("tsi:water");
        int coal = registry.getNumericId("tsi:coal_ore");
        int iron = registry.getNumericId("tsi:iron_ore");
        int gold = registry.getNumericId("tsi:gold_ore");
        int redstone = registry.getNumericId("tsi:redstone_ore");
        int lapis = registry.getNumericId("tsi:lapis_ore");
        int diamond = registry.getNumericId("tsi:diamond_ore");
        int emerald = registry.getNumericId("tsi:emerald_ore");

        for (int x=0;x<WIDTH;x++) {
            for (int z=0;z<DEPTH;z++) {
                WorldSystems.TerrainColumn column = WorldSystems.sampleColumn(
                        DEFAULT_SEED,x,z,HEIGHT,SEA_LEVEL);
                int surface = column.getSurfaceY();
                int top = registry.getNumericId(column.getTopBlock());
                int filler = registry.getNumericId(column.getFillerBlock());
                for (int y=0;y<=surface;y++) {
                    if (WorldSystems.isCave(DEFAULT_SEED,x,y,z,surface)) continue;
                    int id;
                    if (y==surface) id=top==0?grass:top;
                    else if (y>=surface-2) id=filler==0?dirt:filler;
                    else id=stone;

                    if (y<surface-4) {
                        int ore=terrainHash(x*19349663+y*83492791+z*297121507);
                        if (y<5 && (ore&1023)<5) id=diamond;
                        else if (y<8 && (ore&2047)<4) id=emerald;
                        else if (y<10 && (ore&511)<7) id=redstone;
                        else if (y<13 && (ore&511)<5) id=lapis;
                        else if (y<surface-6 && (ore&255)<5) id=gold;
                        else if (y<surface-3 && (ore&127)<7) id=iron;
                        else if ((ore&63)<5) id=coal;
                    }
                    blocks[x][y][z]=id;
                }
                if (surface<SEA_LEVEL) {
                    for (int y=surface+1;y<=SEA_LEVEL && y<HEIGHT;y++) blocks[x][y][z]=water;
                }
            }
        }

        generateVegetation();
        generateStructures();
    }

    private void generateVegetation() {
        int wood=registry.getNumericId("tsi:wood");
        int leaves=registry.getNumericId("tsi:leaves");
        for (int x=4;x<WIDTH-3;x+=7) {
            for (int z=4;z<DEPTH-3;z+=8) {
                WorldSystems.TerrainColumn column=WorldSystems.sampleColumn(
                        DEFAULT_SEED,x,z,HEIGHT,SEA_LEVEL);
                if (!column.hasTrees() || column.isUnderwater()) continue;
                if ((terrainHash(x*31+z*97)&3)==0) continue;
                int ground=column.getSurfaceY();
                int trunkHeight=3+(terrainHash(x*173+z*311)&1);
                if (ground+trunkHeight+2>=HEIGHT) continue;
                for (int y=ground+1;y<=ground+trunkHeight;y++) blocks[x][y][z]=wood;
                int leafY=ground+trunkHeight-1;
                for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) for (int dy=0;dy<=2;dy++) {
                    if (Math.abs(dx)+Math.abs(dz)+dy>4) continue;
                    int px=x+dx,py=leafY+dy,pz=z+dz;
                    if (inside(px,py,pz) && blocks[px][py][pz]==0) blocks[px][py][pz]=leaves;
                }
            }
        }
    }

    private void generateStructures() {
        for(WorldSystems.Structure structure:WorldSystems.generateDimensionStructures(
                DEFAULT_SEED,WIDTH,DEPTH,HEIGHT,WorldSystems.Dimension.OVERWORLD)) {
            int x=structure.getX(),z=structure.getZ(),y=structure.getY();
            switch(structure.getType()) {
                case VILLAGE: placeVillage(x,z,y); break;
                case DESERT_TEMPLE: placeDesertRuin(x,z,y); break;
                case OCEAN_RUIN: placeOceanRuin(x,z,y); break;
                case RUINED_PORTAL: placePortalRuin(x,z,y); break;
                case MINESHAFT: placeMineSupport(x,z,y); break;
                case STRONGHOLD: placeStronghold(x,z,y); break;
                case IGLOO: placeIgloo(x,z,y); break;
                case WITCH_HUT: placeWitchHut(x,z,y); break;
                case SHIPWRECK: placeShipwreck(x,z,y); break;
                case OCEAN_MONUMENT: placeOceanMonument(x,z,y); break;
                case MANSION: placeMansion(x,z,y); break;
                case CORAL_REEF: placeCoralReef(x,z,y); break;
                case TRIAL_CHAMBERS: placeTrialChamber(x,z,y); break;
                default: break;
            }
        }
    }

    private void placeStronghold(int x,int z,int surfaceY) {
        int brick=registry.getNumericId("tsi:stone_bricks");
        int cracked=registry.getNumericId("tsi:cracked_stone_bricks");
        int floor=Math.max(2,surfaceY-7);
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            setGeneratedBlock(x+dx,floor,z+dz,brick);
            if(Math.abs(dx)==3||Math.abs(dz)==3) {
                for(int dy=1;dy<=3;dy++) setGeneratedBlock(x+dx,floor+dy,z+dz,
                        ((dx+dz+dy)&3)==0?cracked:brick);
            }
        }
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            setGeneratedBlock(x+dx,floor+1,z+dz,0);
        }
        int portal=registry.getNumericId("tsi:end_portal_frame");
        setGeneratedBlock(x-1,floor+1,z,portal);
        setGeneratedBlock(x+1,floor+1,z,portal);
        setGeneratedBlock(x,floor+1,z-1,portal);
        setGeneratedBlock(x,floor+1,z+1,portal);
    }

    private void placeIgloo(int x,int z,int y) {
        int snow=registry.getNumericId("tsi:snow_block");
        int ice=registry.getNumericId("tsi:packed_ice");
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            int radius=Math.abs(dx)+Math.abs(dz);
            setGeneratedBlock(x+dx,y+1,z+dz,radius<=3?snow:ice);
            if(radius<=3) setGeneratedBlock(x+dx,y+2,z+dz,snow);
        }
        setGeneratedBlock(x,y+2,z,0);
        setGeneratedBlock(x,y+1,z+2,0);
    }

    private void placeWitchHut(int x,int z,int y) {
        int wood=registry.getNumericId("tsi:wood");
        int planks=registry.getNumericId("tsi:dark_oak_planks");
        int roof=registry.getNumericId("tsi:dark_oak_stairs");
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            setGeneratedBlock(x+dx,y-2,z+dz,wood);
            setGeneratedBlock(x+dx,y+1,z+dz,planks);
            if(Math.abs(dx)==2||Math.abs(dz)==2) {
                for(int dy=2;dy<=3;dy++) setGeneratedBlock(x+dx,y+dy,z+dz,planks);
            }
        }
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            setGeneratedBlock(x+dx,y+4,z+dz,roof);
        }
        setGeneratedBlock(x,y+2,z+2,0);
    }

    private void placeShipwreck(int x,int z,int y) {
        int plank=registry.getNumericId("tsi:oak_planks");
        int log=registry.getNumericId("tsi:oak_log");
        for(int dx=-3;dx<=3;dx++) for(int dz=-1;dz<=1;dz++) {
            setGeneratedBlock(x+dx,y+1,z+dz,plank);
            if(Math.abs(dx)==3||Math.abs(dz)==1) setGeneratedBlock(x+dx,y+2,z+dz,plank);
        }
        for(int dy=2;dy<=5;dy++) setGeneratedBlock(x,y+dy,z,log);
        setGeneratedBlock(x-3,y+2,z,0);
        setGeneratedBlock(x+3,y+2,z,0);
    }

    private void placeOceanMonument(int x,int z,int y) {
        int prismarine=registry.getNumericId("tsi:prismarine");
        int dark=registry.getNumericId("tsi:dark_prismarine");
        int seaLantern=registry.getNumericId("tsi:sea_lantern");
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            setGeneratedBlock(x+dx,y+1,z+dz,prismarine);
            if(Math.abs(dx)==3||Math.abs(dz)==3) {
                for(int dy=2;dy<=5;dy++) setGeneratedBlock(x+dx,y+dy,z+dz,dark);
            }
        }
        setGeneratedBlock(x,y+3,z,seaLantern);
        setGeneratedBlock(x,y+5,z,seaLantern);
    }

    private void placeMansion(int x,int z,int y) {
        int wall=registry.getNumericId("tsi:dark_oak_planks");
        int glass=registry.getNumericId("tsi:glass");
        int log=registry.getNumericId("tsi:dark_oak_log");
        for(int dx=-4;dx<=4;dx++) for(int dz=-3;dz<=3;dz++) {
            setGeneratedBlock(x+dx,y+1,z+dz,wall);
            if(Math.abs(dx)==4||Math.abs(dz)==3) {
                for(int dy=2;dy<=5;dy++) {
                    int id=(dy==3&&Math.abs(dx)==4)?glass:wall;
                    setGeneratedBlock(x+dx,y+dy,z+dz,id);
                }
            }
        }
        for(int dy=2;dy<=6;dy++) {
            setGeneratedBlock(x-4,y+dy,z-3,log);
            setGeneratedBlock(x+4,y+dy,z+3,log);
        }
        setGeneratedBlock(x,y+2,z-3,0);
    }

    private void placeCoralReef(int x,int z,int y) {
        int[] coral={registry.getNumericId("tsi:tube_coral_block"),
                registry.getNumericId("tsi:brain_coral_block"),
                registry.getNumericId("tsi:bubble_coral_block"),
                registry.getNumericId("tsi:fire_coral_block"),
                registry.getNumericId("tsi:horn_coral_block")};
        for(int i=0;i<13;i++) {
            int dx=((i*7)%7)-3,dz=((i*5)%7)-3;
            int px=x+dx,pz=z+dz;
            if(inside(px,y+1,pz)) setGeneratedBlock(px,y+1,pz,coral[i%coral.length]);
            if(i%3==0) setGeneratedBlock(px,y+2,pz,registry.getNumericId("tsi:sea_pickle"));
        }
    }

    private void placeTrialChamber(int x,int z,int y) {
        int tuff=registry.getNumericId("tsi:tuff_bricks");
        int copper=registry.getNumericId("tsi:copper_block");
        int spawner=registry.getNumericId("tsi:trial_spawner");
        int floor=Math.max(2,y-8);
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            setGeneratedBlock(x+dx,floor,z+dz,tuff);
            if(Math.abs(dx)==3||Math.abs(dz)==3) {
                for(int dy=1;dy<=4;dy++) setGeneratedBlock(x+dx,floor+dy,z+dz,tuff);
            }
        }
        setGeneratedBlock(x,floor+1,z,spawner);
        setGeneratedBlock(x-2,floor+2,z,copper);
        setGeneratedBlock(x+2,floor+2,z,copper);
    }

    private void generateNetherStructures() {
        for(WorldSystems.Structure structure:WorldSystems.generateDimensionStructures(
                DEFAULT_SEED,WIDTH,DEPTH,HEIGHT,WorldSystems.Dimension.NETHER)) {
            if(structure.getType()==WorldSystems.StructureType.NETHER_FORTRESS) {
                placeNetherFortress(structure.getX(),structure.getZ(),structure.getY());
            } else if(structure.getType()==WorldSystems.StructureType.BASTION) {
                placeBastion(structure.getX(),structure.getZ(),structure.getY());
            }
        }
    }

    private void placeNetherFortress(int x,int z,int y) {
        int brick=registry.getNumericId("tsi:nether_bricks");
        int fence=registry.getNumericId("tsi:nether_brick_fence");
        for(int dx=-4;dx<=4;dx++) for(int dz=-2;dz<=2;dz++) {
            setGeneratedBlock(x+dx,y,z+dz,brick);
            if(Math.abs(dx)==4||Math.abs(dz)==2) {
                for(int dy=1;dy<=4;dy++) setGeneratedBlock(x+dx,y+dy,z+dz,brick);
            }
        }
        for(int dx=-3;dx<=3;dx+=6) for(int dy=2;dy<=4;dy++) {
            setGeneratedBlock(x+dx,y+dy,z-2,fence);
            setGeneratedBlock(x+dx,y+dy,z+2,fence);
        }
        setGeneratedBlock(x,y+1,z,0);
        setGeneratedBlock(x,y+2,z,0);
    }

    private void placeBastion(int x,int z,int y) {
        int blackstone=registry.getNumericId("tsi:polished_blackstone_bricks");
        int gold=registry.getNumericId("tsi:gold_block");
        for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
            setGeneratedBlock(x+dx,y,z+dz,blackstone);
            if(Math.abs(dx)==3||Math.abs(dz)==3) {
                for(int dy=1;dy<=4;dy++) setGeneratedBlock(x+dx,y+dy,z+dz,blackstone);
            }
        }
        setGeneratedBlock(x,y+1,z,gold);
        setGeneratedBlock(x,y+2,z,gold);
    }

    private void generateEndStructures() {
        for(WorldSystems.Structure structure:WorldSystems.generateDimensionStructures(
                DEFAULT_SEED,WIDTH,DEPTH,HEIGHT,WorldSystems.Dimension.END)) {
            if(structure.getType()==WorldSystems.StructureType.END_CITY) {
                placeEndCity(structure.getX(),structure.getZ(),structure.getY());
            }
        }
    }

    private void placeEndCity(int x,int z,int y) {
        int purpur=registry.getNumericId("tsi:purpur_block");
        int pillar=registry.getNumericId("tsi:purpur_pillar");
        int brick=registry.getNumericId("tsi:end_stone_bricks");
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            setGeneratedBlock(x+dx,y,z+dz,brick);
            if(Math.abs(dx)==2||Math.abs(dz)==2) {
                for(int dy=1;dy<=7;dy++) setGeneratedBlock(x+dx,y+dy,z+dz,purpur);
            }
        }
        for(int dy=1;dy<=9;dy++) setGeneratedBlock(x,y+dy,z,pillar);
        for(int dx=-3;dx<=3;dx++) {
            setGeneratedBlock(x+dx,y+7,z,purpur);
        }
    }

    private void placeVillage(int centerX,int centerZ,int groundY) {
        int plank=registry.getNumericId("tsi:planks");
        int roof=registry.getNumericId("tsi:cobblestone");
        int door=registry.getNumericId("tsi:oak_door");
        placeHut(centerX-3,centerZ-1,groundY,plank,roof,door);
        placeHut(centerX+2,centerZ-2,groundY,plank,roof,door);
        placeHut(centerX-1,centerZ+3,groundY,plank,roof,door);
    }

    private void placeHut(int x,int z,int groundY,int wall,int roof,int door) {
        for (int dx=0;dx<4;dx++) for (int dz=0;dz<4;dz++) {
            int px=x+dx,pz=z+dz;
            if (!inside(px,groundY+4,pz)) continue;
            blocks[px][groundY+1][pz]=wall;
            for (int dy=2;dy<=3;dy++) {
                if (dx==0||dx==3||dz==0||dz==3) blocks[px][groundY+dy][pz]=wall;
            }
            if (dx==2 && dz==0) blocks[px][groundY+2][pz]=door;
            if (dySafe(groundY+4) && (dx==0||dx==3||dz==0||dz==3)) {
                blocks[px][groundY+4][pz]=roof;
            }
        }
    }

    private void placeDesertRuin(int x,int z,int y) {
        int sandstone=registry.getNumericId("tsi:sandstone");
        for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) {
            setGeneratedBlock(x+dx,y+1,z+dz,sandstone);
        }
        for (int dy=2;dy<=4;dy++) {
            setGeneratedBlock(x,y+dy,z,sandstone);
            setGeneratedBlock(x+1,y+dy,z,sandstone);
            setGeneratedBlock(x,y+dy,z+1,sandstone);
            setGeneratedBlock(x+1,y+dy,z+1,sandstone);
        }
    }

    private void placeOceanRuin(int x,int z,int y) {
        int brick=registry.getNumericId("tsi:bricks");
        setGeneratedBlock(x,y+1,z,brick);
        setGeneratedBlock(x+1,y+1,z,brick);
        setGeneratedBlock(x,y+1,z+1,brick);
        setGeneratedBlock(x-1,y+1,z,brick);
        setGeneratedBlock(x,y+2,z,brick);
    }

    private void placePortalRuin(int x,int z,int y) {
        int obsidian=registry.getNumericId("tsi:obsidian");
        int netherrack=registry.getNumericId("tsi:netherrack");
        for (int dy=1;dy<=4;dy++) {
            setGeneratedBlock(x-1,y+dy,z,obsidian);
            setGeneratedBlock(x+1,y+dy,z,obsidian);
        }
        for (int dx=-1;dx<=1;dx++) {
            setGeneratedBlock(x+dx,y+1,z,obsidian);
            setGeneratedBlock(x+dx,y+4,z,obsidian);
        }
        setGeneratedBlock(x,y+1,z-1,netherrack);
        int portal=registry.getNumericId("tsi:nether_portal");
        setGeneratedBlock(x,y+2,z,portal);
        setGeneratedBlock(x,y+3,z,portal);
    }

    private void placeMineSupport(int x,int z,int y) {
        int wood=registry.getNumericId("tsi:wood");
        int tunnelY=Math.max(3,y-5);
        for (int dy=0;dy<3;dy++) {
            setGeneratedBlock(x-1,tunnelY+dy,z,wood);
            setGeneratedBlock(x+1,tunnelY+dy,z,wood);
        }
        setGeneratedBlock(x,tunnelY,z,0);
        setGeneratedBlock(x,tunnelY+1,z,0);
    }

    private boolean dySafe(int y) { return y>=0 && y<HEIGHT; }

    private void setGeneratedBlock(int x,int y,int z,int id) {
        if (inside(x,y,z) && id>=0) blocks[x][y][z]=id;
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
        if (id==0) return false;
        BlockRegistry.BlockType type=registry.get(id);
        return type==null || (!type.isFluid() && !type.isTransparent());
    }

    public int getTopSolidY(int x,int z) {
        if (x<0 || x>=WIDTH || z<0 || z>=DEPTH) return 0;
        for (int y=HEIGHT-4;y>=0;y--) if (isSolid(x,y,z)) return y;
        return 0;
    }

    public WorldSystems.Biome getBiome(int x,int z) {
        if (dimension!=WorldSystems.Dimension.OVERWORLD) return WorldSystems.Biome.MOUNTAINS;
        return WorldSystems.sampleColumn(DEFAULT_SEED,x,z,HEIGHT,SEA_LEVEL).getBiome();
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
                    int neighborId=getBlock(x+normal[0],y+normal[1],z+normal[2]);
                    BlockRegistry.BlockType neighbor=registry.get(neighborId);
                    if (neighborId!=0) {
                        if (block.isFluid()) continue;
                        if (neighbor==null || (!neighbor.isFluid() && !neighbor.isTransparent())) continue;
                    }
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
                         int face,Color color,float shade,int tile) {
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
