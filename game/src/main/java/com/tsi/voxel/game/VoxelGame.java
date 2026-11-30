package com.tsi.voxel.game;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.tsi.bedrock.sdk.SurvivalSystems;
import com.tsi.bedrock.sdk.BedrockGameRules;
import com.tsi.bedrock.sdk.ChunkEditRegionCodec;
import com.tsi.bedrock.sdk.ChunkRegionStore;
import com.tsi.bedrock.sdk.ChunkSystems;
import com.tsi.bedrock.sdk.CraftingSystem;
import com.tsi.bedrock.sdk.StationRecipeSystem;
import com.tsi.bedrock.sdk.BlockBuildingSystem;
import com.tsi.bedrock.sdk.BlockStateSystems;
import com.tsi.bedrock.sdk.BlockEntitySystems;
import com.tsi.bedrock.sdk.ItemStackSystems;
import com.tsi.bedrock.sdk.MobPathfinder;
import com.tsi.bedrock.sdk.MobVisualCatalog;
import com.tsi.bedrock.sdk.CreatureSystems;
import com.tsi.bedrock.sdk.GameplayModes;
import com.tsi.bedrock.sdk.ItemCatalog;
import com.tsi.bedrock.sdk.BlockCatalog;
import com.tsi.bedrock.sdk.LanMultiplayerSystems;
import com.tsi.bedrock.sdk.VoxelModLoader;
import com.tsi.bedrock.sdk.WorldSaveCodec;
import com.tsi.bedrock.sdk.WorldSystems;
import com.tsi.bedrock.sdk.WorldMechanics;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * TSI Voxel: Modding Edition.
 * Original Java voxel sandbox with local survival, inventory, crafting, mobs and saves.
 */
public final class VoxelGame extends ApplicationAdapter {
    private static final String VERTEX_SHADER =
            "attribute vec3 a_position;\nattribute vec4 a_color;\nattribute vec2 a_texCoord0;\n"
            + "uniform mat4 u_projTrans;\nvarying vec4 v_color;\nvarying vec2 v_texCoord;\n"
            + "void main(){v_color=a_color;v_texCoord=a_texCoord0;gl_Position=u_projTrans*vec4(a_position,1.0);}";
    private static final String FRAGMENT_SHADER =
            "#ifdef GL_ES\nprecision mediump float;\n#endif\nuniform sampler2D u_texture;\n"
            + "varying vec4 v_color;\nvarying vec2 v_texCoord;\n"
            + "void main(){gl_FragColor=texture2D(u_texture,v_texCoord)*v_color;}";
    private static final float[] MOB_LEG_X = {-0.25f,0.25f,-0.25f,0.25f};
    private static final float[] MOB_LEG_Z = {-0.22f,-0.22f,0.22f,0.22f};

    private enum Screen { TITLE, MODE_SELECT, LAN, WORLD, INVENTORY, CHEST, CRAFTING, DEATH, PAUSE, SETTINGS, GAMERULES, SERVERS }
    private Screen screen=Screen.TITLE;

    private PerspectiveCamera camera;
    private OrthographicCamera hudCamera;
    private ShaderProgram worldShader;
    private ShapeRenderer shapes;
    private ShapeRenderer mobShapes;
    private SpriteBatch batch;
    private BitmapFont font;
    private BlockRegistry blocks;
    private VoxelWorld world;
    private WorldSystems.Dimension activeDimension=WorldSystems.Dimension.OVERWORLD;
    private VoxelTextureAtlas textureAtlas;
    private final SurvivalSystems.PlayerStats stats=new SurvivalSystems.PlayerStats();
    private final SurvivalSystems.Inventory inventory=new SurvivalSystems.Inventory();
    private GameplayModes.Session gameMode=new GameplayModes.Session();
    private BedrockGameRules gameRules=BedrockGameRules.standard();
    private long worldSeed=VoxelWorld.DEFAULT_SEED;
    private GameplayModes.Mode selectedMode=GameplayModes.Mode.SURVIVAL;
    private int creativeCatalogPage;
    private int creativeCategory;
    private String creativeSearch="";
    private String craftingSearch="";
    private String offhandItemId;
    private int offhandCount;
    private final CraftingSystem crafting=CraftingSystem.standard();
    private final StationRecipeSystem stationRecipes=StationRecipeSystem.standard();
    private final Map<String,StationRecipeSystem.StationSession> stationSessions=new HashMap<>();
    private final Map<String,WorldMechanics.Container> chestContainers=new HashMap<>();
    private final BlockStateSystems.Store blockStateStore=new BlockStateSystems.Store();
    private final BlockEntitySystems.Store blockEntityStore=new BlockEntitySystems.Store();
    private final ItemStackSystems.EquipmentInventory equipment=new ItemStackSystems.EquipmentInventory();
    private final ItemStackSystems.InventoryMetadata inventoryMetadata=new ItemStackSystems.InventoryMetadata();
    private WorldMechanics.Container activeChest;
    private String activeChestKey;
    private StationRecipeSystem.Station activeStation;
    private StationRecipeSystem.StationSession activeStationSession;
    private BlockEntitySystems.StationBlockEntity activeStationEntity;
    private CraftingSystem.Grid manualCraftingGrid=new CraftingSystem.Grid(2);
    private int manualGridSize=2;
    private int selectedManualCraftingSlot=-1;
    private int selectedStationSlot=-1;
    private String activeStationKey;
    private int craftingPage;
    private int gamerulePage;
    private final WorldSystems.WorldClock worldClock=new WorldSystems.WorldClock();
    private final WorldSystems.WeatherCycle weatherCycle=
            new WorldSystems.WeatherCycle(VoxelWorld.DEFAULT_SEED);
    private final List<CreatureSystems.Creature> mobs=new ArrayList<>();
    private final Map<CreatureSystems.Creature,MobPathState> mobPaths=new java.util.IdentityHashMap<>();
    private final UUID lanPlayerId=UUID.randomUUID();
    private final UUID lanSessionId=UUID.randomUUID();
    private final LanMultiplayerSystems.PeerDirectory lanPeers=new LanMultiplayerSystems.PeerDirectory(16);
    private LanMultiplayerSystems.UdpEndpoint lanEndpoint;
    private UUID joiningLanSession;
    private volatile String lanStatus="Local network discovery is not running.";
    private final ExecutorService networkExecutor=Executors.newSingleThreadExecutor();

    private static final class MobPathState {
        int targetX;
        int targetZ;
        float elapsed=1f;
        int nextNode;
        List<MobPathfinder.Node> route=java.util.Collections.emptyList();
    }

    private float yaw;
    private float pitch;
    private float moveForward;
    private float moveStrafe;
    private float moveStartX;
    private float moveStartY;
    private int movementPointer=-1;
    private int lookPointer=-1;
    private float lastLookX;
    private float lastLookY;
    private float verticalVelocity;
    private boolean onGround;
    private float fallStartHeight;
    private boolean settingsFromTitle;
    private boolean cursorCaptured;
    private boolean mouseLookReady;
    private int lastMouseX;
    private int lastMouseY;
    private float exhaustionTimer;
    private float autosaveTimer;
    private float worldTickAccumulator;
    private float fov=70f;
    private int loadedMods;
    private String status="World generated";
    private String serverStatus="Enter a server URL to check its NetherNet capability.";
    private String pendingServerUrl;
    private boolean networkBusy;
    private Runnable modImportAction;

