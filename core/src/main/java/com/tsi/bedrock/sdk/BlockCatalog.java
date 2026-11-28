package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data-driven, original block catalogue. Variant families are expanded into
 * stable namespaced IDs so block registries, saves and resource packs can
 * address each block independently.
 */
public final class BlockCatalog {
    public enum Category {
        NATURAL, WOOD, ORE, BUILDING, DECORATION, REDSTONE, FUNCTIONAL,
        FLUID, CROP, NETHER, END, COLORED
    }

    public static final class BlockDefinition {
        private final String id;
        private final String displayName;
        private final Category category;
        private final int rgba;
        private final float hardness;
        private final int textureTile;
        private final boolean fluid;
        private final boolean transparent;

        private BlockDefinition(String id, String displayName, Category category,
                                int rgba, float hardness, int textureTile,
                                boolean fluid, boolean transparent) {
            this.id=id; this.displayName=displayName; this.category=category;
            this.rgba=rgba; this.hardness=hardness; this.textureTile=textureTile;
            this.fluid=fluid; this.transparent=transparent;
        }
        public String getId() { return id; }
        public String getDisplayName() { return displayName; }
        public Category getCategory() { return category; }
        public int getRgba() { return rgba; }
        public float getHardness() { return hardness; }
        public int getTextureTile() { return textureTile; }
        public boolean isFluid() { return fluid; }
        public boolean isTransparent() { return transparent; }
    }

    private static final List<BlockDefinition> ALL=createAll();
    private static final Map<String,BlockDefinition> BY_ID=index(ALL);
    private BlockCatalog() { }

    public static List<BlockDefinition> all() { return ALL; }
    public static BlockDefinition get(String id) { return BY_ID.get(id); }
    public static int size() { return ALL.size(); }

