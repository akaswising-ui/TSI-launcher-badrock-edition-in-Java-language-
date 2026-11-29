package com.tsi.voxel.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.BufferUtils;

import java.nio.IntBuffer;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.Texture.TextureWrap;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

/**
 * Builds a GPU-sized atlas from small runtime previews while preserving full-size
 * 512px master textures in the bundled content pack.
 */
public final class VoxelTextureAtlas implements Disposable {
    private static final int MIN_TILE_SIZE = 16;
    private static final int MAX_TILE_SIZE = 64;
    private static final String RUNTIME_PACK_ROOT = "packs/tsi-hd-content-1.0/runtime/blocks/";
    private static final String HD_PACK_ROOT = "packs/tsi-hd-content-1.0/blocks/";
    public static final int TILES_PER_ROW = 32;
    public static final int TILE_ROWS = 64;
    public static final int TILE_COUNT = TILES_PER_ROW * TILE_ROWS;

    private final int tileSize;
    private final int atlasWidth;
    private final int atlasHeight;
    private final Texture texture;
    private final TextureRegion[] regions = new TextureRegion[TILE_COUNT];
    private int loadedHdTextureCount;

    public VoxelTextureAtlas(BlockRegistry registry) {
        if (registry == null || registry.getBlockCount() > TILE_COUNT) {
            throw new IllegalArgumentException("The texture atlas requires a registry with at most 2048 blocks.");
        }

        IntBuffer maximumTextureSize = BufferUtils.newIntBuffer(1);
        Gdx.gl.glGetIntegerv(GL20.GL_MAX_TEXTURE_SIZE, maximumTextureSize);
        int maxTextureSize = maximumTextureSize.get(0);
        if (maxTextureSize <= 0) maxTextureSize = 2048;

        tileSize = chooseTileSize(maxTextureSize);
        atlasWidth = tileSize * TILES_PER_ROW;
        atlasHeight = tileSize * TILE_ROWS;
        if (atlasWidth > maxTextureSize || atlasHeight > maxTextureSize) {
            throw new IllegalStateException("GPU texture limit " + maxTextureSize
                    + " is too small for the complete block atlas.");
        }

        Pixmap pixmap = new Pixmap(atlasWidth, atlasHeight, Pixmap.Format.RGBA8888);
        try {
            for (int tile = 0; tile < TILE_COUNT; tile++) {
                BlockRegistry.BlockType block =
                        tile < registry.getBlockCount() ? registry.get(tile + 1) : null;
                int tileX = tile % TILES_PER_ROW;
                int tileY = tile / TILES_PER_ROW;
                if (block != null && drawHdTexture(pixmap, block, tileX, tileY)) {
                    loadedHdTextureCount++;
                } else {
                    for (int y = 0; y < tileSize; y++) {
                        for (int x = 0; x < tileSize; x++) {
                            pixmap.drawPixel(tileX * tileSize + x, tileY * tileSize + y,
                                    pixel(block, tile, x, y));
                        }
                    }
                }
            }
            texture = new Texture(pixmap);
        } finally {
            pixmap.dispose();
        }
        texture.setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
        texture.setWrap(TextureWrap.ClampToEdge, TextureWrap.ClampToEdge);
        for (int tile = 0; tile < TILE_COUNT; tile++) {
            regions[tile] = new TextureRegion(texture,
                    (tile % TILES_PER_ROW) * tileSize,
                    (tile / TILES_PER_ROW) * tileSize, tileSize, tileSize);
        }
    }

    static int chooseTileSize(int maxTextureSize) {
        if (maxTextureSize <= 0) maxTextureSize = 2048;
        if (maxTextureSize < TILE_ROWS * MIN_TILE_SIZE) {
            throw new IllegalArgumentException("GPU supports only " + maxTextureSize
                    + "px textures; at least " + (TILE_ROWS * MIN_TILE_SIZE)
                    + "px is required for the full block registry.");
        }
        int maximumSupportedTile = Math.min(MAX_TILE_SIZE, maxTextureSize / TILE_ROWS);
        int selected = Integer.highestOneBit(maximumSupportedTile);
        return Math.max(MIN_TILE_SIZE, selected);
    }

    public int getTileSize() { return tileSize; }
    public int getAtlasWidth() { return atlasWidth; }
    public int getAtlasHeight() { return atlasHeight; }

    private boolean drawHdTexture(Pixmap atlas, BlockRegistry.BlockType block,
                                  int tileX, int tileY) {
        String id = block.getId();
        int separator = id.indexOf(':');
        String fileName = (separator >= 0 ? id.substring(separator + 1) : id) + ".png";
        FileHandle file = Gdx.files.internal(RUNTIME_PACK_ROOT + fileName);
        if (!file.exists()) file = Gdx.files.internal(HD_PACK_ROOT + fileName);
        if (!file.exists()) return false;

        Pixmap source = null;
        try {
            source = new Pixmap(file);
            atlas.drawPixmap(source, 0, 0, source.getWidth(), source.getHeight(),
                    tileX * tileSize, tileY * tileSize, tileSize, tileSize);
            return true;
        } catch (RuntimeException error) {
            Gdx.app.error("TSI Voxel", "Could not load HD block texture " + file.path(), error);
            return false;
        } finally {
            if (source != null) source.dispose();
        }
    }