    @Override public void create() {
        ShaderProgram.pedantic=false;
        worldShader=new ShaderProgram(VERTEX_SHADER,FRAGMENT_SHADER);
        if (!worldShader.isCompiled()) throw new IllegalStateException("Voxel shader failed: "+worldShader.getLog());
        shapes=new ShapeRenderer();
        mobShapes=new ShapeRenderer();
        batch=new SpriteBatch();
        font=new BitmapFont();
        font.setColor(Color.WHITE);

        camera=new PerspectiveCamera(fov,Gdx.graphics.getWidth(),Gdx.graphics.getHeight());
        camera.near=0.1f; camera.far=180f;
        hudCamera=new OrthographicCamera();
        hudCamera.setToOrtho(false,Gdx.graphics.getWidth(),Gdx.graphics.getHeight());

        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA,GL20.GL_ONE_MINUS_SRC_ALPHA);
        Gdx.input.setInputProcessor(new Controls());
        loadModsAndWorld();
    }

    /** Supplies the platform file-picker action used by the title-screen mod button. */
    public void setModImportAction(Runnable action) {
        modImportAction=action;
    }

    /** Saves the active world before rebuilding the registry and renderer for newly imported mods. */
    public void reloadMods() {
        if (Gdx.app!=null) Gdx.app.postRunnable(() -> {
            if (world!=null && camera!=null && !saveWorld(false)) {
                status="Mod reload cancelled because the active world could not be saved.";
                return;
            }
            loadModsAndWorld();
        });
    }

    private void loadModsAndWorld() {
        if (world!=null) world.dispose();
        blocks=new BlockRegistry();
        loadedMods=0;
        try {
            FileHandle folder=Gdx.files.local("mods");
            folder.mkdirs();
            for (FileHandle file:folder.list(".tmod")) {
                try (InputStream input=file.read()) {
                    VoxelModLoader.ModDefinition mod=VoxelModLoader.inspect(input,file.name());
                    java.util.HashSet<String> proposedIds=new java.util.HashSet<>();
                    for (VoxelModLoader.ModBlock block:mod.getBlocks()) {
                        if (blocks.getNumericId(block.getId())!=0 || !proposedIds.add(block.getId())) {
                            throw new IllegalArgumentException("Mod contains a duplicate or already registered block ID: "+block.getId());
                        }
                    }
                    for (VoxelModLoader.ModBlock block:mod.getBlocks()) blocks.registerModBlock(block);
                    loadedMods++;
                    Gdx.app.log("TSI Voxel","Loaded mod "+mod.getName());
                } catch (Exception error) {
                    Gdx.app.error("TSI Voxel","Skipped "+file.name()+": "+error.getMessage());
                }
            }
        } catch (Exception error) {
            Gdx.app.error("TSI Voxel","Mod directory error",error);
        }

        if(textureAtlas!=null) textureAtlas.dispose();
        textureAtlas=new VoxelTextureAtlas(blocks);
        world=new VoxelWorld(blocks,activeDimension,worldSeed,blockStateStore);
        inventory.add("tsi:grass",16);
        inventory.add("tsi:wood",8);
        inventory.add("tsi:stone",8);
        mobs.clear();
        mobPaths.clear();

        int ground=world.getTopSolidY(VoxelWorld.DEFAULT_SPAWN_X,VoxelWorld.DEFAULT_SPAWN_Z);
        camera.position.set(VoxelWorld.DEFAULT_SPAWN_X,ground+2.62f,VoxelWorld.DEFAULT_SPAWN_Z+3f);
        camera.lookAt(VoxelWorld.DEFAULT_SPAWN_X,ground+1f,VoxelWorld.DEFAULT_SPAWN_Z);
        camera.update();
        updateAnglesFromCamera();
        onGround=true;
        fallStartHeight=camera.position.y;
        populateWorldMobs();
        loadWorld();
        loadChestContainers();
        loadOffhand();
        if(status==null || (!status.startsWith("Recovered world")
                && !status.startsWith("Recovered saved container/offhand"))) {
            status=loadedMods+" mod(s) loaded  •  survival ready";
        } else {
            status=loadedMods+" mod(s) loaded  •  "+status;
        }
    }

    private void spawnMob(String type,int x,int z) {
        CreatureSystems.MobKind kind;
        try {
            kind=CreatureSystems.MobKind.valueOf(type.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException error) {
            status="Unknown creature: "+type;
            return;
        }
        CreatureSystems.Definition definition=CreatureSystems.definition(kind);
        if (definition.getNaturalDimension()!=activeDimension) return;
        if (definition.isHostile() && !gameMode.spawnsHostileMobs()) return;
        if (mobs.size()>=32) return;
        if (!gameRules.getBoolean("domobspawning")) return;
        mobs.add(new CreatureSystems.Creature(kind,x,
                world.getTopSolidY(x,z)+1,z));
    }

    private void populateWorldMobs() {
        mobs.clear();
        if (!gameRules.getBoolean("domobspawning")) return;
        java.util.List<CreatureSystems.SpawnRule> rules=CreatureSystems.spawnRules(activeDimension);
        boolean night=worldClock.isNight();
        int light=activeDimension==WorldSystems.Dimension.OVERWORLD?(night?4:12):4;
        int centerX=MathUtils.floor(camera.position.x);
        int centerZ=MathUtils.floor(camera.position.z);
        for(int x=centerX-32;x<=centerX+32 && mobs.size()<24;x+=8) {
            for(int z=centerZ-32;z<=centerZ+32 && mobs.size()<24;z+=8) {
                WorldSystems.Biome biome=world.getBiome(x,z);
                for(CreatureSystems.SpawnRule rule:rules) {
                    if(!rule.allows(biome,light,night)) continue;
                    int spawnHash=x*73856093 ^ z*19349663 ^ rule.getKind().ordinal()*83492791;
                    int roll=(spawnHash & 0x7fffffff)%100;
                    int chance=Math.min(24,Math.max(2,rule.getWeight()/4));
                    if(roll<chance) {
                        spawnMob(rule.getKind().name(),x,z);
                        if(mobs.size()>=24) break;
                    }
                }
            }
        }
        if(mobs.isEmpty() && activeDimension==WorldSystems.Dimension.OVERWORLD) {
            spawnMob("sheep",10,12);
            spawnMob("cow",23,22);
            if(gameMode.spawnsHostileMobs()) spawnMob("zombie",7,23);
        }
    }

    @Override public void render() {
        float delta=Math.min(Gdx.graphics.getDeltaTime(),0.05f);
        syncCursorCapture();
        if (isGameplayScreen()) {
            if(screen==Screen.WORLD) updatePlayer(delta);
            camera.position.x=MathUtils.clamp(camera.position.x,
                    -VoxelWorld.WORLD_BORDER+1f,VoxelWorld.WORLD_BORDER-1f);
            camera.position.z=MathUtils.clamp(camera.position.z,
                    -VoxelWorld.WORLD_BORDER+1f,VoxelWorld.WORLD_BORDER-1f);
            updateMobs(delta);
            if (gameMode.usesHunger()) stats.tick(delta,gameRules.getBoolean("naturalregeneration"));
            tickEnvironment(delta);
            world.streamAround(MathUtils.floor(camera.position.x),MathUtils.floor(camera.position.z));
            world.tickFluids(24);
            tickStationBlockEntities();
            autosaveTimer+=delta;
            if (autosaveTimer>=90f) {
                autosaveTimer=saveWorld(false)?0f:85f;
            }
        }

        float daylight=daylightFactor();
        float weatherDim=weatherCycle.getWeather()==WorldSystems.Weather.CLEAR?1f:0.72f;
        Gdx.gl.glClearColor(0.48f*daylight*weatherDim,
                0.70f*daylight*weatherDim,0.84f*daylight*weatherDim,1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT|GL20.GL_DEPTH_BUFFER_BIT);
        camera.update();
        worldShader.bind();
        worldShader.setUniformMatrix("u_projTrans",camera.combined);
        textureAtlas.bind();
        worldShader.setUniformi("u_texture",0);
        world.render(worldShader);
        renderMobs();
        renderHud();
    }

    private void tickStationBlockEntities() {
        for(BlockEntitySystems.BlockEntityRecord record:blockEntityStore.exportRecords()) {
            BlockEntitySystems.BlockEntity entity=blockEntityStore.get(record.x,record.y,record.z);
            if(entity instanceof BlockEntitySystems.StationBlockEntity) {
                ((BlockEntitySystems.StationBlockEntity)entity).tick();
            }
        }
    }

    private void tickEnvironment(float delta) {
        worldTickAccumulator+=delta*20f;
        long ticks=(long)worldTickAccumulator;
        if (ticks<=0L) return;
        worldTickAccumulator-=ticks;
        if (gameRules.getBoolean("dodaylightcycle")) worldClock.advance(ticks);
        if (gameRules.getBoolean("doweathercycle")) weatherCycle.tick(ticks);
    }

    private float daylightFactor() {
        int time=worldClock.getTimeOfDay();
        if (time>=13000 && time<23000) return 0.20f;
        if (time>=11000 && time<13000) return 0.55f;
        if (time>=23000 || time<1000) return 0.35f;
        if (time>=1000 && time<3000) return 0.65f;
        return 1f;
    }

    private String environmentLabel() {
        int minutes=(worldClock.getTimeOfDay()*24*60)/WorldSystems.DAY_LENGTH_TICKS;
        int hour=(minutes/60)%24;
        int minute=minutes%60;
        String clock=(hour<10?"0":"")+hour+":"+(minute<10?"0":"")+minute;
        String days=gameRules.getBoolean("showdaysplayed")?"DAY "+(worldClock.getDay()+1)+"  ":"";
        return days+clock+"  "+weatherCycle.getWeather();
    }

    private void updatePlayer(float delta) {
        if(gameMode.canFly()) {
            updateFlyingPlayer(delta);
            return;
        }
        Vector3 forward=new Vector3(camera.direction.x,0f,camera.direction.z).nor();
        Vector3 right=new Vector3(forward).crs(Vector3.Y).nor();
        float forwardAmount=moveForward, strafeAmount=moveStrafe;
        if (Gdx.input.isKeyPressed(Input.Keys.W)||Gdx.input.isKeyPressed(Input.Keys.UP)) forwardAmount+=1f;
        if (Gdx.input.isKeyPressed(Input.Keys.S)||Gdx.input.isKeyPressed(Input.Keys.DOWN)) forwardAmount-=1f;
        if (Gdx.input.isKeyPressed(Input.Keys.D)||Gdx.input.isKeyPressed(Input.Keys.RIGHT)) strafeAmount+=1f;
        if (Gdx.input.isKeyPressed(Input.Keys.A)||Gdx.input.isKeyPressed(Input.Keys.LEFT)) strafeAmount-=1f;

        boolean moving=Math.abs(forwardAmount)>0.1f||Math.abs(strafeAmount)>0.1f;
        float speed=Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)?6.3f:4.3f;
        float oldX=camera.position.x;
        float nextX=oldX+(forward.x*forwardAmount+right.x*strafeAmount)*speed*delta;
        if (!collides(nextX,camera.position.y,camera.position.z)) camera.position.x=nextX;
        float nextZ=camera.position.z+(forward.z*forwardAmount+right.z*strafeAmount)*speed*delta;
        if (!collides(camera.position.x,camera.position.y,nextZ)) camera.position.z=nextZ;

        if (moving) exhaustionTimer+=delta;
        if (exhaustionTimer>=18f) { stats.addExhaustion(1f); exhaustionTimer=0f; }

        if (onGround && Gdx.input.isKeyJustPressed(Input.Keys.SPACE)) {
            fallStartHeight=camera.position.y;
            verticalVelocity=8.2f;
            onGround=false;
        }
        verticalVelocity-=23f*delta;
        float nextY=camera.position.y+verticalVelocity*delta;
        if (!collides(camera.position.x,nextY,camera.position.z)) {
            if (onGround && verticalVelocity<0f) fallStartHeight=camera.position.y;
            camera.position.y=nextY;
            onGround=false;
        } else if (verticalVelocity<=0f) {
            int ground=findGroundY(camera.position.x,camera.position.z,camera.position.y-1.62f);
            camera.position.y=ground+1f+1.62f;
            if (!onGround) {
                float fallDistance=Math.max(0f,fallStartHeight-camera.position.y);
                if (fallDistance>3f) {
                    float damage=Math.max(0f,fallDistance-3f)*1.5f;
                    if(!gameMode.isInvulnerable() && gameRules.getBoolean("falldamage")) stats.damage(damage);
                    status="Fall damage: "+Math.round(damage);
                }
            }
            verticalVelocity=0f;
            onGround=true;
        } else {
            verticalVelocity=0f;
        }
        if (camera.position.y<VoxelWorld.MIN_Y-4f) {
            if(!gameMode.isInvulnerable() && gameRules.getBoolean("falldamage")) stats.damage(20f);
            if(!stats.isAlive()) { handlePlayerDeath(); return; }
            respawn();
        }
        if (!stats.isAlive()) { handlePlayerDeath(); return; }

    }

    private void updateFlyingPlayer(float delta) {
        Vector3 forward=new Vector3(camera.direction).nor();
        Vector3 right=new Vector3(forward).crs(Vector3.Y).nor();
        float forwardAmount=moveForward,strafeAmount=moveStrafe;
        if(Gdx.input.isKeyPressed(Input.Keys.W)||Gdx.input.isKeyPressed(Input.Keys.UP)) forwardAmount+=1f;
        if(Gdx.input.isKeyPressed(Input.Keys.S)||Gdx.input.isKeyPressed(Input.Keys.DOWN)) forwardAmount-=1f;
        if(Gdx.input.isKeyPressed(Input.Keys.D)||Gdx.input.isKeyPressed(Input.Keys.RIGHT)) strafeAmount+=1f;
        if(Gdx.input.isKeyPressed(Input.Keys.A)||Gdx.input.isKeyPressed(Input.Keys.LEFT)) strafeAmount-=1f;
        float speed=gameMode.isSpectator()?8f:6f;
        camera.position.mulAdd(forward,forwardAmount*speed*delta);
        camera.position.mulAdd(right,strafeAmount*speed*delta);
        if(Gdx.input.isKeyPressed(Input.Keys.SPACE)) camera.position.y+=speed*delta;
        if(Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)) camera.position.y-=speed*delta;
        camera.position.y=MathUtils.clamp(camera.position.y,VoxelWorld.MIN_Y-32f,VoxelWorld.MAX_Y+24f);
        onGround=false;
        verticalVelocity=0f;
        if(moveForward!=0f||moveStrafe!=0f) {
            if(gameMode.usesHunger()) stats.addExhaustion(delta*0.12f);
        }
    }

    private void handlePlayerDeath() {
        boolean mayRespawn=gameMode.recordPlayerDeath();
        if(!mayRespawn) {
            status="HARDCORE DEATH • THIS WORLD IS PERMANENTLY LOCKED";
            saveWorld(false);
            screen=Screen.DEATH;
            return;
        }
        // The same respawn routine and survival rules are retained; the UI now asks first.
        status="YOU DIED • SELECT RESPAWN TO CONTINUE";
        screen=Screen.DEATH;
    }

    private boolean correctToolFor(BlockRegistry.BlockType block) {
        if(block==null||block.getHardness()>=100f) return false;
        String id=block.getId();
        String held=inventory.getSelectedItemId();
        if(id.contains("ore")||id.contains("stone")||id.contains("deepslate")
                ||id.contains("obsidian")||id.contains("bricks")) {
            return held!=null&&held.contains("pickaxe");
        }
        if(id.contains("log")||id.contains("wood")||id.contains("planks")
                ||id.contains("fence")||id.contains("door")) {
            return held!=null&&held.contains("axe");
        }
        if(id.contains("dirt")||id.contains("sand")||id.contains("gravel")
                ||id.contains("mud")||id.contains("clay")||id.contains("snow")) {
            return held!=null&&held.contains("shovel");
        }
        return true;
    }

    private boolean adventurePlaceAllowed(String itemId) {
        return itemId!=null && (itemId.contains("torch") || itemId.contains("button")
                || itemId.contains("lever") || itemId.contains("door")
                || itemId.contains("sign") || itemId.contains("pressure_plate"));
    }

    private boolean collides(float x,float eyeY,float z) {
        float feet=eyeY-1.62f, head=feet+1.8f;
        int minX=MathUtils.floor(x-0.29f), maxX=MathUtils.floor(x+0.29f);
        int minZ=MathUtils.floor(z-0.29f), maxZ=MathUtils.floor(z+0.29f);
        int minY=MathUtils.floor(feet+0.04f), maxY=MathUtils.floor(head-0.04f);
        for (int bx=minX;bx<=maxX;bx++) for (int bz=minZ;bz<=maxZ;bz++) for (int by=minY;by<=maxY;by++) {
            if (world.isSolid(bx,by,bz)) return true;
        }
        return false;
    }

    private int findGroundY(float x,float z,float feet) {
        int best=VoxelWorld.MIN_Y;
        int cx=MathUtils.floor(x), cz=MathUtils.floor(z);
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            int gx=cx+dx,gz=cz+dz;
            int top=world.getTopSolidY(gx,gz);
            if (top<=feet+0.8f) best=Math.max(best,top);
        }
        return best;
    }

    private void updateMobs(float delta) {
        Iterator<CreatureSystems.Creature> iterator=mobs.iterator();
        while(iterator.hasNext()) {
            CreatureSystems.Creature mob=iterator.next();
            if(!mob.isAlive()) {
                iterator.remove();
                mobPaths.remove(mob);
                continue;
            }
            boolean shouldNavigate=mob.getDefinition().isHostile() || mob.isTamed();
            if(shouldNavigate) {
                // Update timers, retaliation and attack cooldowns without using direct steering.
                mob.tick(delta,mob.getX(),mob.getY(),mob.getZ());
                followMobPath(mob,delta);
            } else {
                mob.tick(delta,camera.position.x,camera.position.y,camera.position.z);
                float x=mob.getX();
                float z=mob.getZ();
                mob.setPosition(x,world.getTopSolidY(MathUtils.floor(x),MathUtils.floor(z))+1f,z);
            }
            if(!gameMode.isInvulnerable() && mob.canAttackTarget(camera.position.x,camera.position.z)) {
                float rawDamage=mob.getAttackDamage();
                float mitigation=Math.min(20,equipment.getArmorPoints())*0.04f;
                float appliedDamage=rawDamage*(1f-mitigation);
                stats.damage(appliedDamage);
                equipment.damageArmor(Math.max(1,MathUtils.ceil(appliedDamage/4f)));
                status=mob.getKind().name()+" attacked you!";
            }
        }
    }

    private void followMobPath(CreatureSystems.Creature mob,float delta) {
        int goalX=MathUtils.floor(camera.position.x);
        int goalZ=MathUtils.floor(camera.position.z);
        int goalY=world.getTopSolidY(goalX,goalZ)+1;
        MobPathState state=mobPaths.computeIfAbsent(mob,ignored->new MobPathState());
        state.elapsed+=delta;
        boolean newTarget=state.targetX!=goalX || state.targetZ!=goalZ;
        if(newTarget || state.elapsed>=0.35f
                || state.nextNode>=state.route.size()) {
            int startX=MathUtils.floor(mob.getX());
            int startY=Math.max(VoxelWorld.MIN_Y+1,MathUtils.floor(mob.getY()));
            int startZ=MathUtils.floor(mob.getZ());
            state.route=MobPathfinder.findPath((x,feetY,z)->
                    !world.isSolid(x,feetY,z)
                    && !world.isSolid(x,feetY+1,z)
                    && world.isSolid(x,feetY-1,z),
                    startX,startY,startZ,goalX,goalY,goalZ,512,20);
            state.targetX=goalX;
            state.targetZ=goalZ;
            state.nextNode=0;
            state.elapsed=0f;
        }
        if(state.route.isEmpty() || state.nextNode>=state.route.size()) return;
        MobPathfinder.Node next=state.route.get(state.nextNode);
        float targetX=next.x+0.5f;
        float targetZ=next.z+0.5f;
        float dx=targetX-mob.getX();
        float dz=targetZ-mob.getZ();
        float distance=(float)Math.sqrt(dx*dx+dz*dz);
        if(distance<0.12f) {
            state.nextNode++;
            return;
        }
        float step=Math.min(distance,mob.getDefinition().getMovementSpeed()*delta);
        float x=mob.getX()+dx/Math.max(0.001f,distance)*step;
        float z=mob.getZ()+dz/Math.max(0.001f,distance)*step;
        float y=mob.getY()+(next.y-mob.getY())*Math.min(1f,delta*8f);
        mob.setPosition(x,y,z);
    }

    private void renderMobs() {
        mobShapes.setProjectionMatrix(camera.combined);
        mobShapes.begin(ShapeRenderer.ShapeType.Filled);
        for(CreatureSystems.Creature mob:mobs) {
            if(!mob.isAlive()) continue;
            MobVisualCatalog.Model model=MobVisualCatalog.modelFor(mob.getKind());
            MobVisualCatalog.BodyType type=model.getBodyType();
            int primary=model.getPrimaryRgb(),secondary=model.getSecondaryRgb();
            float r=((primary>>16)&255)/255f,g=((primary>>8)&255)/255f,b=(primary&255)/255f;
            float sr=((secondary>>16)&255)/255f,sg=((secondary>>8)&255)/255f,sb=(secondary&255)/255f;
            float x=mob.getX(),y=mob.getY(),z=mob.getZ();
            float phase=worldClock.getTotalTicks()*0.42f+(x+z)*0.8f+mob.getKind().ordinal()*0.71f;
            float gait=MathUtils.sin(phase)*0.20f;
            float bob=model.getAnimation()==MobVisualCatalog.Animation.FLOAT
                    ?MathUtils.sin(phase*0.55f)*0.11f
                    :model.getAnimation()==MobVisualCatalog.Animation.HOP
                    ?Math.abs(MathUtils.sin(phase*0.7f))*0.14f:0f;
            float height=model.getHeight(),width=model.getWidth(),length=model.getBodyLength();
            float bodyY=y+height*0.32f+bob,bodyH=height*0.42f,bodyW=width*0.72f;
            mobShapes.setColor(r,g,b,1f);
            mobShapes.box(x-bodyW*0.5f,bodyY,z-length*0.36f,bodyW,bodyH,length*0.72f);
            float head=model.getHeadScale(),headY=y+height*0.69f+bob;
            float headZ=z+length*0.34f;
            mobShapes.setColor(sr,sg,sb,1f);
            if(type==MobVisualCatalog.BodyType.SLIME) {
                mobShapes.box(x-width*0.45f,y+0.08f+bob,z-length*0.42f,
                        width*0.90f,height*0.80f,length*0.84f);
            } else {
                mobShapes.box(x-head*0.5f,headY-head*0.5f,headZ-head*0.5f,head,head,head);
            }

            if(type==MobVisualCatalog.BodyType.ARACHNID) {
                for(int leg=0;leg<8;leg++) {
                    float side=leg<4?-1f:1f,forward=(leg%4-1.5f)*0.28f;
                    float swing=MathUtils.sin(phase+(leg%2)*MathUtils.PI)*0.12f;
                    float lx=x+side*(width*0.34f+Math.abs(forward)*0.25f);
                    float lz=z+forward+swing;
                    mobShapes.setColor(r*0.72f,g*0.72f,b*0.72f,1f);
                    mobShapes.box(lx-0.055f,y+height*0.18f,lz-0.055f,0.11f,height*0.10f,0.11f);
                    mobShapes.box(lx-side*0.09f,y+height*0.10f,lz+(forward>0?0.10f:-0.10f),
                            0.10f,height*0.09f,0.10f);
                }
            } else if(type==MobVisualCatalog.BodyType.BIRD) {
                float flap=MathUtils.sin(phase*2.8f)*model.getWingSpan()*0.24f;
                mobShapes.setColor(r*0.82f,g*0.82f,b*0.82f,1f);
                mobShapes.box(x-model.getWingSpan()*0.5f,y+height*0.40f+flap,z,
                        model.getWingSpan()*0.40f,0.10f,length*0.55f);
                mobShapes.box(x+model.getWingSpan()*0.10f,y+height*0.40f-flap,z,
                        model.getWingSpan()*0.40f,0.10f,length*0.55f);
                mobShapes.setColor(0.92f,0.66f,0.22f,1f);
                mobShapes.box(x-head*0.14f,headY-head*0.12f,headZ+head*0.38f,
                        head*0.28f,head*0.16f,head*0.42f);
            } else if(type==MobVisualCatalog.BodyType.AQUATIC) {
                float tail=MathUtils.sin(phase*1.7f)*0.13f;
                mobShapes.setColor(sr,sg,sb,1f);
                mobShapes.box(x-width*0.18f,bodyY,z-length*0.92f+tail,
                        width*0.36f,bodyH*0.62f,length*0.28f);
                mobShapes.box(x-width*0.55f,bodyY+bodyH*0.20f,z+length*0.02f,
                        width*0.28f,0.07f,length*0.25f);
            } else if(type==MobVisualCatalog.BodyType.FLOATING) {
                for(int limb=0;limb<4;limb++) {
                    float angle=limb*MathUtils.PI/2f+phase*0.15f;
                    float lx=x+MathUtils.cos(angle)*width*0.34f;
                    float lz=z+MathUtils.sin(angle)*length*0.28f;
                    mobShapes.setColor(sr,sg,sb,1f);
                    mobShapes.box(lx-0.06f,y+height*0.08f+bob,lz-0.06f,
                            0.12f,height*0.26f,0.12f);
                }
                if(model.getWingSpan()>0.5f) {
                    mobShapes.setColor(r*0.8f,g*0.8f,b*0.8f,1f);
                    mobShapes.box(x-model.getWingSpan()*0.5f,y+height*0.48f+bob,z,
                            model.getWingSpan()*0.35f,0.12f,length*0.34f);
                    mobShapes.box(x+model.getWingSpan()*0.15f,y+height*0.48f+bob,z,
                            model.getWingSpan()*0.35f,0.12f,length*0.34f);
                }
            } else if(type==MobVisualCatalog.BodyType.BOSS) {
                mobShapes.setColor(r*0.66f,g*0.66f,b*0.66f,1f);
                mobShapes.box(x-width*0.68f,y+height*0.60f,z-length*0.24f,
                        width*1.36f,height*0.13f,length*0.48f);
                mobShapes.box(x-width*0.12f,y+height*0.28f,z-length*0.76f,
                        width*0.24f,height*0.20f,length*0.60f);
            }

            if(type==MobVisualCatalog.BodyType.BIPED || type==MobVisualCatalog.BodyType.BOSS) {
                mobShapes.setColor(r*0.68f,g*0.68f,b*0.68f,1f);
                for(int arm=0;arm<2;arm++) {
                    float side=arm==0?-1f:1f;
                    float swing=(arm==0?gait:-gait)*0.45f;
                    mobShapes.box(x+side*width*0.42f-0.07f,y+height*0.34f+swing,z-0.06f,
                            0.14f,height*0.38f,0.14f);
                }
            }

            for(int leg=0;leg<model.getLegCount();leg++) {
                float lx,lz;
                if(model.getLegCount()==2) {
                    lx=(leg==0?-0.22f:0.22f)*width; lz=0f;
                } else {
                    lx=(leg%2==0?-0.28f:0.28f)*width;
                    lz=(leg<2?-0.24f:0.24f)*length;
                }
                float swing=(leg%2==0)?gait:-gait;
                mobShapes.setColor(r*0.62f,g*0.62f,b*0.62f,1f);
                mobShapes.box(x+lx-0.07f,y+0.04f+bob+swing*0.30f,z+lz-0.07f,
                        0.14f,height*0.31f,0.14f);
            }

            boolean hostile=mob.getDefinition().isHostile();
            mobShapes.setColor(hostile?0.98f:0.08f,hostile?0.20f:0.08f,hostile?0.14f:0.08f,1f);
            float eye=head*0.08f;
            mobShapes.box(x-head*0.23f,headY+head*0.05f,headZ+head*0.46f,eye,eye,eye);
            mobShapes.box(x+head*0.13f,headY+head*0.05f,headZ+head*0.46f,eye,eye,eye);
        }
        mobShapes.end();
    }

    private void equipSelectedArmor(ItemCatalog.ArmorSlot armorSlot) {
        int inventorySlot=inventory.getSelectedSlot();
        ItemStackSystems.ItemStack selected=inventoryMetadata.get(inventory,inventorySlot);
        if(selected==null || selected.getCount()!=1) {
            status="Select one armor item in the hotbar first";
            return;
        }
        ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(selected.getItemId());
        if(definition==null || definition.getArmorSlot()!=armorSlot) {
            status="This item does not fit the selected armor slot";
            return;
        }
        ItemStackSystems.ItemStack previous=equipment.getArmor(armorSlot);
        SurvivalSystems.Inventory simulation=new SurvivalSystems.Inventory();
        simulation.restore(inventory.copyItemIds(),inventory.copyCounts(),inventory.getSelectedSlot());
        if(!simulation.remove(selected.getItemId(),1)
                || previous!=null && simulation.add(previous.getItemId(),previous.getCount())
                        !=previous.getCount()) {
            status="Not enough inventory space to swap armor";
            return;
        }
        ItemStackSystems.ItemStack replaced=equipment.equip(selected);
        inventory.remove(selected.getItemId(),1);
        inventoryMetadata.clearSlot(inventorySlot);
        if(replaced!=null) {
            int inserted=inventory.add(replaced.getItemId(),replaced.getCount());
            if(inserted==replaced.getCount()) {
                for(int slotIndex=0;slotIndex<SurvivalSystems.Inventory.SIZE;slotIndex++) {
                    if(replaced.getItemId().equals(inventory.getItemId(slotIndex))
                            && inventory.getCount(slotIndex)==replaced.getCount()) {
                        inventoryMetadata.set(inventory,slotIndex,replaced);
                        break;
                    }
                }
            }
        }
        status="Equipped "+definition.getDisplayName();
    }

    private void breakBlock() {
        if(gameMode.isSpectator()) { status="Spectators cannot break blocks"; return; }
        VoxelWorld.RayHit hit=world.raycast(camera.position,camera.direction,5.5f);
        if(hit==null) return;
        BlockRegistry.BlockType type=blocks.get(world.getBlock(hit.x,hit.y,hit.z));
        if(type==null) return;
        boolean toolReady=correctToolFor(type);
        if(!gameMode.canBreakBlock(toolReady)) {
            status=gameMode.getMode()==GameplayModes.Mode.ADVENTURE
                    ?"Adventure mode requires the correct tool":"Block cannot be broken in this mode";
            return;
        }
        removePairedBlock(hit.x,hit.y,hit.z,type.getId());
        world.setBlock(hit.x,hit.y,hit.z,0);
        if(!gameMode.isCreative()) inventoryMetadata.damage(inventory,inventory.getSelectedSlot(),1);
        if(!gameMode.isCreative() && gameRules.getBoolean("dotiledrops")) {
            String dropId=blockDropId(type.getId());
            int amount=blockDropCount(type.getId());
            int received=inventory.add(dropId,amount);
            if(gameMode.usesHunger()) stats.addExhaustion(0.15f);
            status=received==amount?"Collected "+dropId+" x"+amount:"Inventory is full";
        } else status=gameMode.isCreative()?"Creative block removed":"Block broken • tile drops disabled";
    }

    private void removePairedBlock(int x,int y,int z,String blockId) {
        boolean paired=blockId.endsWith("_door") || blockId.endsWith("_bed")
                || blockId.endsWith("sunflower") || blockId.endsWith("lilac")
                || blockId.endsWith("rose_bush") || blockId.endsWith("peony")
                || blockId.endsWith("large_fern") || blockId.endsWith("tall_grass")
                || blockId.endsWith("large_dripleaf");
        if(!paired) return;
        int[][] offsets={{0,1,0},{0,-1,0},{1,0,0},{-1,0,0},{0,0,1},{0,0,-1}};
        int id=blocks.getNumericId(blockId);
        for(int[] offset:offsets) {
            int px=x+offset[0],py=y+offset[1],pz=z+offset[2];
            if(world.getBlock(px,py,pz)==id) {
                world.setBlock(px,py,pz,0);
                return;
            }
        }
    }

    private String blockDropId(String blockId) {
        if(blockId.contains("coal_ore")) return "tsi:coal";
        if(blockId.contains("iron_ore")) return "tsi:raw_iron";
        if(blockId.contains("gold_ore")||blockId.contains("nether_gold_ore")) return "tsi:raw_gold";
        if(blockId.contains("copper_ore")) return "tsi:raw_copper";
        if(blockId.contains("redstone_ore")) return "tsi:redstone_dust";
        if(blockId.contains("lapis_ore")) return "tsi:lapis_lazuli";
        if(blockId.contains("diamond_ore")) return "tsi:diamond";
        if(blockId.contains("emerald_ore")) return "tsi:emerald";
        if(blockId.contains("quartz_ore")) return "tsi:quartz";
        return blockId;
    }

    private int blockDropCount(String blockId) {
        if(blockId.contains("redstone_ore")) return 4;
        if(blockId.contains("lapis_ore")) return 4;
        return 1;
    }

    private void placeBlock() {
        if(gameMode.isSpectator()) { status="Spectators cannot place blocks"; return; }
        VoxelWorld.RayHit hit=world.raycast(camera.position,camera.direction,5.5f);
        if(hit==null) return;
        String itemId=inventory.getSelectedItemId();
        if(itemId==null) { status="Select a block in the hotbar"; return; }
        int blockId=blocks.getNumericId(itemId);
        if(blockId==0) { status="Selected item cannot be placed"; return; }
        if(!gameMode.canPlaceBlock(adventurePlaceAllowed(itemId))) {
            status="Adventure mode: this item is not marked placeable";
            return;
        }
        BlockBuildingSystem.Facing facing=BlockBuildingSystem.Facing.fromDirection(
                camera.direction.x,camera.direction.z);
        BlockBuildingSystem.WorldAccess adapter=new BlockBuildingSystem.WorldAccess() {
            @Override public int getMinY() { return VoxelWorld.MIN_Y; }
            @Override public int getMaxY() { return VoxelWorld.MAX_Y; }
            @Override public int getBlock(int x,int y,int z) { return world.getBlock(x,y,z); }
            @Override public boolean isReplaceable(int x,int y,int z) {
                if(y<VoxelWorld.MIN_Y||y>VoxelWorld.MAX_Y) return false;
                int current=world.getBlock(x,y,z);
                if(current==0) return Math.abs((long)x)<=30_000_000L&&Math.abs((long)z)<=30_000_000L;
                BlockRegistry.BlockType type=blocks.get(current);
                if(type==null) return false;
                if(type.isFluid()) return true;
                String id=type.getId();
                return id.contains("short_grass")||id.contains("tall_grass")
                        ||id.equals("tsi:flower")||id.endsWith("_flower")||id.endsWith("_flowers")
                        ||id.contains("fern")||id.contains("sapling")
                        ||id.contains("vine")||id.contains("crop")||id.contains("mushroom")
                        ||id.contains("dead_bush")||id.contains("snow_layer")
                        ||id.contains("pink_petals")||id.contains("seagrass");
            }
            @Override public boolean isSolid(int x,int y,int z) { return world.isSolid(x,y,z); }
            @Override public boolean canOccupy(int x,int y,int z) {
                return !collides(x+0.5f,camera.position.y,z+0.5f);
            }
            @Override public void setBlock(int x,int y,int z,String id) {
                int numeric=blocks.getNumericId(id);
                if(numeric>0) world.setBlock(x,y,z,numeric);
            }
        };
        BlockBuildingSystem.PlacementPlan plan=BlockBuildingSystem.plan(
                adapter,itemId,hit.previousX,hit.previousY,hit.previousZ,facing);
        if(plan==null) {
            status="Placement blocked: need support or free space";
            return;
        }
        if(!plan.commit(adapter)) {
            status="Placement failed: target changed or collides with player";
            return;
        }
        if(gameMode.consumesPlacedBlocks()) inventory.removeSelected(1);
        if(gameMode.usesHunger()) stats.addExhaustion(0.05f);
        status=plan.getParts().size()>1?"Multi-block structure placed":"Block placed";
    }

    private void moveInventoryToManualGrid(int inventorySlot) {
        if(selectedManualCraftingSlot<0 || selectedManualCraftingSlot>=manualGridSize*manualGridSize) {
            status="Select a crafting slot first";
            return;
        }
        String incomingId=inventory.getItemId(inventorySlot);
        int incomingCount=inventory.getCount(inventorySlot);
        if(incomingId==null || incomingCount<=0) return;
        CraftingSystem.Stack existing=manualCraftingGrid.get(selectedManualCraftingSlot);
        if(existing==null) {
            manualCraftingGrid.set(selectedManualCraftingSlot,incomingId,incomingCount);
            inventory.setSlot(inventorySlot,null,0);
            status="Placed "+formatItemName(incomingId)+" in crafting grid";
            return;
        }
        SurvivalSystems.Inventory simulation=new SurvivalSystems.Inventory();
        simulation.restore(inventory.copyItemIds(),inventory.copyCounts(),inventory.getSelectedSlot());
        simulation.setSlot(inventorySlot,existing.getItemId(),existing.getCount());
        if(!incomingId.equals(existing.getItemId())
                && simulation.count(existing.getItemId())<existing.getCount()) {
            // The replaced grid stack occupies exactly this inventory slot after the swap.
            simulation.setSlot(inventorySlot,existing.getItemId(),existing.getCount());
        }
        inventory.setSlot(inventorySlot,existing.getItemId(),existing.getCount());
        manualCraftingGrid.set(selectedManualCraftingSlot,incomingId,incomingCount);
        status="Swapped crafting grid ingredient";
    }

    private void returnManualGridStack(int gridSlot) {
        if(gridSlot<0 || gridSlot>=manualGridSize*manualGridSize) return;
        CraftingSystem.Stack stack=manualCraftingGrid.get(gridSlot);
        if(stack==null) return;
        int moved=inventory.add(stack.getItemId(),stack.getCount());
        if(moved>0) {
            manualCraftingGrid.set(gridSlot,stack.getItemId(),stack.getCount()-moved);
            if(manualCraftingGrid.get(gridSlot)!=null
                    && manualCraftingGrid.get(gridSlot).getCount()==0) {
                manualCraftingGrid.set(gridSlot,null,0);
            }
            status="Returned "+formatItemName(stack.getItemId())+" to inventory";
        } else status="Inventory is full";
    }

    private void craftManualGrid() {
        String stationTag=manualGridSize==2
                ?CraftingSystem.INVENTORY_STATION:CraftingSystem.TABLE_STATION;
        CraftingSystem.Match match=crafting.findMatch(manualCraftingGrid,stationTag);
        if(match==null) { status="No matching recipe in the manual grid"; return; }
        CraftingSystem.Recipe recipe=match.getRecipe();
        SurvivalSystems.Inventory simulation=new SurvivalSystems.Inventory();
        simulation.restore(inventory.copyItemIds(),inventory.copyCounts(),inventory.getSelectedSlot());
        if(simulation.add(recipe.getOutputId(),recipe.getOutputCount())!=recipe.getOutputCount()) {
            status="Inventory is full; crafting output was not consumed";
            return;
        }
        CraftingSystem.CraftResult result=crafting.craft(manualCraftingGrid,stationTag);
        if(result==null) { status="Crafting pattern changed"; return; }
        inventory.add(result.getItemId(),result.getCount());
        for(int slot=0;slot<manualGridSize*manualGridSize;slot++) {
            CraftingSystem.Stack remaining=manualCraftingGrid.get(slot);
            if(remaining==null || remaining.getCount()<=0) continue;
            int moved=inventory.add(remaining.getItemId(),remaining.getCount());
            if(moved>0) manualCraftingGrid.set(slot,remaining.getItemId(),remaining.getCount()-moved);
        }
        status="Crafted "+formatItemName(result.getItemId())+" ×"+result.getCount();
    }

    private void moveInventoryToStation(int inventorySlot) {
        if(activeStationEntity==null || selectedStationSlot<0 || selectedStationSlot>6) {
            status="Select a station input or fuel slot first";
            return;
        }
        String id=inventory.getItemId(inventorySlot);
        int count=inventory.getCount(inventorySlot);
        if(id==null || count<=0) return;
        ItemStackSystems.ItemStack stack=new ItemStackSystems.ItemStack(id,count);
        int moved=activeStationEntity.insert(selectedStationSlot,stack);
        if(moved>0) {
            inventory.setSlot(inventorySlot,id,count-moved);
            status="Moved "+formatItemName(id)+" ×"+moved+" into station";
        } else status="Station slot cannot accept that item";
    }

    private void extractStationSlot(int stationSlot) {
        if(activeStationEntity==null || stationSlot<0 || stationSlot>8) return;
        ItemStackSystems.ItemStack stack=activeStationEntity.getSlot(stationSlot);
        if(stack==null) { status="Station slot is empty"; return; }
        SurvivalSystems.Inventory simulation=new SurvivalSystems.Inventory();
        simulation.restore(inventory.copyItemIds(),inventory.copyCounts(),inventory.getSelectedSlot());
        int accepted=simulation.add(stack.getItemId(),stack.getCount());
        if(accepted<=0) { status="Inventory is full"; return; }
        ItemStackSystems.ItemStack result=activeStationEntity.extract(stationSlot,accepted);
        inventory.add(result.getItemId(),result.getCount());
        status="Collected "+formatItemName(result.getItemId())+" ×"+result.getCount();
    }

    private void openCraftingScreen() {
        activeStation=null;
        activeStationSession=null;
        activeStationEntity=null;
        activeStationKey=null;
        activeChest=null;
        activeChestKey=null;
        VoxelWorld.RayHit target=world.raycast(camera.position,camera.direction,5.5f);
        if(target!=null) {
            BlockRegistry.BlockType selected=blocks.get(world.getBlock(target.x,target.y,target.z));
            if(selected!=null && (selected.getId().contains("chest") || selected.getId().contains("barrel"))) {
                activeChestKey=chestKey(target.x,target.y,target.z);
                activeChest=chestContainers.computeIfAbsent(activeChestKey,
                        ignored->new WorldMechanics.Container());
                screen=Screen.CHEST;
                return;
            }
            if(selected!=null) {
                for(StationRecipeSystem.Station station:StationRecipeSystem.Station.values()) {
                    if(station.getBlockId().equals(selected.getId())) {
                        activeStation=station;
                        activeStationKey=station.name()+":"+target.x+":"+target.y+":"+target.z;
                        activeStationSession=stationSessions.computeIfAbsent(activeStationKey,
                                ignored->new StationRecipeSystem.StationSession(station));
                        BlockEntitySystems.BlockEntity existing=blockEntityStore.get(target.x,target.y,target.z);
                        if(existing instanceof BlockEntitySystems.StationBlockEntity) {
                            activeStationEntity=(BlockEntitySystems.StationBlockEntity)existing;
                        } else {
                            activeStationEntity=blockEntityStore.createStation(station,target.x,target.y,target.z);
                        }
                        break;
                    }
                }
            }
        }
        manualGridSize=activeStation==null?craftingGridSize():3;
        manualCraftingGrid=new CraftingSystem.Grid(manualGridSize);
        selectedManualCraftingSlot=-1;
        selectedStationSlot=-1;
        craftingPage=0;
        screen=Screen.CRAFTING;
    }

    private int craftingGridSize() {
        VoxelWorld.RayHit target=world.raycast(camera.position,camera.direction,5.5f);
        if(target==null) return 2;
        BlockRegistry.BlockType selected=blocks.get(world.getBlock(target.x,target.y,target.z));
        return selected!=null && "tsi:crafting_table".equals(selected.getId()) ? 3 : 2;
    }

    private void attackMob() {
        if(gameMode.isSpectator()) { status="Spectators cannot attack mobs"; return; }
        CreatureSystems.Creature target=null;
        float best=3.4f;
        Vector3 to=new Vector3();
        for(CreatureSystems.Creature mob:mobs) {
            if(!mob.isAlive()) continue;
            to.set(mob.getX()-camera.position.x,(mob.getY()+0.6f)-camera.position.y,
                    mob.getZ()-camera.position.z);
            float distance=to.len();
            if(distance>=best) continue;
            to.nor();
            if(camera.direction.dot(to)>0.72f) { best=distance; target=mob; }
        }
        if(target==null) { status="No mob in reach"; return; }
        float weaponDamage=gameMode.isCreative()?20f:
                (inventory.getSelectedItemId()!=null&&inventory.getSelectedItemId().contains("sword")?8f:5f);
        ItemStackSystems.ItemStack weapon=inventoryMetadata.get(inventory,inventory.getSelectedSlot());
        if(weapon!=null) {
            weaponDamage+=weapon.getEnchantmentLevel(ItemStackSystems.Enchantment.SHARPNESS)*0.5f;
            inventoryMetadata.damage(inventory,inventory.getSelectedSlot(),1);
        }
        target.damage(weaponDamage);
        if(gameMode.usesHunger()) stats.addExhaustion(0.3f);
        if(!target.isAlive()) {
            if(gameRules.getBoolean("domobloot") && gameRules.getBoolean("doentitydrops")) {
                for(String drop:target.getDrops()) inventory.add(drop,1);
            }
            status=target.getKind().name()+" defeated • loot collected";
        } else status="Mob hit";
    }

    private void eatSelected() {
        if(!gameMode.usesHunger()) { status="Hunger is disabled in this game mode"; return; }
        String item=inventory.getSelectedItemId();
        float food="tsi:beef".equals(item)?6f:("tsi:rotten_flesh".equals(item)?3f:0f);
        if (food<=0f) { status="Select beef or rotten flesh to eat"; return; }
        if (stats.consumeFood(food)) {
            inventory.removeSelected(1);
            status="Food eaten • hunger restored";
        } else {
            status="Hunger bar is already full";
        }
    }

    private void respawn() {
        int ground=world.getTopSolidY(VoxelWorld.DEFAULT_SPAWN_X,VoxelWorld.DEFAULT_SPAWN_Z);
        camera.position.set(VoxelWorld.DEFAULT_SPAWN_X,ground+2.62f,VoxelWorld.DEFAULT_SPAWN_Z+2f);
        verticalVelocity=0f;
        onGround=true;
        stats.restore(20f,15f);
        status="Respawned at world spawn";
    }

    private String chestPrefix() {
        return activeDimension.name()+"|"+gameMode.getMode().name()+"|"+worldSeed+"|";
    }

    private String chestKey(int x,int y,int z) {
        return chestPrefix()+x+"|"+y+"|"+z;
    }

    private FileHandle chestSaveFile() {
        return Gdx.files.local("saves/containers-"
                +activeDimension.name().toLowerCase(java.util.Locale.ROOT)+"-"
                +gameMode.getMode().name().toLowerCase(java.util.Locale.ROOT)+"-"+worldSeed+".dat");
    }

    /** Atomic text sidecar write; never replaces a known-good backup with corrupt data. */
    private void writeTextAtomically(FileHandle destination,String value,
                                     Predicate<String> validator) throws IOException {
        FileHandle temporary=destination.sibling(destination.name()+".tmp");
        FileHandle backup=destination.sibling(destination.name()+".bak");
        FileHandle corrupt=destination.sibling(destination.name()+".corrupt-"+System.currentTimeMillis());
        destination.parent().mkdirs();
        if(temporary.exists() && !temporary.delete()) {
            throw new IOException("Could not clear the previous sidecar temporary file.");
        }

        boolean committed=false;
        FileHandle previousLocation=null;
        try {
            try(FileOutputStream output=new FileOutputStream(temporary.file())) {
                output.write(value.getBytes(StandardCharsets.UTF_8));
                output.flush();
                output.getFD().sync();
            }
            if(!validator.test(temporary.readString("UTF-8"))) {
                throw new IOException("New sidecar data failed validation before commit.");
            }

            if(destination.exists()) {
                boolean previousIsValid;
                try {
                    previousIsValid=validator.test(destination.readString("UTF-8"));
                } catch(Exception invalidPreviousSidecar) {
                    previousIsValid=false;
                }
                previousLocation=previousIsValid?backup:corrupt;
                if(previousIsValid && backup.exists() && !backup.delete()) {
                    throw new IOException("Could not rotate the previous valid sidecar backup.");
                }
                if(previousLocation.exists() && !previousLocation.equals(destination)
                        && previousLocation.equals(corrupt) && !previousLocation.delete()) {
                    throw new IOException("Could not preserve the corrupt sidecar for diagnosis.");
                }
                if(!destination.file().renameTo(previousLocation.file())) {
                    throw new IOException("Could not preserve the previous sidecar file.");
                }
            }

            if(!temporary.file().renameTo(destination.file())) {
                if(previousLocation!=null && !previousLocation.file().renameTo(destination.file())) {
                    throw new IOException("Sidecar commit failed; previous data remains at "
                            +previousLocation.path());
                }
                previousLocation=null;
                throw new IOException("Could not commit the validated sidecar temporary file.");
            }
            committed=true;
        } finally {
            if(!committed && temporary.exists()) {
                //noinspection ResultOfMethodCallIgnored
                temporary.delete();
            }
        }
    }

    /** Returns valid primary data or falls back to its validated backup. */
    private String readTextWithBackup(FileHandle primary,Predicate<String> validator)
            throws IOException {
        FileHandle backup=primary.sibling(primary.name()+".bak");
        Exception primaryFailure=null;
        if(primary.exists()) {
            try {
                String data=primary.readString("UTF-8");
                if(validator.test(data)) return data;
                primaryFailure=new IOException("Primary sidecar failed validation.");
            } catch(Exception error) {
                primaryFailure=error;
            }
        }
        if(backup.exists()) {
            try {
                String data=backup.readString("UTF-8");
                if(validator.test(data)) {
                    status="Recovered saved container/offhand data from backup.";
                    return data;
                }
                IOException invalidBackup=new IOException("Backup sidecar failed validation.");
                if(primaryFailure!=null) invalidBackup.addSuppressed(primaryFailure);
                throw invalidBackup;
            } catch(IOException error) {
                if(primaryFailure!=null && error.getSuppressed().length==0) {
                    error.addSuppressed(primaryFailure);
                }
                throw error;
            }
        }
        if(!primary.exists()) return null;
        IOException failure=new IOException("Primary sidecar could not be read or validated.");
        if(primaryFailure!=null) failure.addSuppressed(primaryFailure);
        throw failure;
    }

    private boolean isValidChestSave(String data) {
        if(data==null) return false;
        String[] lines=data.split("\\r?\\n");
        for(String line:lines) {
            if(line.isEmpty()) continue;
            String[] parts=line.split("\\|",-1);
            if(parts.length!=9 || parts[0].isEmpty() || parts[1].isEmpty()
                    || parts[2].isEmpty() || parts[7].isEmpty()) return false;
            try {
                Long.parseLong(parts[2]);
                Integer.parseInt(parts[3]);
                Integer.parseInt(parts[4]);
                Integer.parseInt(parts[5]);
                int slot=Integer.parseInt(parts[6]);
                int count=Integer.parseInt(parts[8]);
                if(slot<0 || slot>=WorldMechanics.Container.CHEST_SLOTS
                        || count<1 || count>64) return false;
            } catch(NumberFormatException invalidRecord) {
                return false;
            }
        }
        return true;
    }

    private boolean isValidOffhandSave(String data) {
        if(data==null) return false;
        if(data.trim().isEmpty()) return true;
        String[] parts=data.trim().split("\\|",-1);
        if(parts.length!=2) return false;
        ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(parts[0]);
        if(definition==null) return false;
        try {
            int count=Integer.parseInt(parts[1]);
            return count>=1 && count<=definition.getMaxStack();
        } catch(NumberFormatException invalidCount) {
            return false;
        }
    }

    private boolean saveChestContainers() {
        try {
            String prefix=chestPrefix();
            StringBuilder data=new StringBuilder();
            for(Map.Entry<String,WorldMechanics.Container> entry:chestContainers.entrySet()) {
                if(!entry.getKey().startsWith(prefix)) continue;
                WorldMechanics.Container container=entry.getValue();
                for(int slot=0;slot<container.size();slot++) {
                    String id=container.getItemId(slot);
                    int count=container.getCount(slot);
                    if(id!=null && count>0) {
                        data.append(entry.getKey()).append('|').append(slot).append('|')
                                .append(id).append('|').append(count).append('\n');
                    }
                }
            }
            FileHandle file=chestSaveFile();
            file.parent().mkdirs();
            writeTextAtomically(file,data.toString(),this::isValidChestSave);
            return true;
        } catch(Exception error) {
            Gdx.app.error("TSI Voxel","Container save failed",error);
            return false;
        }
    }

    private void loadChestContainers() {
        String prefix=chestPrefix();
        try {
            FileHandle file=chestSaveFile();
            String data=readTextWithBackup(file,this::isValidChestSave);
            if(data==null) return;
            Map<String,WorldMechanics.Container> restored=new HashMap<>();
            String[] lines=data.split("\\r?\\n");
            for(String line:lines) {
                if(line.isEmpty()) continue;
                String[] part=line.split("\\|",-1);
                String key=part[0]+"|"+part[1]+"|"+part[2]+"|"+part[3]+"|"+part[4]+"|"+part[5];
                if(!key.startsWith(prefix)) continue;
                int slot=Integer.parseInt(part[6]);
                int count=Integer.parseInt(part[8]);
                WorldMechanics.Container container=restored.computeIfAbsent(key,
                        ignored->new WorldMechanics.Container());
                if(container.getItemId(slot)==null) container.setSlot(slot,part[7],count);
            }
            chestContainers.keySet().removeIf(key->key.startsWith(prefix));
            chestContainers.putAll(restored);
        } catch(Exception error) {
            Gdx.app.error("TSI Voxel","Container load failed",error);
        }
    }

    private void transferInventoryToChest(int inventorySlot) {
        if(activeChest==null || inventorySlot<0 || inventorySlot>=SurvivalSystems.Inventory.SIZE) return;
        String id=inventory.getItemId(inventorySlot);
        int count=inventory.getCount(inventorySlot);
        if(id==null || count<=0) return;
        int moved=activeChest.add(id,count);
        if(moved>0) inventory.setSlot(inventorySlot,id,count-moved);
        status=moved>0?"Moved "+id+" x"+moved+" into chest":"Chest is full";
        if(moved>0) saveChestContainers();
    }

    private void transferChestToInventory(int chestSlot) {
        if(activeChest==null || chestSlot<0 || chestSlot>=activeChest.size()) return;
        String id=activeChest.getItemId(chestSlot);
        int count=activeChest.getCount(chestSlot);
        if(id==null || count<=0) return;
        int moved=inventory.add(id,count);
        if(moved>0) {
            activeChest.setSlot(chestSlot,id,count-moved);
            status="Moved "+id+" x"+moved+" into inventory";
            saveChestContainers();
        } else status="Inventory is full";
    }

    private FileHandle chunkRegionDirectory() {
        String folder="saves/regions-"
                +activeDimension.name().toLowerCase(java.util.Locale.ROOT)+"-"
                +gameMode.getMode().name().toLowerCase(java.util.Locale.ROOT)+"-"+worldSeed;
        FileHandle handle=Gdx.files.local(folder);
        handle.mkdirs();
        return handle;
    }

    /** Writes the current sparse edit set into independent compressed 32x32 region files. */
    private void saveChunkRegions(List<ChunkSystems.BlockEdit> edits) throws IOException {
        if(edits==null) throw new IOException("World chunk edit data is missing.");
        Map<ChunkSystems.ChunkPos,List<ChunkSystems.BlockEdit>> grouped=new java.util.LinkedHashMap<>();
        for(ChunkSystems.BlockEdit edit:edits) {
            ChunkSystems.ChunkPos position=ChunkSystems.ChunkPos.fromBlock(edit.x,edit.z);
            grouped.computeIfAbsent(position,ignored->new ArrayList<>()).add(edit);
        }
        try(ChunkRegionStore store=new ChunkRegionStore(chunkRegionDirectory().file().toPath())) {
            java.util.Set<ChunkSystems.ChunkPos> currentChunks=grouped.keySet();
            for(ChunkRegionStore.ChunkCoordinate stored:store.listStoredChunks()) {
                ChunkSystems.ChunkPos position=new ChunkSystems.ChunkPos(stored.x,stored.z);
                if(!currentChunks.contains(position)) store.removeChunk(stored.x,stored.z);
            }
            for(Map.Entry<ChunkSystems.ChunkPos,List<ChunkSystems.BlockEdit>> entry:grouped.entrySet()) {
                ChunkSystems.ChunkPos position=entry.getKey();
                byte[] encoded=ChunkEditRegionCodec.encode(position.x,position.z,entry.getValue());
                store.writeChunk(position.x,position.z,encoded);
            }
        }
    }

    /** Restores sparse edits from region files; corrupt chunks are reported and skipped individually. */
    private List<ChunkSystems.BlockEdit> loadChunkRegions() throws IOException {
        List<ChunkSystems.BlockEdit> restored=new ArrayList<>();
        FileHandle directory=chunkRegionDirectory();
        try(ChunkRegionStore store=new ChunkRegionStore(directory.file().toPath())) {
            for(ChunkRegionStore.StoredChunk record:store.readAllChunks()) {
                ChunkRegionStore.ChunkCoordinate coordinate=record.getCoordinate();
                try {
                    restored.addAll(ChunkEditRegionCodec.decode(coordinate.x,coordinate.z,record.getData()));
                } catch(IOException corruptChunk) {
                    Gdx.app.error("TSI Voxel","Skipping corrupt chunk region "
                            +coordinate+": "+corruptChunk.getMessage());
                }
            }
        }
        return restored;
    }

    private boolean saveWorld(boolean announce) {
        try {
            WorldSaveCodec.SaveData data=new WorldSaveCodec.SaveData();
            data.worldSeed=worldSeed;
            saveChunkRegions(world.exportChunkEdits());
            data.chunkStorage="REGION_V1";
            data.booleanGameRules=new HashMap<>(gameRules.copyBooleanValues());
            data.integerGameRules=new HashMap<>(gameRules.copyIntegerValues());
            data.playerWaypoints=gameRules.getPlayerWaypoints();
            data.playerX=camera.position.x;
            data.playerY=camera.position.y;
            data.playerZ=camera.position.z;
            data.health=stats.getHealth();
            data.hunger=stats.getHunger();
            data.inventoryIds=inventory.copyItemIds();
            data.inventoryCounts=inventory.copyCounts();
            data.selectedSlot=inventory.getSelectedSlot();
            data.totalWorldTicks=worldClock.getTotalTicks();
            data.dimension=activeDimension.name();
            data.weather=weatherCycle.getWeather().name();
            data.weatherTicksUntilChange=weatherCycle.getTicksUntilChange();
            data.weatherTransition=weatherCycle.getTransitionCount();
            data.gameMode=gameMode.getMode().name();
            data.hardcoreWorldLocked=gameMode.isHardcoreWorldLocked();
            data.blockStates=world.getBlockStateStore().exportRecords();
            data.blockEntities=blockEntityStore.exportRecords();
            data.equipment=equipment.toRecords();
            data.inventoryStackMetadata=inventoryMetadata.toRecords(inventory);
            for(CreatureSystems.Creature mob:mobs) {
                if(mob.isAlive()) data.mobs.add(new WorldSaveCodec.MobRecord(
                        mob.getKind().name().toLowerCase(java.util.Locale.ROOT),
                        mob.getX(),mob.getY(),mob.getZ(),mob.getHealth()));
            }
            FileHandle file=Gdx.files.local("saves/"+activeDimension.name().toLowerCase(java.util.Locale.ROOT)
                    +"-"+gameMode.getMode().name().toLowerCase(java.util.Locale.ROOT)+".json");
            file.parent().mkdirs();
            writeWorldSaveAtomically(file,WorldSaveCodec.encode(data));
            boolean chestSaved=saveChestContainers();
            boolean offhandSaved=saveOffhand();
            if(!chestSaved || !offhandSaved) {
                throw new IOException("One or more chest/offhand sidecar files could not be saved.");
            }
            if (announce) status="World saved locally";
            return true;
        } catch (Exception error) {
            status="Save failed: "+error.getMessage();
            return false;
        }
    }

    /**
     * Writes a verified temporary save, rotates the last valid save to .bak,
     * then renames the new file into place on the same filesystem.
     */
    private void writeWorldSaveAtomically(FileHandle destination,String json) throws IOException {
        FileHandle temporary=destination.sibling(destination.name()+".tmp");
        FileHandle backup=destination.sibling(destination.name()+".bak");
        FileHandle corrupt=destination.sibling(destination.name()+".corrupt-"+System.currentTimeMillis());
        destination.parent().mkdirs();
        if(temporary.exists() && !temporary.delete()) {
            throw new IOException("Could not clear the previous temporary save.");
        }

        boolean committed=false;
        boolean previousMoved=false;
        FileHandle previousLocation=null;
        try {
            try(FileOutputStream output=new FileOutputStream(temporary.file())) {
                output.write(json.getBytes(StandardCharsets.UTF_8));
                output.flush();
                output.getFD().sync();
            }
            WorldSaveCodec.decode(temporary.readString("UTF-8"));

            if(destination.exists()) {
                boolean previousIsValid;
                try {
                    WorldSaveCodec.decode(destination.readString("UTF-8"));
                    previousIsValid=true;
                } catch(Exception invalidPreviousSave) {
                    previousIsValid=false;
                }
                previousLocation=previousIsValid?backup:corrupt;
                if(previousLocation.exists() && !previousLocation.delete()) {
                    throw new IOException("Could not rotate the previous save backup.");
                }
                if(!destination.file().renameTo(previousLocation.file())) {
                    throw new IOException("Could not preserve the previous world save.");
                }
                previousMoved=true;
            }

            if(!temporary.file().renameTo(destination.file())) {
                if(previousMoved && !previousLocation.file().renameTo(destination.file())) {
                    throw new IOException("Save commit failed and the previous save remains at "
                            +previousLocation.path());
                }
                previousMoved=false;
                throw new IOException("Could not commit the verified temporary world save.");
            }
            committed=true;
        } finally {
            if(!committed && temporary.exists()) {
                //noinspection ResultOfMethodCallIgnored
                temporary.delete();
            }
        }
    }

    private void loadWorld() {
        try {
            blockStateStore.restoreRecords(java.util.Collections.emptyList());
            blockEntityStore.restoreRecords(java.util.Collections.emptyList(),stationRecipes);
            equipment.restore(java.util.Collections.emptyMap());
            inventoryMetadata.clear();
            FileHandle file=Gdx.files.local("saves/"+activeDimension.name().toLowerCase(java.util.Locale.ROOT)
                    +"-"+gameMode.getMode().name().toLowerCase(java.util.Locale.ROOT)+".json");
            if(!file.exists() && gameMode.getMode()==GameplayModes.Mode.SURVIVAL) {
                FileHandle legacy=Gdx.files.local("saves/"+activeDimension.name().toLowerCase(java.util.Locale.ROOT)+".json");
                if(legacy.exists()) file=legacy;
            }
            FileHandle backupFile=file.sibling(file.name()+".bak");
            if (!file.exists() && !backupFile.exists()) return;

            boolean recoveredFromBackup=false;
            WorldSaveCodec.SaveData data;
            try {
                if(!file.exists()) throw new IOException("Primary world save is missing.");
                data=WorldSaveCodec.decode(file.readString("UTF-8"));
            } catch(Exception primarySaveError) {
                if(!backupFile.exists()) throw primarySaveError;
                try {
                    data=WorldSaveCodec.decode(backupFile.readString("UTF-8"));
                    recoveredFromBackup=true;
                } catch(Exception backupSaveError) {
                    primarySaveError.addSuppressed(backupSaveError);
                    throw primarySaveError;
                }
            }
            if (data.version>=2 && !activeDimension.name().equals(data.dimension)) {
                status="Save belongs to a different dimension";
                return;
            }
            if (data.version>=4) {
                if(world!=null) world.dispose();
                worldSeed=data.worldSeed;
                world=new VoxelWorld(blocks,activeDimension,worldSeed,blockStateStore);
                if(data.version>=6) {
                    blockStateStore.restoreRecords(data.blockStates);
                    blockEntityStore.restoreRecords(data.blockEntities,stationRecipes);
                    equipment.restore(data.equipment);
                } else {
                    blockStateStore.restoreRecords(java.util.Collections.emptyList());
                    blockEntityStore.restoreRecords(java.util.Collections.emptyList(),stationRecipes);
                    equipment.restore(java.util.Collections.emptyMap());
                }
                List<ChunkSystems.BlockEdit> edits;
                if(data.version>=5 && "REGION_V1".equals(data.chunkStorage)) {
                    edits=loadChunkRegions();
                    // Preserve a recovery path for a hand-authored/early v5 save with inline edits.
                    if(edits.isEmpty() && data.chunkEdits!=null && !data.chunkEdits.isEmpty()) {
                        edits=new ArrayList<>();
                        for(WorldSaveCodec.ChunkEditRecord edit:data.chunkEdits) {
                            edits.add(new ChunkSystems.BlockEdit(edit.x,edit.y,edit.z,edit.blockId));
                        }
                    }
                } else {
                    edits=new ArrayList<>();
                    for(WorldSaveCodec.ChunkEditRecord edit:data.chunkEdits) {
                        edits.add(new ChunkSystems.BlockEdit(edit.x,edit.y,edit.z,edit.blockId));
                    }
                }
                world.restoreChunkEdits(edits);
                gameRules.restore(data.booleanGameRules,data.integerGameRules,data.playerWaypoints);
            } else {
                if (data.worldWidth!=VoxelWorld.WIDTH||data.worldHeight!=VoxelWorld.HEIGHT
                        ||data.worldDepth!=VoxelWorld.DEPTH) {
                    status="Legacy save dimensions differ from the 32-cube migration format";
                    return;
                }
                world.restoreBlockData(data.blocks);
                worldSeed=VoxelWorld.DEFAULT_SEED;
                gameRules=BedrockGameRules.standard();
            }
            camera.position.set(data.playerX,data.playerY,data.playerZ);
            world.streamAround(MathUtils.floor(camera.position.x),MathUtils.floor(camera.position.z));
            stats.restore(data.health,data.hunger);
            inventory.restore(data.inventoryIds,data.inventoryCounts,data.selectedSlot);
            if(data.version>=7) inventoryMetadata.restore(inventory,data.inventoryStackMetadata);
            else inventoryMetadata.clear();
            if (data.version>=2) {
                worldClock.setTotalTicks(data.totalWorldTicks);
                weatherCycle.restore(WorldSystems.Weather.valueOf(data.weather),
                        data.weatherTicksUntilChange,data.weatherTransition);
            } else {
                worldClock.setTotalTicks(0L);
                weatherCycle.restore(WorldSystems.Weather.CLEAR,12000L,0L);
            }
            if(data.version>=3) {
                if(!gameMode.getMode().name().equals(data.gameMode)) {
                    status="Save belongs to a different game mode";
                    return;
                }
                gameMode.restore(GameplayModes.Mode.valueOf(data.gameMode),data.hardcoreWorldLocked);
                selectedMode=gameMode.getMode();
            }
            worldTickAccumulator=0f;
            verticalVelocity=0f;
            onGround=false;
            fallStartHeight=camera.position.y;
            mobs.clear();
            for(WorldSaveCodec.MobRecord record:data.mobs) {
                CreatureSystems.MobKind kind=CreatureSystems.MobKind.valueOf(
                        record.type.toUpperCase(java.util.Locale.ROOT));
                CreatureSystems.Creature mob=new CreatureSystems.Creature(kind,record.x,record.y,record.z);
                mob.restoreHealth(record.health);
                mobs.add(mob);
            }
            status=recoveredFromBackup
                    ?"Recovered world from the last valid backup save"
                    :(gameMode.isHardcoreWorldLocked()
                    ?"Hardcore world is permanently locked after death":"World save loaded");
        } catch (Exception error) {
            status="Save load failed: "+error.getMessage();
        }
    }

    private void switchDimension() {
        WorldSystems.Dimension[] dimensions=WorldSystems.Dimension.values();
        int next=(activeDimension.ordinal()+1)%dimensions.length;
        if(!saveWorld(false)) {
            status="Dimension switch cancelled because the active world could not be saved.";
            return;
        }
        if (world!=null) world.dispose();
        activeDimension=dimensions[next];
        worldSeed=VoxelWorld.DEFAULT_SEED;
        world=new VoxelWorld(blocks,activeDimension,worldSeed,blockStateStore);
        int ground=world.getTopSolidY(VoxelWorld.DEFAULT_SPAWN_X,VoxelWorld.DEFAULT_SPAWN_Z);
        camera.position.set(VoxelWorld.DEFAULT_SPAWN_X,ground+2.62f,VoxelWorld.DEFAULT_SPAWN_Z+2f);
        verticalVelocity=0f;
        onGround=true;
        fallStartHeight=camera.position.y;
        mobs.clear();
        mobPaths.clear();
        populateWorldMobs();
        loadWorld();
        loadChestContainers();
        loadOffhand();
        status="Entered "+activeDimension.name()+" dimension";
    }

    private void openLanScreen() {
        screen=Screen.LAN;
        ensureLanEndpoint();
    }

    private void ensureLanEndpoint() {
        if(lanEndpoint!=null&&lanEndpoint.isRunning()) return;
        try {
            lanEndpoint=new LanMultiplayerSystems.UdpEndpoint(LanMultiplayerSystems.DEFAULT_PORT);
            lanEndpoint.start(this::onLanMessage);
            lanStatus="Listening on UDP port "+LanMultiplayerSystems.DEFAULT_PORT;
        } catch(Exception error) {
            lanEndpoint=null;
            lanStatus="LAN discovery could not start: "+error.getMessage();
        }
    }

    private void discoverLan() {
        ensureLanEndpoint();
        if(lanEndpoint==null||!lanEndpoint.isRunning()) return;
        lanPeers.expire(System.currentTimeMillis(),12000L);
        try {
            LanMultiplayerSystems.Message discover=LanMultiplayerSystems.Message.discover(
                    lanPlayerId,"TSI Voxel Player",System.currentTimeMillis());
            lanEndpoint.broadcast(discover,LanMultiplayerSystems.DEFAULT_PORT);
            lanStatus="Searching local Wi-Fi/LAN for TSI Voxel hosts...";
        } catch(Exception error) {
            lanStatus="LAN discovery failed: "+error.getMessage();
        }
    }

    private void onLanMessage(LanMultiplayerSystems.Message message) {
        if(message==null||message.playerId.equals(lanPlayerId)) return;
        if(message.type==LanMultiplayerSystems.Type.DISCOVER) {
            LanMultiplayerSystems.UdpEndpoint endpoint=lanEndpoint;
            if(endpoint!=null&&endpoint.isRunning()) {
                try {
                    endpoint.broadcast(LanMultiplayerSystems.Message.advertise(
                            lanSessionId,lanPlayerId,"TSI Voxel World",
                            LanMultiplayerSystems.DEFAULT_PORT,System.currentTimeMillis()),
                            LanMultiplayerSystems.DEFAULT_PORT);
                } catch(Exception error) {
                    lanStatus="Could not advertise local world: "+error.getMessage();
                }
            }
        } else if(message.type==LanMultiplayerSystems.Type.ADVERTISE
                ||message.type==LanMultiplayerSystems.Type.PLAYER_STATE
                ||message.type==LanMultiplayerSystems.Type.HEARTBEAT) {
            lanPeers.update(message,"local-network",System.currentTimeMillis());
            Gdx.app.postRunnable(() -> lanStatus="Found "+lanPeers.size()+" local peer(s).");
        } else if(message.type==LanMultiplayerSystems.Type.JOIN
                &&lanSessionId.equals(message.sessionId)) {
            LanMultiplayerSystems.UdpEndpoint endpoint=lanEndpoint;
            if(endpoint!=null&&endpoint.isRunning()) {
                try {
                    endpoint.broadcast(LanMultiplayerSystems.Message.welcome(
                            lanSessionId,lanPlayerId,"TSI Voxel Host",System.currentTimeMillis()),
                            LanMultiplayerSystems.DEFAULT_PORT);
                    Gdx.app.postRunnable(() -> lanStatus=message.displayName+" requested to join. "
                            +"Discovery handshake sent; gameplay sync is not enabled yet.");
                } catch(Exception error) {
                    lanStatus="Could not reply to LAN join: "+error.getMessage();
                }
            }
        } else if(message.type==LanMultiplayerSystems.Type.WELCOME) {
            lanPeers.update(message,"local-network",System.currentTimeMillis());
            if(joiningLanSession!=null&&joiningLanSession.equals(message.sessionId)) {
                Gdx.app.postRunnable(() -> lanStatus="LAN handshake with "+message.displayName
                        +" succeeded. Shared-world replication is not enabled yet.");
            }
        } else if(message.type==LanMultiplayerSystems.Type.LEAVE) {
            lanPeers.update(message,"local-network",System.currentTimeMillis());
            Gdx.app.postRunnable(() -> lanStatus="A peer left the local session.");
        }
    }

    private void joinLanPeer(int index) {
        List<LanMultiplayerSystems.Peer> peers=lanPeers.all();
        if(index<0||index>=peers.size()) return;
        LanMultiplayerSystems.Peer peer=peers.get(index);
        if(peer.getPlayerId().equals(lanPlayerId)) return;
        ensureLanEndpoint();
        if(lanEndpoint==null||!lanEndpoint.isRunning()) return;
        joiningLanSession=peer.getSessionId();
        try {
            lanEndpoint.broadcast(LanMultiplayerSystems.Message.join(
                    peer.getSessionId(),lanPlayerId,"TSI Voxel Player",System.currentTimeMillis()),
                    LanMultiplayerSystems.DEFAULT_PORT);
            lanStatus="Join request broadcast to "+peer.getDisplayName()+"...";
        } catch(Exception error) {
            lanStatus="LAN join request failed: "+error.getMessage();
        }
    }

    private void openServerCheck() {
        Gdx.input.getTextInput(new com.badlogic.gdx.Input.TextInputListener() {
            @Override public void input(String text) {
                String url=text==null?"":text.trim();
                if (!(url.startsWith("http://")||url.startsWith("https://"))) {
                    serverStatus="Use a server signalling URL beginning with http:// or https://.";
                    return;
                }
                pendingServerUrl=url;
                checkBedrockServer(url);
            }
            @Override public void canceled() { serverStatus="Server check cancelled."; }
        },"Bedrock server signalling URL","https://example.org","https://");
    }

    private void checkBedrockServer(String url) {
        if (networkBusy) return;
        networkBusy=true;
        serverStatus="Checking NetherNet capability endpoint...";
        networkExecutor.execute(() -> {
            String result;
            try {
                com.tsi.bedrock.sdk.BedrockServerProbe.ServerInfo info=
                        com.tsi.bedrock.sdk.BedrockServerProbe.probe(url);
                result="NetherNet endpoint detected: "+info.getName()+" • "+info.getVersion()
                        +" • "+info.getPlayers()+"/"+info.getMaxPlayers()
                        +". Authenticated login and gameplay transport are not yet wired in this build.";
            } catch (Exception error) {
                result="Server check failed: "+error.getMessage();
            }
            final String message=result;
            Gdx.app.postRunnable(() -> { serverStatus=message; networkBusy=false; });
        });
    }

    private void renderHud() {
        float width=Gdx.graphics.getWidth(), height=Gdx.graphics.getHeight();
        float cx=width*0.5f, cy=height*0.5f;
        hudCamera.setToOrtho(false,width,height);
        shapes.setProjectionMatrix(hudCamera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        if(screen==Screen.TITLE) {
            boolean canImportMods=modImportAction!=null;
            shapes.setColor(0f,0f,0f,0.30f);
            shapes.rect(0f,0f,width,height);
            JavaUiTheme.drawWindow(shapes,cx-190f,cy-(canImportMods?205f:180f),
                    380f,canImportMods?410f:360f);
            if(canImportMods) {
                JavaUiTheme.drawButton(shapes,cx-145f,cy+70f,290f,34f,false);
                JavaUiTheme.drawButton(shapes,cx-145f,cy+24f,290f,34f,false);
                JavaUiTheme.drawButton(shapes,cx-145f,cy-22f,290f,34f,false);
                JavaUiTheme.drawButton(shapes,cx-145f,cy-68f,290f,34f,false);
                JavaUiTheme.drawButton(shapes,cx-145f,cy-114f,290f,34f,false);
            } else {
                JavaUiTheme.drawButton(shapes,cx-145f,cy+59f,290f,34f,false);
                JavaUiTheme.drawButton(shapes,cx-145f,cy+13f,290f,34f,false);
                JavaUiTheme.drawButton(shapes,cx-145f,cy-33f,290f,34f,false);
                JavaUiTheme.drawButton(shapes,cx-145f,cy-79f,290f,34f,false);
            }
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined);
            batch.begin();
            font.setColor(0.17f,0.28f,0.20f,1f);
            font.getData().setScale(2.15f);
            drawUiTextCentered("TSI VOXEL",cx,cy+145f);
            font.getData().setScale(1f);
            font.setColor(0.12f,0.12f,0.12f,1f);
            drawUiTextCentered("Singleplayer",cx,canImportMods?cy+91f:cy+80f);
            drawUiTextCentered("Multiplayer",cx,canImportMods?cy+45f:cy+34f);
            drawUiTextCentered("Options...",cx,canImportMods?cy-1f:cy-12f);
            drawUiTextCentered("Quit Game",cx,canImportMods?cy-47f:cy-58f);
            if(canImportMods) drawUiTextCentered("Import .TMOD",cx,cy-93f);
            font.getData().setScale(0.72f);
            font.setColor(0.18f,0.18f,0.18f,1f);
            drawUiTextCentered("Independent voxel sandbox • Java-style interface",cx,canImportMods?cy-157f:cy-125f);
            font.getData().setScale(0.68f);
            drawUiTextCentered("Not affiliated with Mojang Studios or Microsoft",cx,canImportMods?cy-181f:cy-151f);
            font.getData().setScale(1f);
            batch.end();
            return;
        }

        if(screen==Screen.MODE_SELECT) {
            shapes.setColor(0f,0f,0f,0.45f); shapes.rect(0f,0f,width,height);
            JavaUiTheme.drawWindow(shapes,cx-300f,cy-230f,600f,460f);
            GameplayModes.Mode[] modes=GameplayModes.Mode.values();
            for(int i=0;i<modes.length;i++) {
                JavaUiTheme.drawButton(shapes,cx-230f,cy+103f-i*52f,460f,39f,
                        modes[i]==selectedMode);
            }
            JavaUiTheme.drawButton(shapes,cx-110f,cy-190f,220f,32f,false);
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.setColor(0.12f,0.12f,0.12f,1f);
            font.getData().setScale(1.35f);
            drawUiTextCentered("Singleplayer",cx,cy+178f);
            font.getData().setScale(0.86f);
            String[] descriptions={
                "Health, hunger, resource gathering and hostile mobs",
                "Unlimited catalogue, flight and invulnerability",
                "Survival rules with permanent world lock after death",
                "Mining checks tools and placement uses an allowlist",
                "Noclip flight without mining, placing or attacking"
            };
            for(int i=0;i<modes.length;i++) {
                float rowY=cy+103f-i*52f;
                font.setColor(0.10f,0.10f,0.10f,1f);
                drawUiTextCentered(modes[i].name(),cx,rowY+22f);
                font.getData().setScale(0.63f);
                font.setColor(0.20f,0.20f,0.20f,1f);
                drawUiTextCentered(descriptions[i],cx,rowY+7f);
                font.getData().setScale(0.86f);
            }
            font.getData().setScale(0.88f);
            drawUiTextCentered("Back",cx,cy-178f);
            font.getData().setScale(1f);
            batch.end();
            return;
        }

        if(screen==Screen.LAN) {
            shapes.setColor(0f,0f,0f,0.45f); shapes.rect(0f,0f,width,height);
            JavaUiTheme.drawWindow(shapes,cx-310f,cy-230f,620f,460f);
            JavaUiTheme.drawButton(shapes,cx-250f,cy+151f,500f,34f,false);
            JavaUiTheme.drawButton(shapes,cx-250f,cy+106f,500f,34f,false);
            List<LanMultiplayerSystems.Peer> peers=lanPeers.all();
            for(int i=0;i<Math.min(5,peers.size());i++) {
                JavaUiTheme.drawButton(shapes,cx-250f,cy+62f-i*38f,500f,31f,false);
            }
            JavaUiTheme.drawButton(shapes,cx-100f,cy-193f,200f,31f,false);
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.setColor(0.12f,0.12f,0.12f,1f); font.getData().setScale(1.30f);
            drawUiTextCentered("Multiplayer",cx,cy+192f);
            font.getData().setScale(0.90f);
            drawUiTextCentered("Scan for LAN Worlds",cx,cy+173f);
            drawUiTextCentered("Server Tools",cx,cy+128f);
            font.getData().setScale(0.76f);
            drawUiTextCentered("Local network games",cx,cy+88f);
            for(int i=0;i<Math.min(5,peers.size());i++) {
                LanMultiplayerSystems.Peer peer=peers.get(i);
                String label=peer.getDisplayName()+"  •  JOIN";
                drawUiTextCentered(label,cx,cy+81f-i*38f);
            }
            font.getData().setScale(0.68f);
            font.setColor(0.20f,0.20f,0.20f,1f);
            drawUiTextCentered(lanStatus,cx,cy-151f);
            font.getData().setScale(0.88f);
            font.setColor(0.12f,0.12f,0.12f,1f);
            drawUiTextCentered("Back",cx,cy-181f);
            font.getData().setScale(1f);
            batch.end();
            return;
        }

        if(screen==Screen.CHEST) {
            shapes.setColor(0f,0f,0f,0.48f); shapes.rect(0f,0f,width,height);
            JavaUiTheme.drawWindow(shapes,cx-340f,cy-235f,680f,470f);
            float gridX=cx-190f;
            for(int row=0;row<3;row++) for(int col=0;col<9;col++) {
                JavaUiTheme.drawSlot(shapes,gridX+col*42f,cy+128f-row*42f,36f,false);
            }
            JavaUiTheme.drawSeparator(shapes,cx-310f,cy+6f,620f);
            for(int row=0;row<4;row++) for(int col=0;col<9;col++) {
                int modelSlot=row==3?col:9+row*9+col;
                JavaUiTheme.drawSlot(shapes,gridX+col*42f,cy-57f-row*42f,36f,
                        !gameMode.isCreative() && modelSlot==inventory.getSelectedSlot());
            }
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.setColor(0.12f,0.12f,0.12f,1f); font.getData().setScale(1.05f);
            drawUiTextCentered("Chest",cx,cy+194f);
            font.getData().setScale(0.78f);
            drawUiTextCentered("Chest",cx-280f,cy+165f);
            for(int i=0;i<27;i++) {
                String id=activeChest==null?null:activeChest.getItemId(i);
                if(id!=null) {
                    int col=i%9,row=i/9;
                    float x=gridX+col*42f, y=cy+128f-row*42f;
                    drawUiItem(id,activeChest.getCount(i),x,y,36f);
                }
            }
            font.getData().setScale(0.78f);
            drawUiTextCentered("Inventory",cx-275f,cy-18f);
            for(int display=0;display<36;display++) {
                int modelSlot=inventoryModelSlot(display);
                String id=inventory.getItemId(modelSlot);
                if(id!=null) {
                    int col=display%9,row=display/9;
                    float x=gridX+col*42f,y=cy-57f-row*42f;
                    drawUiItem(id,inventory.getCount(modelSlot),x,y,36f);
                }
            }
            font.getData().setScale(0.64f);
            drawUiTextCentered("Tap an item slot to move the complete stack • Esc closes",cx,cy-218f);
            font.getData().setScale(1f);
            batch.end();
            return;
        }

        if(screen==Screen.WORLD) {
            boolean showSurvivalBars=gameMode.usesHunger() && !gameMode.isCreative()
                    && !gameMode.isSpectator();
            if(showSurvivalBars) {
                for(int i=0;i<10;i++) {
                    float x=cx-165f+i*16f;
                    boolean heartFull=stats.getHealth()>=((i+1)*2f);
                    boolean heartHalf=!heartFull && stats.getHealth()>(i*2f);
                    shapes.setColor(0.17f,0.08f,0.08f,1f);
                    shapes.rect(x+2f,76f,10f,6f);
                    shapes.rect(x+4f,72f,6f,5f);
                    shapes.rect(x+5f,69f,4f,3f);
                    if(heartFull || heartHalf) {
                        shapes.setColor(0.82f,0.10f,0.16f,1f);
                        shapes.rect(x+3f,77f,4f,4f);
                        shapes.rect(x+8f,77f,4f,4f);
                        shapes.rect(x+2f,73f,11f,5f);
                        shapes.rect(x+4f,70f,7f,4f);
                        if(heartHalf) shapes.rect(x+2f,73f,5f,5f);
                    }
                    float food=stats.getHunger();
                    boolean foodFull=food>=((i+1)*2f);
                    boolean foodHalf=!foodFull && food>(i*2f);
                    shapes.setColor(0.25f,0.18f,0.08f,1f);
                    shapes.rect(cx+18f+i*16f+2f,72f,10f,9f);
                    if(foodFull || foodHalf) {
                        shapes.setColor(0.80f,0.53f,0.14f,1f);
                        shapes.rect(cx+18f+i*16f+3f,77f,8f,4f);
                        shapes.rect(cx+18f+i*16f+2f,73f,10f,5f);
                        if(foodHalf) shapes.rect(cx+18f+i*16f+2f,73f,5f,5f);
                    }
                }
            }

            shapes.setColor(1f,1f,1f,0.95f);
            shapes.rect(cx-1f,cy-7f,2f,14f);
            shapes.rect(cx-7f,cy-1f,14f,2f);

            float hotbarStart=cx-171f;
            JavaUiTheme.drawSlot(shapes,hotbarStart-43f,17f,36f,false);
            for(int i=0;i<9;i++) {
                JavaUiTheme.drawSlot(shapes,hotbarStart+i*38f,17f,36f,i==inventory.getSelectedSlot());
            }

            if(isAndroidTouchDevice()) {
                shapes.setColor(0f,0f,0f,0.28f);
                shapes.circle(72f,88f,42f);
                shapes.setColor(0.76f,0.76f,0.76f,0.65f);
                shapes.circle(72f+moveStrafe*20f,88f+moveForward*20f,14f);
                JavaUiTheme.drawButton(shapes,width-188f,76f,64f,34f,false);
                JavaUiTheme.drawButton(shapes,width-116f,76f,64f,34f,false);
                JavaUiTheme.drawButton(shapes,width-188f,34f,64f,34f,false);
                JavaUiTheme.drawButton(shapes,width-116f,34f,64f,34f,false);
                JavaUiTheme.drawButton(shapes,width-82f,height-126f,62f,34f,false);
                JavaUiTheme.drawButton(shapes,width-82f,height-82f,62f,34f,false);
            }
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.setColor(Color.WHITE);
            if(showSurvivalBars) {
                font.getData().setScale(0.62f);
                font.draw(batch,"HP "+Math.round(stats.getHealth()),cx-165f,102f);
                font.draw(batch,"FOOD "+Math.round(stats.getHunger()),cx+18f,102f);
            }
            for(int i=0;i<9;i++) {
                String id=inventory.getItemId(i);
                if(id!=null) drawUiItem(id,inventory.getCount(i),hotbarStart+i*38f,17f,36f);
            }
            if(offhandItemId!=null) drawUiItem(offhandItemId,offhandCount,hotbarStart-43f,17f,36f);
            font.getData().setScale(0.74f);
            if(gameRules.getBoolean("showcoordinates")) {
                font.draw(batch,"XYZ "+MathUtils.floor(camera.position.x)+" "
                        +MathUtils.floor(camera.position.y)+" "+MathUtils.floor(camera.position.z),16f,height-18f);
            }
            font.draw(batch,environmentLabel(),width-170f,height-18f);
            font.setColor(1f,1f,1f,0.82f);
            font.getData().setScale(0.70f);
            font.draw(batch,status,16f,24f);
            if(isAndroidTouchDevice()) {
                font.setColor(0.10f,0.10f,0.10f,1f);
                font.getData().setScale(0.62f);
                drawUiTextCentered("MINE",width-156f,97f);
                drawUiTextCentered("USE",width-84f,97f);
                drawUiTextCentered("HIT",width-156f,55f);
                drawUiTextCentered("JUMP",width-84f,55f);
                drawUiTextCentered("BAG",width-51f,height-104f);
                drawUiTextCentered("ESC",width-51f,height-60f);
            }
            font.getData().setScale(1f);
            batch.end();
            return;
        }

        if(screen==Screen.INVENTORY) {
            shapes.setColor(0f,0f,0f,0.48f); shapes.rect(0f,0f,width,height);
            if(gameMode.isCreative()) {
                JavaUiTheme.drawWindow(shapes,cx-400f,cy-240f,800f,480f);
                String[] tabs={"All","Build","Natural","Functional","Redstone","Tools","Combat","Food","Materials"};
                for(int i=0;i<tabs.length;i++) {
                    JavaUiTheme.drawTab(shapes,cx-380f+i*80f,cy+121f,76f,28f,i==creativeCategory);
                }
                JavaUiTheme.drawButton(shapes,cx+150f,cy+160f,220f,28f,false);
                JavaUiTheme.drawButton(shapes,cx+205f,cy-28f,75f,32f,false);
                JavaUiTheme.drawButton(shapes,cx+285f,cy-28f,75f,32f,false);
                for(int row=0;row<3;row++) for(int col=0;col<9;col++) {
                    JavaUiTheme.drawSlot(shapes,cx-188f+col*42f,cy+55f-row*42f,36f,false);
                }
                for(int col=0;col<9;col++) {
                    JavaUiTheme.drawSlot(shapes,cx-188f+col*42f,cy-112f,36f,
                            col==inventory.getSelectedSlot());
                }
            } else {
                JavaUiTheme.drawWindow(shapes,cx-330f,cy-205f,660f,410f);
                for(int row=0;row<4;row++) {
                    JavaUiTheme.drawSlot(shapes,cx-300f,cy+52f-row*46f,36f,false);
                }
                for(int row=0;row<4;row++) for(int col=0;col<9;col++) {
                    int display=row*9+col;
                    int model=inventoryModelSlot(display);
                    JavaUiTheme.drawSlot(shapes,cx-188f+col*42f,cy+91f-row*42f,36f,
                            row==3 && model==inventory.getSelectedSlot());
                }
                JavaUiTheme.drawSlot(shapes,cx+218f,cy-35f,36f,false);
            }
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.setColor(0.12f,0.12f,0.12f,1f);
            font.getData().setScale(1.15f);
            drawUiTextCentered(gameMode.isCreative()?"Creative Inventory":"Inventory",cx,cy+174f);
            font.getData().setScale(0.75f);
            if(gameMode.isCreative()) {
                String[] tabs={"All","Build","Natural","Functional","Redstone","Tools","Combat","Food","Materials"};
                for(int i=0;i<tabs.length;i++) drawUiTextCentered(tabs[i],cx-342f+i*80f,cy+141f);
                font.getData().setScale(0.68f);
                font.setColor(0.17f,0.17f,0.17f,1f);
                drawUiTextCentered(creativeSearch.isEmpty()?"Search Items":creativeSearch,cx+260f,cy+178f);
                List<String> items=creativeItemsForUi();
                int pageSize=27;
                int pages=Math.max(1,(items.size()+pageSize-1)/pageSize);
                creativeCatalogPage=MathUtils.clamp(creativeCatalogPage,0,pages-1);
                for(int display=0;display<pageSize;display++) {
                    int index=creativeCatalogPage*pageSize+display;
                    if(index>=items.size()) break;
                    int col=display%9,row=display/9;
                    String id=items.get(index);
                    float x=cx-188f+col*42f,y=cy+55f-row*42f;
                    drawUiItem(id,1,x,y,36f);
                }
                for(int col=0;col<9;col++) {
                    String id=inventory.getItemId(col);
                    if(id!=null) drawUiItem(id,inventory.getCount(col),cx-188f+col*42f,cy-112f,36f);
                }
                font.getData().setScale(0.70f);
                font.draw(batch,"Page "+(creativeCatalogPage+1)+" / "+pages,cx+165f,cy-45f);
                font.getData().setScale(0.68f);
                drawUiTextCentered("‹",cx+242f,cy-18f);
                drawUiTextCentered("›",cx+322f,cy-18f);
                font.getData().setScale(1f);
                font.draw(batch,"Selected hotbar slot: "+(inventory.getSelectedSlot()+1),cx+150f,cy-80f);
            } else {
                font.getData().setScale(0.78f);
                font.draw(batch,"Storage",cx-188f,cy+150f);
                for(int display=0;display<36;display++) {
                    int col=display%9,row=display/9;
                    int model=inventoryModelSlot(display);
                    String id=inventory.getItemId(model);
                    if(id!=null) drawUiItem(id,inventory.getCount(model),
                            cx-188f+col*42f,cy+91f-row*42f,36f);
                }
                font.draw(batch,"Armor",cx-310f,cy+120f);
                ItemCatalog.ArmorSlot[] armorSlots=ItemCatalog.ArmorSlot.values();
                for(int row=0;row<armorSlots.length;row++) {
                    ItemStackSystems.ItemStack armorStack=equipment.getArmor(armorSlots[row]);
                    if(armorStack!=null) drawUiItem(armorStack.getItemId(),armorStack.getCount(),
                            cx-300f,cy+52f-row*46f,36f);
                }
                font.getData().setScale(0.68f);
                font.draw(batch,"Armor points: "+equipment.getArmorPoints(),cx-310f,cy-142f);
                font.getData().setScale(0.75f);
                font.draw(batch,"Offhand  [F]",cx+190f,cy+18f);
                if(offhandItemId!=null) drawUiItem(offhandItemId,offhandCount,cx+218f,cy-35f,36f);
                font.getData().setScale(0.68f);
                font.draw(batch,"Click a slot to swap with the selected hotbar slot",cx-188f,cy-158f);
            }
            font.getData().setScale(1f);
            batch.end();
            return;
        }

        if(screen==Screen.CRAFTING) {
            shapes.setColor(0f,0f,0f,0.48f);
            shapes.rect(0f,0f,width,height);
            JavaUiTheme.drawWindow(shapes,cx-390f,cy-240f,780f,480f);

            if(activeStation==null) {
                for(int row=0;row<manualGridSize;row++) for(int col=0;col<manualGridSize;col++) {
                    int slot=row*manualGridSize+col;
                    JavaUiTheme.drawSlot(shapes,cx-330f+col*42f,cy+76f-row*42f,36f,
                            slot==selectedManualCraftingSlot);
                }
                JavaUiTheme.drawSlot(shapes,cx-188f,cy+34f,36f,false);
                shapes.setColor(0.20f,0.20f,0.20f,1f);
                shapes.rect(cx-235f,cy+49f,26f,2f);
                shapes.rect(cx-214f,cy+38f,2f,24f);
            } else {
                for(int row=0;row<2;row++) for(int col=0;col<3;col++) {
                    int slot=row*3+col;
                    JavaUiTheme.drawSlot(shapes,cx-340f+col*42f,cy+58f-row*42f,36f,
                            slot==selectedStationSlot);
                }
                JavaUiTheme.drawSlot(shapes,cx-340f,cy-36f,36f,selectedStationSlot==6);
                JavaUiTheme.drawSlot(shapes,cx-220f,cy+24f,40f,false);
                JavaUiTheme.drawSlot(shapes,cx-220f,cy-28f,40f,false);
                JavaUiTheme.drawSeparator(shapes,cx-350f,cy-50f,250f);
            }

            JavaUiTheme.drawSeparator(shapes,cx-350f,cy-60f,345f);
            for(int row=0;row<4;row++) for(int col=0;col<9;col++) {
                JavaUiTheme.drawSlot(shapes,cx-350f+col*38f,cy-72f-row*38f,32f,
                        row==3 && col==inventory.getSelectedSlot());
            }

            JavaUiTheme.drawButton(shapes,cx+36f,cy+155f,300f,28f,false);
            List<?> recipes=activeStation==null?craftingRecipesForUi():stationRecipesForUi();
            int pageSize=7;
            int pages=Math.max(1,(recipes.size()+pageSize-1)/pageSize);
            craftingPage=MathUtils.clamp(craftingPage,0,pages-1);
            for(int row=0;row<pageSize;row++) {
                int index=craftingPage*pageSize+row;
                if(index>=recipes.size()) break;
                boolean ready;
                if(activeStation==null) {
                    CraftingSystem.Recipe recipe=(CraftingSystem.Recipe)recipes.get(index);
                    ready=crafting.canCraft(inventory,recipe.getOutputId(),manualGridSize);
                } else {
                    StationRecipeSystem.Recipe recipe=(StationRecipeSystem.Recipe)recipes.get(index);
                    ready=activeStationEntity!=null && activeStationEntity.canStart(recipe);
                }
                JavaUiTheme.drawButton(shapes,cx+36f,cy+107f-row*39f,300f,31f,ready);
            }
            JavaUiTheme.drawButton(shapes,cx+42f,cy-195f,120f,30f,false);
            JavaUiTheme.drawButton(shapes,cx+210f,cy-195f,120f,30f,false);
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined);
            batch.begin();
            font.setColor(0.12f,0.12f,0.12f,1f);
            font.getData().setScale(1.10f);
            String craftingTitle=activeStation==null
                    ?(manualGridSize==3?"Crafting Table":"Crafting")
                    :activeStation.name().replace('_',' ');
            drawUiTextCentered(craftingTitle,cx,cy+205f);
            font.getData().setScale(0.73f);
            if(activeStation==null) {
                drawUiTextCentered(manualGridSize==3?"3 × 3 Manual Crafting Grid":"2 × 2 Manual Crafting Grid",
                        cx-265f,cy+118f);
                drawUiTextCentered("Tap a grid slot, then an inventory stack",cx-170f,cy-56f);
                for(int row=0;row<manualGridSize;row++) for(int col=0;col<manualGridSize;col++) {
                    CraftingSystem.Stack stack=manualCraftingGrid.get(row*manualGridSize+col);
                    if(stack!=null) drawUiItem(stack.getItemId(),stack.getCount(),
                            cx-330f+col*42f,cy+76f-row*42f,36f);
                }
                CraftingSystem.Match match=crafting.findMatch(manualCraftingGrid,
                        manualGridSize==2?CraftingSystem.INVENTORY_STATION:CraftingSystem.TABLE_STATION);
                if(match!=null) drawUiItem(match.getRecipe().getOutputId(),
                        match.getRecipe().getOutputCount(),cx-188f,cy+34f,36f);
            } else {
                drawUiTextCentered("Block-entity inputs • fuel • output",cx-220f,cy+113f);
                if(activeStationEntity!=null) {
                    for(int slot=0;slot<6;slot++) {
                        int row=slot/3,col=slot%3;
                        ItemStackSystems.ItemStack stack=activeStationEntity.getSlot(slot);
                        if(stack!=null) drawUiItem(stack.getItemId(),stack.getCount(),
                                cx-340f+col*42f,cy+58f-row*42f,36f);
                    }
                    ItemStackSystems.ItemStack fuel=activeStationEntity.getSlot(6);
                    ItemStackSystems.ItemStack output=activeStationEntity.getSlot(7);
                    ItemStackSystems.ItemStack byproduct=activeStationEntity.getSlot(8);
                    if(fuel!=null) drawUiItem(fuel.getItemId(),fuel.getCount(),cx-340f,cy-36f,36f);
                    if(output!=null) drawUiItem(output.getItemId(),output.getCount(),cx-220f,cy+24f,40f);
                    if(byproduct!=null) drawUiItem(byproduct.getItemId(),byproduct.getCount(),cx-220f,cy-28f,40f);
                    font.getData().setScale(0.66f);
                    font.draw(batch,"Progress "+activeStationEntity.getProgressTicks()
                            +" / "+activeStationEntity.getTotalProgressTicks(),cx-350f,cy-62f);
                    font.draw(batch,"Fuel "+activeStationEntity.getRemainingFuelTicks()
                            +"  Charges "+activeStationEntity.getBrewingCharges(),cx-350f,cy-82f);
                }
            }

            font.setColor(0.12f,0.12f,0.12f,1f);
            font.getData().setScale(0.68f);
            drawUiTextCentered("Player Inventory",cx-175f,cy-62f);
            for(int display=0;display<36;display++) {
                int col=display%9,row=display/9;
                int model=inventoryModelSlot(display);
                String id=inventory.getItemId(model);
                if(id!=null) drawUiItem(id,inventory.getCount(model),
                        cx-350f+col*38f,cy-72f-row*38f,32f);
            }

            drawUiTextCentered("Recipe Book",cx+185f,cy+190f);
            font.setColor(0.18f,0.18f,0.18f,1f);
            font.getData().setScale(0.67f);
            drawUiTextCentered(craftingSearch.isEmpty()?"Search Recipes":craftingSearch,cx+186f,cy+174f);
            for(int row=0;row<pageSize;row++) {
                int index=craftingPage*pageSize+row;
                if(index>=recipes.size()) break;
                String output;
                int count;
                boolean ready;
                if(activeStation==null) {
                    CraftingSystem.Recipe recipe=(CraftingSystem.Recipe)recipes.get(index);
                    output=recipe.getOutputId(); count=recipe.getOutputCount();
                    ready=crafting.canCraft(inventory,output,manualGridSize);
                } else {
                    StationRecipeSystem.Recipe recipe=(StationRecipeSystem.Recipe)recipes.get(index);
                    output=recipe.getOutputId(); count=recipe.getOutputCount();
                    ready=activeStationEntity!=null && activeStationEntity.canStart(recipe);
                }
                float rowY=cy+119f-row*39f;
                font.setColor(ready?0.12f:0.42f,ready?0.20f:0.16f,ready?0.12f:0.16f,1f);
                drawUiTextCentered(formatItemName(output)+" ×"+count,cx+186f,rowY);
            }
            font.setColor(0.12f,0.12f,0.12f,1f);
            font.getData().setScale(0.78f);
            drawUiTextCentered("Page "+(craftingPage+1)+" / "+pages,cx+186f,cy-177f);
            drawUiTextCentered("Previous",cx+102f,cy-175f);
            drawUiTextCentered("Next",cx+270f,cy-175f);
            font.getData().setScale(1f);
            batch.end();
            return;
        }
        shapes.setColor(0f,0f,0f,0.48f); shapes.rect(0f,0f,width,height);
        if(screen==Screen.PAUSE) {
            JavaUiTheme.drawWindow(shapes,cx-275f,cy-190f,550f,380f);
            JavaUiTheme.drawButton(shapes,cx-240f,cy+120f,480f,34f,false);
            JavaUiTheme.drawButton(shapes,cx-240f,cy+72f,230f,34f,false);
            JavaUiTheme.drawButton(shapes,cx+10f,cy+72f,230f,34f,false);
            JavaUiTheme.drawButton(shapes,cx-240f,cy+24f,230f,34f,false);
            JavaUiTheme.drawButton(shapes,cx+10f,cy+24f,230f,34f,false);
            JavaUiTheme.drawButton(shapes,cx-240f,cy-78f,480f,34f,false);
        } else if(screen==Screen.SETTINGS) {
            JavaUiTheme.drawWindow(shapes,cx-280f,cy-175f,560f,350f);
            JavaUiTheme.drawButton(shapes,cx-132f,cy+12f,56f,34f,false);
            JavaUiTheme.drawButton(shapes,cx+76f,cy+12f,56f,34f,false);
            JavaUiTheme.drawButton(shapes,cx-100f,cy-119f,200f,34f,false);
        } else if(screen==Screen.GAMERULES) {
            JavaUiTheme.drawWindow(shapes,cx-340f,cy-225f,680f,450f);
            List<String> names=gameruleNames();
            int pages=Math.max(1,(names.size()+6)/7);
            gamerulePage=MathUtils.clamp(gamerulePage,0,pages-1);
            for(int row=0;row<7;row++) {
                int index=gamerulePage*7+row;
                if(index<names.size()) JavaUiTheme.drawButton(shapes,cx-300f,cy+120f-row*37f,600f,29f,false);
            }
            JavaUiTheme.drawButton(shapes,cx-205f,cy-190f,120f,30f,false);
            JavaUiTheme.drawButton(shapes,cx+85f,cy-190f,120f,30f,false);
        } else if(screen==Screen.DEATH) {
            JavaUiTheme.drawWindow(shapes,cx-250f,cy-160f,500f,320f);
            if(!gameMode.isHardcoreWorldLocked()) {
                JavaUiTheme.drawButton(shapes,cx-210f,cy-20f,420f,36f,false);
                JavaUiTheme.drawButton(shapes,cx-210f,cy-78f,420f,36f,false);
            } else {
                JavaUiTheme.drawButton(shapes,cx-210f,cy-78f,420f,36f,false);
            }
        } else if(screen==Screen.SERVERS) {
            JavaUiTheme.drawWindow(shapes,cx-310f,cy-180f,620f,360f);
            JavaUiTheme.drawButton(shapes,cx-210f,cy-64f,420f,36f,false);
            JavaUiTheme.drawButton(shapes,cx-130f,cy-132f,260f,34f,false);
        }
        shapes.end();

        batch.setProjectionMatrix(hudCamera.combined); batch.begin();
        font.setColor(0.12f,0.12f,0.12f,1f);
        font.getData().setScale(1.18f);
        String title=screen==Screen.PAUSE?"Game Menu":screen==Screen.SETTINGS?"Options"
                :screen==Screen.GAMERULES?"World Rules":screen==Screen.DEATH?"You Died!"
                :"Server Tools";
        drawUiTextCentered(title,cx,cy+155f);
        font.getData().setScale(0.80f);

        if(screen==Screen.PAUSE) {
            drawUiTextCentered("Back to Game",cx,cy+142f);
            drawUiTextCentered("Save World",cx-125f,cy+94f);
            drawUiTextCentered("Load World",cx+125f,cy+94f);
            drawUiTextCentered("Options...",cx-125f,cy+46f);
            drawUiTextCentered("World Rules",cx+125f,cy+46f);
            drawUiTextCentered("Save and Quit to Title",cx,cy-56f);
        } else if(screen==Screen.SETTINGS) {
            drawUiTextCentered("Field of View",cx,cy+75f);
            drawUiTextCentered(Integer.toString(Math.round(fov)),cx,cy+24f);
            drawUiTextCentered("−",cx-104f,cy+35f);
            drawUiTextCentered("+",cx+104f,cy+35f);
            font.getData().setScale(0.68f);
            drawUiTextCentered("Java-style GUI profile",cx,cy-42f);
            drawUiTextCentered("Interface style is enabled",cx,cy-64f);
            font.getData().setScale(0.80f);
            drawUiTextCentered("Done",cx,cy-108f);
        } else if(screen==Screen.GAMERULES) {
            List<String> names=gameruleNames();
            int pages=Math.max(1,(names.size()+6)/7);
            drawUiTextCentered("Page "+(gamerulePage+1)+" / "+pages,cx,cy+186f);
            for(int row=0;row<7;row++) {
                int index=gamerulePage*7+row;
                if(index>=names.size()) break;
                String name=names.get(index),value;
                if(gameRules.hasBooleanRule(name)) value=gameRules.getBoolean(name)?"ON":"OFF";
                else if(gameRules.hasIntegerRule(name)) value=Integer.toString(gameRules.getInteger(name));
                else value=gameRules.getPlayerWaypoints();
                font.draw(batch,name.toUpperCase(java.util.Locale.ROOT)+" : "+value,cx-285f,cy+140f-row*37f);
            }
            font.getData().setScale(0.72f);
            drawUiTextCentered("Previous",cx-145f,cy-171f);
            drawUiTextCentered("Next",cx+145f,cy-171f);
            font.getData().setScale(0.80f);
        } else if(screen==Screen.DEATH) {
            font.setColor(0.60f,0.04f,0.04f,1f);
            font.getData().setScale(2.0f);
            drawUiTextCentered("You Died!",cx,cy+90f);
            font.setColor(0.12f,0.12f,0.12f,1f);
            font.getData().setScale(0.82f);
            if(gameMode.isHardcoreWorldLocked()) {
                drawUiTextCentered("This Hardcore world is locked",cx,cy+28f);
                drawUiTextCentered("Return to Title",cx,cy-54f);
            } else {
                drawUiTextCentered("Your inventory is retained in this prototype.",cx,cy+52f);
                drawUiTextCentered("Respawn",cx,cy+2f);
                drawUiTextCentered("Title Menu",cx,cy-56f);
            }
        } else if(screen==Screen.SERVERS) {
            font.getData().setScale(0.76f);
            font.draw(batch,serverStatus,cx-275f,cy+74f);
            font.setColor(0.12f,0.12f,0.12f,1f);
            font.getData().setScale(0.82f);
            drawUiTextCentered("Check Server Address",cx,cy-40f);
            drawUiTextCentered("Back to Multiplayer",cx,cy-108f);
            font.getData().setScale(0.68f);
            drawUiTextCentered("This check reads signalling metadata; it is not an authenticated game login.",cx,cy-155f);
        }
        font.setColor(0.20f,0.20f,0.20f,1f);
        font.getData().setScale(0.64f);
        drawUiTextCentered("TSI Voxel • Independent Java voxel sandbox",cx,cy-217f);
        font.getData().setScale(1f);
        batch.end();
    }

    private void drawUiTextCentered(String value,float centerX,float baselineY) {
        com.badlogic.gdx.graphics.g2d.GlyphLayout layout=
                new com.badlogic.gdx.graphics.g2d.GlyphLayout(font,value);
        font.draw(batch,value,centerX-layout.width*0.5f,baselineY);
    }


    private void syncCursorCapture() {
        if(Gdx.app==null || isAndroidTouchDevice()) return;
        boolean shouldCapture=screen==Screen.WORLD;
        if(shouldCapture!=cursorCaptured) {
            Gdx.input.setCursorCatched(shouldCapture);
            cursorCaptured=shouldCapture;
            mouseLookReady=false;
        }
    }

    private boolean isGameplayScreen() {
        return screen==Screen.WORLD || screen==Screen.INVENTORY
                || screen==Screen.CHEST || screen==Screen.CRAFTING;
    }

    private boolean isAndroidTouchDevice() {
        return Gdx.app!=null && Gdx.app.getType()==Application.ApplicationType.Android;
    }

    private String offhandSavePath() {
        return "saves/offhand-"+activeDimension.name().toLowerCase(java.util.Locale.ROOT)
                +"-"+gameMode.getMode().name().toLowerCase(java.util.Locale.ROOT)+"-"+worldSeed+".dat";
    }

    private boolean saveOffhand() {
        try {
            FileHandle file=Gdx.files.local(offhandSavePath());
            file.parent().mkdirs();
            String value=offhandItemId==null || offhandCount<=0
                    ?"":offhandItemId+"|"+offhandCount;
            writeTextAtomically(file,value,this::isValidOffhandSave);
            return true;
        } catch(Exception error) {
            Gdx.app.error("TSI Voxel","Offhand save failed",error);
            return false;
        }
    }

    private void loadOffhand() {
        offhandItemId=null;
        offhandCount=0;
        try {
            FileHandle file=Gdx.files.local(offhandSavePath());
            String data=readTextWithBackup(file,this::isValidOffhandSave);
            if(data==null || data.trim().isEmpty()) return;
            String[] parts=data.trim().split("\\|",-1);
            offhandItemId=parts[0];
            offhandCount=Integer.parseInt(parts[1]);
        } catch(Exception error) {
            Gdx.app.error("TSI Voxel","Offhand load failed",error);
        }
    }

    private void swapOffhandItem() {
        int slot=inventory.getSelectedSlot();
        String heldId=inventory.getItemId(slot);
        int heldCount=inventory.getCount(slot);
        inventory.setSlot(slot,offhandItemId,offhandCount);
        offhandItemId=heldId;
        offhandCount=heldCount;
        saveOffhand();
        status=offhandItemId==null?"Offhand cleared":"Offhand: "+formatItemName(offhandItemId);
    }

    private void useBlockOrItem() {
        VoxelWorld.RayHit hit=world.raycast(camera.position,camera.direction,5.5f);
        if(hit!=null) {
            BlockRegistry.BlockType target=blocks.get(world.getBlock(hit.x,hit.y,hit.z));
            if(target!=null) {
                String id=target.getId();
                if(id.contains("chest") || id.contains("barrel")
                        || "tsi:crafting_table".equals(id)) {
                    openCraftingScreen();
                    return;
                }
                for(StationRecipeSystem.Station station:StationRecipeSystem.Station.values()) {
                    if(station.getBlockId().equals(id)) {
                        openCraftingScreen();
                        return;
                    }
                }
            }
        }
        placeBlock();
    }

    private String formatItemName(String itemId) {
        if(itemId==null) return "Empty";
        ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(itemId);
        if(definition!=null) return definition.getDisplayName();
        String raw=itemId.substring(itemId.indexOf(':')+1).replace('_',' ');
        StringBuilder result=new StringBuilder(raw.length());
        boolean upper=true;
        for(int i=0;i<raw.length();i++) {
            char ch=raw.charAt(i);
            result.append(upper?Character.toUpperCase(ch):ch);
            upper=Character.isWhitespace(ch);
        }
        return result.toString();
    }

    private void drawUiItem(String id,int count,float x,float y,float size) {
        if(id==null || count<=0) return;
        int tile=textureForItem(id);
        batch.draw(textureAtlas.region(tile),x+4f,y+4f,size-8f,size-8f);
        if(count>1) {
            font.getData().setScale(0.62f);
            font.setColor(1f,1f,1f,1f);
            String amount=Integer.toString(count);
            float textWidth=amount.length()*5.2f;
            font.draw(batch,amount,x+size-textWidth-3f,y+6f);
            font.getData().setScale(1f);
        }
    }

    private List<String> creativeItemsForUi() {
        List<String> all=creativeItemIds();
        List<String> filtered=new ArrayList<>();
        String search=creativeSearch.trim().toLowerCase(java.util.Locale.ROOT);
        for(String id:all) {
            String lower=id.toLowerCase(java.util.Locale.ROOT);
            if(!search.isEmpty() && !lower.contains(search)
                    && !formatItemName(id).toLowerCase(java.util.Locale.ROOT).contains(search)) continue;
            if(!creativeTabMatches(lower,creativeCategory)) continue;
            filtered.add(id);
        }
        return filtered;
    }

    private boolean creativeTabMatches(String id,int tab) {
        if(tab==0) return true;
        if(tab==1) return containsAny(id,"planks","stairs","slab","wall","brick","stone",
                "glass","wool","concrete","terracotta","fence","door","trapdoor");
        if(tab==2) return containsAny(id,"grass","dirt","sand","log","wood","leaves","sapling",
                "ore","deepslate","gravel","clay","snow","flower","mushroom","water","ice");
        if(tab==3) return containsAny(id,"chest","barrel","furnace","smoker","crafting_table",
                "anvil","hopper","brewing","stonecutter","enchanting","bed","torch");
        if(tab==4) return containsAny(id,"redstone","repeater","comparator","piston","observer",
                "lever","button","pressure_plate","dispenser","dropper","target");
        if(tab==5) return containsAny(id,"pickaxe","axe","shovel","hoe","shears","fishing_rod",
                "flint_and_steel","bucket","compass","clock");
        if(tab==6) return containsAny(id,"sword","bow","arrow","shield","helmet","chestplate",
                "leggings","boots","trident","crossbow","armor");
        if(tab==7) return containsAny(id,"beef","pork","chicken","mutton","fish","salmon","bread",
                "apple","carrot","potato","stew","cookie","cake","melon","berry","food");
        return containsAny(id,"ingot","nugget","coal","charcoal","diamond","emerald","lapis",
                "quartz","stick","string","leather","paper","book","wheat","gunpowder",
                "blaze","netherite","redstone_dust","flint");
    }

    private boolean containsAny(String value,String... needles) {
        for(String needle:needles) if(value.contains(needle)) return true;
        return false;
    }

    private void openCreativeSearch() {
        Gdx.input.getTextInput(new Input.TextInputListener() {
            @Override public void input(String text) {
                creativeSearch=text==null?"":text.trim();
                creativeCatalogPage=0;
            }
            @Override public void canceled() { }
        },"Search Items",creativeSearch,"Enter item name");
    }

    private void openCraftingSearch() {
        Gdx.input.getTextInput(new Input.TextInputListener() {
            @Override public void input(String text) {
                craftingSearch=text==null?"":text.trim();
                craftingPage=0;
            }
            @Override public void canceled() { }
        },"Search Recipes",craftingSearch,"Enter recipe name");
    }

    private List<CraftingSystem.Recipe> craftingRecipesForUi() {
        List<CraftingSystem.Recipe> result=new ArrayList<>();
        String search=craftingSearch.trim().toLowerCase(java.util.Locale.ROOT);
        for(CraftingSystem.Recipe recipe:crafting.getRecipes()) {
            String output=recipe.getOutputId();
            if(search.isEmpty() || output.toLowerCase(java.util.Locale.ROOT).contains(search)
                    || formatItemName(output).toLowerCase(java.util.Locale.ROOT).contains(search)) {
                result.add(recipe);
            }
        }
        return result;
    }

    private List<StationRecipeSystem.Recipe> stationRecipesForUi() {
        List<StationRecipeSystem.Recipe> result=new ArrayList<>();
        if(activeStation==null) return result;
        String search=craftingSearch.trim().toLowerCase(java.util.Locale.ROOT);
        for(StationRecipeSystem.Recipe recipe:stationRecipes.getRecipes(activeStation)) {
            String output=recipe.getOutputId();
            if(search.isEmpty() || output.toLowerCase(java.util.Locale.ROOT).contains(search)
                    || formatItemName(output).toLowerCase(java.util.Locale.ROOT).contains(search)) {
                result.add(recipe);
            }
        }
        return result;
    }

    private int inventoryModelSlot(int displaySlot) {
        int row=displaySlot/9;
        int col=displaySlot%9;
        return row==3?col:9+row*9+col;
    }

    private void closeGuiToWorld() {
        activeChest=null;
        activeChestKey=null;
        screen=Screen.WORLD;
    }

    private List<String> creativeItemIds() {
        List<String> ids=new ArrayList<>();
        for(BlockRegistry.BlockType block:blocks.all()) ids.add(block.getId());
        for(ItemCatalog.ItemDefinition item:ItemCatalog.standard().all()) {
            if(!ids.contains(item.getId())) ids.add(item.getId());
        }
        return ids;
    }


    private List<String> gameruleNames() {
        List<String> names=new ArrayList<>(gameRules.copyBooleanValues().keySet());
        names.addAll(gameRules.copyIntegerValues().keySet());
        names.add("playerwaypoints");
        return names;
    }

    private int maxGameruleValue(String name) {
        if("randomtickspeed".equals(name)) return 4096;
        if("functioncommandlimit".equals(name)) return 10000;
        if("spawnradius".equals(name)) return 128;
        if("playerssleepingpercentage".equals(name)) return 100;
        if("maxcommandchainlength".equals(name)) return 1000000;
        return 0;
    }

    private void beginSelectedMode() {
        gameMode=new GameplayModes.Session(selectedMode);
        gameRules=BedrockGameRules.standard();
        stats.restore(20f,20f);
        inventory.clear();
        creativeCatalogPage=0;
        creativeCategory=0;
        creativeSearch="";
        craftingSearch="";
        if(gameMode.isCreative()) {
            List<String> initial=creativeItemIds();
            for(int i=0;i<Math.min(9,initial.size());i++) {
                String id=initial.get(i);
                inventory.setSlot(i,id,ItemCatalog.standard().getMaxStack(id));
            }
        } else {
            inventory.add("tsi:grass",16);
            inventory.add("tsi:wood",8);
            inventory.add("tsi:stone",8);
        }
        mobs.clear();
        screen=Screen.WORLD;
        populateWorldMobs();
        loadWorld();
        loadChestContainers();
        loadOffhand();
        if(!gameMode.canEnterWorld()) {
            screen=Screen.TITLE;
            status="HARDCORE WORLD LOCKED • choose a different mode or create a separate save";
            return;
        }
        status="Started "+gameMode.getMode().name()+" mode";
    }

    private int textureForItem(String id) {
        if (id==null) return 3;
        if (id.contains("grass")) return 1;
        if (id.contains("dirt")) return 2;
        if (id.contains("wood")||id.contains("plank")) return 7;
        if (id.contains("stone")||id.contains("cobble")) return 8;
        if (id.contains("sand")) return 4;
        if (id.contains("wool")) return 10;
        if (id.contains("coal")) return 11;
        if (id.contains("iron")) return 12;
        if (id.contains("gold")) return 13;
        if (id.contains("obsidian")) return 15;
        return 3;
    }

    private void panel(float x,float y,float w,float h,int rgba) {
        if(screen==Screen.WORLD && (w>200f || h>50f)) {
            shapes.setColor(new Color(rgba));
            shapes.rect(x,y,w,h);
        } else {
            JavaUiTheme.drawPanel(shapes,x,y,w,h,rgba);
        }
    }

    private void drawButtonText(String label,float x,float y) {
        Color previous=new Color(font.getColor());
        font.setColor(0.12f,0.12f,0.12f,1f);
        font.draw(batch,label,x,y);
        font.setColor(previous);
    }

    private void updateAnglesFromCamera() {
        yaw=MathUtils.atan2(camera.direction.z,camera.direction.x)*MathUtils.radiansToDegrees;
        pitch=MathUtils.asin(MathUtils.clamp(camera.direction.y,-1f,1f))*MathUtils.radiansToDegrees;
    }

    private void updateCameraDirection() {
        float yr=yaw*MathUtils.degreesToRadians, pr=pitch*MathUtils.degreesToRadians;
        camera.direction.set(MathUtils.cos(yr)*MathUtils.cos(pr),MathUtils.sin(pr),
                MathUtils.sin(yr)*MathUtils.cos(pr)).nor();
        camera.up.set(Vector3.Y);
    }

    @Override public void pause() {
        if (world!=null && camera!=null) saveWorld(false);
    }

    @Override public void resize(int width,int height) {
        if (camera!=null) { camera.viewportWidth=width; camera.viewportHeight=height; camera.update(); }
        if (hudCamera!=null) hudCamera.setToOrtho(false,width,height);
    }

    @Override public void dispose() {
        if (world!=null) world.dispose();
        if (worldShader!=null) worldShader.dispose();
        if (textureAtlas!=null) textureAtlas.dispose();
        if (shapes!=null) shapes.dispose();
        if (mobShapes!=null) mobShapes.dispose();
        if (batch!=null) batch.dispose();
        if (font!=null) font.dispose();
        if(lanEndpoint!=null) lanEndpoint.close();
        networkExecutor.shutdownNow();
    }

    private final class Controls extends InputAdapter {
        @Override public boolean touchDown(int screenX,int screenY,int pointer,int button) {
            float width=Gdx.graphics.getWidth(),height=Gdx.graphics.getHeight();
            float x=screenX,y=height-screenY;
            float cx=width*0.5f,cy=height*0.5f;

            if(screen==Screen.TITLE) {
                if(x>=cx-150f && x<=cx+150f) {
                    if(modImportAction!=null) {
                        if(y>=cy+70f && y<=cy+104f) screen=Screen.MODE_SELECT;
                        else if(y>=cy+24f && y<=cy+58f) openLanScreen();
                        else if(y>=cy-22f && y<=cy+12f) {
                            settingsFromTitle=true;
                            screen=Screen.SETTINGS;
                        } else if(y>=cy-68f && y<=cy-34f) Gdx.app.exit();
                        else if(y>=cy-114f && y<=cy-80f) modImportAction.run();
                    } else {
                        if(y>=cy+59f && y<=cy+93f) screen=Screen.MODE_SELECT;
                        else if(y>=cy+13f && y<=cy+47f) openLanScreen();
                        else if(y>=cy-33f && y<=cy+1f) {
                            settingsFromTitle=true;
                            screen=Screen.SETTINGS;
                        } else if(y>=cy-79f && y<=cy-45f) Gdx.app.exit();
                    }
                }
                return true;
            }

            if(screen==Screen.MODE_SELECT) {
                if(x>=cx-235f && x<=cx+235f && y>=cy-105f && y<=cy+142f) {
                    int row=(int)Math.floor((cy+142f-y)/52f);
                    GameplayModes.Mode[] modes=GameplayModes.Mode.values();
                    if(row>=0 && row<modes.length) {
                        selectedMode=modes[row];
                        beginSelectedMode();
                    }
                } else if(y>=cy-194f && y<=cy-155f) {
                    screen=Screen.TITLE;
                }
                return true;
            }

            if(screen==Screen.LAN) {
                if(x>=cx-255f && x<=cx+255f && y>=cy+151f && y<=cy+185f) {
                    discoverLan();
                } else if(x>=cx-255f && x<=cx+255f && y>=cy+106f && y<=cy+140f) {
                    screen=Screen.SERVERS;
                } else if(x>=cx-255f && x<=cx+255f && y>=cy-95f && y<=cy+93f) {
                    int index=(int)Math.floor((cy+93f-y)/38f);
                    if(index>=0 && index<Math.min(5,lanPeers.size())) joinLanPeer(index);
                } else if(y>=cy-198f && y<=cy-160f) {
                    if(lanEndpoint!=null) lanEndpoint.close();
                    lanEndpoint=null;
                    screen=Screen.TITLE;
                }
                return true;
            }

            if(screen==Screen.SERVERS) {
                if(x>=cx-215f && x<=cx+215f && y>=cy-68f && y<=cy-25f) {
                    openServerCheck();
                } else if(y>=cy-138f && y<=cy-95f) {
                    screen=Screen.LAN;
                }
                return true;
            }

            if(screen==Screen.DEATH) {
                if(gameMode.isHardcoreWorldLocked()) {
                    screen=Screen.TITLE;
                    return true;
                }
                if(x>=cx-215f && x<=cx+215f && y>=cy-24f && y<=cy+18f) {
                    respawn();
                    screen=Screen.WORLD;
                } else if(x>=cx-215f && x<=cx+215f && y>=cy-82f && y<=cy-40f) {
                    screen=Screen.TITLE;
                }
                return true;
            }

            if(screen==Screen.WORLD) {
                if(!isAndroidTouchDevice()) {
                    if(button==Input.Buttons.LEFT) {
                        breakBlock();
                        return true;
                    }
                    if(button==Input.Buttons.RIGHT) {
                        useBlockOrItem();
                        return true;
                    }
                    if(button==Input.Buttons.MIDDLE) {
                        lookPointer=pointer;
                        lastLookX=x;
                        lastLookY=screenY;
                        return true;
                    }
                    return false;
                }

                float hotbarLeft=cx-171f;
                if(y>=17f && y<=53f && x>=hotbarLeft-45f && x<=hotbarLeft+9f*38f) {
                    if(x<hotbarLeft-3f) {
                        swapOffhandItem();
                    } else {
                        int slot=MathUtils.clamp((int)((x-hotbarLeft)/38f),0,8);
                        inventory.selectSlot(slot);
                    }
                    return true;
                }
                if(x>=width-86f && y>=height-85f) {
                    saveWorld(false);
                    screen=Screen.PAUSE;
                    return true;
                }
                if(x>=width-86f && y>=height-130f && y<height-85f) {
                    screen=Screen.INVENTORY;
                    return true;
                }
                if(x>=width-192f && x<=width-120f && y>=72f && y<=114f) {
                    breakBlock();
                    return true;
                }
                if(x>=width-120f && x<=width-48f && y>=72f && y<=114f) {
                    useBlockOrItem();
                    return true;
                }
                if(x>=width-192f && x<=width-120f && y>=30f && y<72f) {
                    attackMob();
                    return true;
                }
                if(x>=width-120f && x<=width-48f && y>=30f && y<72f) {
                    if(gameMode.canFly()) {
                        camera.position.y=Math.min(VoxelWorld.MAX_Y+24,camera.position.y+1f);
                    } else {
                        verticalVelocity=8.2f;
                        onGround=false;
                        fallStartHeight=camera.position.y;
                    }
                    return true;
                }
                if(x<width*0.30f && y<180f) {
                    movementPointer=pointer;
                    moveStartX=x;
                    moveStartY=screenY;
                    updateMovement(screenX,screenY);
                    return true;
                }
                lookPointer=pointer;
                lastLookX=x;
                lastLookY=screenY;
                return true;
            }

            if(screen==Screen.INVENTORY) {
                if(gameMode.isCreative()) {
                    if(y>=cy+160f && y<=cy+190f && x>=cx+145f && x<=cx+375f) {
                        openCreativeSearch();
                        return true;
                    }
                    if(y>=cy+121f && y<=cy+151f && x>=cx-382f && x<=cx+340f) {
                        int tab=MathUtils.clamp((int)((x-(cx-380f))/80f),0,8);
                        creativeCategory=tab;
                        creativeCatalogPage=0;
                        return true;
                    }
                    float gridX=cx-188f;
                    if(y>=cy-31f && y<=cy+92f && x>=gridX && x<gridX+9f*42f) {
                        int col=MathUtils.clamp((int)((x-gridX)/42f),0,8);
                        int row=MathUtils.clamp((int)((cy+92f-y)/42f),0,2);
                        int display=row*9+col;
                        List<String> items=creativeItemsForUi();
                        int index=creativeCatalogPage*27+display;
                        if(index<items.size()) {
                            String id=items.get(index);
                            int max=ItemCatalog.standard().getMaxStack(id);
                            inventory.setSlot(inventory.getSelectedSlot(),id,max);
                            status="Selected "+formatItemName(id);
                        }
                        return true;
                    }
                    if(y>=cy-112f && y<=cy-76f && x>=gridX && x<gridX+9f*42f) {
                        int slot=MathUtils.clamp((int)((x-gridX)/42f),0,8);
                        inventory.selectSlot(slot);
                        return true;
                    }
                    if(y>=cy-28f && y<=cy+4f && x>=cx+205f && x<=cx+365f) {
                        List<String> items=creativeItemsForUi();
                        int pages=Math.max(1,(items.size()+26)/27);
                        creativeCatalogPage=MathUtils.clamp(creativeCatalogPage+(x<cx+285f?-1:1),0,pages-1);
                        return true;
                    }
                } else {
                    if(x>=cx-322f && x<=cx-278f && y>=cy-94f && y<=cy+88f) {
                        int row=MathUtils.clamp((int)((cy+88f-y)/46f),0,3);
                        equipSelectedArmor(ItemCatalog.ArmorSlot.values()[row]);
                        return true;
                    }
                    float gridX=cx-188f;
                    if(x>=gridX && x<gridX+9f*42f && y>=cy-38f && y<=cy+130f) {
                        int col=MathUtils.clamp((int)((x-gridX)/42f),0,8);
                        int row=MathUtils.clamp((int)((cy+127f-y)/42f),0,3);
                        int modelSlot=inventoryModelSlot(row*9+col);
                        if(row==3) {
                            inventory.selectSlot(col);
                        } else {
                            inventory.swapSlots(modelSlot,inventory.getSelectedSlot());
                        }
                        status="Inventory updated";
                        return true;
                    }
                    if(x>=cx+214f && x<=cx+258f && y>=cy-40f && y<=cy+5f) {
                        swapOffhandItem();
                        return true;
                    }
                }
                closeGuiToWorld();
                return true;
            }

            if(screen==Screen.CHEST) {
                if(activeChest==null) { closeGuiToWorld(); return true; }
                float gridX=cx-190f;
                if(x>=gridX && x<gridX+9f*42f && y>=cy+43f && y<=cy+164f) {
                    int col=MathUtils.clamp((int)((x-gridX)/42f),0,8);
                    int row=MathUtils.clamp((int)((cy+164f-y)/42f),0,2);
                    transferChestToInventory(row*9+col);
                } else if(x>=gridX && x<gridX+9f*42f && y>=cy-195f && y<=cy-20f) {
                    int col=MathUtils.clamp((int)((x-gridX)/42f),0,8);
                    int row=MathUtils.clamp((int)((cy-21f-y)/42f),0,3);
                    transferInventoryToChest(inventoryModelSlot(row*9+col));
                } else {
                    closeGuiToWorld();
                }
                return true;
            }

            if(screen==Screen.CRAFTING) {
                if(x>=cx+34f && x<=cx+340f && y>=cy+153f && y<=cy+187f) {
                    openCraftingSearch();
                    return true;
                }
                if(y>=cy-198f && y<=cy-162f) {
                    if(x>=cx+36f && x<=cx+168f) {
                        craftingPage=Math.max(0,craftingPage-1);
                        return true;
                    }
                    if(x>=cx+204f && x<=cx+340f) {
                        int total=activeStation==null?craftingRecipesForUi().size():stationRecipesForUi().size();
                        int pages=Math.max(1,(total+6)/7);
                        craftingPage=Math.min(pages-1,craftingPage+1);
                        return true;
                    }
                }
                if(activeStation==null) {
                    float gridX=cx-330f, gridY=cy+76f;
                    if(x>=gridX && x<=gridX+manualGridSize*42f
                            && y>=gridY-(manualGridSize-1)*42f
                            && y<=gridY+36f) {
                        int col=(int)((x-gridX)/42f);
                        int row=(int)((gridY+36f-y)/42f);
                        if(col>=0 && col<manualGridSize && row>=0 && row<manualGridSize) {
                            selectedManualCraftingSlot=row*manualGridSize+col;
                            if(button==Input.Buttons.RIGHT) returnManualGridStack(selectedManualCraftingSlot);
                            return true;
                        }
                    }
                    if(x>=cx-208f && x<=cx-168f && y>=cy+25f && y<=cy+65f) {
                        craftManualGrid();
                        return true;
                    }
                } else if(activeStationEntity!=null) {
                    float inputX=cx-340f;
                    if(x>=inputX && x<inputX+3f*42f && y>=cy+16f && y<=cy+94f) {
                        int col=MathUtils.clamp((int)((x-inputX)/42f),0,2);
                        int row=y>=cy+58f?0:1;
                        selectedStationSlot=row*3+col;
                        if(button==Input.Buttons.RIGHT) extractStationSlot(selectedStationSlot);
                        return true;
                    }
                    if(x>=cx-340f && x<=cx-300f && y>=cy-40f && y<=cy) {
                        selectedStationSlot=6;
                        if(button==Input.Buttons.RIGHT) extractStationSlot(6);
                        return true;
                    }
                    if(x>=cx-225f && x<=cx-185f && y>=cy+20f && y<=cy+60f) {
                        extractStationSlot(7);
                        return true;
                    }
                    if(x>=cx-225f && x<=cx-185f && y>=cy-30f && y<=cy+10f) {
                        extractStationSlot(8);
                        return true;
                    }
                }
                float inventoryX=cx-350f;
                if(x>=inventoryX && x<inventoryX+9f*38f && y>=cy-190f && y<=cy-40f) {
                    int col=MathUtils.clamp((int)((x-inventoryX)/38f),0,8);
                    int row=MathUtils.clamp((int)((cy-40f-y)/38f),0,3);
                    int inventorySlot=inventoryModelSlot(row*9+col);
                    if(activeStation!=null) moveInventoryToStation(inventorySlot);
                    else moveInventoryToManualGrid(inventorySlot);
                    return true;
                }
                if(x>=cx+32f && x<=cx+340f && y>=cy-132f && y<=cy+139f) {
                    int row=MathUtils.clamp((int)Math.floor((cy+138f-y)/39f),0,6);
                    int index=craftingPage*7+row;
                    if(activeStation!=null && activeStationEntity!=null) {
                        List<StationRecipeSystem.Recipe> recipes=stationRecipesForUi();
                        if(index<recipes.size()) {
                            StationRecipeSystem.Recipe recipe=recipes.get(index);
                            status=activeStationEntity.start(recipe)
                                    ?"Station started "+formatItemName(recipe.getOutputId())
                                    :"Insert the correct ingredients/fuel and clear output space";
                        }
                    } else {
                        List<CraftingSystem.Recipe> recipes=craftingRecipesForUi();
                        if(index<recipes.size()) {
                            CraftingSystem.Recipe recipe=recipes.get(index);
                            status=crafting.craft(inventory,recipe.getOutputId(),craftingGridSize())
                                    ?"Crafted "+formatItemName(recipe.getOutputId())
                                    :"Missing ingredients or inventory space";
                        }
                    }
                    return true;
                }
                closeGuiToWorld();
                return true;
            }

            if(screen==Screen.PAUSE) {
                if(x>=cx-245f && x<=cx+245f && y>=cy+118f && y<=cy+156f) {
                    screen=Screen.WORLD;
                } else if(y>=cy+70f && y<=cy+110f) {
                    if(x<cx) saveWorld(true);
                    else { loadWorld(); loadOffhand(); }
                } else if(y>=cy+22f && y<=cy+62f) {
                    if(x<cx) { settingsFromTitle=false; screen=Screen.SETTINGS; }
                    else { gamerulePage=0; screen=Screen.GAMERULES; }
                } else if(y>=cy-84f && y<=cy-40f) {
                    if(saveWorld(true)) screen=Screen.TITLE;
                    else status="Cannot leave this world until its save succeeds.";
                } else {
                    screen=Screen.WORLD;
                }
                return true;
            }

            if(screen==Screen.SETTINGS) {
                if(y>=cy+10f && y<=cy+50f && x>=cx-135f && x<=cx-72f) {
                    fov=MathUtils.clamp(fov-5f,50f,100f);
                    camera.fieldOfView=fov;
                    camera.update();
                } else if(y>=cy+10f && y<=cy+50f && x>=cx+70f && x<=cx+135f) {
                    fov=MathUtils.clamp(fov+5f,50f,100f);
                    camera.fieldOfView=fov;
                    camera.update();
                } else if(y>=cy-125f && y<=cy-80f) {
                    screen=settingsFromTitle?Screen.TITLE:Screen.PAUSE;
                }
                return true;
            }

            if(screen==Screen.GAMERULES) {
                List<String> names=gameruleNames();
                int pages=Math.max(1,(names.size()+6)/7);
                if(y>=cy-207f && y<=cy-170f) {
                    gamerulePage=MathUtils.clamp(gamerulePage+(x<cx?-1:1),0,pages-1);
                    return true;
                }
                if(x>=cx-305f && x<=cx+305f && y>=cy-145f && y<=cy+151f) {
                    int row=MathUtils.clamp((int)Math.floor((cy+149f-y)/37f),0,6);
                    int index=gamerulePage*7+row;
                    if(index<names.size()) {
                        String name=names.get(index);
                        if(gameRules.hasBooleanRule(name)) {
                            gameRules.setBoolean(name,!gameRules.getBoolean(name));
                        } else if(gameRules.hasIntegerRule(name)) {
                            int direction=x<cx? -1:1;
                            gameRules.setInteger(name,MathUtils.clamp(
                                    gameRules.getInteger(name)+direction,0,maxGameruleValue(name)));
                        } else {
                            gameRules.setPlayerWaypoints(
                                    "everyone".equals(gameRules.getPlayerWaypoints())?"off":"everyone");
                        }
                        status="World rule updated: "+name;
                        saveWorld(false);
                    }
                } else {
                    screen=Screen.PAUSE;
                }
                return true;
            }

            return true;
        }

        private void updateMovement(int screenX,int screenY) {
            moveStrafe=MathUtils.clamp((screenX-moveStartX)/52f,-1f,1f);
            moveForward=MathUtils.clamp((moveStartY-screenY)/52f,-1f,1f);
        }

        @Override public boolean mouseMoved(int screenX,int screenY) {
            if(screen!=Screen.WORLD || isAndroidTouchDevice()) return false;
            if(!mouseLookReady) {
                lastMouseX=screenX;
                lastMouseY=screenY;
                mouseLookReady=true;
                return true;
            }
            float dx=screenX-lastMouseX;
            float dy=screenY-lastMouseY;
            lastMouseX=screenX;
            lastMouseY=screenY;
            yaw-=dx*0.18f;
            pitch=MathUtils.clamp(pitch+dy*0.16f,-78f,78f);
            updateCameraDirection();
            return true;
        }

        @Override public boolean touchDragged(int screenX,int screenY,int pointer) {
            if(screen!=Screen.WORLD || !isAndroidTouchDevice()) return false;
            if(pointer==movementPointer) {
                updateMovement(screenX,screenY);
                return true;
            }
            if(pointer==lookPointer) {
                float dx=screenX-lastLookX,dy=screenY-lastLookY;
                yaw-=dx*0.22f;
                pitch=MathUtils.clamp(pitch+dy*0.20f,-78f,78f);
                lastLookX=screenX;
                lastLookY=screenY;
                updateCameraDirection();
                return true;
            }
            return false;
        }

        @Override public boolean touchUp(int screenX,int screenY,int pointer,int button) {
            if(pointer==movementPointer) {
                movementPointer=-1;
                moveForward=0f;
                moveStrafe=0f;
            }
            if(pointer==lookPointer) lookPointer=-1;
            return true;
        }

        @Override public boolean keyDown(int keycode) {
            if(keycode==Input.Keys.ESCAPE || keycode==Input.Keys.BACK) {
                if(screen==Screen.WORLD) {
                    saveWorld(false);
                    screen=Screen.PAUSE;
                } else if(screen==Screen.PAUSE) {
                    screen=Screen.WORLD;
                } else if(screen==Screen.INVENTORY || screen==Screen.CHEST || screen==Screen.CRAFTING) {
                    closeGuiToWorld();
                } else if(screen==Screen.SETTINGS) {
                    screen=settingsFromTitle?Screen.TITLE:Screen.PAUSE;
                } else if(screen==Screen.GAMERULES) {
                    screen=Screen.PAUSE;
                } else if(screen==Screen.SERVERS) {
                    screen=Screen.LAN;
                } else if(screen==Screen.LAN) {
                    if(lanEndpoint!=null) lanEndpoint.close();
                    lanEndpoint=null;
                    screen=Screen.TITLE;
                } else {
                    screen=Screen.TITLE;
                }
                return true;
            }

            if(screen==Screen.WORLD) {
                if(keycode==Input.Keys.E) {
                    screen=Screen.INVENTORY;
                    return true;
                }
                if(keycode==Input.Keys.F) {
                    swapOffhandItem();
                    return true;
                }
                if(keycode==Input.Keys.R) {
                    eatSelected();
                    return true;
                }
                if(keycode>=Input.Keys.NUM_1 && keycode<=Input.Keys.NUM_9) {
                    inventory.selectSlot(keycode-Input.Keys.NUM_1);
                    return true;
                }
            } else if(screen==Screen.INVENTORY && keycode==Input.Keys.E) {
                closeGuiToWorld();
                return true;
            }
            return false;
        }

        @Override public boolean scrolled(float amountX,float amountY) {
            if(screen!=Screen.WORLD) return false;
            if(amountY>0f) inventory.selectSlot((inventory.getSelectedSlot()+1)%9);
            else if(amountY<0f) inventory.selectSlot((inventory.getSelectedSlot()+8)%9);
            return true;
        }
    }
}
