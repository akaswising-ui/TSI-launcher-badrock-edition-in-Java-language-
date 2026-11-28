package com.tsi.voxel.game;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.tsi.bedrock.sdk.VoxelModLoader;

import java.io.InputStream;

/** First playable local-world prototype for TSI Voxel. */
public final class VoxelGame extends ApplicationAdapter {
    private static final String VERTEX_SHADER =
            "attribute vec3 a_position;\n"
            + "attribute vec4 a_color;\n"
            + "uniform mat4 u_projTrans;\n"
            + "varying vec4 v_color;\n"
            + "void main(){ v_color=a_color; gl_Position=u_projTrans*vec4(a_position,1.0); }";
    private static final String FRAGMENT_SHADER =
            "#ifdef GL_ES\nprecision mediump float;\n#endif\n"
            + "varying vec4 v_color;\n"
            + "void main(){ gl_FragColor=v_color; }";

    private PerspectiveCamera camera;
    private OrthographicCamera hudCamera;
    private ShaderProgram worldShader;
    private ShapeRenderer shapes;
    private SpriteBatch batch;
    private BitmapFont font;
    private BlockRegistry blocks;
    private VoxelWorld world;

    private float yaw;
    private float pitch;
    private float moveForward;
    private float moveStrafe;
    private float moveStartX;
    private float moveStartY;
    private int movementPointer = -1;
    private int lookPointer = -1;
    private float lastLookX;
    private float lastLookY;
    private String status = "Local world ready";
    private int loadedMods;