    public int getLoadedHdTextureCount() { return loadedHdTextureCount; }

    public TextureRegion region(int tile) {
        int safe = Math.max(0, Math.min(TILE_COUNT - 1, tile));
        return regions[safe];
    }

    public void bind() { texture.bind(0); }

    private int pixel(BlockRegistry.BlockType block, int tile, int x, int y) {
        String id = block == null ? "tsi:empty_" + tile : block.getId();
        int seed = stableHash(id);
        int noise = hash(seed ^ (x * 73428767) ^ (y * 912931));
        int style = (seed >>> 5) & 7;
        Color base = block == null ? new Color(0.25f, 0.28f, 0.31f, 1f) : block.getColor();
        float r = base.r, g = base.g, b = base.b, a = base.a;

        if (r > 0.96f && g > 0.96f && b > 0.96f) {
            float[] palette = palette(id, seed);
            r = palette[0]; g = palette[1]; b = palette[2];
        }
        float shade = 0.90f + (noise & 31) / 155f;
        boolean mark = false;
        switch (style) {
            case 0: mark = y % 5 == 0 || (noise & 31) < 2; break;
            case 1: mark = x % 5 == 0 || (noise & 31) < 3; break;
            case 2: mark = (x + y) % 7 == 0 || (noise & 63) == 0; break;
            case 3: mark = (noise & 15) < 3; break;
            case 4: mark = x == 2 || x == 13 || y == 2 || y == 13; break;
            case 5: mark = (x + (y / 4) * 3 + (seed & 7)) % 9 < 2; break;
            case 6: mark = (noise & 63) < 7; break;
            default: mark = (x == 0 || y == 0 || x == tileSize - 1 || y == tileSize - 1); break;
        }
        if (id.contains("grass") || id.contains("leaves") || id.contains("sapling")) {
            if (mark) { r *= 0.72f; g = Math.min(1f, g * 1.12f); b *= 0.72f; }
        } else if (id.contains("ore")) {
            if (mark) { r = Math.min(1f, r * 1.22f + 0.08f); g = Math.min(1f, g * 1.18f + 0.05f); b = Math.min(1f, b * 1.15f + 0.05f); }
        } else if (id.contains("plank") || id.contains("log") || id.contains("wood")) {
            if (mark) { r *= 0.68f; g *= 0.68f; b *= 0.68f; }
        } else if (id.contains("brick") || id.contains("tile")) {
            if (x == 0 || y == 0 || (y % 5 == 0 && (x + (y / 5) % 2 * 4) % 8 < 2)) {
                r *= 0.62f; g *= 0.62f; b *= 0.62f;
            }
        } else if (mark) {
            shade *= 0.78f;
        }
        if (id.contains("water") || id.contains("ice") || id.contains("glass")) {
            a = Math.min(a, id.contains("glass") ? 0.72f : 0.90f);
        }
        if (x == 0 || y == 0 || x == tileSize - 1 || y == tileSize - 1) shade *= 0.83f;
        float n = (noise & 7) / 190f;
        return Color.rgba8888(clamp(r * shade + n), clamp(g * shade + n),
                clamp(b * shade + n), clamp(a));
    }

    private static float[] palette(String id, int seed) {
        if (id.contains("grass") || id.contains("leaves")) return new float[]{0.30f,0.58f,0.23f};
        if (id.contains("dirt") || id.contains("mud")) return new float[]{0.47f,0.31f,0.19f};
        if (id.contains("sand")) return new float[]{0.79f,0.70f,0.48f};
        if (id.contains("stone") || id.contains("ore")) return new float[]{0.47f,0.49f,0.51f};
        if (id.contains("water") || id.contains("ice")) return new float[]{0.22f,0.54f,0.79f};
        if (id.contains("snow")) return new float[]{0.86f,0.91f,0.97f};
        if (id.contains("lava") || id.contains("fire")) return new float[]{0.91f,0.32f,0.07f};
        return new float[]{0.22f + ((seed >>> 1) & 127) / 255f,
                0.20f + ((seed >>> 9) & 127) / 255f,
                0.20f + ((seed >>> 17) & 127) / 255f};
    }

    private static int stableHash(String value) {
        int hash = 0x811c9dc5;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= 0x01000193;
        }
        return hash(value.hashCode() ^ hash);
    }

    private static int hash(int value) {
        value ^= value >>> 16; value *= 0x7feb352d;
        value ^= value >>> 15; value *= 0x846ca68b;
        return value ^ (value >>> 16);
    }

    private static float clamp(float value) { return Math.max(0f, Math.min(1f, value)); }

    @Override public void dispose() { texture.dispose(); }
}
