package com.tsi.bedrock.sdk;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Portable Java utilities for the TSI Bedrock add-on toolkit. */
public final class BedrockToolkit {
    private BedrockToolkit() { }

    public static final class PackSummary {
        private final String name;
        private final String description;
        private final String headerUuid;
        private final int[] version;
        private final List<String> moduleTypes;

        private PackSummary(String name, String description, String headerUuid,
                            int[] version, List<String> moduleTypes) {
            this.name = name;
            this.description = description;
            this.headerUuid = headerUuid;
            this.version = version.clone();
            this.moduleTypes = Collections.unmodifiableList(new ArrayList<>(moduleTypes));
        }
        public String getName() { return name; }
        public String getDescription() { return description; }
        public String getHeaderUuid() { return headerUuid; }
        public int[] getVersion() { return version.clone(); }
        public List<String> getModuleTypes() { return moduleTypes; }
        public String getVersionString() { return version[0] + "." + version[1] + "." + version[2]; }
    }

    public static final class PackageSummary {
        private final String fileName;
        private final String extension;
        private final List<PackSummary> packs;

        private PackageSummary(String fileName, String extension, List<PackSummary> packs) {
            this.fileName = fileName;
            this.extension = extension;
            this.packs = Collections.unmodifiableList(new ArrayList<>(packs));
        }
        public String getFileName() { return fileName; }
        public String getExtension() { return extension; }
        public List<PackSummary> getPacks() { return packs; }

        public String toDisplayText() {
            StringBuilder text = new StringBuilder();
            text.append("File: ").append(fileName).append('\n');
            text.append("Type: .").append(extension).append('\n');
            text.append("Packs found: ").append(packs.size());
            for (int index = 0; index < packs.size(); index++) {
                PackSummary pack = packs.get(index);
                text.append("\n\n").append(index + 1).append(". ").append(pack.getName());
                text.append("\nVersion: ").append(pack.getVersionString());
                text.append("\nModules: ").append(String.join(", ", pack.getModuleTypes()));
                text.append("\nUUID: ").append(pack.getHeaderUuid());
                if (pack.getDescription() != null && !pack.getDescription().isEmpty()) {
                    text.append("\nDescription: ").append(pack.getDescription());
                }
            }
            return text.toString();
        }
    }

    /** Read-only archive inspector. No archive entries are extracted to disk. */
    public static final class AddonArchiveInspector {
        private static final long MAX_ARCHIVE_BYTES = 256L * 1024L * 1024L;
        private static final int MAX_MANIFEST_BYTES = 2 * 1024 * 1024;
        private static final int MAX_NESTED_PACK_BYTES = 128 * 1024 * 1024;

        private AddonArchiveInspector() { }

        public static PackageSummary inspect(InputStream source, String fileName) throws IOException {
            if (source == null) throw new IOException("No file stream was provided.");
            String safeName = fileName == null ? "unnamed-package" : fileName;
            String extension = extensionOf(safeName);
            if (!"mcpack".equals(extension) && !"mcaddon".equals(extension)) {
                throw new IOException("Unsupported file. Choose a .mcpack or .mcaddon file.");
            }

            List<PackSummary> packs = new ArrayList<>();
            long totalBytes = 0L;
            try (ZipInputStream zip = new ZipInputStream(source)) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    String entryName = entry.getName() == null ? "" : entry.getName();
                    String lowerName = entryName.toLowerCase(Locale.ROOT);
                    if (entry.isDirectory()) {
                        zip.closeEntry();
                        continue;
                    }

                    if ("manifest.json".equalsIgnoreCase(entryName)) {
                        byte[] manifest = readBounded(zip, MAX_MANIFEST_BYTES, "manifest.json");
                        totalBytes += manifest.length;
                        ensureLimit(totalBytes, MAX_ARCHIVE_BYTES, "archive");
                        packs.add(parseManifest(manifest));
                    } else if ("mcaddon".equals(extension) && lowerName.endsWith(".mcpack")) {
                        byte[] nested = readBounded(zip, MAX_NESTED_PACK_BYTES, "nested .mcpack");
                        totalBytes += nested.length;
                        ensureLimit(totalBytes, MAX_ARCHIVE_BYTES, "archive");
                        PackSummary found = inspectNestedPack(nested);
                        if (found != null) packs.add(found);
                    } else {
                        totalBytes += drainBounded(zip, MAX_ARCHIVE_BYTES - totalBytes);
                        ensureLimit(totalBytes, MAX_ARCHIVE_BYTES, "archive");
                    }
                    zip.closeEntry();
                }
            }

