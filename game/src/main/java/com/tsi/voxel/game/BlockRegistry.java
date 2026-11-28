package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.Color;
import com.tsi.bedrock.sdk.VoxelModLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Maps stable namespaced block IDs to renderer/game block definitions. */
public final class BlockRegistry {
    public static final class BlockType {
        private final String id;
        private final String name;
        private final Color color;
        private final float hardness;
        private final boolean modded;

        private BlockType(String id, String name, int rgba8888, float hardness, boolean modded) {
            this.id = id;
            this.name = name;
            this.color = new Color(rgba8888);
            this.hardness = hardness;
            this.modded = modded;
        }
        public String getId() { return id; }
        public String getName() { return name; }
        public Color getColor() { return color; }
        public float getHardness() { return hardness; }
        public boolean isModded() { return modded; }
    }

    private final List<BlockType> byNumericId = new ArrayList<>();
    private final Map<String, Integer> byName = new LinkedHashMap<>();
    private int moddedBlockCount;

    public BlockRegistry() {
        byNumericId.add(null);
        registerBuiltin("tsi:grass", "Grass", 0x6EAE4CFF, 0.6f);
        registerBuiltin("tsi:dirt", "Dirt", 0x805638FF, 0.5f);
        registerBuiltin("tsi:stone", "Stone", 0x858B91FF, 1.5f);
        registerBuiltin("tsi:sand", "Sand", 0xDCCB8AFF, 0.5f);
        registerBuiltin("tsi:wood", "Wood", 0x93653CFF, 2.0f);
        registerBuiltin("tsi:leaves", "Leaves", 0x438F4EFF, 0.2f);
    }

    public int registerModBlock(VoxelModLoader.ModBlock block) {
        if (byName.containsKey(block.getId())) {
            throw new IllegalArgumentException("Duplicate block ID: " + block.getId());
        }
        int id = byNumericId.size();
        byNumericId.add(new BlockType(
                block.getId(), block.getName(), block.getColorRgba8888(),
                block.getHardness(), true));
        byName.put(block.getId(), id);
        moddedBlockCount++;
        return id;
    }

    private void registerBuiltin(String id, String name, int rgba, float hardness) {
        int numericId = byNumericId.size();
        byNumericId.add(new BlockType(id, name, rgba, hardness, false));
        byName.put(id, numericId);
    }

    public BlockType get(int numericId) {
        if (numericId <= 0 || numericId >= byNumericId.size()) return null;
        return byNumericId.get(numericId);
    }

    public int getNumericId(String id) {
        Integer result = byName.get(id);
        return result == null ? 0 : result;
    }

    public int getModdedBlockCount() { return moddedBlockCount; }

    public List<BlockType> all() {
        List<BlockType> result = new ArrayList<>();
        for (int i = 1; i < byNumericId.size(); i++) result.add(byNumericId.get(i));
        return Collections.unmodifiableList(result);
    }
}
