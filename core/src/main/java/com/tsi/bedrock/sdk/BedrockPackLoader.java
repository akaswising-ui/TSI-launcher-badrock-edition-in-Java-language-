package com.tsi.bedrock.sdk;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Safe, data-only inspector for Bedrock .mcpack and .mcaddon archives.
 * It validates package manifests and catalogs JSON/resources without executing scripts.
 */
public final class BedrockPackLoader {
    private static final long MAX_ARCHIVE_BYTES=32L*1024L*1024L;
    private static final long MAX_UNCOMPRESSED_BYTES=128L*1024L*1024L;
    private static final int MAX_ENTRIES=4096;
    private static final int MAX_MANIFEST_BYTES=1024*1024;

    private BedrockPackLoader() { }

    public enum PackType { RESOURCE, BEHAVIOR, SCRIPT, WORLD_TEMPLATE, UNKNOWN }

    public static final class Pack {
        private final String uuid,name;
        private final int[] version;
        private final PackType type;
        private final List<String> dependencies;
        private final int blockDefinitions,itemDefinitions,entityDefinitions,recipeDefinitions;
        private final int textureFiles,soundFiles,scriptFiles;

        private Pack(String uuid,String name,int[] version,PackType type,List<String> dependencies,
                     int blocks,int items,int entities,int recipes,int textures,int sounds,int scripts) {
            this.uuid=uuid; this.name=name; this.version=version.clone(); this.type=type;
            this.dependencies=Collections.unmodifiableList(new ArrayList<>(dependencies));
            blockDefinitions=blocks; itemDefinitions=items; entityDefinitions=entities;
            recipeDefinitions=recipes; textureFiles=textures; soundFiles=sounds; scriptFiles=scripts;
        }
        public String getUuid() { return uuid; }
        public String getName() { return name; }
        public int[] getVersion() { return version.clone(); }
        public PackType getType() { return type; }
        public List<String> getDependencies() { return dependencies; }
        public int getBlockDefinitions() { return blockDefinitions; }
        public int getItemDefinitions() { return itemDefinitions; }
        public int getEntityDefinitions() { return entityDefinitions; }
        public int getRecipeDefinitions() { return recipeDefinitions; }
        public int getTextureFiles() { return textureFiles; }
        public int getSoundFiles() { return soundFiles; }
        public int getScriptFiles() { return scriptFiles; }
    }

    public static final class Addon {
        private final String fileName;
        private final List<Pack> packs;
        private final long uncompressedBytes;
        private final int entryCount;

        private Addon(String fileName,List<Pack> packs,long bytes,int entries) {
            this.fileName=fileName;
            this.packs=Collections.unmodifiableList(new ArrayList<>(packs));
            this.uncompressedBytes=bytes;
            this.entryCount=entries;
        }
        public String getFileName() { return fileName; }
        public List<Pack> getPacks() { return packs; }
        public long getUncompressedBytes() { return uncompressedBytes; }
        public int getEntryCount() { return entryCount; }
        public boolean hasScripts() {
            for(Pack pack:packs) if(pack.scriptFiles>0 || pack.type==PackType.SCRIPT) return true;
            return false;
        }
    }

    public static Addon inspect(InputStream source,String fileName) throws IOException {
        if(source==null || fileName==null) throw new IOException("Addon stream and filename are required.");
        String lower=fileName.toLowerCase(Locale.ROOT);
        boolean addon=lower.endsWith(".mcaddon");
        if(!addon && !lower.endsWith(".mcpack")) {
            throw new IOException("Only .mcpack and .mcaddon packages are supported.");
        }
        byte[] bytes=readBounded(source,MAX_ARCHIVE_BYTES,"addon archive");
        List<Pack> packs=new ArrayList<>();
        int[] totals=new int[5];
        long[] byteCounter={0L};
        int[] entryCounter={0};
        if(addon) {
            inspectAddonContainer(bytes,packs,byteCounter,entryCounter);
        } else {
            packs.add(inspectPack(bytes,fileName,byteCounter,entryCounter));
        }
        if(packs.isEmpty()) throw new IOException("Archive contains no valid Bedrock pack manifests.");
        Set<String> uuids=new HashSet<>();
        for(Pack pack:packs) if(!uuids.add(pack.uuid)) {
            throw new IOException("Addon contains duplicate pack UUID: "+pack.uuid);
        }
        return new Addon(fileName,packs,byteCounter[0],entryCounter[0]);
    }

