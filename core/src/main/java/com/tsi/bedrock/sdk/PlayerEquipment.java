package com.tsi.bedrock.sdk;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** Four armor slots plus an independently tracked offhand slot. */
public final class PlayerEquipment {
    public enum Slot { HEAD, CHEST, LEGS, FEET, OFFHAND }

    private final EnumMap<Slot,ItemStackData> equipped=new EnumMap<>(Slot.class);

    public ItemStackData get(Slot slot) {
        ItemStackData stack=equipped.get(slot);
        return stack==null?null:stack.copy();
    }

    public void equip(Slot slot,ItemStackData stack) {
        if(slot==null) throw new IllegalArgumentException("Equipment slot is required.");
        if(stack==null) { equipped.remove(slot); return; }
        if(stack.getCount()!=1) throw new IllegalArgumentException("Equipment stacks must contain one item.");
        if(!accepts(slot,stack.getItemId())) {
            throw new IllegalArgumentException("Item does not fit equipment slot "+slot+".");
        }
        equipped.put(slot,stack.copy());
    }

    public ItemStackData unequip(Slot slot) {
        ItemStackData removed=equipped.remove(slot);
        return removed==null?null:removed.copy();
    }

    public Map<String,ItemStackData.Snapshot> copySnapshots() {
        Map<String,ItemStackData.Snapshot> copy=new java.util.LinkedHashMap<>();
        for(Map.Entry<Slot,ItemStackData> entry:equipped.entrySet()) {
            copy.put(entry.getKey().name(),entry.getValue().snapshot(entry.getKey().ordinal()));
        }
        return Collections.unmodifiableMap(copy);
    }

    public void restoreSnapshots(Map<String,ItemStackData.Snapshot> snapshots) {
        equipped.clear();
        if(snapshots==null) return;
        if(snapshots.size()>Slot.values().length) {
            throw new IllegalArgumentException("Saved equipment has too many slots.");
        }
        for(Map.Entry<String,ItemStackData.Snapshot> entry:snapshots.entrySet()) {
            Slot slot;
            try { slot=Slot.valueOf(entry.getKey()); }
            catch(RuntimeException error) { throw new IllegalArgumentException("Unknown equipment slot.",error); }
            ItemStackData.Snapshot snapshot=entry.getValue();
            if(snapshot==null || snapshot.slot!=slot.ordinal()) {
                throw new IllegalArgumentException("Equipment snapshot slot does not match its key.");
            }
            equip(slot,ItemStackData.fromSnapshot(snapshot));
        }
    }

    public Map<Slot,ItemStackData> copyAll() {
        EnumMap<Slot,ItemStackData> copy=new EnumMap<>(Slot.class);
        for(Map.Entry<Slot,ItemStackData> entry:equipped.entrySet()) copy.put(entry.getKey(),entry.getValue().copy());
        return Collections.unmodifiableMap(copy);
    }

    /** Returns the armor-point total before protection enchantment reductions. */
    public int getArmorPoints() {
        int total=0;
        for(Slot slot:new Slot[]{Slot.HEAD,Slot.CHEST,Slot.LEGS,Slot.FEET}) {
            ItemStackData stack=equipped.get(slot);
            if(stack!=null && stack.getMaxDamage()>0) {
                total+=armorPoints(slot,stack.getItemId());
            }
        }
        return total;
    }

    /** Minecraft-like base reduction capped to 80%; protection is applied separately. */
    public float damageMultiplier() {
        return 1f-Math.min(20,getArmorPoints())/25f;
    }

    public boolean isShieldEquipped() {
        ItemStackData offhand=equipped.get(Slot.OFFHAND);
        return offhand!=null && offhand.getItemId().endsWith(":shield");
    }

    public void damageEquipped(Slot slot,int damage) {
        ItemStackData stack=equipped.get(slot);
        if(stack==null) return;
        if(stack.applyDamage(damage)) equipped.remove(slot);
    }

    public void restore(Map<Slot,ItemStackData> saved) {
        equipped.clear();
        if(saved==null) return;
        for(Map.Entry<Slot,ItemStackData> entry:saved.entrySet()) equip(entry.getKey(),entry.getValue());
    }

    private static boolean accepts(Slot slot,String itemId) {
        String value=itemId.toLowerCase(java.util.Locale.ROOT);
        if(slot==Slot.OFFHAND) return value.endsWith(":shield")
                || value.endsWith(":totem_of_undying") || value.endsWith(":torch");
        if(!value.contains("helmet") && !value.contains("chestplate")
                && !value.contains("leggings") && !value.contains("boots")) return false;
        switch(slot) {
            case HEAD: return value.endsWith("_helmet");
            case CHEST: return value.endsWith("_chestplate");
            case LEGS: return value.endsWith("_leggings");
            case FEET: return value.endsWith("_boots");
            default: return false;
        }
    }

    private static int armorPoints(Slot slot,String id) {
        String material=id.substring(id.indexOf(':')+1);
        int base=material.startsWith("netherite_")?0
                :material.startsWith("diamond_")?0
                :material.startsWith("iron_")?0
                :material.startsWith("chainmail_")?0
                :material.startsWith("golden_")?0
                :material.startsWith("leather_")?0:-1;
        if(base<0) return 0;
        int tier=material.startsWith("netherite_")?5
                :material.startsWith("diamond_")?4
                :material.startsWith("iron_")?3
                :material.startsWith("chainmail_")?2
                :material.startsWith("golden_")?1:0;
        int[][] points={{1,3,2,1},{2,5,4,1},{2,6,5,2},{3,8,6,3},{3,8,6,3},{1,3,2,1}};
        int column=slot==Slot.HEAD?0:slot==Slot.CHEST?1:slot==Slot.LEGS?2:3;
        return points[tier][column];
    }
}
