package com.tsi.bedrock.sdk;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Procedural species-specific visual profiles for the creature catalogue.
 *
 * This catalogue supplies distinct proportions, silhouettes, palettes and
 * animation families to the renderer. It is intentionally a data-driven
 * primitive model system, not a collection of hand-authored rigged meshes.
 */
public final class MobVisualCatalog {
    private MobVisualCatalog() { }

    public enum BodyType {
        QUADRUPED, BIPED, BIRD, AQUATIC, ARACHNID, SLIME, FLOATING, BOSS
    }

    public enum Animation {
        WALK, RUN, FLAP, SWIM, CRAWL, HOP, FLOAT, BOSS
    }

    public static final class Model {
        private final CreatureSystems.MobKind kind;
        private final BodyType bodyType;
        private final Animation animation;
        private final float width;
        private final float height;
        private final float bodyLength;
        private final float headScale;
        private final float wingSpan;
        private final int legCount;
        private final int primaryRgb;
        private final int secondaryRgb;

        private Model(CreatureSystems.MobKind kind,BodyType bodyType,Animation animation,
                      float width,float height,float bodyLength,float headScale,
                      float wingSpan,int legCount,int primaryRgb,int secondaryRgb) {
            this.kind=kind; this.bodyType=bodyType; this.animation=animation;
            this.width=width; this.height=height; this.bodyLength=bodyLength;
            this.headScale=headScale; this.wingSpan=wingSpan; this.legCount=legCount;
            this.primaryRgb=primaryRgb; this.secondaryRgb=secondaryRgb;
        }
        public CreatureSystems.MobKind getKind() { return kind; }
        public BodyType getBodyType() { return bodyType; }
        public Animation getAnimation() { return animation; }
        public float getWidth() { return width; }
        public float getHeight() { return height; }
        public float getBodyLength() { return bodyLength; }
        public float getHeadScale() { return headScale; }
        public float getWingSpan() { return wingSpan; }
        public int getLegCount() { return legCount; }
        public int getPrimaryRgb() { return primaryRgb; }
        public int getSecondaryRgb() { return secondaryRgb; }
    }

    private static final Map<CreatureSystems.MobKind,Model> MODELS=build();

    public static Model modelFor(CreatureSystems.MobKind kind) {
        Model model=MODELS.get(kind);
        if(model==null) throw new IllegalArgumentException("No visual model for creature "+kind);
        return model;
    }

    public static Map<CreatureSystems.MobKind,Model> allModels() {
        return MODELS;
    }

    private static Map<CreatureSystems.MobKind,Model> build() {
        Map<CreatureSystems.MobKind,Model> result=
                new EnumMap<>(CreatureSystems.MobKind.class);
        for(CreatureSystems.MobKind kind:CreatureSystems.MobKind.values()) {
            BodyType type=bodyType(kind);
            Animation animation=animationFor(type,kind);
            float scale=0.84f+(Math.floorMod(kind.ordinal()*37+11,29)/100f);
            float width,height,length,head,wing;
            int legs;
            switch(type) {
                case BIPED:
                    width=0.48f*scale; height=1.72f*scale; length=0.44f*scale;
                    head=0.42f*scale; wing=0f; legs=2; break;
                case BIRD:
                    width=0.52f*scale; height=0.95f*scale; length=0.70f*scale;
                    head=0.31f*scale; wing=1.05f*scale; legs=2; break;
                case AQUATIC:
                    width=0.55f*scale; height=0.52f*scale; length=1.05f*scale;
                    head=0.42f*scale; wing=0f; legs=0; break;
                case ARACHNID:
                    width=0.82f*scale; height=0.58f*scale; length=0.95f*scale;
                    head=0.30f*scale; wing=0f; legs=8; break;
                case SLIME:
                    width=0.92f*scale; height=0.90f*scale; length=0.86f*scale;
                    head=0.56f*scale; wing=0f; legs=0; break;
                case FLOATING:
                    width=0.90f*scale; height=1.20f*scale; length=0.82f*scale;
                    head=0.52f*scale; wing=0.70f*scale; legs=0; break;
                case BOSS:
                    width=1.65f*scale; height=2.85f*scale; length=1.80f*scale;
                    head=0.66f*scale; wing=2.10f*scale; legs=4; break;
                case QUADRUPED:
                default:
                    width=0.78f*scale; height=1.08f*scale; length=1.12f*scale;
                    head=0.34f*scale; wing=0f; legs=4; break;
            }
            int primary=palette(kind.ordinal()*7+kind.name().hashCode());
            int secondary=palette(kind.ordinal()*11+kind.name().hashCode()/3+9);
            result.put(kind,new Model(kind,type,animation,width,height,length,head,wing,
                    legs,primary,secondary));
        }
        return Collections.unmodifiableMap(result);
    }

