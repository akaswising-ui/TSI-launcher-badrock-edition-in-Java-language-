package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic world-generation and environment primitives shared by TSI Voxel.
 * This is original game logic; it does not load Minecraft world or asset data.
 */
public final class WorldSystems {
    public static final int DAY_LENGTH_TICKS = 24000;
    public static final int DEFAULT_SEA_LEVEL = 9;

    private WorldSystems() { }

    public enum Dimension { OVERWORLD, NETHER, END }

    public enum Biome {
        PLAINS, FOREST, DESERT, SAVANNA, SNOWY_PLAINS, SNOWY_TAIGA, TAIGA,
        OLD_GROWTH_PINE_TAIGA, JUNGLE, BAMBOO_JUNGLE, SWAMP, MANGROVE_SWAMP,
        MOUNTAINS, MEADOW, GROVE, CHERRY_GROVE, WINDSWEPT_HILLS,
        WINDSWEPT_FOREST, BADLANDS, ERODED_BADLANDS, WOODED_BADLANDS,
        OCEAN, DEEP_OCEAN, WARM_OCEAN, LUKEWARM_OCEAN, COLD_OCEAN,
        FROZEN_OCEAN, RIVER, FROZEN_RIVER, BEACH, SNOWY_BEACH,
        MUSHROOM_FIELDS
    }

    public enum CaveBiome { NORMAL, DRIPSTONE_CAVES, LUSH_CAVES, DEEP_DARK }

    public enum Weather { CLEAR, RAIN, THUNDER }

    public enum StructureType {
        VILLAGE, DESERT_TEMPLE, OCEAN_RUIN, RUINED_PORTAL, MINESHAFT, STRONGHOLD,
        IGLOO, WITCH_HUT, SHIPWRECK, OCEAN_MONUMENT, MANSION, CORAL_REEF,
        TRIAL_CHAMBERS, NETHER_FORTRESS, BASTION, END_CITY
    }

    public static final class DimensionProfile {
        private final Dimension dimension;
        private final int minY;
        private final int maxY;
        private final int seaLevel;
        private final float gravity;
        private final float ambientLight;
        private final boolean naturalRespawn;

        private DimensionProfile(Dimension dimension, int minY, int maxY, int seaLevel,
                                 float gravity, float ambientLight, boolean naturalRespawn) {
            this.dimension = dimension;
            this.minY = minY;
            this.maxY = maxY;
            this.seaLevel = seaLevel;
            this.gravity = gravity;
            this.ambientLight = ambientLight;
            this.naturalRespawn = naturalRespawn;
        }

        public Dimension getDimension() { return dimension; }
        public int getMinY() { return minY; }
        public int getMaxY() { return maxY; }
        public int getSeaLevel() { return seaLevel; }
        public float getGravity() { return gravity; }
        public float getAmbientLight() { return ambientLight; }
        public boolean allowsNaturalRespawn() { return naturalRespawn; }
    }

    public static DimensionProfile dimension(Dimension dimension) {
        if (dimension == null) throw new IllegalArgumentException("Dimension is required.");
        switch (dimension) {
            case NETHER:
                return new DimensionProfile(Dimension.NETHER, 0, 127, 32, 23f, 0.18f, false);
            case END:
                return new DimensionProfile(Dimension.END, 0, 255, -1, 23f, 0.35f, false);
            case OVERWORLD:
            default:
                return new DimensionProfile(Dimension.OVERWORLD, 0, 255, 63, 23f, 1f, true);
        }
    }

    public static final class TerrainColumn {
        private final Biome biome;
        private final int surfaceY;
        private final int waterLevel;
        private final String topBlock;
        private final String fillerBlock;

        private TerrainColumn(Biome biome, int surfaceY, int waterLevel,
                              String topBlock, String fillerBlock) {
            this.biome = biome;
            this.surfaceY = surfaceY;
            this.waterLevel = waterLevel;
            this.topBlock = topBlock;
            this.fillerBlock = fillerBlock;
        }

        public Biome getBiome() { return biome; }
        public int getSurfaceY() { return surfaceY; }
        public int getWaterLevel() { return waterLevel; }
        public String getTopBlock() { return topBlock; }
        public String getFillerBlock() { return fillerBlock; }
        public boolean isUnderwater() { return surfaceY < waterLevel; }
        public boolean hasTrees() {
            return biome == Biome.FOREST || biome == Biome.JUNGLE
                    || biome == Biome.BAMBOO_JUNGLE || biome == Biome.SWAMP
                    || biome == Biome.MANGROVE_SWAMP || biome == Biome.SAVANNA
                    || biome == Biome.TAIGA || biome == Biome.SNOWY_TAIGA
                    || biome == Biome.OLD_GROWTH_PINE_TAIGA || biome == Biome.CHERRY_GROVE
                    || biome == Biome.WINDSWEPT_FOREST || biome == Biome.WOODED_BADLANDS;
        }
    }

