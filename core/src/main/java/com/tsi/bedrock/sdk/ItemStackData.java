package com.tsi.bedrock.sdk;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Complete, copy-safe runtime item stack state, including durability and enchantments. */
public final class ItemStackData {
    private final String itemId;
    private int count;
    private final int maxStack;
    private int damage;
    private final int maxDamage;
    private final Map<String,Integer> enchantments;
    private final Map<String,String> customData;

    public ItemStackData(String itemId,int count,int maxStack,int damage,int maxDamage,
                         Map<String,Integer> enchantments,Map<String,String> customData) {
        if(itemId==null || !itemId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || count<1 || maxStack<1 || maxStack>64 || count>maxStack
                || damage<0 || maxDamage<0 || (maxDamage>0 && damage>=maxDamage)
                || enchantments==null || customData==null
                || enchantments.size()>32 || customData.size()>64) {
            throw new IllegalArgumentException("Invalid item stack data.");
        }
        this.itemId=itemId;
        this.count=count;
        this.maxStack=maxStack;
        this.damage=damage;
        this.maxDamage=maxDamage;
        this.enchantments=validatedEnchantments(enchantments);
        this.customData=validatedCustomData(customData);
    }

    public static ItemStackData plain(String itemId,int count) {
        ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(itemId);
        int max=definition==null?64:definition.getMaxStack();
        int durability=definition==null?0:definition.getDurability();
        if(durability>0) max=1;
        return new ItemStackData(itemId,count,max,0,durability,
                Collections.emptyMap(),Collections.emptyMap());
    }

    public String getItemId() { return itemId; }
    public int getCount() { return count; }
    public void setCount(int value) {
        if(value<1 || value>maxStack) throw new IllegalArgumentException("Invalid item stack count.");
        count=value;
    }
    public int getMaxStack() { return maxStack; }
    public int getDamage() { return damage; }
    public int getMaxDamage() { return maxDamage; }
    public boolean isDamaged() { return damage>0; }
    public boolean isStackable() { return maxStack>1 && maxDamage==0; }
    public Map<String,Integer> getEnchantments() { return Collections.unmodifiableMap(enchantments); }
    public Map<String,String> getCustomData() { return Collections.unmodifiableMap(customData); }

    public boolean isStackCompatible(ItemStackData other) {
        return other!=null && itemId.equals(other.itemId) && damage==other.damage
                && maxDamage==other.maxDamage && enchantments.equals(other.enchantments)
                && customData.equals(other.customData);
    }

    public int addCount(int amount) {
        if(amount<0) throw new IllegalArgumentException("Stack amount cannot be negative.");
        int moved=Math.min(amount,maxStack-count);
        count+=moved;
        return moved;
    }

    public int removeCount(int amount) {
        if(amount<0) throw new IllegalArgumentException("Stack amount cannot be negative.");
        int removed=Math.min(amount,count);
        count-=removed;
        return removed;
    }

    /** Applies unbreaking-adjusted damage supplied by the caller; returns true when broken. */
    public boolean applyDamage(int amount) {
        if(amount<=0 || maxDamage==0) return false;
        int unbreaking=enchantments.getOrDefault("tsi:unbreaking",0);
        int effective=amount;
        if(unbreaking>0) effective=Math.max(0,amount/(unbreaking+1));
        if(effective==0) return false;
        damage=(int)Math.min((long)maxDamage,(long)damage+effective);
        return damage>=maxDamage;
    }

    public void setEnchantment(String id,int level) {
        if(id==null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                || level<1 || level>10) {
            throw new IllegalArgumentException("Invalid enchantment.");
        }
        if(enchantments.size()>=32 && !enchantments.containsKey(id)) {
            throw new IllegalStateException("A stack cannot contain more than 32 enchantments.");
        }
        enchantments.put(id,level);
    }

    public void setCustomData(String key,String value) {
        if(key==null || !key.matches("[a-zA-Z0-9_.:-]{1,64}")
                || value==null || value.length()>256) {
            throw new IllegalArgumentException("Invalid custom stack metadata.");
        }
        if(customData.size()>=64 && !customData.containsKey(key)) {
            throw new IllegalStateException("A stack cannot contain more than 64 custom fields.");
        }
        customData.put(key,value);
    }

    public ItemStackData copy() {
        return new ItemStackData(itemId,count,maxStack,damage,maxDamage,enchantments,customData);
    }

    public Snapshot snapshot(int slot) {
        if(slot<0 || slot>=SurvivalSystems.Inventory.SIZE) {
            throw new IllegalArgumentException("Inventory slot is outside 0..35.");
        }
        Snapshot result=new Snapshot();
        result.slot=slot;
        result.itemId=itemId;
        result.count=count;
        result.maxStack=maxStack;
        result.damage=damage;
        result.maxDamage=maxDamage;
        result.enchantments=new LinkedHashMap<>(enchantments);
        result.customData=new LinkedHashMap<>(customData);
        return result;
    }

    public static ItemStackData fromSnapshot(Snapshot snapshot) {
        if(snapshot==null) throw new IllegalArgumentException("Item stack snapshot is missing.");
        return new ItemStackData(snapshot.itemId,snapshot.count,snapshot.maxStack,
                snapshot.damage,snapshot.maxDamage,
                snapshot.enchantments==null?Collections.emptyMap():snapshot.enchantments,
                snapshot.customData==null?Collections.emptyMap():snapshot.customData);
    }

    public static final class Snapshot {
        public int slot;
        public String itemId;
        public int count;
        public int maxStack=64;
        public int damage;
        public int maxDamage;
        public Map<String,Integer> enchantments=new LinkedHashMap<>();
        public Map<String,String> customData=new LinkedHashMap<>();
        public Snapshot() { }
    }

    private static Map<String,Integer> validatedEnchantments(Map<String,Integer> source) {
        Map<String,Integer> copy=new LinkedHashMap<>();
        for(Map.Entry<String,Integer> entry:source.entrySet()) {
            String id=entry.getKey();
            Integer level=entry.getValue();
            if(id==null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                    || level==null || level<1 || level>10) {
                throw new IllegalArgumentException("Invalid saved enchantment.");
            }
            copy.put(id,level);
        }
        return copy;
    }

    private static Map<String,String> validatedCustomData(Map<String,String> source) {
        Map<String,String> copy=new LinkedHashMap<>();
        for(Map.Entry<String,String> entry:source.entrySet()) {
            String key=entry.getKey(), value=entry.getValue();
            if(key==null || !key.matches("[a-zA-Z0-9_.:-]{1,64}")
                    || value==null || value.length()>256) {
                throw new IllegalArgumentException("Invalid saved custom item data.");
            }
            copy.put(key,value);
        }
        return copy;
    }
}
