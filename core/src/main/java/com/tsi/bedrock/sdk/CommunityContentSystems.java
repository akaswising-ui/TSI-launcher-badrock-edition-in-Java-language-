package com.tsi.bedrock.sdk;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Validated resource-pack manifests and player-skin metadata for community content. */
public final class CommunityContentSystems {
    private CommunityContentSystems() { }

    public enum PackType { RESOURCE, SKIN, BEHAVIOR }

    public static final class Asset {
        private final String path;
        private final long declaredBytes;
        public Asset(String path,long declaredBytes) {
            validateAssetPath(path);
            if(declaredBytes<0L||declaredBytes>16L*1024L*1024L) {
                throw new IllegalArgumentException("Pack asset size must be 0..16 MiB.");
            }
            this.path=path; this.declaredBytes=declaredBytes;
        }
        public String getPath() { return path; }
        public long getDeclaredBytes() { return declaredBytes; }
    }

    public static final class PackManifest {
        private final String id,name,version;
        private final PackType type;
        private final List<Asset> assets;
        public PackManifest(String id,String name,String version,PackType type,List<Asset> assets) {
            if(id==null||!id.matches("[a-z0-9_.-]+:[a-z0-9_.-]+")) {
                throw new IllegalArgumentException("Pack ID must be namespaced.");
            }
            if(name==null||name.trim().isEmpty()||name.length()>64) {
                throw new IllegalArgumentException("Pack name must be 1..64 characters.");
            }
            if(version==null||!version.matches("[0-9]+\\.[0-9]+\\.[0-9]+")) {
                throw new IllegalArgumentException("Pack version must use major.minor.patch.");
            }
            if(type==null||assets==null||assets.size()>1024) {
                throw new IllegalArgumentException("Pack type and up to 1024 assets are required.");
            }
            Map<String,Boolean> seen=new LinkedHashMap<>();
            long total=0L;
            for(Asset asset:assets) {
                if(asset==null||seen.put(asset.path,Boolean.TRUE)!=null) {
                    throw new IllegalArgumentException("Pack asset paths must be unique and non-null.");
                }
                total+=asset.declaredBytes;
                if(total>64L*1024L*1024L) throw new IllegalArgumentException("Pack exceeds the 64 MiB metadata budget.");
            }
            this.id=id; this.name=name.trim(); this.version=version; this.type=type;
            this.assets=Collections.unmodifiableList(new ArrayList<>(assets));
        }
        public String getId() { return id; }
        public String getName() { return name; }
        public String getVersion() { return version; }
        public PackType getType() { return type; }
        public List<Asset> getAssets() { return assets; }
    }

    private static void validateAssetPath(String path) {
        if(path==null||path.trim().isEmpty()||path.length()>240||path.startsWith("/")
                ||path.startsWith("\\")||path.contains("\\")||path.contains(":")) {
            throw new IllegalArgumentException("Asset path is invalid.");
        }
        String[] segments=path.split("/");
        for(String segment:segments) {
            if(segment.isEmpty()||".".equals(segment)||"..".equals(segment)) {
                throw new IllegalArgumentException("Asset path traversal is not allowed.");
            }
        }
    }

    public static final class PackRegistry {
        private static final class Entry {
            final PackManifest manifest;
            boolean enabled;
            int priority;
            Entry(PackManifest manifest,int priority) {
                this.manifest=manifest; this.enabled=true; this.priority=priority;
            }
        }
        private final Map<String,Entry> packs=new LinkedHashMap<>();

        public synchronized void register(PackManifest manifest) {
            if(manifest==null) throw new IllegalArgumentException("Pack manifest is required.");
            if(packs.containsKey(manifest.id)) throw new IllegalArgumentException("Duplicate pack ID.");
            packs.put(manifest.id,new Entry(manifest,packs.size()));
        }
        public synchronized boolean remove(String id) { return packs.remove(id)!=null; }
        public synchronized boolean setEnabled(String id,boolean enabled) {
            Entry entry=packs.get(id); if(entry==null) return false;
            entry.enabled=enabled; return true;
        }
        public synchronized boolean move(String id,int priority) {
            Entry entry=packs.get(id);
            if(entry==null) return false;
            List<Entry> ordered=new ArrayList<>(packs.values());
            Collections.sort(ordered,new Comparator<Entry>() {
                @Override public int compare(Entry first,Entry second) {
                    return Integer.compare(first.priority,second.priority);
                }
            });
            ordered.remove(entry);
            int target=Math.max(0,Math.min(ordered.size(),priority));
            ordered.add(target,entry);
            for(int i=0;i<ordered.size();i++) ordered.get(i).priority=i;
            return true;
        }
        public synchronized List<PackManifest> enabled(PackType type) {
            List<Entry> entries=new ArrayList<>();
            for(Entry entry:packs.values()) if(entry.enabled&&entry.manifest.type==type) entries.add(entry);
            Collections.sort(entries,new Comparator<Entry>() {
                @Override public int compare(Entry first,Entry second) {
                    return Integer.compare(first.priority,second.priority);
                }
            });
            List<PackManifest> result=new ArrayList<>();
            for(Entry entry:entries) result.add(entry.manifest);
            return Collections.unmodifiableList(result);
        }
        public synchronized int size() { return packs.size(); }
    }

    public static final class Skin {
        private final UUID playerId;
        private final String name;
        private final String geometry;
        private final byte[] png;
        private final int width,height;

        public Skin(UUID playerId,String name,String geometry,byte[] png) {
            if(playerId==null||name==null||name.trim().isEmpty()||name.length()>32) {
                throw new IllegalArgumentException("Skin identity is invalid.");
            }
            if(!"classic".equals(geometry)&&!"slim".equals(geometry)) {
                throw new IllegalArgumentException("Skin geometry must be classic or slim.");
            }
            if(png==null||png.length<24||png.length>256*1024) {
                throw new IllegalArgumentException("Skin PNG must be 24 bytes..256 KiB.");
            }
            byte[] signature={(byte)137,80,78,71,13,10,26,10};
            for(int i=0;i<signature.length;i++) {
                if(png[i]!=signature[i]) throw new IllegalArgumentException("Skin asset is not a PNG file.");
            }
            int imageWidth=readInt(png,16),imageHeight=readInt(png,20);
            if(imageWidth!=64||(imageHeight!=64&&imageHeight!=32)) {
                throw new IllegalArgumentException("Skin image must be 64x64 or legacy 64x32.");
            }
            this.playerId=playerId; this.name=name.trim(); this.geometry=geometry;
            this.png=png.clone(); this.width=imageWidth; this.height=imageHeight;
        }
        public UUID getPlayerId() { return playerId; }
        public String getName() { return name; }
        public String getGeometry() { return geometry; }
        public int getWidth() { return width; }
        public int getHeight() { return height; }
        public byte[] copyPng() { return png.clone(); }
        private static int readInt(byte[] bytes,int offset) {
            return ((bytes[offset]&255)<<24)|((bytes[offset+1]&255)<<16)
                    |((bytes[offset+2]&255)<<8)|(bytes[offset+3]&255);
        }
    }

    public static final class SkinRegistry {
        private final Map<UUID,Skin> skins=new LinkedHashMap<>();
        public synchronized void set(Skin skin) {
            if(skin==null) throw new IllegalArgumentException("Skin is required.");
            skins.put(skin.playerId,skin);
        }
        public synchronized Skin get(UUID playerId) { return skins.get(playerId); }
        public synchronized boolean remove(UUID playerId) { return skins.remove(playerId)!=null; }
        public synchronized int size() { return skins.size(); }
    }
}
