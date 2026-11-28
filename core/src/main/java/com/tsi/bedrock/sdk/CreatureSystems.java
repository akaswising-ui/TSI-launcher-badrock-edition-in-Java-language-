package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Entity catalogue, simple autonomous AI, spawn rules, taming and breeding. */
public final class CreatureSystems {
    private CreatureSystems() { }

    public enum Temperament { PASSIVE, NEUTRAL, HOSTILE, BOSS }
    public enum MobKind {
        SHEEP, COW, PIG, CHICKEN, HORSE, WOLF, CAT, VILLAGER, TURTLE, FISH,
        ZOMBIE, SKELETON, CREEPER, SPIDER, ENDERMAN, BLAZE, GHAST, WARDEN,
        WITHER, ENDER_DRAGON
    }

    public static final class Definition {
        private final MobKind kind;
        private final Temperament temperament;
        private final float maxHealth;
        private final float movementSpeed;
        private final float attackDamage;
        private final boolean breedable;
        private final String tamingItem;
        private final String breedingItem;
        private final String[] drops;

        private Definition(MobKind kind, Temperament temperament, float maxHealth,
                           float movementSpeed, float attackDamage, boolean breedable,
                           String tamingItem, String breedingItem, String... drops) {
            this.kind = kind; this.temperament = temperament; this.maxHealth = maxHealth;
            this.movementSpeed = movementSpeed; this.attackDamage = attackDamage;
            this.breedable = breedable; this.tamingItem = tamingItem;
            this.breedingItem = breedingItem; this.drops = drops;
        }

        public MobKind getKind() { return kind; }
        public Temperament getTemperament() { return temperament; }
        public float getMaxHealth() { return maxHealth; }
        public float getMovementSpeed() { return movementSpeed; }
        public float getAttackDamage() { return attackDamage; }
        public boolean isBreedable() { return breedable; }
        public String getTamingItem() { return tamingItem; }
        public String getBreedingItem() { return breedingItem; }
        public List<String> getDrops() {
            List<String> result = new ArrayList<>();
            Collections.addAll(result, drops);
            return Collections.unmodifiableList(result);
        }
        public boolean isBoss() { return temperament == Temperament.BOSS; }
        public boolean isHostile() {
            return temperament == Temperament.HOSTILE || temperament == Temperament.BOSS;
        }
    }

    private static final Map<MobKind, Definition> DEFINITIONS = buildDefinitions();

    public static Definition definition(MobKind kind) {
        Definition result = DEFINITIONS.get(kind);
        if (result == null) throw new IllegalArgumentException("Unknown mob kind: " + kind);
        return result;
    }

    public static List<Definition> allDefinitions() {
        return Collections.unmodifiableList(new ArrayList<>(DEFINITIONS.values()));
    }

    public static final class Creature {
        private final Definition definition;
        private final String ownerId;
        private float x;
        private float y;
        private float z;
        private float health;
        private float attackCooldown;
        private float loveTicks;
        private float hurtTimer;
        private boolean tamed;
        private boolean sitting;

        public Creature(MobKind kind, float x, float y, float z) {
            this(kind, x, y, z, null);
        }

        public Creature(MobKind kind, float x, float y, float z, String ownerId) {
            this.definition = definition(kind);
            this.x = finiteOrZero(x); this.y = finiteOrZero(y); this.z = finiteOrZero(z);
            this.health = definition.getMaxHealth();
            this.ownerId = ownerId;
            this.tamed = ownerId != null && !ownerId.trim().isEmpty();
        }

        public MobKind getKind() { return definition.getKind(); }
        public float getX() { return x; }
        public float getY() { return y; }
        public float getZ() { return z; }
        public float getHealth() { return health; }
        public boolean isAlive() { return health > 0f; }
        public boolean isTamed() { return tamed; }
        public String getOwnerId() { return ownerId; }
        public boolean isInLove() { return loveTicks > 0f; }
        public boolean isSitting() { return sitting; }
        public float getAttackDamage() { return definition.getAttackDamage(); }

        public void setSitting(boolean value) {
            if (tamed) sitting = value;
        }

        public void damage(float amount) {
            if (!isAlive() || !isFinite(amount) || amount <= 0f) return;
            health = Math.max(0f, health - amount);
            hurtTimer = 10f;
        }

        /** Deterministic chance-based taming for wolves and cats. */
        public boolean tryTame(String itemId, String playerId, long seed) {
            if (!isAlive() || tamed || playerId == null || playerId.trim().isEmpty()
                    || definition.tamingItem == null || !definition.tamingItem.equals(itemId)) return false;
            int chance = (int) (positiveHash(seed, getKind().ordinal(), playerId.hashCode()) % 100L);
            int successThreshold = getKind() == MobKind.WOLF ? 35 : 45;
            if (chance >= successThreshold) return false;
            tamed = true;
            sitting = false;
            return true;
        }