    @Override
    public void create() {
        ShaderProgram.pedantic = false;
        worldShader = new ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        if (!worldShader.isCompiled()) {
            throw new IllegalStateException("World shader failed: " + worldShader.getLog());
        }
        shapes = new ShapeRenderer();
        batch = new SpriteBatch();
        font = new BitmapFont();
        font.setColor(Color.WHITE);

        camera = new PerspectiveCamera(70f, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        camera.position.set(16f, 12f, 28f);
        camera.lookAt(16f, 5f, 16f);
        camera.near = 0.1f;
        camera.far = 150f;
        camera.update();
        updateAnglesFromCamera();

        hudCamera = new OrthographicCamera();
        hudCamera.setToOrtho(false, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());

        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        Gdx.input.setInputProcessor(new Controls());
        loadModsAndWorld();
    }

    public void reloadMods() {
        if (Gdx.app == null) return;
        Gdx.app.postRunnable(this::loadModsAndWorld);
    }

    private void loadModsAndWorld() {
        if (world != null) world.dispose();
        blocks = new BlockRegistry();
        loadedMods = 0;

        try {
            com.badlogic.gdx.files.FileHandle folder = Gdx.files.local("mods");
            folder.mkdirs();
            for (com.badlogic.gdx.files.FileHandle file : folder.list(".tmod")) {
                try (InputStream input = file.read()) {
                    VoxelModLoader.ModDefinition mod = VoxelModLoader.inspect(input, file.name());
                    for (VoxelModLoader.ModBlock block : mod.getBlocks()) {
                        blocks.registerModBlock(block);
                    }
                    loadedMods++;
                    Gdx.app.log("TSI Voxel", "Loaded mod: " + mod.getName());
                } catch (Exception error) {
                    Gdx.app.error("TSI Voxel", "Skipped mod " + file.name() + ": " + error.getMessage());
                }
            }
        } catch (Exception error) {
            Gdx.app.error("TSI Voxel", "Could not read local mods folder", error);
        }

        world = new VoxelWorld(blocks);
        status = loadedMods + " mod pack(s) loaded";
    }

    @Override
    public void render() {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);
        updatePlayer(delta);

        Gdx.gl.glClearColor(0.47f, 0.69f, 0.83f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        camera.update();

        worldShader.bind();
        worldShader.setUniformMatrix("u_projTrans", camera.combined);
        world.render(worldShader);

        renderHud();
    }

    private void updatePlayer(float delta) {
        Vector3 forward = new Vector3(camera.direction.x, 0f, camera.direction.z).nor();
        Vector3 right = new Vector3(forward).crs(Vector3.Y).nor();
        float forwardAmount = moveForward;
        float strafeAmount = moveStrafe;

        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) forwardAmount += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) forwardAmount -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) strafeAmount += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) strafeAmount -= 1f;

        float speed = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) ? 9f : 5f;
        camera.position.mulAdd(forward, forwardAmount * speed * delta);
        camera.position.mulAdd(right, strafeAmount * speed * delta);

        // This prototype uses a simple floating camera. Collision and gravity are roadmap items.
        if (Gdx.input.isKeyPressed(Input.Keys.SPACE)) camera.position.y += speed * delta;
        if (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)) camera.position.y -= speed * delta;
        camera.position.y = MathUtils.clamp(camera.position.y, 1.5f, 30f);
    }

    private void renderHud() {
        float width = Gdx.graphics.getWidth();
        float height = Gdx.graphics.getHeight();
        hudCamera.setToOrtho(false, width, height);

        shapes.setProjectionMatrix(hudCamera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.42f);
        shapes.rect(12, 12, Math.min(width - 24, 480), 68);
        shapes.rect(width - 214, 18, 92, 54);
        shapes.rect(width - 112, 18, 100, 54);
        shapes.setColor(0.20f, 0.45f, 0.24f, 0.92f);
        shapes.circle(72, 82, 43);
        shapes.setColor(0.65f, 0.82f, 0.62f, 0.95f);
        shapes.circle(72 + moveStrafe * 22f, 82 + moveForward * 22f, 14);
        shapes.end();

        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(Color.WHITE);
        shapes.line(width / 2f - 7, height / 2f, width / 2f + 7, height / 2f);
        shapes.line(width / 2f, height / 2f - 7, width / 2f, height / 2f + 7);
        shapes.end();

        batch.setProjectionMatrix(hudCamera.combined);
        batch.begin();
        font.draw(batch, "TSI VOXEL  |  LOCAL WORLD PROTOTYPE", 22, height - 18);
        font.draw(batch, status, 22, height - 40);
        font.draw(batch, "WASD / touch pad: move   |   drag right: look", 22, 58);
        font.draw(batch, "BREAK", width - 194, 50);
        font.draw(batch, "PLACE", width - 91, 50);
        batch.end();
    }

    private void updateAnglesFromCamera() {
        yaw = MathUtils.atan2(camera.direction.z, camera.direction.x) * MathUtils.radiansToDegrees;
        pitch = MathUtils.asin(MathUtils.clamp(camera.direction.y, -1f, 1f)) * MathUtils.radiansToDegrees;
    }

    private void updateCameraDirection() {
        float yawRad = yaw * MathUtils.degreesToRadians;
        float pitchRad = pitch * MathUtils.degreesToRadians;
        camera.direction.set(
                MathUtils.cos(yawRad) * MathUtils.cos(pitchRad),
                MathUtils.sin(pitchRad),
                MathUtils.sin(yawRad) * MathUtils.cos(pitchRad)).nor();
        camera.up.set(Vector3.Y);
    }

    private void breakBlock() {
        VoxelWorld.RayHit hit = world.raycast(camera.position, camera.direction, 6f);
        if (hit != null) {
            world.setBlock(hit.x, hit.y, hit.z, 0);
            status = "Block removed";
        }
    }

    private void placeBlock() {
        VoxelWorld.RayHit hit = world.raycast(camera.position, camera.direction, 6f);
        if (hit != null && world.getBlock(hit.previousX, hit.previousY, hit.previousZ) == 0) {
            world.setBlock(hit.previousX, hit.previousY, hit.previousZ, 1);
            status = "Grass block placed";
        }
    }

    @Override
    public void resize(int width, int height) {
        if (camera != null) {
            camera.viewportWidth = width;
            camera.viewportHeight = height;
            camera.update();
        }
        if (hudCamera != null) hudCamera.setToOrtho(false, width, height);
    }

    @Override
    public void dispose() {
        if (world != null) world.dispose();
        if (worldShader != null) worldShader.dispose();
        if (shapes != null) shapes.dispose();
        if (batch != null) batch.dispose();
        if (font != null) font.dispose();
    }

    private final class Controls extends InputAdapter {
        @Override
        public boolean touchDown(int screenX, int screenY, int pointer, int button) {
            float width = Gdx.graphics.getWidth();
            float height = Gdx.graphics.getHeight();
            float y = height - screenY;

            if (screenX > width - 214 && y < 90) {
                breakBlock();
                return true;
            }
            if (screenX > width - 112 && y < 90) {
                placeBlock();
                return true;
            }
            if (screenX < width * 0.36f && y < 190) {
                movementPointer = pointer;
                moveStartX = screenX;
                moveStartY = screenY;
                updateMovement(screenX, screenY);
                return true;
            }

            lookPointer = pointer;
            lastLookX = screenX;
            lastLookY = screenY;
            return true;
        }

        @Override
        public boolean touchDragged(int screenX, int screenY, int pointer) {
            if (pointer == movementPointer) {
                updateMovement(screenX, screenY);
                return true;
            }
            if (pointer == lookPointer) {
                float dx = screenX - lastLookX;
                float dy = screenY - lastLookY;
                yaw -= dx * 0.22f;
                pitch = MathUtils.clamp(pitch + dy * 0.20f, -78f, 78f);
                lastLookX = screenX;
                lastLookY = screenY;
                updateCameraDirection();
                return true;
            }
            return false;
        }

        private void updateMovement(int screenX, int screenY) {
            float width = Gdx.graphics.getWidth();
            float height = Gdx.graphics.getHeight();
            moveStrafe = MathUtils.clamp((screenX - moveStartX) / 52f, -1f, 1f);
            moveForward = MathUtils.clamp((moveStartY - screenY) / 52f, -1f, 1f);
        }

        @Override
        public boolean touchUp(int screenX, int screenY, int pointer, int button) {
            if (pointer == movementPointer) {
                movementPointer = -1;
                moveForward = 0f;
                moveStrafe = 0f;
            }
            if (pointer == lookPointer) lookPointer = -1;
            return true;
        }

        @Override
        public boolean keyDown(int keycode) {
            if (keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK) {
                status = "Local game running";
                return true;
            }
            if (keycode == Input.Keys.F) breakBlock();
            if (keycode == Input.Keys.G) placeBlock();
            return false;
        }
    }
}
