package com.tsi.bedrock.sdk;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Exports the real runtime registries so the HD pack generator cannot drift
 * away from the blocks, items, mobs and biomes shipped by this source tree.
 */
public final class HdContentPackManifest {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private HdContentPackManifest() { }

    public static void main(String[] args) throws Exception {
        if (args.length != 1 || args[0] == null || args[0].trim().isEmpty()) {
            throw new IllegalArgumentException("Output manifest path is required.");
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("formatVersion", 1);
        root.put("gameVersion", "0.6.6");

        List<Map<String, Object>> blocks = new ArrayList<>();
        for (BlockCatalog.BlockDefinition block : BlockCatalog.all()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", block.getId());
            entry.put("name", block.getDisplayName());
            entry.put("category", block.getCategory().name());
            entry.put("rgba", String.format(java.util.Locale.ROOT, "%08X", block.getRgba()));
            entry.put("fluid", block.isFluid());
            entry.put("transparent", block.isTransparent());
            blocks.add(entry);
        }
        root.put("blocks", blocks);

        List<Map<String, Object>> items = new ArrayList<>();
        for (ItemCatalog.ItemDefinition item : ItemCatalog.standard().all()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", item.getId());
            entry.put("name", item.getDisplayName());
            entry.put("category", item.getCategory().name());
            items.add(entry);
        }
        root.put("items", items);

        List<Map<String, Object>> entities = new ArrayList<>();
        for (CreatureSystems.Definition creature : CreatureSystems.allDefinitions()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", creature.getKind().name().toLowerCase(java.util.Locale.ROOT));
            entry.put("name", pretty(creature.getKind().name()));
            entry.put("temperament", creature.getTemperament().name());
            entry.put("health", creature.getMaxHealth());
            entities.add(entry);
        }
        root.put("entities", entities);

        List<String> biomes = new ArrayList<>();
        for (WorldSystems.Biome biome : WorldSystems.Biome.values()) {
            biomes.add(biome.name().toLowerCase(java.util.Locale.ROOT));
        }
        root.put("biomes", biomes);

        Path output = Paths.get(args[0]).toAbsolutePath();
        File parent = output.getParent().toFile();
        if (!parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create manifest output directory.");
        }
        Files.write(output, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        System.out.println("HD content manifest exported: blocks=" + blocks.size()
                + ", items=" + items.size() + ", entities=" + entities.size()
                + ", biomes=" + biomes.size() + ", path=" + output);
    }

    private static String pretty(String value) {
        String[] words = value.toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (result.length() > 0) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }
}