        public boolean feedForBreeding(String itemId) {
            if (!isAlive() || tamed && definition.breedingItem == null
                    || !definition.breedable || !definition.breedingItem.equals(itemId)
                    || loveTicks > 0f) return false;
            loveTicks = 600f;
            return true;
        }

        public void tick(float deltaSeconds, float targetX, float targetY, float targetZ) {
            if (!isAlive() || !isFinite(deltaSeconds) || deltaSeconds <= 0f) return;
            loveTicks = Math.max(0f, loveTicks - deltaSeconds);
            hurtTimer = Math.max(0f, hurtTimer - deltaSeconds);
            attackCooldown = Math.max(0f, attackCooldown - deltaSeconds);
            if (sitting && tamed) return;

            float dx = targetX - x;
            float dz = targetZ - z;
            float distance = (float) Math.sqrt(dx * dx + dz * dz);
            boolean aggressive = definition.isHostile()
                    || (definition.getTemperament() == Temperament.NEUTRAL && hurtTimer > 0f);
            if (tamed && distance > 3f) {
                float step = Math.min(distance - 2f, definition.getMovementSpeed() * deltaSeconds);
                x += dx / Math.max(0.001f, distance) * step;
                z += dz / Math.max(0.001f, distance) * step;
            } else if (aggressive && distance < 20f && distance > 1.2f) {
                float step = Math.min(distance, definition.getMovementSpeed() * deltaSeconds);
                x += dx / Math.max(0.001f, distance) * step;
                z += dz / Math.max(0.001f, distance) * step;
            } else if (!aggressive && !tamed) {
                float wanderX = (float) Math.sin(x * 0.71f + z * 0.19f);
                float wanderZ = (float) Math.cos(z * 0.63f - x * 0.17f);
                x += wanderX * definition.getMovementSpeed() * 0.15f * deltaSeconds;
                z += wanderZ * definition.getMovementSpeed() * 0.15f * deltaSeconds;
            }
        }

        public boolean canAttackTarget(float targetX, float targetZ) {
            boolean aggressive = definition.isHostile()
                    || (definition.getTemperament() == Temperament.NEUTRAL && hurtTimer > 0f);
            if (!isAlive() || !aggressive || attackCooldown > 0f) return false;
            float dx = targetX - x, dz = targetZ - z;
            if (dx * dx + dz * dz > 1.8f * 1.8f) return false;
            attackCooldown = getKind() == MobKind.WARDEN ? 2.5f : 1.5f;
            return true;
        }

        public List<String> getDrops() {
            if (isAlive()) return Collections.emptyList();
            return definition.getDrops();
        }

        public static Creature breed(Creature first, Creature second, float x, float y, float z) {
            if (first == null || second == null || first == second
                    || !first.isAlive() || !second.isAlive()
                    || first.getKind() != second.getKind()
                    || !first.definition.isBreedable() || !first.isInLove() || !second.isInLove()) {
                return null;
            }
            first.loveTicks = 0f;
            second.loveTicks = 0f;
            return new Creature(first.getKind(), x, y, z,
                    first.tamed && second.tamed && first.ownerId.equals(second.ownerId)
                            ? first.ownerId : null);
        }

        public void restoreHealth(float value) {
            health = isFinite(value) ? Math.max(0f, Math.min(definition.getMaxHealth(), value)) : 0f;
        }
    }

    public static final class SpawnRule {
        private final MobKind kind;
        private final WorldSystems.Biome[] biomes;
        private final int minLight;
        private final int maxLight;
        private final boolean nightOnly;
        private final int weight;

        private SpawnRule(MobKind kind, int minLight, int maxLight, boolean nightOnly,
                          int weight, WorldSystems.Biome... biomes) {
            this.kind = kind; this.minLight = minLight; this.maxLight = maxLight;
            this.nightOnly = nightOnly; this.weight = weight; this.biomes = biomes;
        }

        public MobKind getKind() { return kind; }
        public int getWeight() { return weight; }

        public boolean allows(WorldSystems.Biome biome, int light, boolean night) {
            if (light < minLight || light > maxLight || (nightOnly && !night)) return false;
            if (biomes.length == 0) return true;
            for (WorldSystems.Biome allowed : biomes) if (allowed == biome) return true;
            return false;
        }
    }