    private static BodyType bodyType(CreatureSystems.MobKind kind) {
        switch(kind) {
            case ENDER_DRAGON: case WITHER:
                return BodyType.BOSS;
            case SPIDER: case CAVE_SPIDER:
                return BodyType.ARACHNID;
            case SLIME: case MAGMA_CUBE:
                return BodyType.SLIME;
            case BAT: case CHICKEN: case PARROT: case PHANTOM:
            case BEE: case BREEZE: case ALLAY: case VEX:
                return BodyType.BIRD;
            case COD: case SALMON: case TROPICAL_FISH: case PUFFERFISH:
            case FISH: case DOLPHIN: case SQUID: case GLOW_SQUID:
            case AXOLOTL: case TADPOLE:
                return BodyType.AQUATIC;
            case GHAST: case BLAZE: case STRIDER:
                return BodyType.FLOATING;
            case ZOMBIE: case ZOMBIE_VILLAGER: case SKELETON: case CREEPER:
            case WITCH: case DROWNED: case HUSK: case STRAY: case WITHER_SKELETON:
            case PIGLIN: case ZOMBIFIED_PIGLIN: case PIGLIN_BRUTE:
            case HOGLIN: case ZOGLIN: case SHULKER: case ENDERMITE:
            case SILVERFISH: case VINDICATOR: case EVOKER: case PILLAGER:
            case RAVAGER: case WARDEN: case BOGGED: case CREAKING: case ILLUSIONER:
            case GIANT: case IRON_GOLEM: case SNOW_GOLEM: case VILLAGER:
            case WANDERING_TRADER:
                return BodyType.BIPED;
            default:
                return BodyType.QUADRUPED;
        }
    }

    private static Animation animationFor(BodyType type,CreatureSystems.MobKind kind) {
        if(type==BodyType.BOSS) return Animation.BOSS;
        if(type==BodyType.ARACHNID) return Animation.CRAWL;
        if(type==BodyType.BIRD) return Animation.FLAP;
        if(type==BodyType.AQUATIC) return Animation.SWIM;
        if(type==BodyType.SLIME) return Animation.HOP;
        if(type==BodyType.FLOATING) return Animation.FLOAT;
        if(kind==CreatureSystems.MobKind.RAVAGER || kind==CreatureSystems.MobKind.WARDEN
                || kind==CreatureSystems.MobKind.IRON_GOLEM) return Animation.RUN;
        return Animation.WALK;
    }

    private static int palette(int value) {
        int hue=Math.floorMod(value,24);
        int[][] colours={
                {176,112,72},{126,156,89},{164,146,110},{192,184,154},
                {90,128,158},{174,94,77},{142,106,160},{198,158,75},
                {92,157,142},{168,132,119},{126,128,138},{184,112,144},
                {104,146,192},{195,174,116},{116,156,102},{165,102,91},
                {136,118,96},{108,137,124},{184,142,88},{124,105,143},
                {154,164,174},{190,132,105},{113,150,164},{169,162,130}
        };
        int[] color=colours[hue];
        return (color[0]<<16)|(color[1]<<8)|color[2];
    }
}
