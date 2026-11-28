package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.Color;
import com.tsi.bedrock.sdk.VoxelModLoader;
import com.tsi.bedrock.sdk.BlockCatalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Maps namespaced content IDs to original TSI Voxel block definitions. */
public final class BlockRegistry {
    public static final class BlockType {
        private final String id;
        private final String name;
        private final Color color;
        private final float hardness;
        private final boolean modded;
        private final int textureTile;
        private final int textureStyle;
        private final boolean fluid;
        private final boolean transparent;

        private BlockType(String id, String name, int rgba, float hardness, boolean modded,
                          int textureTile, int textureStyle, boolean fluid, boolean transparent) {
            this.id = id;
            this.name = name;
            this.color = new Color(rgba);
            this.hardness = hardness;
            this.modded = modded;
            this.textureTile = textureTile;
            this.textureStyle = textureStyle;
            this.fluid = fluid;
            this.transparent = transparent;
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public Color getColor() { return color; }
        public float getHardness() { return hardness; }
        public boolean isModded() { return modded; }
        public boolean isFluid() { return fluid; }
        public boolean isTransparent() { return transparent; }
        public int getTextureStyle() { return textureStyle; }

        public int getTextureTile(int face) { return textureTile; }
    }

    private final List<BlockType> byNumericId = new ArrayList<>();
    private final Map<String, Integer> byName = new LinkedHashMap<>();
    private int moddedBlockCount;

    public BlockRegistry() {
        byNumericId.add(null);
        registerBuiltin("tsi:grass", "Grass", 0xFFFFFFFF, 0.6f, 0);
        registerBuiltin("tsi:dirt", "Dirt", 0xFFFFFFFF, 0.5f, 2);
        registerBuiltin("tsi:stone", "Stone", 0xFFFFFFFF, 1.5f, 3);
        registerBuiltin("tsi:sand", "Sand", 0xFFFFFFFF, 0.5f, 4);
        registerBuiltin("tsi:wood", "Wood", 0xFFFFFFFF, 2.0f, 5);
        registerBuiltin("tsi:leaves", "Leaves", 0xFFFFFFFF, 0.2f, 6);
        registerBuiltin("tsi:planks", "Planks", 0xFFFFFFFF, 2.0f, 7);
        registerBuiltin("tsi:cobblestone", "Cobblestone", 0xFFFFFFFF, 2.0f, 8);
        registerFluid("tsi:water", "Water", 0xD8EFFFCC, 100f, 9);
        registerBuiltin("tsi:wool", "Wool", 0xFFFFFFFF, 0.8f, 10);
        registerBuiltin("tsi:coal_ore", "Coal Ore", 0xFFFFFFFF, 3.0f, 11);
        registerBuiltin("tsi:iron_ore", "Iron Ore", 0xFFFFFFFF, 3.0f, 12);
        registerBuiltin("tsi:gold_ore", "Gold Ore", 0xFFFFFFFF, 3.0f, 13);
        registerBuiltin("tsi:bricks", "Bricks", 0xFFFFFFFF, 2.0f, 14);
        registerBuiltin("tsi:obsidian", "Obsidian", 0xFFFFFFFF, 8.0f, 15);
        registerBuiltin("tsi:bedrock", "Bedrock", 0xFFFFFFFF, 100f, 3);

        // Expanded natural blocks, fluids, ores and dimension materials.
        registerFluid("tsi:lava", "Lava", 0xFF6A20FF, 100f, 16);
        registerBuiltin("tsi:gravel", "Gravel", 0xFF969696, 0.6f, 17);
        registerBuiltin("tsi:sandstone", "Sandstone", 0xFFE0C17B, 0.8f, 4);
        registerBuiltin("tsi:snow", "Snow", 0xFFEAF4FF, 0.2f, 18);
        registerBuiltin("tsi:ice", "Ice", 0xFF9EDBFF, 0.5f, 19);
        registerBuiltin("tsi:cactus", "Cactus", 0xFF3D8A43, 0.4f, 20);
        registerBuiltin("tsi:mud", "Mud", 0xFF67513C, 0.5f, 2);
        registerBuiltin("tsi:clay", "Clay", 0xFF9B9E9E, 0.6f, 17);
        registerBuiltin("tsi:deepslate", "Deepslate", 0xFF41464D, 3.5f, 8);
        registerBuiltin("tsi:redstone_ore", "Redstone Ore", 0xFFFFFFFF, 3.0f, 20);
        registerBuiltin("tsi:lapis_ore", "Lapis Ore", 0xFFFFFFFF, 3.0f, 21);
        registerBuiltin("tsi:diamond_ore", "Diamond Ore", 0xFFFFFFFF, 3.0f, 22);
        registerBuiltin("tsi:emerald_ore", "Emerald Ore", 0xFFFFFFFF, 3.0f, 22);
        registerBuiltin("tsi:copper_ore", "Copper Ore", 0xFFFFFFFF, 2.5f, 21);

        // Dimension, utility and redstone building components.
        registerBuiltin("tsi:netherrack", "Netherrack", 0xFF9C453B, 0.4f, 23);
        registerBuiltin("tsi:soul_sand", "Soul Sand", 0xFF806451, 0.5f, 4);
        registerBuiltin("tsi:end_stone", "End Stone", 0xFFE7E2A7, 3.0f, 23);
        registerBuiltin("tsi:quartz_ore", "Quartz Ore", 0xFFFFFFFF, 3.0f, 22);
        registerBuiltin("tsi:glowstone", "Glowstone", 0xFFFFD47A, 0.3f, 16);
        registerBuiltin("tsi:glass", "Glass", 0x88BFE8FF, 0.3f, 19, false, true);
        registerBuiltin("tsi:wheat_crop", "Wheat Crop", 0xFFC8B54A, 0.1f, 20, false, true);
        registerBuiltin("tsi:redstone_block", "Redstone Block", 0xFFB52B25, 5.0f, 20);
        registerBuiltin("tsi:lever", "Lever", 0xFF8A6A4C, 0.5f, 5, false, true);
        registerBuiltin("tsi:stone_button", "Stone Button", 0xFF8A8D90, 0.5f, 8, false, true);
        registerBuiltin("tsi:pressure_plate", "Pressure Plate", 0xFF9A8061, 0.5f, 7, false, true);
        registerBuiltin("tsi:oak_door", "Oak Door", 0xFF8C5D32, 2.0f, 5, false, true);
        registerBuiltin("tsi:chest", "Chest", 0xFF9B6A37, 2.5f, 5);
        registerBuiltin("tsi:furnace", "Furnace", 0xFF777B7F, 3.5f, 8);
        registerBuiltin("tsi:crafting_table", "Crafting Table", 0xFFAE7A45, 2.5f, 7);
        registerBuiltin("tsi:torch", "Torch", 0xFFFFC45C, 0.0f, 16, false, true);
        registerBuiltin("tsi:farmland", "Farmland", 0xFF795536, 0.6f, 2);

        registerBuiltin("tsi:redstone_wire", "Redstone Wire", 0xFF9D2925, 0.1f, 20, false, true);
        registerBuiltin("tsi:nether_portal", "Nether Portal", 0xFF7545A6, 0f, 15, false, true);







        // Populate the renderer-facing numeric registry with every generated block variant.
        for (BlockCatalog.BlockDefinition definition : BlockCatalog.all()) {
            if (byName.containsKey(definition.getId())) continue;
            registerBuiltin(definition.getId(), definition.getDisplayName(), definition.getRgba(),
                    definition.getHardness(), definition.getTextureTile(),
                    definition.isFluid(), definition.isTransparent());
        }
    }