    public static List<SpawnRule> overworldSpawnRules() {
        List<SpawnRule> rules = new ArrayList<>();
        rules.add(new SpawnRule(MobKind.SHEEP, 9, 15, false, 12,
                WorldSystems.Biome.PLAINS, WorldSystems.Biome.FOREST));
        rules.add(new SpawnRule(MobKind.COW, 9, 15, false, 10,
                WorldSystems.Biome.PLAINS, WorldSystems.Biome.FOREST));
        rules.add(new SpawnRule(MobKind.PIG, 9, 15, false, 10,
                WorldSystems.Biome.PLAINS, WorldSystems.Biome.FOREST));
        rules.add(new SpawnRule(MobKind.CHICKEN, 9, 15, false, 10));
        rules.add(new SpawnRule(MobKind.ZOMBIE, 0, 7, true, 90));
        rules.add(new SpawnRule(MobKind.SKELETON, 0, 7, true, 80));
        rules.add(new SpawnRule(MobKind.SPIDER, 0, 7, true, 70));
        rules.add(new SpawnRule(MobKind.CREEPER, 0, 7, true, 60));
        return Collections.unmodifiableList(rules);
    }

    private static Map<MobKind, Definition> buildDefinitions() {
        Map<MobKind, Definition> map = new LinkedHashMap<>();
        add(map, MobKind.SHEEP, Temperament.PASSIVE, 8, 1.0f, 0, true, null, "tsi:wheat",
                "tsi:wool", "tsi:raw_mutton");
        add(map, MobKind.COW, Temperament.PASSIVE, 10, 0.9f, 0, true, null, "tsi:wheat",
                "tsi:leather", "tsi:beef");
        add(map, MobKind.PIG, Temperament.PASSIVE, 10, 1.1f, 0, true, null, "tsi:carrot",
                "tsi:porkchop");
        add(map, MobKind.CHICKEN, Temperament.PASSIVE, 4, 1.0f, 0, true, null, "tsi:seeds",
                "tsi:feather", "tsi:raw_chicken");
        add(map, MobKind.HORSE, Temperament.PASSIVE, 30, 1.2f, 0, false, "tsi:golden_apple", null,
                "tsi:leather");
        add(map, MobKind.WOLF, Temperament.NEUTRAL, 8, 1.4f, 4, false, "tsi:bone", "tsi:meat",
                "tsi:bone");
        add(map, MobKind.CAT, Temperament.PASSIVE, 10, 1.3f, 0, false, "tsi:raw_fish", "tsi:raw_fish",
                "tsi:string");
        add(map, MobKind.VILLAGER, Temperament.PASSIVE, 20, 0.8f, 0, false, null, null);
        add(map, MobKind.TURTLE, Temperament.PASSIVE, 30, 0.4f, 0, true, null, "tsi:seagrass",
                "tsi:scute");
        add(map, MobKind.FISH, Temperament.PASSIVE, 3, 0.8f, 0, false, null, null,
                "tsi:raw_fish");
        add(map, MobKind.ZOMBIE, Temperament.HOSTILE, 20, 1.1f, 3, false, null, null,
                "tsi:rotten_flesh");
        add(map, MobKind.SKELETON, Temperament.HOSTILE, 20, 1.0f, 3, false, null, null,
                "tsi:bone", "tsi:arrow");
        add(map, MobKind.CREEPER, Temperament.HOSTILE, 20, 1.4f, 20, false, null, null,
                "tsi:gunpowder");
        add(map, MobKind.SPIDER, Temperament.HOSTILE, 16, 1.4f, 2, false, null, null,
                "tsi:string", "tsi:spider_eye");
        add(map, MobKind.ENDERMAN, Temperament.NEUTRAL, 40, 1.6f, 7, false, null, null,
                "tsi:ender_pearl");
        add(map, MobKind.BLAZE, Temperament.HOSTILE, 20, 1.0f, 6, false, null, null,
                "tsi:blaze_rod");
        add(map, MobKind.GHAST, Temperament.HOSTILE, 10, 0.6f, 17, false, null, null,
                "tsi:ghast_tear", "tsi:gunpowder");
        add(map, MobKind.WARDEN, Temperament.HOSTILE, 500, 1.0f, 30, false, null, null,
                "tsi:sculk_catalyst");
        add(map, MobKind.WITHER, Temperament.BOSS, 300, 1.0f, 18, false, null, null,
                "tsi:nether_star");
        add(map, MobKind.ENDER_DRAGON, Temperament.BOSS, 200, 1.2f, 12, false, null, null,
                "tsi:dragon_egg");
        return Collections.unmodifiableMap(map);
    }

    private static void add(Map<MobKind, Definition> map, MobKind kind, Temperament temperament,
                            float health, float speed, float damage, boolean breedable,
                            String tamingItem, String breedingItem, String... drops) {
        map.put(kind, new Definition(kind, temperament, health, speed, damage,
                breedable, tamingItem, breedingItem, drops));
    }

    private static long positiveHash(long seed, int x, int z) {
        long value = seed ^ ((long) x * 0x9E3779B185EBCA87L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
        value ^= value >>> 30; value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 27; value *= 0x94D049BB133111EBL;
        value ^= value >>> 31;
        return value & Long.MAX_VALUE;
    }

    private static float finiteOrZero(float value) { return isFinite(value) ? value : 0f; }
    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
}
