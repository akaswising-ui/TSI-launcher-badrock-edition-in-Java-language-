package com.tsi.bedrock.sdk;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads TSI Voxel .tmod packages. This is intentionally data-driven:
 * third-party authors can define blocks without compiling or injecting code.
 */
public final class VoxelModLoader {
    private static final int MAX_JSON_BYTES = 1024 * 1024;
    private static final long MAX_ARCHIVE_BYTES = 8L * 1024L * 1024L;
    private static final int MAX_ARCHIVE_ENTRIES = 512;

    private VoxelModLoader() { }

    public static final class ModBlock {
        private final String id;
        private final String name;
        private final int colorRgba8888;
        private final float hardness;

        private ModBlock(String id, String name, int colorRgba8888, float hardness) {
            this.id = id;
            this.name = name;
            this.colorRgba8888 = colorRgba8888;
            this.hardness = hardness;
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public int getColorRgba8888() { return colorRgba8888; }
        public float getHardness() { return hardness; }
    }

    public static final class ModDefinition {
        private final String id;
        private final String name;
        private final String version;
        private final List<ModBlock> blocks;

        private ModDefinition(String id, String name, String version, List<ModBlock> blocks) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.blocks = Collections.unmodifiableList(new ArrayList<>(blocks));
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public String getVersion() { return version; }
        public List<ModBlock> getBlocks() { return blocks; }
    }

    public static ModDefinition inspect(InputStream input, String fileName) throws IOException {
        if (input == null) throw new IOException("No mod input stream was provided.");
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".tmod")) {
            throw new IOException("Expected a .tmod archive.");
        }

        byte[] manifestBytes = null;
        byte[] blocksBytes = null;
        long total = 0;
        int entryCount = 0;

        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ARCHIVE_ENTRIES) {
                    throw new IOException("Mod archive contains more than 512 ZIP entries.");
                }
                if (entry.isDirectory()) {
                    zip.closeEntry();
                    continue;
                }
                String entryName = entry.getName();
                if ("mod.json".equals(entryName)) {
                    if (manifestBytes != null) throw new IOException("Mod archive contains duplicate mod.json entries.");
                    manifestBytes = readBounded(zip, MAX_JSON_BYTES, "mod.json");
                    total += manifestBytes.length;
                } else if ("blocks.json".equals(entryName)) {
                    if (blocksBytes != null) throw new IOException("Mod archive contains duplicate blocks.json entries.");
                    blocksBytes = readBounded(zip, MAX_JSON_BYTES, "blocks.json");
                    total += blocksBytes.length;
                } else {
                    total += drainBounded(zip, MAX_ARCHIVE_BYTES - total);
                }
                if (total > MAX_ARCHIVE_BYTES) throw new IOException("Mod archive exceeds 8 MiB.");
                zip.closeEntry();
            }
        }

        if (manifestBytes == null) throw new IOException("mod.json is missing from the archive root.");
        if (blocksBytes == null) blocksBytes = "{\"blocks\":[]}".getBytes(StandardCharsets.UTF_8);

        JsonObject manifest = parseObject(manifestBytes, "mod.json");
        String id = requiredString(manifest, "id", "mod.json");
        String name = requiredString(manifest, "name", "mod.json");
        String version = requiredString(manifest, "version", "mod.json");
        if (!id.matches("[a-z0-9][a-z0-9._-]{0,63}")) {
            throw new IOException("Mod ID must use lowercase letters, digits, dot, underscore or hyphen.");
        }
        if (name.length() > 64) throw new IOException("Mod name must be 64 characters or less.");
        if (!version.matches("[0-9]+\\.[0-9]+\\.[0-9]+")) {
            throw new IOException("Mod version must use MAJOR.MINOR.PATCH.");
        }

        JsonObject blockRoot = parseObject(blocksBytes, "blocks.json");
        JsonElement blockElement = blockRoot.get("blocks");
        if (blockElement == null || !blockElement.isJsonArray()) {
            throw new IOException("blocks.json must contain a 'blocks' array.");
        }

        JsonArray blockArray = blockElement.getAsJsonArray();
        if (blockArray.size() > 128) throw new IOException("A mod may define at most 128 blocks.");
        List<ModBlock> blocks = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();

        for (JsonElement element : blockArray) {
            if (!element.isJsonObject()) throw new IOException("Each block definition must be a JSON object.");
            JsonObject object = element.getAsJsonObject();
            String blockId = requiredString(object, "id", "block");
            String blockName = requiredString(object, "name", "block");
            String color = requiredString(object, "color", "block");
            if (!blockId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IOException("Block ID must be namespaced, for example example:ruby_ore.");
            }
            if (!seen.add(blockId)) throw new IOException("Duplicate block ID inside mod: " + blockId);
            if (blockName.length() > 48) throw new IOException("Block name must be 48 characters or less.");
            if (!color.matches("#[0-9A-Fa-f]{6}")) {
                throw new IOException("Block color must be a hex RGB value such as #C83F62.");
            }

            float hardness = 1.0f;
            if (object.has("hardness")) {
                try {
                    hardness = object.get("hardness").getAsFloat();
                } catch (RuntimeException error) {
                    throw new IOException("Block hardness must be a number.", error);
                }
            }
            if (Float.isNaN(hardness) || Float.isInfinite(hardness)
                    || hardness < 0.1f || hardness > 100f) {
                throw new IOException("Block hardness must be between 0.1 and 100.");
            }

            int rgb = Integer.parseInt(color.substring(1), 16);
            int rgba = (rgb << 8) | 0xFF;
            blocks.add(new ModBlock(blockId, blockName, rgba, hardness));
        }

        return new ModDefinition(id, name, version, blocks);
    }

    private static JsonObject parseObject(byte[] bytes, String label) throws IOException {
        try {
            JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) throw new IOException(label + " must contain a JSON object.");
            return root.getAsJsonObject();
        } catch (com.google.gson.JsonParseException error) {
            throw new IOException(label + " is not valid JSON: " + error.getMessage(), error);
        }
    }

    private static String requiredString(JsonObject object, String key, String context) throws IOException {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IOException(context + " requires a string field '" + key + "'.");
        }
        String result = value.getAsString().trim();
        if (result.isEmpty()) throw new IOException(context + " field '" + key + "' cannot be empty.");
        return result;
    }

    private static byte[] readBounded(InputStream input, int max, String label) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        int total = 0;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > max) throw new IOException(label + " exceeds the 1 MiB safety limit.");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private static long drainBounded(InputStream input, long remaining) throws IOException {
        byte[] buffer = new byte[8192];
        int count;
        long total = 0;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > remaining) throw new IOException("Mod archive exceeds the 8 MiB safety limit.");
        }
        return total;
    }
}
