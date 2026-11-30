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
import com.tsi.bedrock.sdk.ChunkSystems;
import com.tsi.bedrock.sdk.CraftingSystem;
import com.tsi.bedrock.sdk.StationRecipeSystem;
import com.tsi.bedrock.sdk.BlockBuildingSystem;
import com.tsi.bedrock.sdk.CreatureSystems;
import com.tsi.bedrock.sdk.GameplayModes;
import com.tsi.bedrock.sdk.ItemCatalog;
import com.tsi.bedrock.sdk.BlockCatalog;
import com.tsi.bedrock.sdk.LanMultiplayerSystems;
import com.tsi.bedrock.sdk.VoxelModLoader;
import com.tsi.bedrock.sdk.WorldSaveCodec;
import com.tsi.bedrock.sdk.WorldSystems;
import com.tsi.bedrock.sdk.WorldMechanics;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
    private WorldMechanics.Container activeChest;
    private String activeChestKey;
    private StationRecipeSystem.Station activeStation;
    private StationRecipeSystem.StationSession activeStationSession;
    private String activeStationKey;
    private int craftingPage;
    private int gamerulePage;
    private final WorldSystems.WorldClock worldClock=new WorldSystems.WorldClock();
    private final WorldSystems.WeatherCycle weatherCycle=
            new WorldSystems.WeatherCycle(VoxelWorld.DEFAULT_SEED);
    private final List<CreatureSystems.Creature> mobs=new ArrayList<>();
    private final UUID lanPlayerId=UUID.randomUUID();
    private final UUID lanSessionId=UUID.randomUUID();
    private final LanMultiplayerSystems.PeerDirectory lanPeers=new LanMultiplayerSystems.PeerDirectory(16);
    private LanMultiplayerSystems.UdpEndpoint lanEndpoint;
    private UUID joiningLanSession;
    private volatile String lanStatus="Local network discovery is not running.";
    private final ExecutorService networkExecutor=Executors.newSingleThreadExecutor();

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
    private float exhaustionTimer;
    private float autosaveTimer;
    private float worldTickAccumulator;
    private float fov=70f;
    private int loadedMods;
    private String status="World generated";
    private String serverStatus="Enter a server URL to check its NetherNet capability.";
    private String pendingServerUrl;
    private boolean networkBusy;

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

    public void reloadMods() {
        if (Gdx.app!=null) Gdx.app.postRunnable(this::loadModsAndWorld);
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
        world=new VoxelWorld(blocks,activeDimension,worldSeed);
        inventory.add("tsi:grass",16);
        inventory.add("tsi:wood",8);
        inventory.add("tsi:stone",8);
        mobs.clear();

        int ground=world.getTopSolidY(VoxelWorld.DEFAULT_SPAWN_X,VoxelWorld.DEFAULT_SPAWN_Z);
        camera.position.set(VoxelWorld.DEFAULT_SPAWN_X,ground+2.62f,VoxelWorld.DEFAULT_SPAWN_Z+3f);
        camera.lookAt(VoxelWorld.DEFAULT_SPAWN_X,ground+1f,VoxelWorld.DEFAULT_SPAWN_Z);
        camera.update();
        updateAnglesFromCamera();
        onGround=true;
        fallStartHeight=camera.position.y;
        populateWorldMobs();
        loadWorld();
        status=loadedMods+" mod(s) loaded  •  survival ready";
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
            autosaveTimer+=delta;
            if (autosaveTimer>=90f) { autosaveTimer=0f; saveWorld(false); }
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
            if(!mob.isAlive()) { iterator.remove(); continue; }
            mob.tick(delta,camera.position.x,camera.position.y,camera.position.z);
            float x=mob.getX();
            float z=mob.getZ();
            mob.setPosition(x,world.getTopSolidY(MathUtils.floor(x),MathUtils.floor(z))+1f,z);
            if(!gameMode.isInvulnerable() && mob.canAttackTarget(camera.position.x,camera.position.z)) {
                stats.damage(mob.getAttackDamage());
                status=mob.getKind().name()+" attacked you!";
            }
        }
    }

    private void renderMobs() {
        mobShapes.setProjectionMatrix(camera.combined);
        mobShapes.begin(ShapeRenderer.ShapeType.Filled);
        for(CreatureSystems.Creature mob:mobs) {
            if(!mob.isAlive()) continue;
            CreatureSystems.Temperament temperament=mob.getDefinition().getTemperament();
            if(temperament==CreatureSystems.Temperament.HOSTILE) mobShapes.setColor(0.55f,0.22f,0.18f,1f);
            else if(temperament==CreatureSystems.Temperament.BOSS) mobShapes.setColor(0.31f,0.14f,0.42f,1f);
            else if(temperament==CreatureSystems.Temperament.UTILITY) mobShapes.setColor(0.58f,0.64f,0.68f,1f);
            else if(temperament==CreatureSystems.Temperament.NEUTRAL) mobShapes.setColor(0.68f,0.52f,0.26f,1f);
            else mobShapes.setColor(0.83f,0.83f,0.77f,1f);
            float height=mob.getDefinition().isBoss()?2.8f:
                    (temperament==CreatureSystems.Temperament.HOSTILE?1.65f:1.05f);
            float width=mob.getDefinition().isBoss()?1.5f:
                    (temperament==CreatureSystems.Temperament.HOSTILE?0.58f:0.82f);
            float x=mob.getX(), y=mob.getY(), z=mob.getZ();
            float phase=worldClock.getTotalTicks()*0.42f+(x+z)*0.8f+mob.getKind().ordinal();
            float gait=MathUtils.sin(phase)*0.20f;
            float bodyY=y+height*0.34f;
            float bodyH=height*0.43f;
            float bodyW=width*0.72f;
            mobShapes.box(x-bodyW/2f,bodyY,z-width*0.36f,bodyW,bodyH,width*0.72f);
            mobShapes.setColor(0.78f,0.70f,0.59f,1f);
            float head=width*(mob.getDefinition().isBoss()?0.58f:0.46f);
            mobShapes.box(x-head/2f,y+height*0.70f,z-head/2f,head,height*0.25f,head);
            mobShapes.setColor(0.24f,0.22f,0.20f,1f);
            float legW=width*0.20f, legH=height*0.34f;
            for(int leg=0;leg<4;leg++) {
                float swing=(leg%2==0)?gait:-gait;
                float legY=y+0.08f+swing*0.35f;
                mobShapes.box(x+MOB_LEG_X[leg]*width-legW/2f,legY,
                        z+MOB_LEG_Z[leg]*width-legW/2f,
                        legW,legH-Math.abs(swing)*0.25f,legW);
            }
            if(temperament==CreatureSystems.Temperament.HOSTILE) {
                mobShapes.setColor(0.92f,0.24f,0.18f,1f);
                mobShapes.box(x-width*0.20f,y+height*0.78f,z+width*0.34f,width*0.12f,height*0.07f,width*0.10f);
                mobShapes.box(x+width*0.08f,y+height*0.78f,z+width*0.34f,width*0.12f,height*0.07f,width*0.10f);
            }
        }
        mobShapes.end();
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

    private void openCraftingScreen() {
        activeStation=null;
        activeStationSession=null;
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
                        break;
                    }
                }
            }
        }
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

    private void saveChestContainers() {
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
            file.writeString(data.toString(),false,"UTF-8");
        } catch(Exception error) {
            Gdx.app.error("TSI Voxel","Container save failed",error);
        }
    }

    private void loadChestContainers() {
        String prefix=chestPrefix();
        chestContainers.keySet().removeIf(key->key.startsWith(prefix));
        try {
            FileHandle file=chestSaveFile();
            if(!file.exists()) return;
            String[] lines=file.readString("UTF-8").split("\\r?\\n");
            for(String line:lines) {
                if(line.isEmpty()) continue;
                String[] part=line.split("\\|",-1);
                if(part.length!=9) continue;
                String key=part[0]+"|"+part[1]+"|"+part[2]+"|"+part[3]+"|"+part[4]+"|"+part[5];
                if(!key.startsWith(prefix)) continue;
                int slot=Integer.parseInt(part[6]);
                int count=Integer.parseInt(part[8]);
                if(slot<0 || slot>=WorldMechanics.Container.CHEST_SLOTS || count<1 || count>64) continue;
                WorldMechanics.Container container=chestContainers.computeIfAbsent(key,
                        ignored->new WorldMechanics.Container());
                if(container.getItemId(slot)==null) container.setSlot(slot,part[7],count);
            }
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

    private void saveWorld(boolean announce) {
        try {
            WorldSaveCodec.SaveData data=new WorldSaveCodec.SaveData();
            data.worldSeed=worldSeed;
            for(ChunkSystems.BlockEdit edit:world.exportChunkEdits()) {
                data.chunkEdits.add(new WorldSaveCodec.ChunkEditRecord(edit.x,edit.y,edit.z,edit.blockId));
            }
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
            for(CreatureSystems.Creature mob:mobs) {
                if(mob.isAlive()) data.mobs.add(new WorldSaveCodec.MobRecord(
                        mob.getKind().name().toLowerCase(java.util.Locale.ROOT),
                        mob.getX(),mob.getY(),mob.getZ(),mob.getHealth()));
            }
            FileHandle file=Gdx.files.local("saves/"+activeDimension.name().toLowerCase(java.util.Locale.ROOT)
                    +"-"+gameMode.getMode().name().toLowerCase(java.util.Locale.ROOT)+".json");
            file.parent().mkdirs();
            file.writeString(WorldSaveCodec.encode(data),false,"UTF-8");
            saveChestContainers();
            saveOffhand();
            if (announce) status="World saved locally";
        } catch (Exception error) {
            status="Save failed: "+error.getMessage();
        }
    }

    private void loadWorld() {
        try {
            FileHandle file=Gdx.files.local("saves/"+activeDimension.name().toLowerCase(java.util.Locale.ROOT)
                    +"-"+gameMode.getMode().name().toLowerCase(java.util.Locale.ROOT)+".json");
            if(!file.exists() && gameMode.getMode()==GameplayModes.Mode.SURVIVAL) {
                FileHandle legacy=Gdx.files.local("saves/"+activeDimension.name().toLowerCase(java.util.Locale.ROOT)+".json");
                if(legacy.exists()) file=legacy;
            }
            if (!file.exists()) return;
            WorldSaveCodec.SaveData data=WorldSaveCodec.decode(file.readString("UTF-8"));
            if (data.version>=2 && !activeDimension.name().equals(data.dimension)) {
                status="Save belongs to a different dimension";
                return;
            }
            if (data.version>=4) {
                if(world!=null) world.dispose();
                worldSeed=data.worldSeed;
                world=new VoxelWorld(blocks,activeDimension,worldSeed);
                List<ChunkSystems.BlockEdit> edits=new ArrayList<>();
                for(WorldSaveCodec.ChunkEditRecord edit:data.chunkEdits) {
                    edits.add(new ChunkSystems.BlockEdit(edit.x,edit.y,edit.z,edit.blockId));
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
            status=gameMode.isHardcoreWorldLocked()
                    ?"Hardcore world is permanently locked after death":"World save loaded";
        } catch (Exception error) {
            status="Save load failed: "+error.getMessage();
        }
    }

    private void switchDimension() {
        WorldSystems.Dimension[] dimensions=WorldSystems.Dimension.values();
        int next=(activeDimension.ordinal()+1)%dimensions.length;
        saveWorld(false);
        if (world!=null) world.dispose();
        activeDimension=dimensions[next];
        worldSeed=VoxelWorld.DEFAULT_SEED;
        world=new VoxelWorld(blocks,activeDimension,worldSeed);
        int ground=world.getTopSolidY(VoxelWorld.DEFAULT_SPAWN_X,VoxelWorld.DEFAULT_SPAWN_Z);
        camera.position.set(VoxelWorld.DEFAULT_SPAWN_X,ground+2.62f,VoxelWorld.DEFAULT_SPAWN_Z+2f);
        verticalVelocity=0f;
        onGround=true;
        fallStartHeight=camera.position.y;
        mobs.clear();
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
        hudCamera.setToOrtho(false,width,height);
        shapes.setProjectionMatrix(hudCamera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        if (screen==Screen.TITLE) {
            shapes.setColor(0f,0f,0f,0.68f); shapes.rect(0,0,width,height);
            panel(width*0.5f-210,height*0.5f-214,420,428,0xFF26382D);
            panel(width*0.5f-110,height*0.5f+76,220,48,0xFF4A803F);
            panel(width*0.5f-110,height*0.5f+10,220,48,0xFF405C4A);
            panel(width*0.5f-110,height*0.5f-56,220,48,0xFF40505B);
            panel(width*0.5f-110,height*0.5f-122,220,48,0xFF40505B);
            panel(width*0.5f-110,height*0.5f-188,220,48,0xFF40505B);
            shapes.end();
            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.getData().setScale(2.2f);
            font.setColor(0.12f,0.28f,0.16f,1f);
            font.draw(batch,"TSI VOXEL",width*0.5f-110,height*0.5f+172);
            font.getData().setScale(1f); font.setColor(0.12f,0.12f,0.12f,1f);
            drawButtonText("SINGLEPLAYER",width*0.5f-95,height*0.5f+93);
            drawButtonText("MULTIPLAYER",width*0.5f-95,height*0.5f+27);
            drawButtonText("SERVER CHECK",width*0.5f-95,height*0.5f-39);
            drawButtonText("OPTIONS",width*0.5f-95,height*0.5f-105);
            drawButtonText("QUIT GAME",width*0.5f-95,height*0.5f-171);
            font.setColor(0.18f,0.18f,0.18f,1f);
            font.draw(batch,"Current mode: "+selectedMode.name(),width*0.5f-74,height*0.5f-203);
            font.getData().setScale(0.78f);
            font.draw(batch,"Independent project • Not associated with Minecraft, Mojang or Microsoft",
                    width*0.5f-198,22);
            font.getData().setScale(1f); batch.end();
            return;
        }

        if(screen==Screen.MODE_SELECT) {
            shapes.setColor(0f,0f,0f,0.78f); shapes.rect(0,0,width,height);
            panel(width/2f-220,height/2f-190,440,380,0xFF26382D);
            float selectedY=height/2f+105f-selectedMode.ordinal()*53f;
            panel(width/2f-190,selectedY-22f,380,43,0xFF526E42);
            shapes.end();
            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.getData().setScale(1.45f); font.setColor(0.12f,0.12f,0.12f,1f);
            font.draw(batch,"SELECT GAME MODE",width/2f-125,height/2f+155);
            font.getData().setScale(0.88f);
            String[] descriptions={
                "Health, hunger, resources and hostile mobs",
                "Unlimited catalogue, free blocks, flight and invulnerability",
                "Survival rules: one death permanently locks this save",
                "Mining requires the correct tool; placement needs permission",
                "Noclip flight: no damage, mining or block placement"
            };
            GameplayModes.Mode[] modes=GameplayModes.Mode.values();
            for(int i=0;i<modes.length;i++) {
                float y=height/2f+105f-i*53f;
                font.draw(batch,(i+1)+". "+modes[i].name(),width/2f-175,y+5);
                font.getData().setScale(0.68f);
                font.draw(batch,descriptions[i],width/2f-150,y-13);
                font.getData().setScale(0.88f);
            }
            font.getData().setScale(0.9f);
            font.draw(batch,"Tap a mode to start • tap below the list to go back",
                    width/2f-170,height/2f-165);
            font.getData().setScale(1f); batch.end();
            return;
        }

        if(screen==Screen.LAN) {
            shapes.setColor(0f,0f,0f,0.76f); shapes.rect(0,0,width,height);
            panel(width/2f-230,height/2f-210,460,420,0xFF26382D);
            panel(width/2f-170,height/2f+75,340,48,0xFF4A803F);
            shapes.end();
            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.getData().setScale(1.45f); font.setColor(0.12f,0.12f,0.12f,1f);
            font.draw(batch,"LOCAL LAN MULTIPLAYER",width/2f-145,height/2f+160);
            font.getData().setScale(1f);
            drawButtonText("DISCOVER LOCAL WORLDS",width/2f-125,height/2f+92);
            font.getData().setScale(0.82f);
            font.draw(batch,"Nearby peers: "+lanPeers.size(),width/2f-180,height/2f+53);
            List<LanMultiplayerSystems.Peer> peers=lanPeers.all();
            for(int i=0;i<Math.min(5,peers.size());i++) {
                LanMultiplayerSystems.Peer peer=peers.get(i);
                font.draw(batch,(i+1)+". "+peer.getDisplayName()+"  •  TAP TO JOIN",
                        width/2f-175,height/2f+18-i*34f);
            }
            font.getData().setScale(0.7f);
            font.draw(batch,lanStatus,width/2f-180,height/2f-110);
            font.draw(batch,"LAN prototype: account auth and world sync are not enabled.",
                    width/2f-180,height/2f-135);
            font.getData().setScale(0.9f);
            font.draw(batch,"BACK",width/2f-28,height/2f-174);
            font.getData().setScale(1f); batch.end();
            return;
        }

        if(screen==Screen.CHEST) {
            shapes.setColor(0f,0f,0f,0.72f); shapes.rect(0,0,width,height);
            panel(width/2f-225f,height/2f-220f,450f,440f,0xFF26382D);
            for(int i=0;i<27;i++) {
                int col=i%9,row=i/9;
                JavaUiTheme.drawSlot(shapes,width/2f-198f+col*44f,height/2f+95f-row*42f,36f,false);
            }
            for(int i=0;i<36;i++) {
                int col=i%9,row=i/9;
                int modelSlot=row==3?col:9+row*9+col;
                JavaUiTheme.drawSlot(shapes,width/2f-198f+col*44f,height/2f-70f-row*38f,34f,
                        !gameMode.isCreative() && modelSlot==inventory.getSelectedSlot());
            }
            shapes.end();
            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.setColor(0.12f,0.12f,0.12f,1f); font.getData().setScale(1.2f);
            font.draw(batch,"CHEST",width/2f-190,height/2f+190);
            font.getData().setScale(0.72f);
            for(int i=0;i<27;i++) {
                String id=activeChest==null?null:activeChest.getItemId(i);
                if(id!=null) {
                    String label=id.substring(id.indexOf(':')+1);
                    if(label.length()>5) label=label.substring(0,5);
                    int col=i%9,row=i/9;
                    font.draw(batch,label+" "+activeChest.getCount(i),width/2f-196f+col*44f,height/2f+108f-row*42f);
                }
            }
            font.getData().setScale(0.82f);
            font.draw(batch,"INVENTORY",width/2f-190,height/2f-45f);
            for(int i=0;i<36;i++) {
                int col=i%9,row=i/9;
                int modelSlot=row==3?col:9+row*9+col;
                String id=inventory.getItemId(modelSlot);
                if(id!=null) {
                    String label=id.substring(id.indexOf(':')+1);
                    if(label.length()>5) label=label.substring(0,5);
                    font.draw(batch,label+" "+inventory.getCount(modelSlot),width/2f-196f+col*44f,height/2f-57f-row*38f);
                }
            }
            font.getData().setScale(0.68f);
            font.draw(batch,"Tap chest or inventory slot to transfer stack • tap outside to close",width/2f-190,22);
            font.getData().setScale(1f); batch.end();
            return;
        }

        if (screen==Screen.WORLD) {
            shapes.setColor(0f,0f,0f,0.48f); shapes.rect(12,height-90,Math.min(width-24,310),78);
            for(int i=0;i<10;i++) {
                float x=24f+i*16f;
                boolean filled=stats.getHealth()>i*2f;
                shapes.setColor(filled?0.88f:0.30f,filled?0.12f:0.08f,filled?0.14f:0.08f,1f);
                shapes.rect(x+1f,height-35f,4f,4f); shapes.rect(x+7f,height-35f,4f,4f);
                shapes.rect(x,height-31f,12f,5f); shapes.rect(x+2f,height-26f,8f,4f);
                shapes.rect(x+4f,height-22f,4f,3f);
                boolean fed=stats.getHunger()>(i*2f);
                shapes.setColor(fed?0.86f:0.34f,fed?0.59f:0.25f,fed?0.17f:0.10f,1f);
                shapes.rect(x+2f,height-57f,8f,5f); shapes.rect(x+8f,height-54f,5f,4f);
                shapes.rect(x,height-56f,3f,3f);
            }
            panel(12,12,Math.min(width-24,430),56,0xCC17231D);
            panel(width*0.5f-163f,12,326f,56f,0xCC17231D);
            shapes.setColor(0.17f,0.39f,0.22f,0.95f);
            shapes.circle(72,88,43);
            shapes.setColor(0.65f,0.82f,0.62f,0.95f);
            shapes.circle(72+moveStrafe*22f,88+moveForward*22f,14);
            shapes.setColor(1f,1f,1f,0.88f);
            shapes.rect(width*0.5f-1f,height*0.5f-7f,2f,14f);
            shapes.rect(width*0.5f-7f,height*0.5f-1f,14f,2f);
            JavaUiTheme.drawButton(shapes,width-333f,74f,58f,34f,false);
            JavaUiTheme.drawButton(shapes,width-268f,74f,58f,34f,false);
            JavaUiTheme.drawButton(shapes,width-203f,74f,58f,34f,false);
            JavaUiTheme.drawButton(shapes,width-138f,74f,58f,34f,false);
            JavaUiTheme.drawButton(shapes,width-78f,74f,66f,34f,false);
            JavaUiTheme.drawButton(shapes,width-105f,128f,93f,32f,false);
            JavaUiTheme.drawButton(shapes,width-105f,height-202f,93f,32f,false);
            JavaUiTheme.drawButton(shapes,width-105f,height-137f,93f,32f,false);
            JavaUiTheme.drawButton(shapes,width-105f,height-72f,93f,32f,false);
            JavaUiTheme.drawButton(shapes,width-92f,height-50f,80f,34f,false);
            float hotbarStart=width*0.5f-158f;
            for (int i=0;i<9;i++) {
                float x=hotbarStart+i*35f;
                panel(x,19,32,42,i==inventory.getSelectedSlot()?0xFF9A8D48:0xFF39483E);
            }
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.getData().setScale(0.9f);
            font.setColor(Color.WHITE);
            font.draw(batch,"HP  "+Math.round(stats.getHealth())+"/20",190,height-20);
            font.draw(batch,"FOOD  "+Math.round(stats.getHunger())+"/20",190,height-43);
            font.draw(batch,status,24,48);
            if(gameRules.getBoolean("showcoordinates")) {
                font.draw(batch,"XYZ "+MathUtils.floor(camera.position.x)+" / "
                        +MathUtils.floor(camera.position.y)+" / "+MathUtils.floor(camera.position.z),24,height-112);
            }
            font.getData().setScale(0.72f);
            font.draw(batch,environmentLabel(),24,height-76);
            for (int i=0;i<9;i++) {
                String id=inventory.getItemId(i);
                if (id!=null) {
                    String shortName=id.substring(id.indexOf(':')+1);
                    if (shortName.length()>4) shortName=shortName.substring(0,4);
                    int tile=textureForItem(id);
                    batch.draw(textureAtlas.region(tile),hotbarStart+7f+i*35f,27,18,18);
                    font.draw(batch,shortName+" "+inventory.getCount(i),hotbarStart+2f+i*35f,18);
                } else font.draw(batch,Integer.toString(i+1),hotbarStart+9f+i*35f,42);
            }
            font.getData().setScale(0.86f);
            font.draw(batch,"MODE: "+gameMode.getMode().name(),24,height-90);
            font.draw(batch,"MOVE",25,112);
            font.draw(batch,"LOOK: DRAG RIGHT",115,112);
            font.draw(batch,"MINE",width-310,91);
            font.draw(batch,"PLACE",width-245,91);
            font.draw(batch,"HIT",width-180,91);
            font.draw(batch,"BAG",width-115,91);
            font.draw(batch,"USE",width-65,91);
            font.draw(batch,"SAVE",width-65,145);
            font.draw(batch,"DIM",width-65,height-180);
            font.draw(batch,"EAT",width-65,height-105);
            font.draw(batch,"JUMP",width-65,height-45);
            font.setColor(0.12f,0.12f,0.12f,1f);
            font.draw(batch,"PAUSE",width-82,height-27);
            font.getData().setScale(1f);
            batch.end();
            return;
        }

        shapes.setColor(0f,0f,0f,0.72f); shapes.rect(0,0,width,height);
        panel(width/2f-225,height/2f-190,450,380,0xFF26382D);
        if(screen==Screen.INVENTORY) {
            for(int i=0;i<36;i++) {
                int col=i%9,row=i/9;
                float sx=width/2f-198f+col*44f;
                float sy=height/2f+34f-row*44f;
                boolean selected=!gameMode.isCreative() && (row==3?col:9+row*9+col)==inventory.getSelectedSlot();
                JavaUiTheme.drawSlot(shapes,sx,sy,38f,selected);
            }
        } else if(screen==Screen.CRAFTING) {
            for(int row=0;row<7;row++) JavaUiTheme.drawButton(shapes,width/2f-78f,
                    height/2f+48f-row*34f,265f,27f,false);
            int grid=activeStation==null?(craftingGridSize()==3?3:2):0;
            for(int row=0;row<grid;row++) for(int col=0;col<grid;col++)
                JavaUiTheme.drawSlot(shapes,width/2f-190f+col*39f,height/2f+30f-row*39f,34f,false);
            if(grid>0) JavaUiTheme.drawSlot(shapes,width/2f-22f,height/2f-9f,38f,false);
            else {
                JavaUiTheme.drawSlot(shapes,width/2f-190f,height/2f+36f,38f,false);
                JavaUiTheme.drawSlot(shapes,width/2f-190f,height/2f-22f,38f,false);
                JavaUiTheme.drawSlot(shapes,width/2f-83f,height/2f+36f,38f,false);
            }
        } else if(screen==Screen.PAUSE || screen==Screen.SETTINGS || screen==Screen.DEATH) {
            int buttons=screen==Screen.PAUSE?6:(screen==Screen.SETTINGS?2:(gameMode.isHardcoreWorldLocked()?1:2));
            for(int i=0;i<buttons;i++) {
                float by=screen==Screen.PAUSE?height/2f+83f-i*45f:
                        screen==Screen.SETTINGS?height/2f-42f-i*55f:height/2f+17f-i*68f;
                JavaUiTheme.drawButton(shapes,width/2f-130f,by-22f,260f,34f,false);
            }
        }
        shapes.end();
        batch.setProjectionMatrix(hudCamera.combined); batch.begin();
        font.setColor(0.12f,0.12f,0.12f,1f); font.getData().setScale(1.4f);
        String title=screen==Screen.INVENTORY?(gameMode.isCreative()?"CREATIVE INVENTORY":"INVENTORY")
                :screen==Screen.CRAFTING?(activeStation==null?"CRAFTING":activeStation.name().replace('_',' '))
                :screen==Screen.CHEST?"CHEST"
                :screen==Screen.DEATH?"YOU DIED":screen==Screen.PAUSE?"GAME MENU"
                :screen==Screen.SETTINGS?"OPTIONS":screen==Screen.GAMERULES?"WORLD RULES":"BEDROCK SERVERS";
        font.draw(batch,title,width/2f-105,height/2f+155);
        font.getData().setScale(0.9f);
        if (screen==Screen.INVENTORY) {
            if(gameMode.isCreative()) {
                List<String> creativeItems=creativeItemIds();
                int pages=Math.max(1,(creativeItems.size()+35)/36);
                creativeCatalogPage=MathUtils.clamp(creativeCatalogPage,0,pages-1);
                font.draw(batch,"CREATIVE CATALOGUE • PAGE "+(creativeCatalogPage+1)+"/"+pages,
                        width/2f-180,height/2f+118);
                font.getData().setScale(0.68f);
                font.draw(batch,"Tap LEFT / RIGHT in the header to change pages",
                        width/2f-160,height/2f+101);
                font.getData().setScale(0.9f);
                for(int i=0;i<36;i++) {
                    int index=creativeCatalogPage*36+i;
                    String id=index<creativeItems.size()?creativeItems.get(index):null;
                    String label=id==null?"":id.substring(id.indexOf(':')+1);
                    if(label.length()>8) label=label.substring(0,8);
                    int col=i%9,row=i/9;
                    float x=width/2f-198f+col*44f;
                    float y=height/2f+56f-row*44f;
                    if(id!=null) batch.draw(textureAtlas.region(textureForItem(id)),x+7f,y-31f,22f,22f);
                    font.draw(batch,(i+1)+". "+label,x,y);
                }
            } else {
                font.draw(batch,"Tap an item row to select a hotbar slot",width/2f-180,height/2f+118);
                for(int i=0;i<SurvivalSystems.Inventory.SIZE;i++) {
                    int col=i%9,row=i/9;
                    int modelSlot=row==3?col:9+row*9+col;
                    float x=width/2f-198f+col*44f;
                    float y=height/2f+56f-row*44f;
                    String id=inventory.getItemId(modelSlot);
                    String label=id==null?"Empty":id.substring(id.indexOf(':')+1);
                    if(label.length()>6) label=label.substring(0,6);
                    if(id!=null) batch.draw(textureAtlas.region(textureForItem(id)),x+7f,y-31f,22f,22f);
                    font.draw(batch,(modelSlot+1)+". "+label+" x"+inventory.getCount(modelSlot),x,y);
                }
            }
        } else if (screen==Screen.CRAFTING) {
            int perPage=7;
            if(activeStation!=null && activeStationSession!=null) {
                List<StationRecipeSystem.Recipe> recipes=stationRecipes.getRecipes(activeStation);
                int pages=Math.max(1,(recipes.size()+perPage-1)/perPage);
                craftingPage=MathUtils.clamp(craftingPage,0,pages-1);
                font.draw(batch,activeStation.name().replace('_',' ')+" • PAGE "
                        +(craftingPage+1)+"/"+pages,width/2f-180,height/2f+119);
                font.getData().setScale(0.72f);
                font.draw(batch,"Tap a process recipe • Fuel ticks: "
                        +activeStationSession.getRemainingFuelTicks()
                        +" • Brew charges: "+activeStationSession.getBrewingCharges(),
                        width/2f-195,height/2f+101);
                font.getData().setScale(0.9f);
                for(int row=0;row<perPage;row++) {
                    int index=craftingPage*perPage+row;
                    if(index>=recipes.size()) break;
                    StationRecipeSystem.Recipe recipe=recipes.get(index);
                    String label=recipe.getOutputId().substring(recipe.getOutputId().indexOf(':')+1);
                    boolean ready=stationRecipes.canProcess(activeStationSession,inventory,recipe.getOutputId());
                    font.draw(batch,(ready?"[READY] ":"[NEED] ")+label+" x"+recipe.getOutputCount(),
                            width/2f-180,height/2f+76-row*34);
                }
            } else {
                List<CraftingSystem.Recipe> recipes=crafting.getRecipes();
                int pages=Math.max(1,(recipes.size()+perPage-1)/perPage);
                craftingPage=MathUtils.clamp(craftingPage,0,pages-1);
                int gridSize=craftingGridSize();
                font.draw(batch,(gridSize==3?"WORKBENCH 3x3":"PERSONAL GRID 2x2")
                        +"  PAGE "+(craftingPage+1)+"/"+pages,width/2f-180,height/2f+119);
                font.getData().setScale(0.72f);
                font.draw(batch,"Tap recipe to craft • Tap LEFT / RIGHT above to change page",
                        width/2f-180,height/2f+101);
                font.getData().setScale(0.9f);
                for(int row=0;row<perPage;row++) {
                    int index=craftingPage*perPage+row;
                    if(index>=recipes.size()) break;
                    CraftingSystem.Recipe recipe=recipes.get(index);
                    String label=recipe.getOutputId().substring(recipe.getOutputId().indexOf(':')+1);
                    boolean ready=crafting.canCraft(inventory,recipe.getOutputId(),gridSize);
                    font.draw(batch,(ready?"[READY] ":"[NEED] ")+label+" x"+recipe.getOutputCount(),
                            width/2f-180,height/2f+76-row*34);
                }
            }
        } else if (screen==Screen.GAMERULES) {
            List<String> names=gameruleNames();
            int pages=Math.max(1,(names.size()+6)/7);
            gamerulePage=MathUtils.clamp(gamerulePage,0,pages-1);
            font.draw(batch,"PAGE "+(gamerulePage+1)+"/"+pages+"  •  TAP LEFT / RIGHT TO CHANGE",
                    width/2f-190,height/2f+119);
            font.getData().setScale(0.78f);
            for(int row=0;row<7;row++) {
                int index=gamerulePage*7+row;
                if(index>=names.size()) break;
                String name=names.get(index);
                String value;
                if(gameRules.hasBooleanRule(name)) value=gameRules.getBoolean(name)?"ON":"OFF";
                else if(gameRules.hasIntegerRule(name)) value=Integer.toString(gameRules.getInteger(name));
                else value=gameRules.getPlayerWaypoints();
                font.draw(batch,name.toUpperCase(java.util.Locale.ROOT)+" : "+value,
                        width/2f-170,height/2f+76-row*34);
            }
            font.getData().setScale(0.68f);
            font.draw(batch,"Tap a row to toggle or adjust • BACK below",
                    width/2f-160,height/2f-158);
            font.getData().setScale(0.9f);
        } else if (screen==Screen.PAUSE) {
            font.draw(batch,"Back to Game",width/2f-55,height/2f+100);
            font.draw(batch,"Save World",width/2f-55,height/2f+55);
            font.draw(batch,"Load World",width/2f-55,height/2f+10);
            font.draw(batch,"Options",width/2f-35,height/2f-35);
            font.draw(batch,"World Rules",width/2f-50,height/2f-80);
            font.draw(batch,"Save & Quit to Title",width/2f-85,height/2f-125);
        } else if (screen==Screen.DEATH) {
            font.setColor(0.65f,0.05f,0.05f,1f);
            font.getData().setScale(1.7f);
            font.draw(batch,"YOU DIED!",width/2f-75,height/2f+90);
            font.getData().setScale(0.9f);
            font.setColor(0.12f,0.12f,0.12f,1f);
            if(gameMode.isHardcoreWorldLocked()) {
                font.draw(batch,"HARDCORE WORLD LOCKED",width/2f-92,height/2f+30);
                font.draw(batch,"RETURN TO TITLE",width/2f-70,height/2f-32);
            } else {
                font.draw(batch,"You died. Respawn to continue.",width/2f-110,height/2f+48);
                font.draw(batch,"Respawn",width/2f-35,height/2f+10);
                font.draw(batch,"Title Menu",width/2f-45,height/2f-58);
            }
        } else if (screen==Screen.SETTINGS) {
            font.draw(batch,"Field of view: "+Math.round(fov),width/2f-170,height/2f+65);
            font.draw(batch,"Tap LEFT / RIGHT to adjust FOV",width/2f-170,height/2f+20);
            font.draw(batch,"LEFT                 RIGHT",width/2f-170,height/2f-35);
            font.draw(batch,"RETURN",width/2f-45,height/2f-115);
        } else if (screen==Screen.SERVERS) {
            font.getData().setScale(0.78f);
            font.draw(batch,"CHECK SERVER: enter its HTTP(S) NetherNet signalling base URL.",
                    width/2f-190,height/2f+100);
            font.draw(batch,serverStatus,width/2f-190,height/2f+35);
            font.draw(batch,"CHECK NETHERNET",width/2f-190,height/2f-65);
            font.draw(batch,"BACK",width/2f-190,height/2f-130);
            font.draw(batch,"A successful metadata check is NOT a player login.",width/2f-190,height/2f-165);
        }
        font.setColor(0.78f,0.84f,0.78f,1f);
        font.draw(batch,"MODDING EDITION • Independent voxel game",width/2f-125,28);
        font.getData().setScale(1f); batch.end();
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

    private void saveOffhand() {
        try {
            FileHandle file=Gdx.files.local(offhandSavePath());
            file.parent().mkdirs();
            if(offhandItemId==null || offhandCount<=0) {
                if(file.exists()) file.delete();
                return;
            }
            file.writeString(offhandItemId+"|"+offhandCount,false,"UTF-8");
        } catch(Exception error) {
            Gdx.app.error("TSI Voxel","Offhand save failed",error);
        }
    }

    private void loadOffhand() {
        offhandItemId=null;
        offhandCount=0;
        try {
            FileHandle file=Gdx.files.local(offhandSavePath());
            if(!file.exists()) return;
            String[] parts=file.readString("UTF-8").trim().split("\\|",-1);
            if(parts.length!=2) return;
            ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(parts[0]);
            int count=Integer.parseInt(parts[1]);
            if(definition==null || count<1 || count>definition.getMaxStack()) return;
            offhandItemId=parts[0];
            offhandCount=count;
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
            float textWidth=font.getData().getGlyphLayout(amount).width;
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
        if(gameMode.isCreative()) {
            List<String> initial=creativeItemIds();
            for(int i=0;i<Math.min(9,initial.size());i++) inventory.setSlot(i,initial.get(i),64);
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
            float width=Gdx.graphics.getWidth(), height=Gdx.graphics.getHeight();
            float x=screenX, y=height-screenY;
            if (screen==Screen.TITLE) {
                float center=height/2f;
                if(x>width/2f-130&&x<width/2f+130) {
                    if(y>center+55&&y<center+125) screen=Screen.MODE_SELECT;
                    else if(y>center+2&&y<=center+65) openLanScreen();
                    else if(y>center-65&&y<=center-2) screen=Screen.SERVERS;
                    else if(y>center-132&&y<=center-68) { settingsFromTitle=true; screen=Screen.SETTINGS; }
                    else if(y>center-198&&y<=center-133) Gdx.app.exit();
                }
                return true;
            }
            if(screen==Screen.MODE_SELECT) {
                float center=height/2f;
                if(y>center+72&&y<center+130) { selectedMode=GameplayModes.Mode.SURVIVAL; beginSelectedMode(); }
                else if(y>center+19&&y<=center+72) { selectedMode=GameplayModes.Mode.CREATIVE; beginSelectedMode(); }
                else if(y>center-34&&y<=center+19) { selectedMode=GameplayModes.Mode.HARDCORE; beginSelectedMode(); }
                else if(y>center-87&&y<=center-34) { selectedMode=GameplayModes.Mode.ADVENTURE; beginSelectedMode(); }
                else if(y>center-140&&y<=center-87) { selectedMode=GameplayModes.Mode.SPECTATOR; beginSelectedMode(); }
                else if(y<=center-145) screen=Screen.TITLE;
                return true;
            }
            if (screen==Screen.DEATH) {
                if(gameMode.isHardcoreWorldLocked()) { screen=Screen.TITLE; return true; }
                float center=height/2f;
                if(y>center-18f && y<center+35f) { respawn(); screen=Screen.WORLD; }
                else screen=Screen.TITLE;
                return true;
            }
            if (screen==Screen.WORLD) {
                float hotbarLeft=width*0.5f-158f;
                if(y>=17f && y<=64f && x>=hotbarLeft-4f && x<=hotbarLeft+9f*35f-3f) {
                    int slot=MathUtils.clamp((int)((x-hotbarLeft)/35f),0,8);
                    inventory.selectSlot(slot);
                    return true;
                }
                if (x>width-95 && y>height-60 && y<height-10) { saveWorld(false); screen=Screen.PAUSE; return true; }
                if (x>width-110 && y>height-215 && y<height-155) { switchDimension(); return true; }
                if (x>width-100 && y>height-85 && y<height-20) {
                    if(gameMode.canFly()) camera.position.y=Math.min(VoxelWorld.MAX_Y+24,camera.position.y+1f);
                    else { verticalVelocity=8.2f; onGround=false; fallStartHeight=camera.position.y; }
                    return true;
                }
                if (x>width-100 && y>height-150 && y<height-85) { eatSelected(); return true; }
                if (y>72 && y<112 && x>width-345 && x<width-275) { breakBlock(); return true; }
                if (y>72 && y<112 && x>width-275 && x<width-210) { placeBlock(); return true; }
                if (y>72 && y<112 && x>width-210 && x<width-145) { attackMob(); return true; }
                if (y>72 && y<112 && x>width-145 && x<width-80) { screen=Screen.INVENTORY; return true; }
                if (y>72 && y<112 && x>width-80) { openCraftingScreen(); return true; }
                if (y>110 && y<170 && x>width-110) { saveWorld(true); return true; }
                if (x<width*0.36f && y<190) {
                    movementPointer=pointer; moveStartX=x; moveStartY=screenY;
                    updateMovement(screenX,screenY); return true;
                }
                lookPointer=pointer; lastLookX=x; lastLookY=screenY; return true;
            }
            if (screen==Screen.CHEST) {
                if(activeChest==null) { screen=Screen.WORLD; return true; }
                float cx=width/2f,cy=height/2f;
                if(x>=cx-205f && x<=cx+205f && y>=cy+12f && y<=cy+138f) {
                    int col=MathUtils.clamp((int)((x-(cx-198f))/44f),0,8);
                    int row=MathUtils.clamp((int)((cy+113f-y)/42f),0,2);
                    transferChestToInventory(row*9+col);
                } else if(x>=cx-205f && x<=cx+205f && y>=cy-200f && y<=cy-48f) {
                    int col=MathUtils.clamp((int)((x-(cx-198f))/44f),0,8);
                    int row=MathUtils.clamp((int)((cy-58f-y)/38f),0,3);
                    int modelSlot=row==3?col:9+row*9+col;
                    transferInventoryToChest(modelSlot);
                } else { activeChest=null; activeChestKey=null; screen=Screen.WORLD; }
                return true;
            }
            if (screen==Screen.INVENTORY) {
                if(gameMode.isCreative() && y>height/2f+94 && y<height/2f+135) {
                    int pages=Math.max(1,(creativeItemIds().size()+35)/36);
                    creativeCatalogPage=MathUtils.clamp(creativeCatalogPage+(x<width/2f?-1:1),0,pages-1);
                    return true;
                }
                if(x>width/2f-205&&x<width/2f+205&&y>height/2f-115&&y<height/2f+80) {
                    int col=MathUtils.clamp((int)((x-(width/2f-198f))/44f),0,8);
                    int row=MathUtils.clamp((int)((height/2f+56f-y)/44f),0,3);
                    int displaySlot=row*9+col;
                    int slot=gameMode.isCreative()?displaySlot:(row==3?col:9+row*9+col);
                    if(gameMode.isCreative()) {
                        List<String> items=creativeItemIds();
                        int index=creativeCatalogPage*36+slot;
                        if(index<items.size()) {
                            inventory.setSlot(inventory.getSelectedSlot(),items.get(index),1);
                            status="Creative item selected: "+items.get(index);
                        }
                    } else if(slot<SurvivalSystems.Inventory.HOTBAR_SIZE) {
                        inventory.selectSlot(slot);
                    } else {
                        inventory.swapSlots(slot,inventory.getSelectedSlot());
                    }
                    if(!gameMode.isCreative()) status="Inventory slot "+(slot+1)+" selected / moved to hotbar";
                } else screen=Screen.WORLD;
                return true;
            }
            if (screen==Screen.CRAFTING) {
                float center=height/2f;
                int pages;
                int row;
                int index;
                if(activeStation!=null && activeStationSession!=null) {
                    List<StationRecipeSystem.Recipe> recipes=stationRecipes.getRecipes(activeStation);
                    pages=Math.max(1,(recipes.size()+6)/7);
                    if(y>center+94&&y<center+143) {
                        craftingPage=MathUtils.clamp(craftingPage+(x<width/2f?-1:1),0,pages-1);
                        return true;
                    }
                    row=Math.round((center+76-y)/34f);
                    index=craftingPage*7+row;
                    if(row>=0&&row<7&&index<recipes.size()) {
                        StationRecipeSystem.Recipe recipe=recipes.get(index);
                        StationRecipeSystem.ProcessResult result=stationRecipes.processOne(
                                activeStationSession,inventory,recipe.getOutputId());
                        if(result!=null) {
                            status="Processed "+result.getOutputId()+" x"+result.getOutputCount();
                        } else status="Need input ingredients, fuel or output space";
                    } else if(y<center-150) screen=Screen.WORLD;
                } else {
                    List<CraftingSystem.Recipe> recipes=crafting.getRecipes();
                    pages=Math.max(1,(recipes.size()+6)/7);
                    if(y>center+94&&y<center+143) {
                        craftingPage=MathUtils.clamp(craftingPage+(x<width/2f?-1:1),0,pages-1);
                        return true;
                    }
                    row=Math.round((center+76-y)/34f);
                    index=craftingPage*7+row;
                    if(row>=0&&row<7&&index<recipes.size()) {
                        CraftingSystem.Recipe recipe=recipes.get(index);
                        if(crafting.craft(inventory,recipe.getOutputId(),craftingGridSize())) {
                            status="Crafted "+recipe.getOutputId();
                        } else status="Missing ingredients or inventory full / wrong grid";
                    } else if(y<center-150) screen=Screen.WORLD;
                }
                return true;
            }
            if (screen==Screen.PAUSE) {
                float cy=height/2f;
                if (y>cy+77) screen=Screen.WORLD;
                else if (y>cy+32) { saveWorld(true); }
                else if (y>cy-13) { loadWorld(); }
                else if (y>cy-58) { settingsFromTitle=false; screen=Screen.SETTINGS; }
                else if (y>cy-103) { gamerulePage=0; screen=Screen.GAMERULES; }
                else if (y>cy-148) screen=Screen.TITLE;
                else screen=Screen.WORLD;
                return true;
            }
            if (screen==Screen.GAMERULES) {
                float center=height/2f;
                List<String> names=gameruleNames();
                int pages=Math.max(1,(names.size()+6)/7);
                if(y>center+94&&y<center+143) {
                    gamerulePage=MathUtils.clamp(gamerulePage+(x<width/2f?-1:1),0,pages-1);
                    return true;
                }
                int row=Math.round((center+76-y)/34f);
                int index=gamerulePage*7+row;
                if(row>=0&&row<7&&index<names.size()) {
                    String name=names.get(index);
                    if(gameRules.hasBooleanRule(name)) {
                        gameRules.setBoolean(name,!gameRules.getBoolean(name));
                    } else if(gameRules.hasIntegerRule(name)) {
                        int max=maxGameruleValue(name);
                        gameRules.setInteger(name,MathUtils.clamp(
                                gameRules.getInteger(name)+(x<width/2f?-1:1),0,max));
                    } else {
                        gameRules.setPlayerWaypoints(
                                "everyone".equals(gameRules.getPlayerWaypoints())?"off":"everyone");
                    }
                    status="World rule updated: "+name;
                    saveWorld(false);
                } else if(y<center-145) screen=Screen.PAUSE;
                return true;
            }
            if (screen==Screen.SETTINGS) {
                if (y>height/2f-55&&y<height/2f+5) {
                    fov=MathUtils.clamp(fov+(x<width/2f?-5f:5f),50f,100f);
                    camera.fieldOfView=fov;
                    camera.update();
                } else screen=settingsFromTitle?Screen.TITLE:Screen.PAUSE;
                return true;
            }
            if(screen==Screen.LAN) {
                float center=height/2f;
                if(y>center+70&&y<center+130) discoverLan();
                else if(y<=center+55&&y>center-130) {
                    int index=Math.max(0,(int)((center+35-y)/34f));
                    joinLanPeer(index);
                } else if(y<center-145) {
                    if(lanEndpoint!=null) lanEndpoint.close();
                    lanEndpoint=null;
                    screen=Screen.TITLE;
                }
                return true;
            }
            if (screen==Screen.SERVERS) {
                if (y>height/2f-95&&y<height/2f-35) openServerCheck();
                else if (y<height/2f-100) screen=Screen.TITLE;
                return true;
            }
            return true;
        }

        private void updateMovement(int sx,int sy) {
            moveStrafe=MathUtils.clamp((sx-moveStartX)/52f,-1f,1f);
            moveForward=MathUtils.clamp((moveStartY-sy)/52f,-1f,1f);
        }

        @Override public boolean touchDragged(int screenX,int screenY,int pointer) {
            if (screen!=Screen.WORLD) return false;
            if (pointer==movementPointer) { updateMovement(screenX,screenY); return true; }
            if (pointer==lookPointer) {
                float dx=screenX-lastLookX,dy=screenY-lastLookY;
                yaw-=dx*0.22f;
                pitch=MathUtils.clamp(pitch+dy*0.20f,-78f,78f);
                lastLookX=screenX; lastLookY=screenY;
                updateCameraDirection(); return true;
            }
            return false;
        }

        @Override public boolean touchUp(int screenX,int screenY,int pointer,int button) {
            if (pointer==movementPointer) {
                movementPointer=-1; moveForward=0f; moveStrafe=0f;
            }
            if (pointer==lookPointer) lookPointer=-1;
            return true;
        }

        @Override public boolean keyDown(int keycode) {
            if (keycode==Input.Keys.ESCAPE||keycode==Input.Keys.BACK) {
                if (screen==Screen.WORLD) { saveWorld(false); screen=Screen.PAUSE; }
                else if (screen==Screen.INVENTORY||screen==Screen.CHEST||screen==Screen.CRAFTING) {
                    activeChest=null; activeChestKey=null; screen=Screen.WORLD;
                }
                else if(screen==Screen.LAN) {
                    if(lanEndpoint!=null) lanEndpoint.close();
                    lanEndpoint=null;
                    screen=Screen.TITLE;
                } else screen=Screen.TITLE;
                return true;
            }
            if (screen==Screen.WORLD) {
                if (keycode==Input.Keys.E) screen=Screen.INVENTORY;
                if (keycode==Input.Keys.C) screen=Screen.CRAFTING;
                if (keycode==Input.Keys.F) breakBlock();
                if (keycode==Input.Keys.G) placeBlock();
                if (keycode==Input.Keys.H) attackMob();
                if (keycode==Input.Keys.R) eatSelected();
                if (keycode>=Input.Keys.NUM_1&&keycode<=Input.Keys.NUM_9) inventory.selectSlot(keycode-Input.Keys.NUM_1);
            }
            return false;
        }
    }
}
