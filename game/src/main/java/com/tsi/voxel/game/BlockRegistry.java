package com.tsi.voxel.game;

import com.badlogic.gdx.graphics.Color;
import com.tsi.bedrock.sdk.VoxelModLoader;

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

        private BlockType(String id,String name,int rgba,float hardness,boolean modded,int textureTile) {
            this.id=id;
            this.name=name;
            this.color=new Color(rgba);
            this.hardness=hardness;
            this.modded=modded;
            this.textureTile=textureTile;
        }
        public String getId() { return id; }
        public String getName() { return name; }
        public Color getColor() { return color; }
        public float getHardness() { return hardness; }
        public boolean isModded() { return modded; }
        public int getTextureTile(int face) {
            if ("tsi:grass".equals(id)) {
                if (face==2) return 1;
                if (face==3) return 2;
                return 0;
            }
            return textureTile;
        }
    }

    private final List<BlockType> byNumericId=new ArrayList<>();
    private final Map<String,Integer> byName=new LinkedHashMap<>();
    private int moddedBlockCount;

    public BlockRegistry() {
        byNumericId.add(null);
        registerBuiltin("tsi:grass","Grass",0xFFFFFFFF,0.6f,0);
        registerBuiltin("tsi:dirt","Dirt",0xFFFFFFFF,0.5f,2);
        registerBuiltin("tsi:stone","Stone",0xFFFFFFFF,1.5f,3);
        registerBuiltin("tsi:sand","Sand",0xFFFFFFFF,0.5f,4);
        registerBuiltin("tsi:wood","Wood",0xFFFFFFFF,2.0f,5);
        registerBuiltin("tsi:leaves","Leaves",0xFFFFFFFF,0.2f,6);
        registerBuiltin("tsi:planks","Planks",0xFFFFFFFF,2.0f,7);
        registerBuiltin("tsi:cobblestone","Cobblestone",0xFFFFFFFF,2.0f,8);
        registerBuiltin("tsi:water","Water",0xD8EFFFCC,100f,9);
        registerBuiltin("tsi:wool","Wool",0xFFFFFFFF,0.8f,10);
        registerBuiltin("tsi:coal_ore","Coal Ore",0xFFFFFFFF,3.0f,11);
        registerBuiltin("tsi:iron_ore","Iron Ore",0xFFFFFFFF,3.0f,12);
        registerBuiltin("tsi:gold_ore","Gold Ore",0xFFFFFFFF,3.0f,13);
        registerBuiltin("tsi:bricks","Bricks",0xFFFFFFFF,2.0f,14);
        registerBuiltin("tsi:obsidian","Obsidian",0xFFFFFFFF,8.0f,15);
        registerBuiltin("tsi:bedrock","Bedrock",0xFFFFFFFF,100f,3);
    }

    public int registerModBlock(VoxelModLoader.ModBlock block) {
        if (byName.containsKey(block.getId())) {
            throw new IllegalArgumentException("Duplicate block ID: "+block.getId());
        }
        int id=byNumericId.size();
        byNumericId.add(new BlockType(block.getId(),block.getName(),
                block.getColorRgba8888(),block.getHardness(),true,7));
        byName.put(block.getId(),id);
        moddedBlockCount++;
        return id;
    }

    private void registerBuiltin(String id,String name,int rgba,float hardness,int tile) {
        int numericId=byNumericId.size();
        byNumericId.add(new BlockType(id,name,rgba,hardness,false,tile));
        byName.put(id,numericId);
    }

    public BlockType get(int numericId) {
        if (numericId<=0||numericId>=byNumericId.size()) return null;
        return byNumericId.get(numericId);
    }
    public int getNumericId(String id) {
        Integer result=byName.get(id);
        return result==null?0:result;
    }
    public int getModdedBlockCount() { return moddedBlockCount; }
    public List<BlockType> all() {
        List<BlockType> result=new ArrayList<>();
        for (int i=1;i<byNumericId.size();i++) result.add(byNumericId.get(i));
        return Collections.unmodifiableList(result);
    }
}