    private static List<BlockDefinition> createAll() {
        Map<String,BlockDefinition> blocks=new LinkedHashMap<>();
        addMany(blocks,Category.NATURAL,0xFF777777,1.0f,3,
                "stone","dirt","coarse_dirt","rooted_dirt","grass_block","podzol","mycelium",
                "sand","red_sand","gravel","clay","mud","packed_mud","terracotta","snow","snow_block",
                "stone_bricks","mossy_stone_bricks","purpur","red_sandstone","prismarine_bricks","nether_quartz_block","quartz_block",
                "ice","packed_ice","blue_ice","moss_block","moss_carpet","dripstone_block",
                "pointed_dripstone","calcite","tuff","smooth_basalt","bedrock","cobblestone",
                "mossy_cobblestone","andesite","diorite","granite","polished_andesite",
                "polished_diorite","polished_granite","deepslate","cobbled_deepslate",
                "polished_deepslate","tuff_bricks","mud_bricks","obsidian","crying_obsidian",
                "netherrack","soul_sand","soul_soil","basalt","blackstone","end_stone",
                "purpur_block","prismarine","dark_prismarine","sea_lantern","magma_block",
                "mushroom_stem","brown_mushroom_block","red_mushroom_block","nether_wart_block",
                "warped_wart_block","shroomlight","ancient_debris","bone_block","hay_block",
                "sponge","wet_sponge","melon","pumpkin","carved_pumpkin","jack_o_lantern",
                "amethyst_block","budding_amethyst","sculk","sculk_catalyst","sculk_shrieker",
                "sculk_sensor","reinforced_deepslate","furnace","blast_furnace","smoker",
                "crafting_table","stonecutter","cartography_table","fletching_table",
                "smithing_table","loom","composter","barrel","chest","ender_chest",
                "trapped_chest","bookshelf","chiseled_bookshelf","lectern","jukebox",
                "note_block","beacon","conduit","bell","anvil","chipped_anvil","damaged_anvil",
                "enchanting_table","brewing_stand","cauldron","hopper","dispenser","dropper",
                "observer","piston","sticky_piston","target","tnt","daylight_detector",
                "lightning_rod","lodestone","respawn_anchor","end_portal_frame","end_gateway",
                "decorated_pot","crafter","trial_spawner","vault");

        addMany(blocks,Category.ORE,0xFF737373,3.0f,11,
                "coal_ore","deepslate_coal_ore","iron_ore","deepslate_iron_ore",
                "raw_iron_block","gold_ore","deepslate_gold_ore","nether_gold_ore",
                "raw_gold_block","copper_ore","deepslate_copper_ore","raw_copper_block",
                "lapis_ore","deepslate_lapis_ore","redstone_ore","deepslate_redstone_ore",
                "diamond_ore","deepslate_diamond_ore","emerald_ore","deepslate_emerald_ore",
                "nether_quartz_ore","netherite_block","iron_block","gold_block",
                "copper_block","exposed_copper","weathered_copper","oxidized_copper",
                "waxed_copper_block","lapis_block","redstone_block","diamond_block","emerald_block");

        addMany(blocks,Category.NETHER,0xFF9A4A3D,0.4f,23,
                "crimson_nylium","warped_nylium","crimson_fungus","warped_fungus",
                "crimson_roots","warped_roots","nether_bricks","red_nether_bricks",
                "cracked_nether_bricks","chiseled_nether_bricks","nether_brick_fence",
                "nether_brick_stairs","nether_brick_slab","nether_brick_wall",
                "polished_blackstone","polished_blackstone_bricks","cracked_polished_blackstone_bricks",
                "gilded_blackstone","blackstone_wall","blackstone_stairs","blackstone_slab",
                "basalt","polished_basalt","smooth_basalt","glowstone","crying_obsidian",
                "ancient_debris","nether_portal","respawn_anchor","lodestone");

        addMany(blocks,Category.END,0xFFE7E2A7,3.0f,23,
                "end_stone_bricks","end_rod","chorus_plant","chorus_flower",
                "purpur_pillar","purpur_stairs","purpur_slab","end_portal","end_gateway");

        String[] woods={"oak","spruce","birch","jungle","acacia","dark_oak","mangrove",
                "cherry","bamboo","crimson","warped","pale_oak"};
        String[] woodForms={"log","wood","stripped_log","stripped_wood","planks","stairs",
                "slab","fence","fence_gate","door","trapdoor","pressure_plate","button",
                "sign","hanging_sign","leaves","sapling","ladder"};
        for(int w=0;w<woods.length;w++) for(String form:woodForms) {
            add(blocks,woods[w]+"_"+form,pretty(woods[w]+" "+form),Category.WOOD,
                    woodColor(w),2.0f,w%24,false,form.equals("leaves"));
        }

        String[] colors={"white","orange","magenta","light_blue","yellow","lime","pink","gray",
                "light_gray","cyan","purple","blue","brown","green","red","black"};
        int[] rgba={0xFFEDEDEB,0xFFE88B35,0xFFB84AB8,0xFF5A9FD2,0xFFE6D447,0xFF82B936,
                0xFFE48FAF,0xFF55585B,0xFF9B9B97,0xFF369D9B,0xFF9A4AC2,0xFF3C55AE,
                0xFF79543B,0xFF5B7738,0xFFB33A36,0xFF252528};
        String[] colorForms={"wool","carpet","stained_glass","stained_glass_pane",
                "concrete","concrete_powder","terracotta","glazed_terracotta",
                "bed","banner","candle","shulker_box"};
        for(int c=0;c<colors.length;c++) for(String form:colorForms) {
            add(blocks,colors[c]+"_"+form,pretty(colors[c]+" "+form),Category.COLORED,
                    rgba[c],0.8f,(c+form.length())%24,form.contains("glass"),form.contains("glass"));
        }

        String[] stoneFamilies={"stone","cobblestone","mossy_cobblestone","stone_bricks",
                "mossy_stone_bricks","granite","diorite","andesite","deepslate","cobbled_deepslate",
                "polished_deepslate","tuff","calcite","sandstone","red_sandstone","prismarine",
                "blackstone","end_stone","nether_bricks","quartz","purpur"};
        String[] stoneForms={"stairs","slab","wall","polished","chiseled","cracked","bricks","pillar"};
        for(int i=0;i<stoneFamilies.length;i++) for(String form:stoneForms) {
            add(blocks,stoneFamilies[i]+"_"+form,pretty(stoneFamilies[i]+" "+form),
                    Category.BUILDING,stoneColor(i),1.5f,(i+form.length())%24,false,false);
        }

        addMany(blocks,Category.REDSTONE,0xFF9D2925,0.1f,20,
                "redstone_wire","redstone_torch","redstone_wall_torch","redstone_lamp",
                "repeater","comparator","lever","stone_button","polished_blackstone_button",
                "stone_pressure_plate","oak_pressure_plate","heavy_weighted_pressure_plate",
                "light_weighted_pressure_plate","piston","sticky_piston","observer","target",
                "dispenser","dropper","hopper","tnt","daylight_detector","tripwire_hook",
                "tripwire","sculk_sensor","calibrated_sculk_sensor","crafter",
                "iron_door","iron_trapdoor","oak_door","oak_trapdoor","fence_gate",
                "copper_bulb","exposed_copper_bulb","weathered_copper_bulb","oxidized_copper_bulb",
                "waxed_copper_bulb","redstone_block","tnt_minecart_rail","activator_rail",
                "detector_rail","powered_rail","rail","target_block","redstone_ore",
                "deepslate_redstone_ore","lightning_rod","bell");

        addMany(blocks,Category.CROP,0xFF75A84B,0.1f,20,
                "wheat_crop","carrots","potatoes","beetroots","melon_stem","pumpkin_stem",
                "sugar_cane","cactus","bamboo","sweet_berry_bush","glow_berries",
                "cocoa","nether_wart","torchflower_crop","pitcher_crop","moss_carpet",
                "pink_petals","big_dripleaf","small_dripleaf","sea_pickle","kelp",
                "seagrass","tall_seagrass","lily_pad","vine","weeping_vines",
                "twisting_vines","cave_vines","dead_bush","fern","large_fern",
                "short_grass","tall_grass","dandelion","poppy","blue_orchid",
                "allium","azure_bluet","tulip","oxeye_daisy","cornflower","lily_of_the_valley",
                "sunflower","lilac","rose_bush","peony","torchflower","pitcher_plant");

        addMany(blocks,Category.DECORATION,0xFFB7B1A2,0.5f,19,
                "glass","glass_pane","tinted_glass","bookshelf","chiseled_bookshelf",
                "lantern","soul_lantern","torch","soul_torch","campfire","soul_campfire",
                "chain","iron_bars","cobweb","ladder","scaffolding","flower_pot",
                "item_frame","glow_item_frame","painting","armor_stand","banner",
                "end_rod","sea_lantern","shroomlight","frogspawn","honeycomb_block",
                "honey_block","slime_block","decorated_pot","sniffer_egg","turtle_egg",
                "dragon_egg","respawn_anchor","bell","conduit","amethyst_cluster",
                "small_amethyst_bud","medium_amethyst_bud","large_amethyst_bud",
                "lightning_rod","suspicious_sand","suspicious_gravel","pointed_dripstone",
                "sculk_vein","sculk_sensor","sculk_shrieker","reinforced_deepslate",
                "trial_spawner","vault","heavy_core","ominous_trial_key","trial_key",
                "copper_grate","exposed_copper_grate","weathered_copper_grate","oxidized_copper_grate",
                "waxed_copper_grate","copper_door","copper_trapdoor","copper_bulb");

        // Additional workstation, storage, transport and utility blocks.
        String[] utilities={"furnace","blast_furnace","smoker","crafting_table","smithing_table",
                "cartography_table","fletching_table","loom","stonecutter","grindstone",
                "anvil","chipped_anvil","damaged_anvil","enchanting_table","brewing_stand",
                "cauldron","composter","barrel","chest","trapped_chest","ender_chest",
                "shulker_box","hopper","dispenser","dropper","jukebox","note_block",
                "beacon","conduit","lectern","bell","respawn_anchor","lodestone",
                "decorated_pot","crafter","turtle_egg","sniffer_egg","beehive",
                "bee_nest","honey_block","slime_block","scaffolding","rail","powered_rail",
                "detector_rail","activator_rail","minecart_track","soul_torch","soul_lantern",
                "lantern","chain","iron_bars","glass_pane","end_rod","candle","cake",
                "bed","white_bed","red_bed","campfire","soul_campfire"};
        addMany(blocks,Category.FUNCTIONAL,0xFF9A8061,2.0f,7,utilities);

        // More common building and decorative families.
        String[] walls={"brick","mud_brick","nether_brick","red_nether_brick","quartz",
                "purpur","prismarine","dark_prismarine","copper","exposed_copper",
                "weathered_copper","oxidized_copper","waxed_copper","deepslate_brick",
                "deepslate_tile","tuff_brick","polished_blackstone_brick","end_stone_brick"};
        String[] extras={"stairs","slab","wall","chiseled","cracked","polished","pillar","tiles"};
        for(int i=0;i<walls.length;i++) for(String form:extras) {
            add(blocks,walls[i]+"_"+form,pretty(walls[i]+" "+form),Category.BUILDING,
                    stoneColor(i+7),1.7f,(i+form.length()+8)%24,false,false);
        }

        // Ore block families and their host-rock variants.
        String[] oreHosts={"stone","deepslate"};
        String[] ores={"coal","iron","copper","gold","redstone","lapis","diamond","emerald"};
        for(String host:oreHosts) for(String ore:ores) {
            String id=host+"_"+ore+"_ore";
            add(blocks,id,pretty(id),Category.ORE,0xFF858585,3f,11,false,false);
        }

        // Farm, ocean, cave and biome-specific blocks.
        addMany(blocks,Category.NATURAL,0xFF537A50,0.5f,6,
                "mangrove_roots","muddy_mangrove_roots","mangrove_propagule","cherry_sapling",
                "terracotta","red_sandstone","stone_bricks","oak_log","oak_planks","birch_log",
                "spruce_log","jungle_log","acacia_log","dark_oak_log","mangrove_log","cherry_log",
                "azalea","flowering_azalea","azalea_leaves","flowering_azalea_leaves",
                "spore_blossom","hanging_roots","rooted_dirt","dripstone_block","pointed_dripstone",
                "lush_cave_moss","moss_block","moss_carpet","glow_lichen","cave_vines",
                "sculk","sculk_vein","sculk_catalyst","sculk_sensor","sculk_shrieker",
                "tube_coral","brain_coral","bubble_coral","fire_coral","horn_coral",
                "dead_tube_coral","dead_brain_coral","dead_bubble_coral","dead_fire_coral",
                "dead_horn_coral","tube_coral_block","brain_coral_block","bubble_coral_block",
                "fire_coral_block","horn_coral_block","sea_lantern","prismarine_bricks",
                "dark_prismarine","sponge","wet_sponge","sea_pickle","conduit",
                "kelp","dried_kelp_block","seagrass","tall_seagrass","lily_pad",
                "blue_ice","packed_ice","frosted_ice","snow_layer","powder_snow",
                "honeycomb_block","honey_block","slime_block","bee_nest","beehive");

        List<BlockDefinition> result=new ArrayList<>(blocks.values());
        return Collections.unmodifiableList(result);
    }