    /**
     * Samples one deterministic overworld column. Coordinates may be negative,
     * so the same seed produces the same terrain regardless of chunk order.
     */
    public static TerrainColumn sampleColumn(long seed, int x, int z,
                                             int worldHeight, int seaLevel) {
        if (worldHeight < 8 || seaLevel < 1 || seaLevel >= worldHeight) {
            throw new IllegalArgumentException("Invalid world height or sea level.");
        }

        double continent = fractal2(seed, x, z, 26.0);
        double detail = fractal2(seed + 0x51EDL, x, z, 9.0);
        double ridgeNoise = Math.abs(valueNoise2(seed + 0xA11CEL, x, z, 34.0));
        double mountain = Math.max(0.0, ridgeNoise - 0.50) * 18.0;
        int surface = clamp((int) Math.round(7.0 + continent * 3.8
                + detail * 1.7 + mountain), 3, worldHeight - 4);

        double temperature = fractal2(seed + 0xC0FFEE, x, z, 54.0);
        double moisture = fractal2(seed + 0xBADC0DEL, x, z, 42.0);
        Biome biome;
        if (surface < seaLevel - 4) {
            if (temperature > 0.42) biome = Biome.WARM_OCEAN;
            else if (temperature > 0.10) biome = Biome.LUKEWARM_OCEAN;
            else if (temperature < -0.40) biome = Biome.FROZEN_OCEAN;
            else biome = Biome.DEEP_OCEAN;
        } else if (surface < seaLevel - 1) {
            if (temperature > 0.40) biome = Biome.WARM_OCEAN;
            else if (temperature > 0.12) biome = Biome.LUKEWARM_OCEAN;
            else if (temperature < -0.42) biome = Biome.FROZEN_OCEAN;
            else if (temperature < -0.18) biome = Biome.COLD_OCEAN;
            else biome = Biome.OCEAN;
        } else if (surface >= seaLevel + 10) {
            if (temperature < -0.28) biome = Biome.GROVE;
            else if (moisture > 0.25) biome = Biome.MEADOW;
            else if (ridgeNoise > 0.72) biome = Biome.WINDSWEPT_HILLS;
            else biome = Biome.MOUNTAINS;
        } else if (temperature < -0.48) {
            biome = moisture > 0.10 ? Biome.SNOWY_TAIGA : Biome.SNOWY_PLAINS;
        } else if (temperature < -0.20) {
            biome = moisture > 0.08 ? Biome.TAIGA : Biome.SNOWY_PLAINS;
        } else if (temperature > 0.58 && moisture < -0.05) {
            biome = ridgeNoise > 0.60 ? Biome.ERODED_BADLANDS : Biome.BADLANDS;
        } else if (temperature > 0.38 && moisture < -0.18) {
            biome = Biome.DESERT;
        } else if (temperature > 0.36 && moisture > 0.32) {
            biome = moisture > 0.58 ? Biome.BAMBOO_JUNGLE : Biome.JUNGLE;
        } else if (moisture > 0.48 && surface <= seaLevel + 3) {
            biome = temperature > 0.25 ? Biome.MANGROVE_SWAMP : Biome.SWAMP;
        } else if (temperature > 0.12 && moisture < 0.05) {
            biome = Biome.SAVANNA;
        } else if (temperature > 0.10 && moisture > 0.45 && ridgeNoise > 0.4) {
            biome = Biome.CHERRY_GROVE;
        } else if (moisture > 0.04) {
            biome = Biome.FOREST;
        } else {
            biome = Biome.PLAINS;
        }

        String top;
        String filler;
        switch (biome) {
            case DESERT:
                top = "tsi:sand"; filler = "tsi:sand"; break;
            case BADLANDS:
            case ERODED_BADLANDS:
            case WOODED_BADLANDS:
                top = "tsi:red_sand"; filler = "tsi:terracotta"; break;
            case OCEAN:
            case DEEP_OCEAN:
            case WARM_OCEAN:
            case LUKEWARM_OCEAN:
            case COLD_OCEAN:
            case FROZEN_OCEAN:
            case BEACH:
            case SNOWY_BEACH:
                top = "tsi:sand"; filler = "tsi:sand"; break;
            case SNOWY_PLAINS:
            case SNOWY_TAIGA:
            case GROVE:
                top = "tsi:snow"; filler = "tsi:dirt"; break;
            case MOUNTAINS:
            case WINDSWEPT_HILLS:
                top = temperature < -0.15 ? "tsi:snow" : "tsi:stone";
                filler = "tsi:stone"; break;
            case SWAMP:
            case MANGROVE_SWAMP:
                top = "tsi:mud"; filler = "tsi:dirt"; break;
            case TAIGA:
            case OLD_GROWTH_PINE_TAIGA:
                top = "tsi:podzol"; filler = "tsi:dirt"; break;
            case MUSHROOM_FIELDS:
                top = "tsi:mycelium"; filler = "tsi:dirt"; break;
            case MEADOW:
            case CHERRY_GROVE:
            case WINDSWEPT_FOREST:
            case BAMBOO_JUNGLE:
            case JUNGLE:
            case FOREST:
            case PLAINS:
            case SAVANNA:
            default:
                top = "tsi:grass"; filler = "tsi:dirt"; break;
            default:
                top = "tsi:grass";
                filler = "tsi:dirt";
                break;
        }
        return new TerrainColumn(biome, surface, seaLevel, top, filler);
    }