    private static void inspectAddonContainer(byte[] bytes,List<Pack> packs,long[] byteCounter,
                                              int[] entryCounter) throws IOException {
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while((entry=zip.getNextEntry())!=null) {
                countEntry(entryCounter);
                String name=safeEntryName(entry.getName());
                if(entry.isDirectory()) { zip.closeEntry(); continue; }
                if(name.toLowerCase(Locale.ROOT).endsWith(".mcpack")) {
                    byte[] nested=readBounded(zip,MAX_ARCHIVE_BYTES,"nested mcpack");
                    byteCounter[0]+=nested.length;
                    packs.add(inspectPack(nested,name,byteCounter,entryCounter));
                } else if("manifest.json".equals(name)) {
                    byte[] manifest=readBounded(zip,MAX_MANIFEST_BYTES,"manifest.json");
                    packs.add(parsePack(manifest,"addon",new int[6]));
                } else {
                    byteCounter[0]+=drainBounded(zip,MAX_UNCOMPRESSED_BYTES-byteCounter[0]);
                }
                if(byteCounter[0]>MAX_UNCOMPRESSED_BYTES) {
                    throw new IOException("Addon exceeds the 128 MiB uncompressed safety limit.");
                }
                zip.closeEntry();
            }
        }
    }

    private static Pack inspectPack(byte[] archive,String name,long[] byteCounter,
                                    int[] entryCounter) throws IOException {
        byte[] manifest=null;
        int[] counts=new int[6];
        long uncompressed=0L;
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry;
            while((entry=zip.getNextEntry())!=null) {
                countEntry(entryCounter);
                String path=safeEntryName(entry.getName());
                if(entry.isDirectory()) { zip.closeEntry(); continue; }
                if("manifest.json".equals(path)) {
                    if(manifest!=null) throw new IOException("Pack contains duplicate manifest.json.");
                    manifest=readBounded(zip,MAX_MANIFEST_BYTES,"manifest.json");
                    uncompressed+=manifest.length;
                } else {
                    long size=drainBounded(zip,MAX_UNCOMPRESSED_BYTES-byteCounter[0]-uncompressed);
                    uncompressed+=size;
                    String lower=path.toLowerCase(Locale.ROOT);
                    if(lower.matches(".*(^|/)blocks/[^/]+\\.json$")) counts[0]++;
                    if(lower.matches(".*(^|/)items/[^/]+\\.json$")) counts[1]++;
                    if(lower.matches(".*(^|/)entities/[^/]+\\.json$")) counts[2]++;
                    if(lower.matches(".*(^|/)recipes/[^/]+\\.json$")) counts[3]++;
                    if(lower.endsWith(".png") || lower.endsWith(".tga")) counts[4]++;
                    if(lower.endsWith(".ogg") || lower.endsWith(".wav")) counts[5]++;
                    if(lower.startsWith("scripts/") || lower.endsWith(".js")) {
                        // Script contents are counted but never evaluated by this parser.
                    }
                }
                if(uncompressed>MAX_UNCOMPRESSED_BYTES || byteCounter[0]+uncompressed>MAX_UNCOMPRESSED_BYTES) {
                    throw new IOException("Pack exceeds the 128 MiB uncompressed safety limit.");
                }
                zip.closeEntry();
            }
        }
        if(manifest==null) throw new IOException(name+" is missing root manifest.json.");
        byteCounter[0]+=uncompressed;
        return parsePack(manifest,name,counts);
    }

    private static Pack parsePack(byte[] manifestBytes,String sourceName,int[] counts)
            throws IOException {
        JsonObject root;
        try {
            JsonElement parsed=JsonParser.parseString(new String(manifestBytes,StandardCharsets.UTF_8));
            if(!parsed.isJsonObject()) throw new IOException("Bedrock manifest root must be an object.");
            root=parsed.getAsJsonObject();
        } catch(com.google.gson.JsonParseException error) {
            throw new IOException("Bedrock manifest JSON is invalid.",error);
        }
        JsonObject header=root.getAsJsonObject("header");
        JsonArray modules=root.getAsJsonArray("modules");
        if(header==null || modules==null || modules.size()==0) {
            throw new IOException("Bedrock manifest requires header and modules.");
        }
        String uuid=requiredString(header,"uuid");
        String name=requiredString(header,"name");
        int[] version=version(header.getAsJsonArray("version"));
        if(!uuid.matches("[0-9a-fA-F-]{36}") || name.length()>96) {
            throw new IOException("Bedrock pack header UUID or name is invalid.");
        }
        PackType type=PackType.UNKNOWN;
        int scriptCount=0;
        for(JsonElement moduleElement:modules) {
            if(!moduleElement.isJsonObject()) throw new IOException("Bedrock module is not an object.");
            JsonObject module=moduleElement.getAsJsonObject();
            String moduleType=requiredString(module,"type").toLowerCase(Locale.ROOT);
            switch(moduleType) {
                case "resources": if(type==PackType.UNKNOWN) type=PackType.RESOURCE; break;
                case "data": if(type==PackType.UNKNOWN) type=PackType.BEHAVIOR; break;
                case "script": type=PackType.SCRIPT; scriptCount++; break;
                case "world_template": if(type==PackType.UNKNOWN) type=PackType.WORLD_TEMPLATE; break;
                default: break;
            }
        }
        List<String> dependencies=new ArrayList<>();
        JsonArray dependencyArray=root.getAsJsonArray("dependencies");
        if(dependencyArray!=null) {
            if(dependencyArray.size()>128) throw new IOException("Pack has too many dependencies.");
            for(JsonElement element:dependencyArray) {
                if(!element.isJsonObject()) throw new IOException("Pack dependency is invalid.");
                JsonObject dependency=element.getAsJsonObject();
                String dependencyUuid=requiredString(dependency,"uuid");
                int[] dependencyVersion=version(dependency.getAsJsonArray("version"));
                dependencies.add(dependencyUuid+":"+dependencyVersion[0]+"."+dependencyVersion[1]
                        +"."+dependencyVersion[2]);
            }
        }
        return new Pack(uuid,name,version,type,dependencies,counts[0],counts[1],counts[2],
                counts[3],counts[4],counts[5],scriptCount);
    }

    private static int[] version(JsonArray array) throws IOException {
        if(array==null || array.size()!=3) throw new IOException("Pack version must contain three integers.");
        int[] result=new int[3];
        for(int i=0;i<3;i++) {
            try {
                result[i]=array.get(i).getAsInt();
                if(result[i]<0 || result[i]>1_000_000) throw new NumberFormatException();
            } catch(RuntimeException error) {
                throw new IOException("Pack version contains an invalid integer.",error);
            }
        }
        return result;
    }

    private static String requiredString(JsonObject object,String key) throws IOException {
        JsonElement element=object.get(key);
        if(element==null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IOException("Pack manifest requires string field "+key+".");
        }
        String value=element.getAsString().trim();
        if(value.isEmpty()) throw new IOException("Pack manifest field "+key+" is empty.");
        return value;
    }

    private static String safeEntryName(String raw) throws IOException {
        if(raw==null || raw.isEmpty() || raw.startsWith("/") || raw.indexOf('\\')>=0) {
            throw new IOException("Archive contains an unsafe path.");
        }
        String[] parts=raw.split("/");
        for(String part:parts) if("..".equals(part) || ".".equals(part)) {
            throw new IOException("Archive path traversal is not allowed.");
        }
        if(raw.length()>240) throw new IOException("Archive entry path is too long.");
        return raw;
    }

    private static void countEntry(int[] counter) throws IOException {
        if(++counter[0]>MAX_ENTRIES) throw new IOException("Archive contains more than 4096 entries.");
    }

    private static byte[] readBounded(InputStream input,long maximum,String label) throws IOException {
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];
        int count;
        while((count=input.read(buffer))!=-1) {
            if(output.size()+count>maximum) throw new IOException(label+" exceeds its size limit.");
            output.write(buffer,0,count);
        }
        return output.toByteArray();
    }

    private static long drainBounded(InputStream input,long remaining) throws IOException {
        if(remaining<0) throw new IOException("Pack exceeds the uncompressed safety limit.");
        byte[] buffer=new byte[8192];
        int count;
        long total=0;
        while((count=input.read(buffer))!=-1) {
            total+=count;
            if(total>remaining) throw new IOException("Pack exceeds the uncompressed safety limit.");
        }
        return total;
    }
}
