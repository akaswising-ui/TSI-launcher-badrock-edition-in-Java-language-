package com.tsi.voxel.game;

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
import com.tsi.bedrock.sdk.BedrockEngineProfile;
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
    public interface StartupListener {
        void onReady();
        void onFailure(String message);
    }

    public interface MenuActionListener {
        void onAccount();
        void onFriends();
        void onImportPack();
    }

    private volatile StartupListener startupListener;
    private volatile MenuActionListener menuActionListener;
    private volatile String startupFailure;
    private volatile boolean startupReady;

    public void setMenuActionListener(MenuActionListener listener) {
        menuActionListener = listener;
    }

    public void setResourcePackStatus(String message) {
        resourcePackStatus = message == null || message.trim().isEmpty()
                ? "No external resource pack imported." : message.trim();
    }

    public void setStartupListener(StartupListener listener) {
        startupListener = listener;
        if (listener == null || Gdx.app == null) return;

        // create() may finish before MainActivity attaches its overlay listener.
        // Replay the terminal renderer state on the LibGDX thread in that case.
        Gdx.app.postRunnable(() -> {
            String failure = startupFailure;
            if (failure != null) listener.onFailure(failure);
            else if (startupReady) listener.onReady();
        });
    }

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

    private enum Screen { TITLE, MODE_SELECT, LAN, WORLD, INVENTORY, CRAFTING, PAUSE, SETTINGS, GAMERULES, SERVERS }

    private enum SettingsPage {
        MAIN, GENERAL, MUSIC_SOUNDS, VIDEO, CONTROLS, LANGUAGE, MORE,
        RESOURCE_PACKS, ACCESSIBILITY, ACCOUNT, CREDITS, STORAGE
    }

    private static final SettingsPage[] SETTINGS_BUTTON_PAGES = {
        SettingsPage.GENERAL, SettingsPage.MUSIC_SOUNDS,
        SettingsPage.VIDEO, SettingsPage.CONTROLS,
        SettingsPage.LANGUAGE, SettingsPage.MORE,
        SettingsPage.RESOURCE_PACKS, SettingsPage.ACCESSIBILITY,
        SettingsPage.ACCOUNT, SettingsPage.CREDITS
    };

    private static final String[] SETTINGS_BUTTON_LABELS = {
        "General...", "Music & Sounds...",
        "Video Settings...", "Controls...",
        "Language...", "More Settings...",
        "Resource Packs...", "Accessibility Settings...",
        "Account...", "Credits & Attribution..."
    };

    private static final class InventoryLayout {
        float scale, panelX, panelY, panelWidth, panelHeight;
        float gridX, firstRowY, cellWidth, cellHeight, gapX, gapY;
        float armorX, avatarX, avatarY, offhandX, offhandY, craftX, craftY;
    }

    private static final class OptionsLayout {
        float scale, leftX, rightX, columnWidth, buttonHeight, rowStep;
        float fovX, fovY, fovWidth, storageX, storageWidth;
        float firstRowY, doneX, doneY, doneWidth, doneHeight;
        boolean twoColumns;
    }


    private static final class TitleMenuLayout {
        float scale;
        float buttonX;
        float buttonWidth;
        float buttonHeight;
        float singleY;
        float multiplayerY;
        float serversY;
        float iconSize;
        float iconGap;
        float iconStartX;
        float iconY;
        float optionY;
        float optionGap;
        float optionWidth;
        float optionLeftX;
        float optionRightX;
    }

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
    private final OffhandSlot offhand=new OffhandSlot();
    private boolean shieldRaised;
    private GameplayModes.Session gameMode=new GameplayModes.Session();
    private BedrockGameRules gameRules=BedrockGameRules.standard();
    private long worldSeed=VoxelWorld.DEFAULT_SEED;
    private GameplayModes.Mode selectedMode=GameplayModes.Mode.SURVIVAL;
    private int creativeCatalogPage;
    private final CraftingSystem crafting=CraftingSystem.standard();
    private final StationRecipeSystem stationRecipes=StationRecipeSystem.standard();
    private final Map<String,StationRecipeSystem.StationSession> stationSessions=new HashMap<>();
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
    private SettingsPage settingsPage=SettingsPage.MAIN;
    private boolean offhandSelectionMode;
    private volatile String resourcePackStatus="No external resource pack imported.";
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
        try {
            createGame();
        } catch (Throwable error) {
            failStartup(error);
        }
    }

    private void createGame() {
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
        if (startupFailure != null) {
            Gdx.gl.glClearColor(0.035f, 0.045f, 0.04f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
            return;
        }
        try {
            renderFrame();
            if (!startupReady) {
                startupReady = true;
                StartupListener listener = startupListener;
                if (listener != null) listener.onReady();
            }
        } catch (Throwable error) {
            failStartup(error);
            Gdx.gl.glClearColor(0.035f, 0.045f, 0.04f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        }
    }

    private void failStartup(Throwable error) {
        String detail = error == null ? "Unknown renderer error" : error.getMessage();
        if (detail == null || detail.trim().isEmpty()) {
            detail = error == null ? "Unknown renderer error" : error.getClass().getSimpleName();
        }
        if (detail.length() > 420) detail = detail.substring(0, 420);
        startupFailure = detail;
        if (Gdx.app != null) Gdx.app.error("TSI Voxel", "3D renderer failed: " + detail, error);
        StartupListener listener = startupListener;
        if (listener != null) listener.onFailure(detail);
    }

    private void renderFrame() {
        float delta=Math.min(Gdx.graphics.getDeltaTime(),0.05f);
        if (screen==Screen.WORLD) {
            updatePlayer(delta);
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

        // This is a screen-space UI pass; do not depth-test it against world meshes.
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        renderHud();
        Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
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
        if(offhand.consumeOne("tsi:totem_of_undying")) {
            stats.restore(10f,Math.max(8f,stats.getHunger()));
            shieldRaised=false;
            status="TOTEM OF UNDYING • fatal damage prevented";
            saveWorld(false);
            return;
        }
        boolean mayRespawn=gameMode.recordPlayerDeath();
        if(!mayRespawn) {
            status="HARDCORE DEATH • THIS WORLD IS PERMANENTLY LOCKED";
            saveWorld(false);
            screen=Screen.TITLE;
            return;
        }
        // The current prototype has no dropped-item entity container, so retain items
        // rather than silently deleting an entire survival inventory on respawn.
        respawn();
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
                float incomingDamage=mob.getAttackDamage();
                if(shieldRaised && "tsi:shield".equals(offhand.getItemId()) && isMobInFront(mob)) {
                    incomingDamage*=0.20f;
                    status="Shield blocked most of "+mob.getKind().name()+"'s attack";
                } else {
                    status=mob.getKind().name()+" attacked you!";
                }
                stats.damage(incomingDamage);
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
        placeBlock(false);
    }

    private void placeBlock(boolean fromOffhand) {
        if(gameMode.isSpectator()) { status="Spectators cannot place blocks"; return; }
        VoxelWorld.RayHit hit=world.raycast(camera.position,camera.direction,5.5f);
        if(hit==null) return;
        String itemId=fromOffhand?offhand.getItemId():inventory.getSelectedItemId();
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
        if(gameMode.consumesPlacedBlocks()) {
            if(fromOffhand) offhand.removeOne();
            else inventory.removeSelected(1);
        }
        if(gameMode.usesHunger()) stats.addExhaustion(0.05f);
        status=plan.getParts().size()>1?"Multi-block structure placed":"Block placed";
    }

    private void openCraftingScreen() {
        activeStation=null;
        activeStationSession=null;
        activeStationKey=null;
        VoxelWorld.RayHit target=world.raycast(camera.position,camera.direction,5.5f);
        if(target!=null) {
            BlockRegistry.BlockType selected=blocks.get(world.getBlock(target.x,target.y,target.z));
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

    private boolean isMobInFront(CreatureSystems.Creature mob) {
        float dx=mob.getX()-camera.position.x;
        float dz=mob.getZ()-camera.position.z;
        float length=(float)Math.sqrt(dx*dx+dz*dz);
        if(length<0.001f) return true;
        float facing=(camera.direction.x*dx+camera.direction.z*dz)/length;
        return facing>0.20f;
    }

    private void swapHands() {
        try {
            offhand.swapWith(inventory);
            shieldRaised=false;
            String held=offhand.getItemId();
            status=held==null?"Offhand is now empty":"Offhand equipped: "+held+" x"+offhand.getCount();
            saveWorld(false);
        } catch(IllegalArgumentException error) {
            status="Could not swap hands: "+error.getMessage();
        }
    }

    private void useOffhand() {
        String itemId=offhand.getItemId();
        if(itemId==null || offhand.getCount()<=0) {
            status="Offhand is empty • tap SWAP after selecting an item";
            return;
        }
        if("tsi:shield".equals(itemId)) {
            shieldRaised=!shieldRaised;
            status=shieldRaised?"Shield raised • frontal mob damage reduced":"Shield lowered";
            return;
        }
        if("tsi:totem_of_undying".equals(itemId)) {
            status="Totem of Undying is armed in offhand and will trigger on fatal damage";
            return;
        }
        if("tsi:map".equals(itemId)) {
            status="Map • "+world.getBiome(MathUtils.floor(camera.position.x),
                    MathUtils.floor(camera.position.z)).name()
                    +" • X "+MathUtils.floor(camera.position.x)
                    +"  Z "+MathUtils.floor(camera.position.z);
            return;
        }
        ItemCatalog.ItemDefinition offhandDefinition=ItemCatalog.standard().get(itemId);
        if(offhandDefinition!=null && offhandDefinition.isEdible() && gameMode.usesHunger()) {
            if(stats.consumeFood(offhandDefinition.getFoodRestore())) {
                offhand.removeOne();
                status="Ate "+offhandDefinition.getDisplayName()+" from offhand";
                saveWorld(false);
            } else {
                status="Hunger bar is already full";
            }
            return;
        }
        if(blocks.getNumericId(itemId)>0) {
            placeBlock(true);
            return;
        }
        status="No offhand use action is registered for "+itemId;
    }

    private void respawn() {
        int ground=world.getTopSolidY(VoxelWorld.DEFAULT_SPAWN_X,VoxelWorld.DEFAULT_SPAWN_Z);
        camera.position.set(VoxelWorld.DEFAULT_SPAWN_X,ground+2.62f,VoxelWorld.DEFAULT_SPAWN_Z+2f);
        verticalVelocity=0f;
        onGround=true;
        stats.restore(20f,15f);
        status="Respawned at world spawn";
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
            data.offhandItemId=offhand.getItemId();
            data.offhandCount=offhand.getCount();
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
            offhand.restore(data.version>=5?data.offhandItemId:null,
                    data.version>=5?data.offhandCount:0);
            shieldRaised=false;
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
        if (screen==Screen.SETTINGS) {
            renderOptionsScreen(width,height);
            return;
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        if (screen==Screen.TITLE) {
            TitleMenuLayout layout=buildTitleMenuLayout(width,height);

            // Keep the generated voxel panorama visible behind the menu.
            shapes.setColor(0f,0f,0f,0.14f);
            shapes.rect(0,0,width,height);

            drawBeveledButton(layout.buttonX,layout.singleY,layout.buttonWidth,
                    layout.buttonHeight,false);
            drawBeveledButton(layout.buttonX,layout.multiplayerY,layout.buttonWidth,
                    layout.buttonHeight,false);
            drawBeveledButton(layout.buttonX,layout.serversY,layout.buttonWidth,
                    layout.buttonHeight,false);

            float iconStep=layout.iconSize+layout.iconGap;
            for(int i=0;i<3;i++) {
                float ix=layout.iconStartX+i*iconStep;
                panel(ix,layout.iconY,layout.iconSize,layout.iconSize,0xFF101010);
                panel(ix+4f,layout.iconY+4f,layout.iconSize-8f,layout.iconSize-8f,
                        0xFF888888);
                panel(ix+7f,layout.iconY+layout.iconSize-9f,layout.iconSize-14f,2f,
                        0xFFBFBFBF);
            }
            drawBeveledButton(layout.optionLeftX,layout.optionY,layout.optionWidth,
                    layout.buttonHeight,false);
            drawBeveledButton(layout.optionRightX,layout.optionY,layout.optionWidth,
                    layout.buttonHeight,false);
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined);
            batch.begin();
            float titleScale=Math.max(1.7f,2.9f*layout.scale);
            font.getData().setScale(titleScale);
            String logo="TSI VOXEL";
            com.badlogic.gdx.graphics.g2d.GlyphLayout logoLayout=
                    new com.badlogic.gdx.graphics.g2d.GlyphLayout(font,logo);
            float logoX=(width-logoLayout.width)/2f;
            float logoY=height*0.905f;
            font.setColor(0f,0f,0f,0.95f);
            font.draw(batch,logo,logoX+4f,logoY-4f);
            font.setColor(0.96f,0.96f,0.96f,1f);
            font.draw(batch,logo,logoX,logoY);

            font.getData().setScale(Math.max(0.78f,1.05f*layout.scale));
            String subtitle="VOXEL SANDBOX EDITION";
            com.badlogic.gdx.graphics.g2d.GlyphLayout subtitleLayout=
                    new com.badlogic.gdx.graphics.g2d.GlyphLayout(font,subtitle);
            font.setColor(0.08f,0.08f,0.08f,1f);
            font.draw(batch,subtitle,(width-subtitleLayout.width)/2f+2f,height*0.82f-2f);
            font.setColor(0.93f,0.93f,0.93f,1f);
            font.draw(batch,subtitle,(width-subtitleLayout.width)/2f,height*0.82f);

            float menuTextScale=Math.max(0.82f,0.98f*layout.scale);
            drawCenteredMenuText("Singleplayer",layout.buttonX,layout.singleY,
                    layout.buttonWidth,layout.buttonHeight,menuTextScale);
            drawCenteredMenuText("Multiplayer",layout.buttonX,layout.multiplayerY,
                    layout.buttonWidth,layout.buttonHeight,menuTextScale);
            drawCenteredMenuText("Servers",layout.buttonX,layout.serversY,
                    layout.buttonWidth,layout.buttonHeight,menuTextScale);
            drawCenteredMenuText("A",layout.iconStartX,layout.iconY,
                    layout.iconSize,layout.iconSize,Math.max(0.9f,1.25f*layout.scale));
            drawCenteredMenuText("F",layout.iconStartX+iconStep,layout.iconY,
                    layout.iconSize,layout.iconSize,Math.max(0.9f,1.25f*layout.scale));
            drawCenteredMenuText("P",layout.iconStartX+2f*iconStep,layout.iconY,
                    layout.iconSize,layout.iconSize,Math.max(0.9f,1.25f*layout.scale));
            drawCenteredMenuText("Options...",layout.optionLeftX,layout.optionY,
                    layout.optionWidth,layout.buttonHeight,menuTextScale);
            drawCenteredMenuText("Quit Game",layout.optionRightX,layout.optionY,
                    layout.optionWidth,layout.buttonHeight,menuTextScale);

            font.getData().setScale(Math.max(0.55f,0.68f*layout.scale));
            font.setColor(1f,1f,1f,0.95f);
            font.draw(batch,"TSI Voxel • Independent voxel game",12f,20f);
            String legal="Not affiliated with Mojang or Microsoft";
            com.badlogic.gdx.graphics.g2d.GlyphLayout legalLayout=
                    new com.badlogic.gdx.graphics.g2d.GlyphLayout(font,legal);
            font.draw(batch,legal,width-legalLayout.width-12f,20f);
            font.getData().setScale(1f);
            font.setColor(Color.WHITE);
            batch.end();
            return;
        }

        if(screen==Screen.MODE_SELECT) {
            shapes.setColor(0f,0f,0f,0.78f); shapes.rect(0,0,width,height);
            panel(width/2f-220,height/2f-190,440,380,JavaEditionUiTheme.PANEL);
            float selectedY=height/2f+105f-selectedMode.ordinal()*53f;
            panel(width/2f-190,selectedY-22f,380,43,JavaEditionUiTheme.BUTTON_SELECTED);
            shapes.end();
            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.getData().setScale(1.45f); font.setColor(Color.WHITE);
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
            panel(width/2f-230,height/2f-210,460,420,JavaEditionUiTheme.PANEL);
            panel(width/2f-170,height/2f+75,340,48,JavaEditionUiTheme.BUTTON_PRIMARY);
            shapes.end();
            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.getData().setScale(1.45f); font.setColor(Color.WHITE);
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

        if (screen==Screen.WORLD) {
            shapes.setColor(0f,0f,0f,0.48f); shapes.rect(12,height-90,Math.min(width-24,310),78);
            shapes.setColor(0.68f,0.14f,0.12f,0.95f); shapes.rect(24,height-38,stats.getHealth()*12f,8);
            shapes.setColor(0.82f,0.58f,0.17f,0.95f); shapes.rect(24,height-58,stats.getHunger()*12f,8);
            float hotbarX=worldHotbarX(width);
            panel(12,12,Math.min(width-24,430),56,JavaEditionUiTheme.HUD_PANEL);
            panel(hotbarX-58f,12f,402f,56f,JavaEditionUiTheme.HUD_PANEL);
            shapes.setColor(0.17f,0.39f,0.22f,0.95f);
            shapes.circle(72,88,43);
            shapes.setColor(0.65f,0.82f,0.62f,0.95f);
            shapes.circle(72+moveStrafe*22f,88+moveForward*22f,14);
            for (int i=0;i<9;i++) {
                float x=hotbarX+i*38f;
                panel(x,19,36,42,
                        i==inventory.getSelectedSlot()?JavaEditionUiTheme.SLOT_SELECTED:
                                JavaEditionUiTheme.SLOT);
            }
            panel(hotbarX-50f,19f,44f,42f,JavaEditionUiTheme.OFFHAND_SLOT);
            panel(hotbarX-53f,78f,50f,34f,JavaEditionUiTheme.CONTROL);
            panel(width-190,height-151,76,58,JavaEditionUiTheme.CONTROL);
            shapes.end();

            batch.setProjectionMatrix(hudCamera.combined); batch.begin();
            font.getData().setScale(0.9f);
            font.setColor(Color.WHITE);
            font.draw(batch,"HEALTH  "+Math.round(stats.getHealth())+"/20",24,height-20);
            font.draw(batch,"HUNGER  "+Math.round(stats.getHunger())+"/20",24,height-43);
            font.draw(batch,status,24,48);
            if(gameRules.getBoolean("showcoordinates")) {
                font.draw(batch,"XYZ "+MathUtils.floor(camera.position.x)+" / "
                        +MathUtils.floor(camera.position.y)+" / "+MathUtils.floor(camera.position.z),24,height-112);
            }
            font.getData().setScale(0.72f);
            font.draw(batch,environmentLabel(),24,height-76);
            float hotbarX=worldHotbarX(width);
            for (int i=0;i<9;i++) {
                float slotX=hotbarX+i*38f;
                String id=inventory.getItemId(i);
                if (id!=null) {
                    batch.draw(textureAtlas.region(textureForItem(id)),slotX+8f,28f,20f,20f);
                    font.getData().setScale(0.62f);
                    font.draw(batch,Integer.toString(inventory.getCount(i)),slotX+22f,25f);
                    font.getData().setScale(0.9f);
                } else font.draw(batch,Integer.toString(i+1),slotX+14f,42f);
            }
            String offhandId=offhand.getItemId();
            if(offhandId==null) {
                font.getData().setScale(0.68f);
                font.draw(batch,"OFF",hotbarX-45f,43f);
                font.getData().setScale(0.9f);
            } else {
                batch.draw(textureAtlas.region(textureForItem(offhandId)),
                        hotbarX-42f,29f,22f,22f);
                if(offhand.getCount()>1) {
                    font.getData().setScale(0.62f);
                    font.draw(batch,Integer.toString(offhand.getCount()),hotbarX-49f,18f);
                    font.getData().setScale(0.9f);
                }
            }
            font.getData().setScale(0.76f);
            font.draw(batch,"SWAP",hotbarX-49f,100f);
            font.draw(batch,"USE ITEM",width-183,height-117);
            font.getData().setScale(0.86f);
            font.draw(batch,"MODE: "+gameMode.getMode().name(),24,height-90);
            font.draw(batch,"MOVE",25,112);
            font.draw(batch,"LOOK: DRAG RIGHT",115,112);
            font.draw(batch,"MINE",width-310,91);
            font.draw(batch,"PLACE",width-245,91);
            font.draw(batch,"HIT",width-180,91);
            font.draw(batch,"BAG",width-115,91);
            font.draw(batch,"CRAFT",width-65,91);
            font.draw(batch,"SAVE",width-65,145);
            font.draw(batch,"DIM",width-65,height-180);
            font.draw(batch,"EAT",width-65,height-105);
            font.draw(batch,"JUMP",width-65,height-45);
            font.getData().setScale(1f);
            batch.end();
            return;
        }

        shapes.setColor(0f,0f,0f,0.72f); shapes.rect(0,0,width,height);
        if (screen==Screen.INVENTORY) {
            InventoryLayout layout=buildInventoryLayout(width,height);
            String title=gameMode.isCreative()?"CREATIVE INVENTORY":"INVENTORY";
            font.setColor(Color.WHITE);
            font.getData().setScale(Math.max(0.78f,0.98f*layout.scale));
            font.draw(batch,title,layout.panelX+22f*layout.scale,
                    layout.panelY+layout.panelHeight-28f*layout.scale);
            font.getData().setScale(Math.max(0.62f,0.72f*layout.scale));
            if(gameMode.isCreative()) {
                List<String> creativeItems=creativeItemIds();
                int pages=Math.max(1,(creativeItems.size()+35)/36);
                creativeCatalogPage=MathUtils.clamp(creativeCatalogPage,0,pages-1);
                font.draw(batch,"ITEM CATALOGUE  •  PAGE "+(creativeCatalogPage+1)+"/"+pages,
                        layout.gridX,layout.panelY+layout.panelHeight-78f*layout.scale);
            } else {
                font.draw(batch,offhandSelectionMode
                        ?"SELECT ANY INVENTORY SLOT TO SWAP INTO OFFHAND"
                        :"TAP OFFHAND SLOT, THEN TAP ANY OF THE 36 INVENTORY SLOTS",
                        layout.gridX,layout.panelY+layout.panelHeight-78f*layout.scale);
            }

            for(int visualIndex=0;visualIndex<36;visualIndex++) {
                int visualRow=visualIndex/9;
                int col=visualIndex%9;
                int inventorySlot=(3-visualRow)*9+col;
                String id;
                int count;
                if(gameMode.isCreative()) {
                    List<String> creativeItems=creativeItemIds();
                    int itemIndex=creativeCatalogPage*36+visualIndex;
                    id=itemIndex<creativeItems.size()?creativeItems.get(itemIndex):null;
                    count=id==null?0:1;
                } else {
                    id=inventory.getItemId(inventorySlot);
                    count=inventory.getCount(inventorySlot);
                }

                float slotX=layout.gridX+col*(layout.cellWidth+layout.gapX);
                float slotY=layout.firstRowY-visualRow*(layout.cellHeight+layout.gapY);
                if(id!=null) {
                    batch.draw(textureAtlas.region(textureForItem(id)),
                            slotX+7f*layout.scale,slotY+8f*layout.scale,
                            24f*layout.scale,24f*layout.scale);
                    if(count>1) {
                        font.getData().setScale(Math.max(0.55f,0.62f*layout.scale));
                        font.draw(batch,Integer.toString(count),
                                slotX+layout.cellWidth-14f*layout.scale,
                                slotY+8f*layout.scale);
                    }
                }
                font.getData().setScale(Math.max(0.5f,0.56f*layout.scale));
                font.draw(batch,Integer.toString(visualIndex+1),
                        slotX+2f*layout.scale,slotY+layout.cellHeight-4f*layout.scale);
                font.getData().setScale(Math.max(0.62f,0.72f*layout.scale));
            }

            font.setColor(JavaEditionUiTheme.PANEL_TEXT);
            font.draw(batch,"HEAD",layout.armorX,layout.avatarY+98f*layout.scale);
            font.draw(batch,"CHEST",layout.armorX,layout.avatarY+54f*layout.scale);
            font.draw(batch,"LEGS",layout.armorX,layout.avatarY+10f*layout.scale);
            font.draw(batch,"FEET",layout.armorX,layout.avatarY-34f*layout.scale);
            font.draw(batch,"PLAYER",layout.avatarX+7f*layout.scale,
                    layout.avatarY+122f*layout.scale);
            font.draw(batch,"OFFHAND",layout.offhandX-2f*layout.scale,
                    layout.offhandY-10f*layout.scale);
            if(!offhand.isEmpty()) {
                batch.draw(textureAtlas.region(textureForItem(offhand.getItemId())),
                        layout.offhandX+10f*layout.scale,layout.offhandY+10f*layout.scale,
                        28f*layout.scale,28f*layout.scale);
                font.getData().setScale(Math.max(0.56f,0.65f*layout.scale));
                font.draw(batch,Integer.toString(offhand.getCount()),
                        layout.offhandX+30f*layout.scale,layout.offhandY+9f*layout.scale);
            } else {
                font.getData().setScale(Math.max(0.5f,0.58f*layout.scale));
                font.draw(batch,"EMPTY",layout.offhandX+5f*layout.scale,
                        layout.offhandY+25f*layout.scale);
            }
            font.getData().setScale(Math.max(0.58f,0.68f*layout.scale));
            font.draw(batch,"Crafting",layout.craftX,layout.craftY+78f*layout.scale);
            font.draw(batch,"2 x 2",layout.craftX+3f*layout.scale,
                    layout.craftY-12f*layout.scale);
            font.draw(batch,offhandSelectionMode
                    ?"OFFHAND PICK: ON"
                    :"OFFHAND PICK: tap slot to start",
                    layout.armorX,layout.panelY+24f*layout.scale);
            font.getData().setScale(1f);
            font.setColor(Color.WHITE);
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
            float buttonW=Math.min(360f,width*0.56f), buttonH=43f;
            float buttonX=(width-buttonW)/2f;
            float[] ys={height/2f+78f,height/2f+32f,height/2f-14f,
                    height/2f-60f,height/2f-106f,height/2f-152f};
            String[] labels={"Back to Game","Save World","Load World",
                    "Options...","World Rules","Save and Quit to Title"};
            for(int i=0;i<labels.length;i++) {
                drawCenteredMenuText(labels[i],buttonX,ys[i],buttonW,buttonH,0.84f);
            }
        } else if (screen==Screen.SETTINGS) {
            // Rendered by renderOptionsScreen() before the generic dialog pass.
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

    private float worldHotbarX(float width) {
        // Desktop layouts center the nine-slot bar; narrow phone layouts keep it
        // on the right edge beside the touch action controls.
        if(width>=1100f) return (width-342f)/2f;
        return width-330f;
    }

    private InventoryLayout buildInventoryLayout(float width,float height) {
        InventoryLayout layout=new InventoryLayout();
        layout.scale=Math.min(1f,Math.min(width/1100f,height/720f));
        layout.panelWidth=Math.min(width*0.92f,860f*layout.scale);
        layout.panelHeight=Math.min(height*0.88f,560f*layout.scale);
        layout.panelX=(width-layout.panelWidth)/2f;
        layout.panelY=(height-layout.panelHeight)/2f;
        layout.cellWidth=44f*layout.scale;
        layout.cellHeight=42f*layout.scale;
        layout.gapX=4f*layout.scale;
        layout.gapY=6f*layout.scale;
        layout.gridX=layout.panelX+20f*layout.scale;
        layout.firstRowY=layout.panelY+layout.panelHeight-200f*layout.scale;
        float gridWidth=9f*layout.cellWidth+8f*layout.gapX;
        layout.armorX=layout.gridX+gridWidth+18f*layout.scale;
        layout.avatarX=layout.armorX+42f*layout.scale;
        layout.avatarY=layout.panelY+220f*layout.scale;
        layout.offhandX=layout.avatarX+108f*layout.scale;
        layout.offhandY=layout.avatarY+25f*layout.scale;
        layout.craftX=layout.avatarX+20f*layout.scale;
        layout.craftY=layout.panelY+35f*layout.scale;
        return layout;
    }

    private OptionsLayout buildOptionsLayout(float width,float height) {
        OptionsLayout layout=new OptionsLayout();
        layout.scale=Math.min(1f,height/864f);
        layout.twoColumns=width>=900f;
        float contentWidth=Math.min(width*0.66f,990f*layout.scale);
        float gap=24f*layout.scale;
        layout.columnWidth=layout.twoColumns?(contentWidth-gap)/2f:contentWidth;
        layout.leftX=(width-contentWidth)/2f;
        layout.rightX=layout.leftX+layout.columnWidth+gap;
        layout.buttonHeight=(layout.twoColumns?62f:44f)*layout.scale;
        layout.rowStep=(layout.twoColumns?78f:49f)*layout.scale;
        layout.fovX=layout.leftX;
        layout.fovY=height-156f*layout.scale;
        layout.fovWidth=layout.columnWidth;
        layout.storageX=layout.rightX;
        layout.storageWidth=layout.columnWidth;
        layout.firstRowY=height-355f*layout.scale;
        layout.doneWidth=Math.min(640f*layout.scale,width*0.62f);
        layout.doneHeight=58f*layout.scale;
        layout.doneX=(width-layout.doneWidth)/2f;
        layout.doneY=14f*layout.scale;
        return layout;
    }

    private float settingsOptionY(OptionsLayout layout,int index) {
        int row=layout.twoColumns?index/2:index;
        return layout.firstRowY-row*layout.rowStep;
    }

    private float settingsOptionX(OptionsLayout layout,int index) {
        return layout.twoColumns && (index%2)==1?layout.rightX:layout.leftX;
    }

    private void updateFovFromTouch(float x,OptionsLayout layout) {
        float fraction=MathUtils.clamp((x-layout.fovX)/Math.max(1f,layout.fovWidth),0f,1f);
        fov=50f+fraction*50f;
        if(camera!=null) {
            camera.fieldOfView=fov;
            camera.update();
        }
    }

    private void closeSettings() {
        settingsPage=SettingsPage.MAIN;
        screen=settingsFromTitle?Screen.TITLE:Screen.PAUSE;
    }

    private void handleOptionsTouch(float x,float y,float width,float height) {
        OptionsLayout layout=buildOptionsLayout(width,height);
        if(hitMenuRect(x,y,layout.doneX,layout.doneY,layout.doneWidth,layout.doneHeight)) {
            closeSettings();
            return;
        }
        if(settingsPage==SettingsPage.MAIN) {
            if(hitMenuRect(x,y,layout.fovX,layout.fovY,layout.fovWidth,layout.buttonHeight)) {
                updateFovFromTouch(x,layout);
                return;
            }
            if(layout.twoColumns && hitMenuRect(x,y,layout.storageX,layout.fovY,
                    layout.storageWidth,layout.buttonHeight)) {
                settingsPage=SettingsPage.STORAGE;
                return;
            }
            for(int i=0;i<SETTINGS_BUTTON_PAGES.length;i++) {
                float bx=settingsOptionX(layout,i), by=settingsOptionY(layout,i);
                if(hitMenuRect(x,y,bx,by,layout.columnWidth,layout.buttonHeight)) {
                    settingsPage=SETTINGS_BUTTON_PAGES[i];
                    return;
                }
            }
            if(!layout.twoColumns && hitMenuRect(x,y,layout.leftX,
                    layout.fovY-layout.buttonHeight-layout.rowStep,
                    layout.columnWidth,layout.buttonHeight)) {
                settingsPage=SettingsPage.STORAGE;
            }
            return;
        }

        float actionWidth=Math.min(480f,width*0.62f);
        float actionX=(width-actionWidth)/2f;
        float actionY=height*0.30f;
        if(hitMenuRect(x,y,actionX,actionY,actionWidth,layout.buttonHeight)) {
            if(settingsPage==SettingsPage.ACCOUNT) {
                MenuActionListener listener=menuActionListener;
                if(listener!=null) listener.onAccount();
            } else if(settingsPage==SettingsPage.RESOURCE_PACKS) {
                MenuActionListener listener=menuActionListener;
                if(listener!=null) listener.onImportPack();
            } else if(settingsPage==SettingsPage.MORE && !settingsFromTitle) {
                gamerulePage=0;
                screen=Screen.GAMERULES;
            } else {
                settingsPage=SettingsPage.MAIN;
            }
            return;
        }
        float backY=height*0.19f;
        if(hitMenuRect(x,y,actionX,backY,actionWidth,layout.buttonHeight)) {
            settingsPage=SettingsPage.MAIN;
        }
    }

    private void renderOptionsScreen(float width,float height) {
        OptionsLayout layout=buildOptionsLayout(width,height);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f,0f,0f,0.28f);
        shapes.rect(0f,0f,width,height);
        if(settingsPage==SettingsPage.MAIN) {
            drawBeveledButton(layout.fovX,layout.fovY,layout.fovWidth,
                    layout.buttonHeight,false);
            float fovHandleX=layout.fovX+(fov-50f)/50f*layout.fovWidth;
            panel(fovHandleX-5f,layout.fovY+7f,10f,layout.buttonHeight-14f,0xFFB8B8B8);
            if(layout.twoColumns) {
                drawBeveledButton(layout.storageX,layout.fovY,layout.storageWidth,
                        layout.buttonHeight,false);
            } else {
                drawBeveledButton(layout.leftX,
                        layout.fovY-layout.buttonHeight-layout.rowStep,
                        layout.columnWidth,layout.buttonHeight,false);
            }
            for(int i=0;i<SETTINGS_BUTTON_PAGES.length;i++) {
                drawBeveledButton(settingsOptionX(layout,i),settingsOptionY(layout,i),
                        layout.columnWidth,layout.buttonHeight,false);
            }
        } else {
            float panelWidth=Math.min(900f*layout.scale,width*0.82f);
            float panelHeight=Math.min(480f*layout.scale,height*0.66f);
            panel((width-panelWidth)/2f,(height-panelHeight)/2f,
                    panelWidth,panelHeight,0xFF202020);
            drawBeveledButton((width-Math.min(480f,width*0.62f))/2f,
                    height*0.30f,Math.min(480f,width*0.62f),
                    layout.buttonHeight,false);
            drawBeveledButton((width-Math.min(480f,width*0.62f))/2f,
                    height*0.19f,Math.min(480f,width*0.62f),
                    layout.buttonHeight,false);
        }
        drawBeveledButton(layout.doneX,layout.doneY,layout.doneWidth,
                layout.doneHeight,false);
        shapes.end();

        batch.setProjectionMatrix(hudCamera.combined);
        batch.begin();
        font.setColor(Color.WHITE);
        font.getData().setScale(1.35f*layout.scale+0.2f);
        drawCenteredMenuText(settingsPage==SettingsPage.MAIN?"Options":
                settingsPage==SettingsPage.STORAGE?"Storage":
                settingsPage==SettingsPage.GENERAL?"General":
                settingsPage==SettingsPage.MUSIC_SOUNDS?"Music & Sounds":
                settingsPage==SettingsPage.VIDEO?"Video Settings":
                settingsPage==SettingsPage.CONTROLS?"Controls":
                settingsPage==SettingsPage.LANGUAGE?"Language":
                settingsPage==SettingsPage.MORE?"More Settings":
                settingsPage==SettingsPage.RESOURCE_PACKS?"Resource Packs":
                settingsPage==SettingsPage.ACCESSIBILITY?"Accessibility Settings":
                settingsPage==SettingsPage.ACCOUNT?"Account":"Credits & Attribution",
                width*0.38f,height-74f*layout.scale,width*0.24f,45f*layout.scale,
                Math.max(0.9f,1.15f*layout.scale));

        if(settingsPage==SettingsPage.MAIN) {
            drawCenteredMenuText("FOV: "+Math.round(fov),layout.fovX,layout.fovY,
                    layout.fovWidth,layout.buttonHeight,Math.max(0.78f,0.96f*layout.scale));
            if(layout.twoColumns) {
                drawCenteredMenuText("Storage...",layout.storageX,layout.fovY,
                        layout.storageWidth,layout.buttonHeight,0.96f*layout.scale);
            } else {
                drawCenteredMenuText("Storage...",layout.leftX,
                        layout.fovY-layout.buttonHeight-layout.rowStep,
                        layout.columnWidth,layout.buttonHeight,0.82f*layout.scale);
            }
            for(int i=0;i<SETTINGS_BUTTON_PAGES.length;i++) {
                drawCenteredMenuText(SETTINGS_BUTTON_LABELS[i],
                        settingsOptionX(layout,i),settingsOptionY(layout,i),
                        layout.columnWidth,layout.buttonHeight,
                        Math.max(0.68f,0.88f*layout.scale));
            }
        } else {
            drawOptionsDetail(width,height,layout);
            float actionWidth=Math.min(480f,width*0.62f);
            float actionX=(width-actionWidth)/2f;
            String action=settingsPage==SettingsPage.ACCOUNT?"Microsoft / Xbox Account...":
                    settingsPage==SettingsPage.RESOURCE_PACKS?"Import .mcpack / .mcaddon...":
                    settingsPage==SettingsPage.MORE?"World Rules...":"Back to Options";
            drawCenteredMenuText(action,actionX,height*0.30f,actionWidth,
                    layout.buttonHeight,0.82f*layout.scale);
            drawCenteredMenuText("Back to Options",actionX,height*0.19f,
                    actionWidth,layout.buttonHeight,0.82f*layout.scale);
        }
        drawCenteredMenuText("Done",layout.doneX,layout.doneY,
                layout.doneWidth,layout.doneHeight,Math.max(0.84f,1.0f*layout.scale));
        font.getData().setScale(1f);
        font.setColor(Color.WHITE);
        batch.end();
    }

    private void panelText(String value,float x,float y,float scale) {
        font.getData().setScale(scale);
        font.setColor(Color.WHITE);
        font.draw(batch,value,x,y);
        font.getData().setScale(1f);
    }

    private void drawOptionsDetail(float width,float height,OptionsLayout layout) {
        float x=width*0.20f;
        float y=height*0.62f;
        float line=30f*layout.scale;
        font.getData().setScale(Math.max(0.64f,0.78f*layout.scale));
        String[] lines;
        switch(settingsPage) {
            case STORAGE:
                FileHandle saves=Gdx.files.local("saves");
                FileHandle[] files=saves.exists()?saves.list():new FileHandle[0];
                long total=0L;
                for(FileHandle file:files) if(!file.isDirectory()) total+=file.length();
                lines=new String[]{
                    "Local save files: "+files.length,
                    "Approximate save folder size: "+(total/1024L)+" KiB",
                    "Worlds are stored in the app's local saves directory.",
                    "Deleting app data may remove local worlds."
                };
                break;
            case GENERAL:
                lines=new String[]{
                    "Game mode: "+gameMode.getMode().name(),
                    "Autosave interval: 90 seconds while playing.",
                    "World rules are stored with the world save.",
                    "Use the pause menu to open World Rules."
                };
                break;
            case MUSIC_SOUNDS:
                lines=new String[]{
                    "Audio mixer controls are not connected in this build.",
                    "World and gameplay sound playback is not yet implemented."
                };
                break;
            case VIDEO:
                lines=new String[]{
                    "Field of View: "+Math.round(fov),
                    "FOV can be changed on the main Options page.",
                    "Chunk streaming radius: "+BedrockEngineProfile.DEFAULT_RENDER_CHUNK_RADIUS,
                    "Advanced graphics controls are not yet exposed."
                };
                break;
            case CONTROLS:
                lines=new String[]{
                    "WASD / Arrow keys: move",
                    "Mouse drag: look around • Space: jump",
                    "E: inventory • C: crafting • F: swap hands",
                    "X: mine • G: place • H: attack • R: eat",
                    "ESC: pause • Touch: on-screen controls"
                };
                break;
            case LANGUAGE:
                lines=new String[]{
                    "Current language: English",
                    "Additional translations are not yet included."
                };
                break;
            case MORE:
                lines=new String[]{
                    "World rules, dimensions and local multiplayer",
                    "are available from the pause and game menus.",
                    "Microsoft/Xbox sign-in is available on Android."
                };
                break;
            case RESOURCE_PACKS:
                lines=new String[]{
                    resourcePackStatus,
                    "Imported .mcpack files are validated and stored.",
                    "Bedrock-specific .uidx UI scripts are not executed",
                    "by this LibGDX renderer yet."
                };
                break;
            case ACCESSIBILITY:
                lines=new String[]{
                    "The menu layout scales to the screen size.",
                    "Keyboard and touch input are supported.",
                    "Text-size and screen-reader controls are not yet available."
                };
                break;
            case ACCOUNT:
                lines=new String[]{
                    "Sign in with your Microsoft / Xbox account.",
                    "TSI Voxel uses a device-code sign-in flow.",
                    "Your Microsoft password is never requested by the game."
                };
                break;
            case CREDITS:
                lines=new String[]{
                    "TSI Voxel is an independent voxel sandbox project.",
                    "Not affiliated with Mojang or Microsoft.",
                    "Game UI artwork and resources are original to TSI Voxel."
                };
                break;
            default:
                lines=new String[]{"Choose an Options category."};
                break;
        }
        for(int i=0;i<lines.length;i++) {
            font.draw(batch,lines[i],x,y-i*line);
        }
        font.getData().setScale(1f);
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
        offhand.clear();
        shieldRaised=false;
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
        shapes.setColor(new Color(rgba));
        shapes.rect(x,y,w,h);
    }

    private TitleMenuLayout buildTitleMenuLayout(float width,float height) {
        TitleMenuLayout layout=new TitleMenuLayout();
        layout.scale=Math.min(1f,height/864f);
        layout.buttonWidth=Math.min(width*0.70f,640f*layout.scale);
        layout.buttonHeight=Math.max(42f,58f*layout.scale);
        float verticalGap=Math.max(10f,18f*layout.scale);
        layout.buttonX=(width-layout.buttonWidth)/2f;
        layout.singleY=height*0.525f;
        layout.multiplayerY=layout.singleY-layout.buttonHeight-verticalGap;
        layout.serversY=layout.multiplayerY-layout.buttonHeight-verticalGap;
        layout.iconSize=Math.max(44f,64f*layout.scale);
        layout.iconGap=16f*layout.scale;
        float iconsWidth=layout.iconSize*3f+layout.iconGap*2f;
        layout.iconStartX=(width-iconsWidth)/2f;
        layout.iconY=layout.serversY-layout.iconSize-14f*layout.scale;
        layout.optionY=layout.iconY-layout.buttonHeight-14f*layout.scale;
        layout.optionGap=18f*layout.scale;
        layout.optionWidth=(layout.buttonWidth-layout.optionGap)/2f;
        layout.optionLeftX=width/2f-layout.optionGap/2f-layout.optionWidth;
        layout.optionRightX=width/2f+layout.optionGap/2f;
        return layout;
    }

    private boolean hitMenuRect(float px,float py,float x,float y,float w,float h) {
        return px>=x && px<=x+w && py>=y && py<=y+h;
    }

    private void drawBeveledButton(float x,float y,float width,float height,boolean selected) {
        panel(x,y,width,height,0xFF101010);
        panel(x+4f,y+4f,width-8f,height-8f,
                selected?0xFFAAAAAA:JavaEditionUiTheme.PANEL);
        panel(x+7f,y+height-9f,width-14f,2f,0xFFD0D0D0);
        panel(x+7f,y+6f,width-14f,2f,0xFF555555);
    }

    private void drawCenteredMenuText(String value,float x,float y,float width,
                                      float height,float scale) {
        font.getData().setScale(scale);
        com.badlogic.gdx.graphics.g2d.GlyphLayout layout=
                new com.badlogic.gdx.graphics.g2d.GlyphLayout(font,value);
        float textX=x+(width-layout.width)/2f;
        float textY=y+(height-layout.height)/2f+layout.height;
        font.setColor(0.12f,0.12f,0.12f,1f);
        font.draw(batch,value,textX+2f,textY-2f);
        font.setColor(0.98f,0.98f,0.98f,1f);
        font.draw(batch,value,textX,textY);
    }

    private void drawButtonText(String label,float x,float y) {
        font.setColor(JavaEditionUiTheme.BUTTON_TEXT);
        font.draw(batch,label,x,y);
        font.setColor(Color.WHITE);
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
                TitleMenuLayout layout=buildTitleMenuLayout(width,height);
                if(hitMenuRect(x,y,layout.buttonX,layout.singleY,
                        layout.buttonWidth,layout.buttonHeight)) {
                    screen=Screen.MODE_SELECT;
                } else if(hitMenuRect(x,y,layout.buttonX,layout.multiplayerY,
                        layout.buttonWidth,layout.buttonHeight)) {
                    openLanScreen();
                } else if(hitMenuRect(x,y,layout.buttonX,layout.serversY,
                        layout.buttonWidth,layout.buttonHeight)) {
                    screen=Screen.SERVERS;
                } else if(hitMenuRect(x,y,layout.optionLeftX,layout.optionY,
                        layout.optionWidth,layout.buttonHeight)) {
                    settingsFromTitle=true;
                    settingsPage=SettingsPage.MAIN;
                    screen=Screen.SETTINGS;
                } else if(hitMenuRect(x,y,layout.optionRightX,layout.optionY,
                        layout.optionWidth,layout.buttonHeight)) {
                    Gdx.app.exit();
                } else {
                    float step=layout.iconSize+layout.iconGap;
                    for(int i=0;i<3;i++) {
                        float iconX=layout.iconStartX+i*step;
                        if(hitMenuRect(x,y,iconX,layout.iconY,
                                layout.iconSize,layout.iconSize)) {
                            MenuActionListener listener=menuActionListener;
                            if(listener!=null) {
                                if(i==0) listener.onAccount();
                                else if(i==1) listener.onFriends();
                                else listener.onImportPack();
                            }
                            break;
                        }
                    }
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
            if (screen==Screen.WORLD) {
                float hotbarX=worldHotbarX(width);
                if(y>=16f&&y<=64f&&x>=hotbarX-50f&&x<=hotbarX-6f) {
                    useOffhand();
                    return true;
                }
                if(y>=16f&&y<=64f&&x>=hotbarX&&x<=hotbarX+342f) {
                    int slot=MathUtils.clamp((int)((x-hotbarX)/38f),0,8);
                    inventory.selectSlot(slot);
                    return true;
                }
                if(x>=hotbarX-53f&&x<=hotbarX-3f&&y>78f&&y<112f) {
                    swapHands();
                    return true;
                }
                if (x>width-110 && y>height-215 && y<height-155) { switchDimension(); return true; }
                if (x>width-100 && y>height-85 && y<height-20) {
                    if(gameMode.canFly()) camera.position.y=Math.min(VoxelWorld.MAX_Y+24,camera.position.y+1f);
                    else { verticalVelocity=8.2f; onGround=false; fallStartHeight=camera.position.y; }
                    return true;
                }
                if (x>width-190 && x<width-110 && y>height-151 && y<height-93) {
                    useOffhand(); return true;
                }
                if (x>width-100 && y>height-150 && y<height-85) { eatSelected(); return true; }
                if (y<75 && x>width-345 && x<width-275) { breakBlock(); return true; }
                if (y<75 && x>width-275 && x<width-210) { placeBlock(); return true; }
                if (y<75 && x>width-210 && x<width-145) { attackMob(); return true; }
                if (y<75 && x>width-145 && x<width-80) { screen=Screen.INVENTORY; return true; }
                if (y<75 && x>width-80) { openCraftingScreen(); return true; }
                if (y>110 && y<170 && x>width-110) { saveWorld(true); return true; }
                if (x<width*0.36f && y<190) {
                    movementPointer=pointer; moveStartX=x; moveStartY=screenY;
                    updateMovement(screenX,screenY); return true;
                }
                lookPointer=pointer; lastLookX=x; lastLookY=screenY; return true;
            }
            if (screen==Screen.INVENTORY) {
                InventoryLayout layout=buildInventoryLayout(width,height);
                if(hitMenuRect(x,y,layout.offhandX-4f*layout.scale,
                        layout.offhandY-4f*layout.scale,56f*layout.scale,56f*layout.scale)) {
                    if(gameMode.isCreative()) {
                        swapHands();
                        status="Selected creative item exchanged with offhand";
                    } else {
                        offhandSelectionMode=!offhandSelectionMode;
                        status=offhandSelectionMode
                                ?"Tap any one of the 36 inventory slots to exchange it with offhand."
                                :"Offhand selection cancelled.";
                    }
                    return true;
                }
                if(gameMode.isCreative()
                        &&y>layout.panelY+layout.panelHeight-112f*layout.scale) {
                    int pages=Math.max(1,(creativeItemIds().size()+35)/36);
                    creativeCatalogPage=MathUtils.clamp(
                            creativeCatalogPage+(x<width/2f?-1:1),0,pages-1);
                    return true;
                }

                int visualIndex=-1;
                int inventorySlot=-1;
                for(int visualRow=0;visualRow<4 && visualIndex<0;visualRow++) {
                    float slotY=layout.firstRowY-visualRow*(layout.cellHeight+layout.gapY);
                    for(int col=0;col<9;col++) {
                        float slotX=layout.gridX+col*(layout.cellWidth+layout.gapX);
                        if(hitMenuRect(x,y,slotX,slotY,layout.cellWidth,layout.cellHeight)) {
                            visualIndex=visualRow*9+col;
                            inventorySlot=(3-visualRow)*9+col;
                            break;
                        }
                    }
                }
                if(visualIndex>=0) {
                    if(gameMode.isCreative()) {
                        List<String> items=creativeItemIds();
                        int index=creativeCatalogPage*36+visualIndex;
                        if(index<items.size()) {
                            inventory.setSlot(inventory.getSelectedSlot(),items.get(index),1);
                            status="Creative item selected: "+items.get(index);
                        }
                    } else if(offhandSelectionMode) {
                        offhand.swapWithSlot(inventory,inventorySlot);
                        offhandSelectionMode=false;
                        shieldRaised=false;
                        status=offhand.isEmpty()?"Offhand cleared from inventory slot "+(inventorySlot+1)
                                :"Equipped "+offhand.getItemId()+" x"+offhand.getCount()
                                        +" from inventory slot "+(inventorySlot+1);
                        saveWorld(false);
                    } else if(inventorySlot<SurvivalSystems.Inventory.HOTBAR_SIZE) {
                        inventory.selectSlot(inventorySlot);
                        status="Hotbar slot "+(inventorySlot+1)+" selected";
                    } else {
                        inventory.swapSlots(inventorySlot,inventory.getSelectedSlot());
                        status="Inventory slot "+(inventorySlot+1)+" moved to hotbar";
                    }
                    return true;
                }
                if(!hitMenuRect(x,y,layout.panelX,layout.panelY,
                        layout.panelWidth,layout.panelHeight)) {
                    offhandSelectionMode=false;
                    screen=Screen.WORLD;
                }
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
                else if (y>cy-58) { settingsFromTitle=false; settingsPage=SettingsPage.MAIN; screen=Screen.SETTINGS; }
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
                handleOptionsTouch(x,y,width,height);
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
                else if (screen==Screen.INVENTORY||screen==Screen.CRAFTING) {
                    offhandSelectionMode=false;
                    screen=Screen.WORLD;
                } else if (screen==Screen.SETTINGS) closeSettings();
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
                if (keycode==Input.Keys.F) swapHands();
                if (keycode==Input.Keys.X) breakBlock();
                if (keycode==Input.Keys.G) placeBlock();
                if (keycode==Input.Keys.H) attackMob();
                if (keycode==Input.Keys.R) eatSelected();
                if (keycode>=Input.Keys.NUM_1&&keycode<=Input.Keys.NUM_9) inventory.selectSlot(keycode-Input.Keys.NUM_1);
            }
            return false;
        }
    }
}