    private static void addMany(Map<String,BlockDefinition> out,Category category,int rgba,
                                float hardness,int tile,String... ids) {
        for(String id:ids) add(out,id,pretty(id),category,rgba,hardness,tile,false,false);
    }

    private static void add(Map<String,BlockDefinition> out,String id,String name,Category category,
                            int rgba,float hardness,int tile,boolean fluid,boolean transparent) {
        String full=id.startsWith("tsi:")?id:"tsi:"+id;
        if(out.containsKey(full)) return;
        out.put(full,new BlockDefinition(full,name,category,rgba,hardness,
                (tile % 24),fluid,transparent));
    }

    private static Map<String,BlockDefinition> index(List<BlockDefinition> definitions) {
        Map<String,BlockDefinition> result=new LinkedHashMap<>();
        for(BlockDefinition definition:definitions) result.put(definition.getId(),definition);
        return Collections.unmodifiableMap(result);
    }

    private static String pretty(String id) {
        String[] words=id.split("[_]");
        StringBuilder result=new StringBuilder();
        for(String word:words) {
            if(word.isEmpty()) continue;
            if(result.length()>0) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }

    private static int woodColor(int index) {
        int[] values={0xFF9A6A3F,0xFF75583C,0xFFD0B88D,0xFF8B5A39,0xFFB36D3F,
                0xFF4E3528,0xFF795744,0xFFD89A9F,0xFFC5A66B,0xFF8B3B33,
                0xFF286C70,0xFFB99B78};
        return values[index%values.length];
    }

    private static int stoneColor(int index) {
        int[] values={0xFF777777,0xFF696969,0xFF71756F,0xFF888888,0xFF757A7D,
                0xFF9A7865,0xFF999999,0xFF898D8F,0xFF52565D,0xFF5A5D63,
                0xFF666B70,0xFF8C8881,0xFFB0AD9F,0xFFD0B77A,0xFFC37D49,
                0xFF61949A,0xFF4E4C4A,0xFFE6E0AA,0xFF7B3029,0xFFE9E0D0,
                0xFFBDA8A4};
        return values[index%values.length];
    }
}
