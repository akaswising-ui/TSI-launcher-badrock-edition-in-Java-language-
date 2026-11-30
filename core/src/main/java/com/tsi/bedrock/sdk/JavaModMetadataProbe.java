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
import java.util.jar.JarEntry;
import java.util.jar.JarInputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Identifies Fabric/Forge/NeoForge metadata without loading arbitrary Java classes.
 * A positive result is an inspection report, not a claim that the mod can execute.
 */
public final class JavaModMetadataProbe {
    private static final int MAX_ARCHIVE_BYTES=32*1024*1024;
    private static final int MAX_METADATA_BYTES=2*1024*1024;
    private static final int MAX_ENTRIES=8192;

    private JavaModMetadataProbe() { }

    public enum Loader { FABRIC, FORGE, NEOFORGE, UNKNOWN }

    public static final class Report {
        private final Loader loader;
        private final String id,name,version;
        private final List<String> dependencies;
        private final boolean containsClasses;
        private final boolean metadataRecognized;

        private Report(Loader loader,String id,String name,String version,List<String> dependencies,
                       boolean classes,boolean recognized) {
            this.loader=loader; this.id=id; this.name=name; this.version=version;
            this.dependencies=Collections.unmodifiableList(new ArrayList<>(dependencies));
            this.containsClasses=classes; this.metadataRecognized=recognized;
        }
        public Loader getLoader() { return loader; }
        public String getId() { return id; }
        public String getName() { return name; }
        public String getVersion() { return version; }
        public List<String> getDependencies() { return dependencies; }
        public boolean containsClasses() { return containsClasses; }
        public boolean isMetadataRecognized() { return metadataRecognized; }
        public boolean canRunInTsiVoxel() { return false; }
        public String getCompatibilityStatus() {
            return metadataRecognized
                    ?"Metadata recognized; executable Forge/Fabric runtime is not installed."
                    :"No supported Fabric/Forge metadata was found.";
        }
    }

    public static Report inspect(InputStream input,String fileName) throws IOException {
        if(input==null || fileName==null || !fileName.toLowerCase(Locale.ROOT).endsWith(".jar")) {
            throw new IOException("Java mod inspection requires a .jar file.");
        }
        byte[] fabric=null,forge=null;
        boolean classes=false;
        long total=0;
        int entries=0;
        try(JarInputStream jar=new JarInputStream(input)) {
            JarEntry entry;
            byte[] buffer=new byte[8192];
            while((entry=jar.getNextJarEntry())!=null) {
                if(++entries>MAX_ENTRIES) throw new IOException("Java mod archive has too many entries.");
                String name=entry.getName();
                if(name.startsWith("/") || name.contains("../") || name.indexOf('\\')>=0) {
                    throw new IOException("Java mod archive contains an unsafe entry path.");
                }
                if(entry.isDirectory()) continue;
                ByteArrayOutputStream metadata=null;
                if("fabric.mod.json".equals(name)) {
                    if(fabric!=null) throw new IOException("Duplicate Fabric metadata entry.");
                    metadata=new ByteArrayOutputStream();
                } else if("META-INF/mods.toml".equals(name)) {
                    if(forge!=null) throw new IOException("Duplicate Forge metadata entry.");
                    metadata=new ByteArrayOutputStream();
                } else if(name.endsWith(".class")) {
                    classes=true;
                }
                long entryBytes=0;
                int count;
                while((count=jar.read(buffer))!=-1) {
                    entryBytes+=count;
                    total+=count;
                    if(total>MAX_ARCHIVE_BYTES) throw new IOException("Java mod expands beyond 32 MiB.");
                    if(metadata!=null) {
                        if(metadata.size()+count>MAX_METADATA_BYTES) {
                            throw new IOException("Java mod metadata exceeds 2 MiB.");
                        }
                        metadata.write(buffer,0,count);
                    }
                }
                if("fabric.mod.json".equals(name)) fabric=metadata.toByteArray();
                if("META-INF/mods.toml".equals(name)) forge=metadata.toByteArray();
            }
        }

        if(fabric!=null) return parseFabric(fabric,classes);
        if(forge!=null) return parseForge(forge,classes);
        return new Report(Loader.UNKNOWN,"","","",Collections.emptyList(),classes,false);
    }

    private static Report parseFabric(byte[] bytes,boolean classes) throws IOException {
        try {
            JsonElement element=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8));
            if(!element.isJsonObject()) throw new IOException("fabric.mod.json root is not an object.");
            JsonObject root=element.getAsJsonObject();
            String id=string(root,"id"),version=string(root,"version");
            String name=root.has("name")?string(root,"name"):id;
            List<String> dependencies=new ArrayList<>();
            for(String key:new String[]{"depends","recommends","suggests"}) {
                JsonObject map=root.getAsJsonObject(key);
                if(map!=null) for(String dependency:map.keySet()) dependencies.add(dependency);
            }
            return new Report(Loader.FABRIC,id,name,version,dependencies,classes,true);
        } catch(com.google.gson.JsonParseException error) {
            throw new IOException("fabric.mod.json is invalid.",error);
        }
    }

    private static Report parseForge(byte[] bytes,boolean classes) throws IOException {
        String toml=new String(bytes,StandardCharsets.UTF_8);
        Matcher modId=Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']").matcher(toml);
        Matcher version=Pattern.compile("(?m)^\\s*version\\s*=\\s*[\"']([^\"']+)[\"']").matcher(toml);
        Matcher display=Pattern.compile("(?m)^\\s*displayName\\s*=\\s*[\"']([^\"']+)[\"']").matcher(toml);
        String id=modId.find()?modId.group(1):"";
        String ver=version.find()?version.group(1):"";
        String name=display.find()?display.group(1):id;
        List<String> dependencies=new ArrayList<>();
        Matcher dependency=Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']").matcher(toml);
        while(dependency.find()) {
            String value=dependency.group(1);
            if(!value.equals(id) && !dependencies.contains(value)) dependencies.add(value);
        }
        if(id.isEmpty() || ver.isEmpty()) throw new IOException("Forge mods.toml lacks modId or version.");
        Loader loader=toml.contains("neoforge")||toml.contains("neoForge")
                ?Loader.NEOFORGE:Loader.FORGE;
        return new Report(loader,id,name,ver,dependencies,classes,true);
    }

    private static String string(JsonObject root,String key) throws IOException {
        JsonElement value=root.get(key);
        if(value==null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IOException("Fabric metadata requires string field "+key+".");
        }
        String result=value.getAsString().trim();
        if(result.isEmpty()) throw new IOException("Fabric metadata field "+key+" is empty.");
        return result;
    }
}
