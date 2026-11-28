package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.Texture.TextureWrap;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;

/**
 * Generates an original 16x16 pixel-art texture atlas at runtime.
 * These tiles are TSI Voxel artwork; no Minecraft texture files are used.
 */
public final class VoxelTextureAtlas implements Disposable {
    public static final int TILE_SIZE=16;
    public static final int TILE_COUNT=16;
    public static final int ATLAS_WIDTH=TILE_SIZE*TILE_COUNT;

    private final Texture texture;
    private final TextureRegion[] regions=new TextureRegion[TILE_COUNT];

    public VoxelTextureAtlas() {
        Pixmap pixmap=new Pixmap(ATLAS_WIDTH,TILE_SIZE,Pixmap.Format.RGBA8888);
        for (int tile=0;tile<TILE_COUNT;tile++) {
            for (int y=0;y<TILE_SIZE;y++) {
                for (int x=0;x<TILE_SIZE;x++) {
                    pixmap.drawPixel(tile*TILE_SIZE+x,y,pixel(tile,x,y));
                }
            }
        }
        texture=new Texture(pixmap);
        texture.setFilter(TextureFilter.Nearest,TextureFilter.Nearest);
        texture.setWrap(TextureWrap.ClampToEdge,TextureWrap.ClampToEdge);
        pixmap.dispose();
        for (int tile=0;tile<TILE_COUNT;tile++) {
            regions[tile]=new TextureRegion(texture,tile*TILE_SIZE,0,TILE_SIZE,TILE_SIZE);
        }
    }

    public TextureRegion region(int tile) {
        int safe=Math.max(0,Math.min(TILE_COUNT-1,tile));
        return regions[safe];
    }

    public void bind() { texture.bind(0); }

    private int pixel(int tile,int x,int y) {
        int noise=hash(tile*913+x*37+y*101);
        int variation=(noise&15)-7;
        float r,g,b;

        switch(tile) {
            case 0: // Grass side, with a rough top edge.
                if (y<4+(hash(x+tile*71)&3)) {
                    r=0.27f; g=0.55f; b=0.20f;
                    variation=(noise&23)-11;
                } else {
                    r=0.38f; g=0.25f; b=0.14f;
                }
                break;
            case 1: // Grass top.
                r=0.34f; g=0.62f; b=0.24f;
                if ((noise&31)==0) { r=0.24f; g=0.49f; b=0.18f; }
                break;
            case 2: // Soil.
                r=0.43f; g=0.29f; b=0.17f;
                break;
            case 3: // Stone.
                r=0.49f; g=0.52f; b=0.54f;
                break;
            case 4: // Sand.
                r=0.78f; g=0.70f; b=0.48f;
                break;
            case 5: // Bark.
                r=(x%5==0)?0.30f:0.48f; g=0.30f; b=0.16f;
                break;
            case 6: // Leaf canopy.
                r=0.17f; g=0.43f; b=0.19f;
                if ((noise&15)==0) { r=0.28f; g=0.56f; b=0.21f; }
                break;
            case 7: // Planks.
                r=0.60f; g=0.42f; b=0.23f;
                if (y%4==0) { r=0.37f; g=0.25f; b=0.14f; }
                break;
            case 8: // Cobble.
                r=0.43f; g=0.45f; b=0.47f;
                if (x%8==0||y%8==0) { r=0.25f; g=0.27f; b=0.28f; }
                break;
            case 9: // Water.
                r=0.16f; g=0.39f; b=0.72f;
                if ((x+y*3)%11<2) { r=0.27f; g=0.53f; b=0.80f; }
                break;
            case 10: // Wool.
                r=0.82f; g=0.81f; b=0.75f;
                break;
            case 11: // Coal ore in stone.
                r=0.49f; g=0.52f; b=0.54f;
                if ((noise&15)<3) { r=0.10f; g=0.11f; b=0.12f; }
                break;
            case 12: // Iron ore in stone.
                r=0.49f; g=0.52f; b=0.54f;
                if ((noise&15)<3) { r=0.65f; g=0.40f; b=0.27f; }
                break;
            case 13: // Gold ore in stone.
                r=0.49f; g=0.52f; b=0.54f;
                if ((noise&15)<3) { r=0.88f; g=0.68f; b=0.16f; }
                break;
            case 14: // Red masonry.
                r=0.60f; g=0.26f; b=0.20f;
                if (y%5==0||((x+(y/5%2)*4)%8==0)) { r=0.27f; g=0.22f; b=0.19f; }
                break;
            default: // Deep violet glassy stone.
                r=0.18f; g=0.13f; b=0.29f;
                if ((noise&31)==0) { r=0.34f; g=0.22f; b=0.47f; }
                break;
        }

        float n=variation/255f;
        r=clamp(r+n); g=clamp(g+n); b=clamp(b+n);
        return Color.rgba8888(r,g,b,1f);
    }

    private static int hash(int value) {
        value^=value>>>16; value*=0x7feb352d;
        value^=value>>>15; value*=0x846ca68b;
        value^=value>>>16;
        return value;
    }

    private static float clamp(float value) {
        return Math.max(0f,Math.min(1f,value));
    }

    @Override public void dispose() { texture.dispose(); }
}
