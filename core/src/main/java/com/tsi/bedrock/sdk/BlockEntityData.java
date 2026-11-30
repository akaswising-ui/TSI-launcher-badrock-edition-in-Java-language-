package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Persistent data attached to a placed block: container slots, station progress and custom properties. */
public final class BlockEntityData {
    private final String typeId;
    private final Map<String,String> properties;
    private final List<ItemStackData.Snapshot> inventory;

    public BlockEntityData(String typeId,Map<String,String> properties,
                           List<ItemStackData.Snapshot> inventory) {
        if(typeId==null || !typeId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || properties==null || inventory==null
                || properties.size()>64 || inventory.size()>54) {
            throw new IllegalArgumentException("Invalid block entity data.");
        }
        Map<String,String> propertyCopy=new LinkedHashMap<>();
        for(Map.Entry<String,String> entry:properties.entrySet()) {
            String key=entry.getKey(),value=entry.getValue();
            if(key==null || !key.matches("[a-z0-9_]{1,48}")
                    || value==null || value.length()>256) {
                throw new IllegalArgumentException("Invalid block entity property.");
            }
            propertyCopy.put(key,value);
        }
        List<ItemStackData.Snapshot> itemCopy=new ArrayList<>();
        boolean[] seen=new boolean[54];
        for(ItemStackData.Snapshot snapshot:inventory) {
            if(snapshot==null || snapshot.slot<0 || snapshot.slot>=54 || seen[snapshot.slot]) {
                throw new IllegalArgumentException("Block entity inventory slot is invalid or duplicated.");
            }
            ItemStackData.fromSnapshot(snapshot);
            seen[snapshot.slot]=true;
            ItemStackData.Snapshot copy=new ItemStackData.Snapshot();
            copy.slot=snapshot.slot;
            copy.itemId=snapshot.itemId;
            copy.count=snapshot.count;
            copy.maxStack=snapshot.maxStack;
            copy.damage=snapshot.damage;
            copy.maxDamage=snapshot.maxDamage;
            copy.enchantments=new LinkedHashMap<>(snapshot.enchantments);
            copy.customData=new LinkedHashMap<>(snapshot.customData);
            itemCopy.add(copy);
        }
        this.typeId=typeId;
        this.properties=Collections.unmodifiableMap(propertyCopy);
        this.inventory=Collections.unmodifiableList(itemCopy);
    }

    public String getTypeId() { return typeId; }
    public Map<String,String> getProperties() { return properties; }
    public List<ItemStackData.Snapshot> getInventory() { return inventory; }
    public String get(String key,String fallback) {
        String value=properties.get(key);
        return value==null?fallback:value;
    }
    public int getInt(String key,int fallback) {
        try { return Integer.parseInt(properties.get(key)); }
        catch(Exception ignored) { return fallback; }
    }

    public static final class Record {
        public int x,y,z;
        public String typeId;
        public Map<String,String> properties=new LinkedHashMap<>();
        public List<ItemStackData.Snapshot> inventory=new ArrayList<>();
        public Record() { }
        public Record(int x,int y,int z,BlockEntityData data) {
            this.x=x; this.y=y; this.z=z;
            this.typeId=data.typeId;
            this.properties=new LinkedHashMap<>(data.properties);
            this.inventory=new ArrayList<>(data.inventory);
        }
    }
}
