package com.tsi.bedrock.sdk;

/**
 * Central Bedrock-oriented simulation and storage profile for TSI Voxel.
 *
 * The profile is deliberately engine-only: presentation classes must not depend
 * on it. UI screens issue commands to gameplay systems and render snapshots.
 */
public final class BedrockEngineProfile {
    private BedrockEngineProfile() { }

    public static final int SIMULATION_TICKS_PER_SECOND = 20;
    public static final int CHUNK_SIZE_BLOCKS = 16;
    public static final int CHUNK_SECTION_HEIGHT_BLOCKS = 16;
    public static final int WORLD_MIN_Y = -64;
    public static final int WORLD_MAX_Y = 319;
    public static final int SEA_LEVEL = 63;
    public static final int DEFAULT_RENDER_CHUNK_RADIUS = 2;
    public static final int WORLD_FORMAT_VERSION = 5;

    public enum Subsystem {
        CHUNK_STORAGE,
        BLOCK_STATE_REGISTRY,
        WORLD_GENERATION,
        ENTITY_SIMULATION,
        GAME_RULES,
        INVENTORY_AND_CRAFTING,
        WORLD_PERSISTENCE,
        RESOURCE_PACKS,
        MULTIPLAYER_TRANSPORT
    }

    public static boolean owns(Subsystem subsystem) {
        return subsystem != null;
    }
}