    public int registerModBlock(VoxelModLoader.ModBlock block) {
        if (block == null) throw new IllegalArgumentException("Mod block is required.");
        if (byName.containsKey(block.getId())) {
            throw new IllegalArgumentException("Duplicate block ID: " + block.getId());
        }
        int id = byNumericId.size();
        byNumericId.add(new BlockType(block.getId(), block.getName(),
                block.getColorRgba8888(), block.getHardness(), true, id - 1, 7, false, false));
        byName.put(block.getId(), id);
        moddedBlockCount++;
        return id;
    }

    private void registerBuiltin(String id, String name, int rgba, float hardness, int tile) {
        registerBuiltin(id, name, rgba, hardness, tile, false, false);
    }

    private void registerBuiltin(String id, String name, int rgba, float hardness, int tile,
                                 boolean fluid, boolean transparent) {
        if (byName.containsKey(id)) throw new IllegalArgumentException("Duplicate built-in block ID: " + id);
        int numericId = byNumericId.size();
        byNumericId.add(new BlockType(id, name, rgba, hardness, false, numericId - 1, tile, fluid, transparent));
        byName.put(id, numericId);
    }

    private void registerFluid(String id, String name, int rgba, float hardness, int tile) {
        registerBuiltin(id, name, rgba, hardness, tile, true, true);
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

    public int getBlockCount() { return byNumericId.size() - 1; }

    public List<BlockType> all() {
        List<BlockType> result = new ArrayList<>();
        for (int i = 1; i < byNumericId.size(); i++) result.add(byNumericId.get(i));
        return Collections.unmodifiableList(result);
    }
}
