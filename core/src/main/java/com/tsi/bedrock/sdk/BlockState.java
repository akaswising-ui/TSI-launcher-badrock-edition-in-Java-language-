package com.tsi.bedrock.sdk;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Immutable, serializable state for a placed block (facing, half, open, waterlogged, level, etc.). */
public final class BlockState {
    private final String blockId;
    private final Map<String,String> properties;

    public BlockState(String blockId,Map<String,String> properties) {
        if(blockId==null || !blockId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || properties==null || properties.size()>32) {
            throw new IllegalArgumentException("Invalid block state.");
        }
        Map<String,String> sorted=new TreeMap<>();
        for(Map.Entry<String,String> entry:properties.entrySet()) {
            String key=entry.getKey(),value=entry.getValue();
            if(key==null || !key.matches("[a-z0-9_]{1,32}")
                    || value==null || value.isEmpty() || value.length()>64
                    || !value.matches("[a-zA-Z0-9_.:-]+")) {
                throw new IllegalArgumentException("Invalid block-state property.");
            }
            sorted.put(key,value);
        }
        this.blockId=blockId;
        this.properties=Collections.unmodifiableMap(new LinkedHashMap<>(sorted));
    }

    public static BlockState of(String blockId) {
        return new BlockState(blockId,Collections.emptyMap());
    }

    public String getBlockId() { return blockId; }
    public Map<String,String> getProperties() { return properties; }
    public String get(String property,String fallback) {
        String value=properties.get(property);
        return value==null?fallback:value;
    }
    public boolean getBoolean(String property,boolean fallback) {
        String value=properties.get(property);
        if(value==null) return fallback;
        if("true".equals(value)) return true;
        if("false".equals(value)) return false;
        return fallback;
    }
    public int getInt(String property,int fallback) {
        String value=properties.get(property);
        if(value==null) return fallback;
        try { return Integer.parseInt(value); }
        catch(NumberFormatException ignored) { return fallback; }
    }

    public BlockState with(String property,String value) {
        Map<String,String> copy=new LinkedHashMap<>(properties);
        copy.put(property,value);
        return new BlockState(blockId,copy);
    }

    public BlockState without(String property) {
        Map<String,String> copy=new LinkedHashMap<>(properties);
        copy.remove(property);
        return new BlockState(blockId,copy);
    }

    public BlockState withBlock(String newBlockId) {
        return new BlockState(newBlockId,properties);
    }

    public String canonicalKey() {
        StringBuilder result=new StringBuilder(blockId);
        for(Map.Entry<String,String> entry:properties.entrySet()) {
            result.append('|').append(entry.getKey()).append('=').append(entry.getValue());
        }
        return result.toString();
    }

    @Override public boolean equals(Object value) {
        if(!(value instanceof BlockState)) return false;
        BlockState other=(BlockState)value;
        return blockId.equals(other.blockId) && properties.equals(other.properties);
    }
    @Override public int hashCode() { return 31*blockId.hashCode()+properties.hashCode(); }
    @Override public String toString() { return canonicalKey(); }
}