    /** Stable cave biome selection for underground decoration and mob spawn rules. */
    public static CaveBiome sampleCaveBiome(long seed, int x, int y, int z) {
        if (y < 8 && valueNoise3(seed ^ 0x444545504441524BL, x, y, z, 14.0) > 0.48) {
            return CaveBiome.DEEP_DARK;
        }
        double humidity = valueNoise3(seed ^ 0x4C55534843415645L, x, y, z, 23.0);
        double formations = valueNoise3(seed ^ 0x4452495053544F4EL, x, y, z, 17.0);
        if (humidity > 0.22) return CaveBiome.LUSH_CAVES;
        if (formations > -0.10) return CaveBiome.DRIPSTONE_CAVES;
        return CaveBiome.NORMAL;
    }

    /** Deterministic 3-D cave field; leaves a roof and floor below the surface. */
    public static boolean isCave(long seed, int x, int y, int z, int surfaceY) {
        if (y < 3 || y >= surfaceY - 2) return false;
        double chamber = valueNoise3(seed, x, y, z, 8.0);
        double tunnel = Math.abs(valueNoise3(seed + 0x71AEL, x, y, z, 5.0));
        return chamber > 0.42 && tunnel < 0.34;
    }

    public static List<Structure> generateStructures(long seed, int width, int depth,
                                                       int worldHeight, int seaLevel) {
        if (width < 1 || depth < 1) throw new IllegalArgumentException("World dimensions must be positive.");
        List<Structure> result = new ArrayList<>();
        final int region = 12;
        for (int rx = 0; rx * region < width; rx++) {
            for (int rz = 0; rz * region < depth; rz++) {
                int x = Math.min(width - 1, rx * region + 3 + (int) (positiveHash(seed, rx, rz) % 6));
                int z = Math.min(depth - 1, rz * region + 3 + (int) (positiveHash(seed ^ 0x5F3759DFL, rz, rx) % 6));
                TerrainColumn column = sampleColumn(seed, x, z, worldHeight, seaLevel);
                long choice = positiveHash(seed ^ 0xD1B54A32D192ED03L, x, z) % 100L;
                StructureType type = null;
                Biome biome = column.getBiome();
                if ((biome == Biome.OCEAN || biome == Biome.DEEP_OCEAN
                        || biome == Biome.COLD_OCEAN || biome == Biome.LUKEWARM_OCEAN)
                        && choice < 10L) {
                    type = StructureType.OCEAN_MONUMENT;
                } else if ((biome == Biome.OCEAN || biome == Biome.DEEP_OCEAN
                        || biome == Biome.WARM_OCEAN || biome == Biome.LUKEWARM_OCEAN)
                        && choice < 32L) {
                    type = StructureType.SHIPWRECK;
                } else if (biome == Biome.DESERT && choice < 17L) {
                    type = StructureType.DESERT_TEMPLE;
                } else if ((biome == Biome.SNOWY_PLAINS || biome == Biome.SNOWY_TAIGA)
                        && choice < 18L) {
                    type = StructureType.IGLOO;
                } else if ((biome == Biome.SWAMP || biome == Biome.MANGROVE_SWAMP)
                        && choice < 16L) {
                    type = StructureType.WITCH_HUT;
                } else if ((biome == Biome.PLAINS || biome == Biome.SAVANNA
                        || biome == Biome.FOREST || biome == Biome.TAIGA)
                        && choice < 13L) {
                    type = StructureType.VILLAGE;
                } else if ((biome == Biome.FOREST || biome == Biome.WOODED_BADLANDS)
                        && choice >= 94L) {
                    type = StructureType.MANSION;
                } else if (choice >= 88L) {
                    type = StructureType.RUINED_PORTAL;
                } else if (choice >= 80L && column.getSurfaceY() < seaLevel - 1) {
                    type = StructureType.MINESHAFT;
                } else if (choice >= 84L && column.getSurfaceY() >= seaLevel + 5) {
                    type = StructureType.TRIAL_CHAMBERS;
                } else if (choice >= 76L && column.getSurfaceY() >= seaLevel + 5) {
                    type = StructureType.STRONGHOLD;
                } else if ((biome == Biome.WARM_OCEAN || biome == Biome.LUKEWARM_OCEAN)
                        && choice >= 68L) {
                    type = StructureType.CORAL_REEF;
                }
                if (type != null) result.add(new Structure(type, x, column.getSurfaceY(), z,
                        column.getBiome()));
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static List<Structure> generateDimensionStructures(long seed,int width,int depth,
                                                                       int worldHeight,Dimension dimension) {
        if(width<1||depth<1||worldHeight<8||dimension==null) {
            throw new IllegalArgumentException("Dimension structure parameters are invalid.");
        }
        if(dimension==Dimension.OVERWORLD) {
            return generateStructures(seed,width,depth,worldHeight,DEFAULT_SEA_LEVEL);
        }
        List<Structure> result=new ArrayList<>();
        final int region=20;
        for(int rx=0;rx*region<width;rx++) {
            for(int rz=0;rz*region<depth;rz++) {
                int x=Math.min(width-2,rx*region+5+(int)(positiveHash(seed,rx,rz)%8));
                int z=Math.min(depth-2,rz*region+5+(int)(positiveHash(seed^0x5F3759DFL,rz,rx)%8));
                long choice=positiveHash(seed^0xD1B54A32D192ED03L,x,z)%100L;
                if(dimension==Dimension.NETHER) {
                    StructureType type=choice<35?StructureType.NETHER_FORTRESS:
                            (choice<58?StructureType.BASTION:null);
                    if(type!=null) {
                        int y=Math.max(5,Math.min(worldHeight-9,worldHeight/2+(int)(choice%5)-2));
                        result.add(new Structure(type,x,y,z,Biome.MOUNTAINS));
                    }
                } else {
                    if(choice<34L) {
                        int y=Math.max(8,Math.min(worldHeight-12,14+(int)(choice%5)));
                        result.add(new Structure(StructureType.END_CITY,x,y,z,Biome.MUSHROOM_FIELDS));
                    }
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static final class Structure {
        private final StructureType type;
        private final int x;
        private final int y;
        private final int z;
        private final Biome biome;

        private Structure(StructureType type, int x, int y, int z, Biome biome) {
            this.type = type; this.x = x; this.y = y; this.z = z; this.biome = biome;
        }
        public StructureType getType() { return type; }
        public int getX() { return x; }
        public int getY() { return y; }
        public int getZ() { return z; }
        public Biome getBiome() { return biome; }
    }

    public static final class WorldClock {
        private long totalTicks;

        public WorldClock() { this(0L); }
        public WorldClock(long totalTicks) { setTotalTicks(totalTicks); }
        public long getTotalTicks() { return totalTicks; }
        public long getDay() { return totalTicks / DAY_LENGTH_TICKS; }
        public int getTimeOfDay() { return (int) (totalTicks % DAY_LENGTH_TICKS); }
        public boolean isNight() {
            int time = getTimeOfDay();
            return time >= 13000 && time < 23000;
        }
        public void setTotalTicks(long ticks) { totalTicks = Math.max(0L, ticks); }
        public void advance(long ticks) {
            if (ticks > 0L && Long.MAX_VALUE - totalTicks >= ticks) totalTicks += ticks;
        }
    }

    /** Seeded weather transitions, so saves and replays can reproduce the cycle. */
    public static final class WeatherCycle {
        private final long seed;
        private Weather weather = Weather.CLEAR;
        private long ticksUntilChange = 12000L;
        private long transition;

        public WeatherCycle(long seed) { this.seed = seed; }
        public Weather getWeather() { return weather; }
        public long getTicksUntilChange() { return ticksUntilChange; }
        public long getTransitionCount() { return transition; }
        public boolean hasPrecipitation() { return weather != Weather.CLEAR; }

        public void tick(long ticks) {
            if (ticks <= 0L) return;
            long remaining = ticks;
            while (remaining >= ticksUntilChange) {
                remaining -= ticksUntilChange;
                transition++;
                long roll = positiveHash(seed + transition, (int) transition, (int) (transition >>> 32)) % 100L;
                weather = roll < 58L ? Weather.CLEAR : (roll < 92L ? Weather.RAIN : Weather.THUNDER);
                ticksUntilChange = 6000L + positiveHash(seed ^ transition, (int) (transition * 31L),
                        (int) (transition * 17L)) % 12001L;
            }
            ticksUntilChange -= remaining;
        }

        public void restore(Weather savedWeather, long remainingTicks, long transitionCount) {
            if (savedWeather == null || remainingTicks < 1L || remainingTicks > 24000L
                    || transitionCount < 0L) {
                throw new IllegalArgumentException("Invalid saved weather state.");
            }
            weather = savedWeather;
            ticksUntilChange = remainingTicks;
            transition = transitionCount;
        }
    }

    private static double fractal2(long seed, int x, int z, double scale) {
        double total = 0.0;
        double amplitude = 1.0;
        double normalization = 0.0;
        for (int octave = 0; octave < 3; octave++) {
            total += valueNoise2(seed + octave * 1013L, x, z, scale / (1 << octave)) * amplitude;
            normalization += amplitude;
            amplitude *= 0.5;
        }
        return total / normalization;
    }

    private static double valueNoise2(long seed, int x, int z, double scale) {
        double sx = x / scale, sz = z / scale;
        int x0 = floor(sx), z0 = floor(sz);
        double fx = smooth(sx - x0), fz = smooth(sz - z0);
        double a = lerp(hashNoise(seed, x0, z0), hashNoise(seed, x0 + 1, z0), fx);
        double b = lerp(hashNoise(seed, x0, z0 + 1), hashNoise(seed, x0 + 1, z0 + 1), fx);
        return lerp(a, b, fz);
    }

    private static double valueNoise3(long seed, int x, int y, int z, double scale) {
        double sx = x / scale, sy = y / scale, sz = z / scale;
        int x0 = floor(sx), y0 = floor(sy), z0 = floor(sz);
        double fx = smooth(sx - x0), fy = smooth(sy - y0), fz = smooth(sz - z0);
        double[] planes = new double[2];
        for (int iy = 0; iy < 2; iy++) {
            double a = lerp(hashNoise(seed + iy * 7919L, x0, y0 + iy, z0),
                    hashNoise(seed + iy * 7919L, x0 + 1, y0 + iy, z0), fx);
            double b = lerp(hashNoise(seed + iy * 7919L, x0, y0 + iy, z0 + 1),
                    hashNoise(seed + iy * 7919L, x0 + 1, y0 + iy, z0 + 1), fx);
            planes[iy] = lerp(a, b, fz);
        }
        return lerp(planes[0], planes[1], fy);
    }

    private static double hashNoise(long seed, int x, int z) {
        long value = seed ^ ((long) x * 0x9E3779B185EBCA87L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
        value = mix(value);
        return ((value >>> 11) * 0x1.0p-52) - 1.0;
    }

    private static double hashNoise(long seed, int x, int y, int z) {
        long value = seed ^ ((long) x * 0x9E3779B185EBCA87L)
                ^ ((long) y * 0xC2B2AE3D27D4EB4FL)
                ^ ((long) z * 0x165667B19E3779F9L);
        value = mix(value);
        return ((value >>> 11) * 0x1.0p-52) - 1.0;
    }

    private static long positiveHash(long seed, int x, int z) {
        return mix(seed ^ ((long) x * 0x9E3779B185EBCA87L)
                ^ ((long) z * 0xC2B2AE3D27D4EB4FL)) & Long.MAX_VALUE;
    }

    private static long mix(long value) {
        value ^= value >>> 30;
        value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27;
        value *= 0x94D049BB133111EBL;
        value ^= value >>> 31;
        return value;
    }

    private static int floor(double value) {
        int integer = (int) value;
        return value < integer ? integer - 1 : integer;
    }

    private static double smooth(double value) { return value * value * (3.0 - 2.0 * value); }
    private static double lerp(double a, double b, double amount) { return a + (b - a) * amount; }
    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