            if (packs.isEmpty()) {
                if ("mcpack".equals(extension)) {
                    throw new IOException("manifest.json was not found at the root of this .mcpack file.");
                }
                throw new IOException("No readable pack manifest was found in this .mcaddon bundle.");
            }
            return new PackageSummary(safeName, extension, packs);
        }

        private static PackSummary inspectNestedPack(byte[] bytes) throws IOException {
            long totalBytes = 0L;
            try (ZipInputStream nested = new ZipInputStream(new ByteArrayInputStream(bytes))) {
                ZipEntry entry;
                while ((entry = nested.getNextEntry()) != null) {
                    if (entry.isDirectory()) {
                        nested.closeEntry();
                        continue;
                    }
                    if ("manifest.json".equalsIgnoreCase(entry.getName())) {
                        byte[] manifest = readBounded(nested, MAX_MANIFEST_BYTES, "nested manifest.json");
                        totalBytes += manifest.length;
                        ensureLimit(totalBytes, MAX_NESTED_PACK_BYTES, "nested pack");
                        return parseManifest(manifest);
                    }
                    totalBytes += drainBounded(nested, MAX_NESTED_PACK_BYTES - totalBytes);
                    ensureLimit(totalBytes, MAX_NESTED_PACK_BYTES, "nested pack");
                    nested.closeEntry();
                }
            }
            return null;
        }

        private static PackSummary parseManifest(byte[] bytes) throws IOException {
            try {
                JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonObject header = requiredObject(root, "header");
                String name = requiredString(header, "name");
                String uuid = requiredString(header, "uuid");
                validateUuid(uuid, "header");
                int[] version = requiredVersion(header, "version");

                JsonArray modules = requiredArray(root, "modules");
                if (modules.size() == 0) throw new IOException("The manifest must contain at least one module.");

                List<String> moduleTypes = new ArrayList<>();
                for (JsonElement element : modules) {
                    if (!element.isJsonObject()) throw new IOException("A module is not a JSON object.");
                    JsonObject module = element.getAsJsonObject();
                    validateUuid(requiredString(module, "uuid"), "module");
                    requiredVersion(module, "version");
                    moduleTypes.add(requiredString(module, "type"));
                }
                String description = header.has("description") && !header.get("description").isJsonNull()
                        ? header.get("description").getAsString() : null;
                return new PackSummary(name, description, uuid, version, moduleTypes);
            } catch (com.google.gson.JsonParseException | IllegalStateException error) {
                throw new IOException("The add-on manifest JSON is invalid: " + error.getMessage(), error);
            }
        }

        private static JsonObject requiredObject(JsonObject object, String key) throws IOException {
            JsonElement value = object.get(key);
            if (value == null || !value.isJsonObject()) throw new IOException("Missing valid '" + key + "' object.");
            return value.getAsJsonObject();
        }
        private static JsonArray requiredArray(JsonObject object, String key) throws IOException {
            JsonElement value = object.get(key);
            if (value == null || !value.isJsonArray()) throw new IOException("Missing valid '" + key + "' array.");
            return value.getAsJsonArray();
        }
        private static String requiredString(JsonObject object, String key) throws IOException {
            JsonElement value = object.get(key);
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                throw new IOException("Manifest field '" + key + "' must be a string.");
            }
            String result = value.getAsString().trim();
            if (result.isEmpty()) throw new IOException("Manifest field '" + key + "' cannot be empty.");
            return result;
        }
        private static int[] requiredVersion(JsonObject object, String key) throws IOException {
            JsonArray array = requiredArray(object, key);
            if (array.size() != 3) throw new IOException("Versions must contain exactly three non-negative integers.");
            int[] result = new int[3];
            for (int index = 0; index < 3; index++) {
                JsonElement part = array.get(index);
                if (!part.isJsonPrimitive() || !part.getAsJsonPrimitive().isNumber()) {
                    throw new IOException("Versions must contain exactly three non-negative integers.");
                }
                double number = part.getAsDouble();
                long value = part.getAsLong();
                if (number != value || value < 0L || value > Integer.MAX_VALUE) {
                    throw new IOException("Manifest version values must be non-negative integers.");
                }
                result[index] = (int) value;
            }
            return result;
        }
        private static void validateUuid(String value, String kind) throws IOException {
            try {
                UUID.fromString(value);
            } catch (IllegalArgumentException error) {
                throw new IOException("The " + kind + " UUID is invalid.", error);
            }
        }
        private static byte[] readBounded(InputStream input, int max, String label) throws IOException {
            ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(max, 8192));
            byte[] buffer = new byte[8192];
            int count;
            int total = 0;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > max) throw new IOException(label + " exceeds the safety limit.");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
        private static long drainBounded(InputStream input, long budget) throws IOException {
            byte[] buffer = new byte[8192];
            int count;
            long total = 0L;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > budget) throw new IOException("The archive exceeds its uncompressed size limit.");
            }
            return total;
        }
        private static void ensureLimit(long size, long max, String label) throws IOException {
            if (size > max) throw new IOException("The " + label + " exceeds its uncompressed size limit.");
        }
        private static String extensionOf(String name) {
            int dot = name.lastIndexOf('.');
            return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
    }

    /** Writes basic .mcpack and .mcaddon starter projects. */
    public static final class PackProjectGenerator {
        public enum PackType { BEHAVIOR, RESOURCE }
        private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

        private PackProjectGenerator() { }

        public static void writeStarterPack(OutputStream destination, PackType type) throws IOException {
            if (type == null) throw new IllegalArgumentException("Pack type is required.");
            try (ZipOutputStream zip = new ZipOutputStream(destination)) {
                writePackEntries(zip, type);
            }
        }
        public static void writeStarterAddon(OutputStream destination) throws IOException {
            byte[] behavior = createPackBytes(PackType.BEHAVIOR);
            byte[] resource = createPackBytes(PackType.RESOURCE);
            try (ZipOutputStream addon = new ZipOutputStream(destination)) {
                writeBytes(addon, "TSI-Starter-Behavior.mcpack", behavior);
                writeBytes(addon, "TSI-Starter-Resources.mcpack", resource);
            }
        }
        private static byte[] createPackBytes(PackType type) throws IOException {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(output)) {
                writePackEntries(zip, type);
            }
            return output.toByteArray();
        }
        private static void writePackEntries(ZipOutputStream zip, PackType type) throws IOException {
            boolean behavior = type == PackType.BEHAVIOR;
            String name = behavior ? "TSI Starter Behavior Pack" : "TSI Starter Resource Pack";
            String description = behavior
                    ? "A starter Bedrock behavior pack generated by TSI's Java toolkit."
                    : "A starter Bedrock resource pack generated by TSI's Java toolkit.";
            writeText(zip, "manifest.json", GSON.toJson(createManifest(name, description,
                    behavior ? "data" : "resources")));
            if (behavior) {
                writeText(zip, "functions/hello.mcfunction", "say Hello from your TSI Bedrock behavior pack!\n");
                writeText(zip, "README.txt", "Edit manifest.json and the files under functions/.\n"
                        + "Add Bedrock JSON definitions and supported scripts.\n");
            } else {
                JsonArray languages = new JsonArray();
                languages.add("en_US");
                writeText(zip, "texts/languages.json", GSON.toJson(languages));
                writeText(zip, "texts/en_US.lang", "pack.name=TSI Starter Resource Pack\n"
                        + "pack.description=Edit this resource pack and add your assets.\n");
                writeText(zip, "README.txt", "Add textures, sounds, models, animations, and language files here.\n");
            }
        }
        private static JsonObject createManifest(String name, String description, String moduleType) {
            JsonObject root = new JsonObject();
            root.addProperty("format_version", 2);
            JsonObject header = new JsonObject();
            header.addProperty("name", name);
            header.addProperty("description", description);
            header.addProperty("uuid", UUID.randomUUID().toString());
            header.add("version", versionArray());
            JsonArray engine = new JsonArray();
            engine.add(1); engine.add(20); engine.add(0);
            header.add("min_engine_version", engine);
            root.add("header", header);
            JsonObject module = new JsonObject();
            module.addProperty("type", moduleType);
            module.addProperty("uuid", UUID.randomUUID().toString());
            module.add("version", versionArray());
            JsonArray modules = new JsonArray();
            modules.add(module);
            root.add("modules", modules);
            return root;
        }
        private static JsonArray versionArray() {
            JsonArray version = new JsonArray();
            version.add(1); version.add(0); version.add(0);
            return version;
        }
        private static void writeText(ZipOutputStream zip, String path, String content) throws IOException {
            writeBytes(zip, path, content.getBytes(StandardCharsets.UTF_8));
        }
        private static void writeBytes(ZipOutputStream zip, String path, byte[] bytes) throws IOException {
            zip.putNextEntry(new ZipEntry(path));
            zip.write(bytes);
            zip.closeEntry();
        }
    }

    /** A bounded unsigned 32-bit VarInt primitive; not a complete network client. */
    public static final class BedrockVarInt {
        private static final long MAX_VALUE = 0xFFFF_FFFFL;
        private BedrockVarInt() { }

        public static byte[] encodeUnsigned(long value) {
            if (value < 0L || value > MAX_VALUE) {
                throw new IllegalArgumentException("Value must fit an unsigned 32-bit integer.");
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream(5);
            long remaining = value;
            while ((remaining & ~0x7FL) != 0L) {
                output.write((int) ((remaining & 0x7F) | 0x80));
                remaining >>>= 7;
            }
            output.write((int) remaining);
            return output.toByteArray();
        }

        public static DecodeResult decodeUnsigned(byte[] input, int offset) throws IOException {
            if (input == null || offset < 0 || offset > input.length) throw new IOException("Invalid VarInt input.");
            long result = 0L;
            for (int index = 0; index < 5; index++) {
                int position = offset + index;
                if (position >= input.length) throw new IOException("Truncated VarInt.");
                int value = input[position] & 0xFF;
                if (index == 4 && (value & 0xF0) != 0) throw new IOException("VarInt overflow.");
                result |= (long) (value & 0x7F) << (index * 7);
                if ((value & 0x80) == 0) return new DecodeResult(result, index + 1);
            }
            throw new IOException("VarInt is longer than five bytes.");
        }

        public static final class DecodeResult {
            private final long value;
            private final int bytesRead;
            private DecodeResult(long value, int bytesRead) {
                this.value = value;
                this.bytesRead = bytesRead;
            }
            public long getValue() { return value; }
            public int getBytesRead() { return bytesRead; }
        }
    }
}
