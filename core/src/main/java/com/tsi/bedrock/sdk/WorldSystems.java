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
        PLAINS, FOREST, DESERT, SAVANNA, SNOWY_PLAINS, JUNGLE,
        SWAMP, MOUNTAINS, OCEAN, DEEP_OCEAN
    }

    public enum Weather { CLEAR, RAIN, THUNDER }

    public enum StructureType {
        VILLAGE, DESERT_TEMPLE, OCEAN_RUIN, RUINED_PORTAL, MINESHAFT, STRONGHOLD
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
                    || biome == Biome.SWAMP || biome == Biome.SAVANNA;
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
            biome = Biome.DEEP_OCEAN;
        } else if (surface < seaLevel - 1) {
            biome = Biome.OCEAN;
        } else if (surface >= seaLevel + 7) {
            biome = temperature < -0.15 ? Biome.SNOWY_PLAINS : Biome.MOUNTAINS;
        } else if (temperature < -0.38) {
            biome = Biome.SNOWY_PLAINS;
        } else if (temperature > 0.35 && moisture > 0.30) {
            biome = Biome.JUNGLE;
        } else if (temperature > 0.25 && moisture < -0.18) {
            biome = Biome.DESERT;
        } else if (moisture > 0.48 && surface <= seaLevel + 2) {
            biome = Biome.SWAMP;
        } else if (temperature > 0.12 && moisture < 0.05) {
            biome = Biome.SAVANNA;
        } else if (moisture > 0.04) {
            biome = Biome.FOREST;
        } else {
            biome = Biome.PLAINS;
        }

        String top;
        String filler;
        switch (biome) {
            case DESERT:
            case OCEAN:
            case DEEP_OCEAN:
                top = "tsi:sand";
                filler = "tsi:sand";
                break;
            case SNOWY_PLAINS:
                top = "tsi:snow";
                filler = "tsi:dirt";
                break;
            case MOUNTAINS:
                top = temperature < -0.15 ? "tsi:snow" : "tsi:stone";
                filler = "tsi:stone";
                break;
            case SWAMP:
                top = "tsi:mud";
                filler = "tsi:dirt";
                break;
            default:
                top = "tsi:grass";
                filler = "tsi:dirt";
                break;
        }
        return new TerrainColumn(biome, surface, seaLevel, top, filler);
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
                if ((column.getBiome() == Biome.OCEAN || column.getBiome() == Biome.DEEP_OCEAN)
                        && choice < 24L) {
                    type = StructureType.OCEAN_RUIN;
                } else if (column.getBiome() == Biome.DESERT && choice < 16L) {
                    type = StructureType.DESERT_TEMPLE;
                } else if ((column.getBiome() == Biome.PLAINS || column.getBiome() == Biome.SAVANNA
                        || column.getBiome() == Biome.FOREST) && choice < 13L) {
                    type = StructureType.VILLAGE;
                } else if (choice >= 88L) {
                    type = StructureType.RUINED_PORTAL;
                } else if (choice >= 80L && column.getSurfaceY() < seaLevel - 1) {
                    type = StructureType.MINESHAFT;
                }
                if (type != null) result.add(new Structure(type, x, column.getSurfaceY(), z,
                        column.getBiome()));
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
