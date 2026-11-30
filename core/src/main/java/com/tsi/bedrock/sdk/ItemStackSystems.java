package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Per-stack durability, enchantments and component data, plus armour equipment slots. */
public final class ItemStackSystems {
    public enum Enchantment {
        PROTECTION(4), FIRE_PROTECTION(4), BLAST_PROTECTION(4), PROJECTILE_PROTECTION(4),
        FEATHER_FALLING(4), RESPIRATION(3), AQUA_AFFINITY(1), THORNS(3),
        DEPTH_STRIDER(3), FROST_WALKER(2), SOUL_SPEED(3), SWIFT_SNEAK(3),
        SHARPNESS(5), SMITE(5), BANE_OF_ARTHROPODS(5), KNOCKBACK(2),
        FIRE_ASPECT(2), LOOTING(3), SWEEPING_EDGE(3), EFFICIENCY(5),
        SILK_TOUCH(1), UNBREAKING(3), FORTUNE(3), POWER(5), PUNCH(2),
        FLAME(1), INFINITY(1), LUCK_OF_THE_SEA(3), LURE(3),
        LOYALTY(3), IMPALING(5), RIPTIDE(3), CHANNELING(1),
        MULTISHOT(1), QUICK_CHARGE(3), PIERCING(4), MENDING(1),
        BINDING_CURSE(1), VANISHING_CURSE(1);

        private final int maximumLevel;
        Enchantment(int maximumLevel) { this.maximumLevel=maximumLevel; }
        public int getMaximumLevel() { return maximumLevel; }
    }

    /** Mutable stack model. Copies are defensive; metadata participates in stack compatibility. */
    public static final class ItemStack {
        private final String itemId;
        private int count;
        private int damage;
        private final Map<Enchantment,Integer> enchantments=new EnumMap<>(Enchantment.class);
        private final Map<String,String> components=new LinkedHashMap<>();

        public ItemStack(String itemId,int count) {
            this(itemId,count,0,Collections.emptyMap(),Collections.emptyMap());
        }

        public ItemStack(String itemId,int count,int damage,
                         Map<Enchantment,Integer> enchantments,Map<String,String> components) {
            ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(itemId);
            if(definition==null || count<1 || count>definition.getMaxStack()
                    || damage<0 || damage>definition.getDurability()
                    || (damage>0 && !definition.isDamageable())
                    || (definition.isDamageable() && count!=1)
                    || enchantments==null || components==null) {
                throw new IllegalArgumentException("Item stack or metadata is invalid.");
            }
            this.itemId=itemId;
            this.count=count;
            this.damage=damage;
            for(Map.Entry<Enchantment,Integer> entry:enchantments.entrySet()) {
                setEnchantmentInternal(entry.getKey(),entry.getValue());
            }
            for(Map.Entry<String,String> entry:components.entrySet()) {
                setComponent(entry.getKey(),entry.getValue());
            }
        }

        public String getItemId() { return itemId; }
        public int getCount() { return count; }
        public int getDamage() { return damage; }
        public int getMaximumDamage() {
            ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(itemId);
            return definition==null?0:definition.getDurability();
        }
        public int getRemainingDurability() { return Math.max(0,getMaximumDamage()-damage); }
        public boolean isEmpty() { return count<=0; }
        public Map<Enchantment,Integer> getEnchantments() {
            return Collections.unmodifiableMap(new EnumMap<>(enchantments));
        }
        public Map<String,String> getComponents() {
            return Collections.unmodifiableMap(new LinkedHashMap<>(components));
        }
        public int getEnchantmentLevel(Enchantment enchantment) {
            return enchantments.getOrDefault(enchantment,0);
        }

        public void setEnchantment(Enchantment enchantment,int level) {
            if(enchantment==null || level<0 || level>enchantment.getMaximumLevel()) {
                throw new IllegalArgumentException("Enchantment or level is invalid.");
            }
            if(level==0) enchantments.remove(enchantment);
            else enchantments.put(enchantment,level);
        }

        private void setEnchantmentInternal(Enchantment enchantment,int level) {
            setEnchantment(enchantment,level);
        }

        public void setComponent(String key,String value) {
            if(key==null || !key.matches("[a-z0-9_.:-]{1,64}") || value==null || value.length()>256) {
                throw new IllegalArgumentException("Item component key or value is invalid.");
            }
            if(components.size()>=32 && !components.containsKey(key)) {
                throw new IllegalArgumentException("An item stack may contain at most 32 components.");
            }
            components.put(key,value);
        }

        public void removeComponent(String key) { components.remove(key); }

        /** Adds one point of damage; returns true when the item breaks. */
        public boolean damageBy(int amount) {
            if(amount<0) throw new IllegalArgumentException("Durability damage cannot be negative.");
            int maximum=getMaximumDamage();
            if(maximum==0 || amount==0 || isEmpty()) return false;
            int unbreaking=getEnchantmentLevel(Enchantment.UNBREAKING);
            int applied=0;
            for(int i=0;i<amount;i++) {
                long value=((long)itemId.hashCode()<<32) ^ ((long)damage<<8) ^ i;
                value^=value>>>33; value*=0xff51afd7ed558ccdL;
                value^=value>>>33;
                if(Long.remainderUnsigned(value,unbreaking+1L)==0L) applied++;
            }
            damage=Math.min(maximum,damage+applied);
            if(damage>=maximum) {
                count=0;
                return true;
            }
            return false;
        }

        public boolean canStackWith(ItemStack other) {
            return other!=null && itemId.equals(other.itemId) && damage==other.damage
                    && enchantments.equals(other.enchantments) && components.equals(other.components)
                    && getMaximumDamage()==0;
        }

        public int getMaximumStack() {
            ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(itemId);
            return definition==null?1:definition.getMaxStack();
        }

        /** Removes up to amount items and returns the amount removed. */
        public int remove(int amount) {
            if(amount<0) throw new IllegalArgumentException("Removal amount cannot be negative.");
            int removed=Math.min(amount,count);
            count-=removed;
            return removed;
        }

        /** Adds up to amount items and returns the amount accepted. */
        public int add(int amount) {
            if(amount<0) throw new IllegalArgumentException("Addition amount cannot be negative.");
            int accepted=Math.min(amount,Math.max(0,getMaximumStack()-count));
            count+=accepted;
            return accepted;
        }

        public ItemStack copy() {
            return new ItemStack(itemId,count,damage,enchantments,components);
        }

        public StackRecord toRecord() {
            StackRecord record=new StackRecord();
            record.itemId=itemId;
            record.count=count;
            record.damage=damage;
            record.enchantments=new LinkedHashMap<>();
            for(Map.Entry<Enchantment,Integer> entry:enchantments.entrySet()) {
                record.enchantments.put(entry.getKey().name(),entry.getValue());
            }
            record.components=new LinkedHashMap<>(components);
            return record;
        }

        public static ItemStack fromRecord(StackRecord record) {
            if(record==null) throw new IllegalArgumentException("Stack record is required.");
            Map<Enchantment,Integer> enchantments=new EnumMap<>(Enchantment.class);
            if(record.enchantments!=null) {
                for(Map.Entry<String,Integer> entry:record.enchantments.entrySet()) {
                    try {
                        enchantments.put(Enchantment.valueOf(entry.getKey()),entry.getValue());
                    } catch(RuntimeException invalid) {
                        throw new IllegalArgumentException("Unknown saved enchantment: "+entry.getKey(),invalid);
                    }
                }
            }
            return new ItemStack(record.itemId,record.count,record.damage,enchantments,
                    record.components==null?Collections.emptyMap():record.components);
        }
    }

    /** Gson-friendly data record for world saves and block-entity inventories. */
    public static final class StackRecord {
        public String itemId;
        public int count;
        public int damage;
        public Map<String,Integer> enchantments=new LinkedHashMap<>();
        public Map<String,String> components=new LinkedHashMap<>();
        public StackRecord() { }
    }

    /**
     * Metadata companion for the existing fast ID/count inventory. It preserves
     * per-slot damage, enchantments and item components without changing legacy
     * inventory save formats or network packet layouts.
     */
    public static final class InventoryMetadata {
        private final Map<Integer,ItemStack> stacks=new LinkedHashMap<>();

        public synchronized ItemStack get(SurvivalSystems.Inventory inventory,int slot) {
            checkInventorySlot(inventory,slot);
            String id=inventory.getItemId(slot);
            int count=inventory.getCount(slot);
            if(id==null || count<=0) {
                stacks.remove(slot);
                return null;
            }
            ItemStack stored=stacks.get(slot);
            if(stored==null || !stored.getItemId().equals(id) || stored.getCount()!=count) {
                stacks.remove(slot);
                if(ItemCatalog.standard().get(id)==null) return null;
                return new ItemStack(id,count);
            }
            return stored.copy();
        }

        public synchronized void set(SurvivalSystems.Inventory inventory,int slot,ItemStack stack) {
            checkInventorySlot(inventory,slot);
            if(stack==null || stack.isEmpty()) {
                inventory.setSlot(slot,null,0);
                stacks.remove(slot);
                return;
            }
            if(!stack.getItemId().equals(inventory.getItemId(slot))
                    || stack.getCount()!=inventory.getCount(slot)) {
                throw new IllegalArgumentException("Metadata stack must match the inventory slot.");
            }
            stacks.put(slot,stack.copy());
        }

        /** Returns true when the selected item breaks and is removed from inventory. */
        public synchronized boolean damage(SurvivalSystems.Inventory inventory,int slot,int amount) {
            ItemStack stack=get(inventory,slot);
            if(stack==null) return false;
            boolean broken=stack.damageBy(amount);
            if(broken) {
                inventory.setSlot(slot,null,0);
                stacks.remove(slot);
            } else if(stack.getDamage()>0 || !stack.getEnchantments().isEmpty()
                    || !stack.getComponents().isEmpty()) {
                stacks.put(slot,stack);
            }
            return broken;
        }

        public synchronized Map<Integer,StackRecord> toRecords(SurvivalSystems.Inventory inventory) {
            if(inventory==null) throw new IllegalArgumentException("Inventory is required.");
            Map<Integer,StackRecord> result=new LinkedHashMap<>();
            for(int slot=0;slot<SurvivalSystems.Inventory.SIZE;slot++) {
                ItemStack stack=get(inventory,slot);
                if(stack==null) continue;
                if(stack.getDamage()>0 || !stack.getEnchantments().isEmpty()
                        || !stack.getComponents().isEmpty()) {
                    result.put(slot,stack.toRecord());
                }
            }
            return result;
        }

        public synchronized void restore(SurvivalSystems.Inventory inventory,
                                         Map<Integer,StackRecord> records) {
            if(inventory==null || records==null || records.size()>SurvivalSystems.Inventory.SIZE) {
                throw new IllegalArgumentException("Inventory metadata save is invalid.");
            }
            Map<Integer,ItemStack> restored=new LinkedHashMap<>();
            for(Map.Entry<Integer,StackRecord> entry:records.entrySet()) {
                int slot=entry.getKey();
                checkInventorySlot(inventory,slot);
                ItemStack stack=ItemStack.fromRecord(entry.getValue());
                if(!stack.getItemId().equals(inventory.getItemId(slot))
                        || stack.getCount()!=inventory.getCount(slot)) {
                    throw new IllegalArgumentException("Saved stack metadata does not match its inventory slot.");
                }
                restored.put(slot,stack);
            }
            stacks.clear();
            stacks.putAll(restored);
        }

        public synchronized void clearSlot(int slot) { stacks.remove(slot); }

        public synchronized void clear() { stacks.clear(); }

        private static void checkInventorySlot(SurvivalSystems.Inventory inventory,int slot) {
            if(inventory==null || slot<0 || slot>=SurvivalSystems.Inventory.SIZE) {
                throw new IndexOutOfBoundsException("Inventory metadata slot "+slot);
            }
        }
    }

    public static final class EquipmentInventory {
        private final Map<ItemCatalog.ArmorSlot,ItemStack> armor=
                new EnumMap<>(ItemCatalog.ArmorSlot.class);
        private ItemStack offhand;

        public EquipmentInventory() {
            for(ItemCatalog.ArmorSlot slot:ItemCatalog.ArmorSlot.values()) armor.put(slot,null);
        }

        public ItemStack getArmor(ItemCatalog.ArmorSlot slot) { return requireSlot(slot)==null?null:copy(armor.get(slot)); }
        public ItemStack getOffhand() { return copy(offhand); }

        /** Equips one armor item and returns the previously equipped stack. */
        public ItemStack equip(ItemStack stack) {
            if(stack==null || stack.isEmpty()) throw new IllegalArgumentException("Armor stack is required.");
            ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(stack.getItemId());
            if(definition==null || !definition.isEquippable() || stack.getCount()!=1) {
                throw new IllegalArgumentException("Item cannot be equipped as armor.");
            }
            ItemCatalog.ArmorSlot slot=definition.getArmorSlot();
            ItemStack previous=armor.put(slot,stack.copy());
            return copy(previous);
        }

        public ItemStack setOffhand(ItemStack stack) {
            ItemStack previous=offhand;
            offhand=copy(stack);
            return copy(previous);
        }

        public int getArmorPoints() {
            int points=0;
            for(ItemStack stack:armor.values()) {
                if(stack==null || stack.isEmpty()) continue;
                ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(stack.getItemId());
                points+=definition==null?0:definition.getArmorPoints();
            }
            return points;
        }

        /** Applies durability damage to each equipped armor piece. */
        public List<ItemCatalog.ArmorSlot> damageArmor(int amount) {
            if(amount<0) throw new IllegalArgumentException("Armor damage cannot be negative.");
            List<ItemCatalog.ArmorSlot> broken=new ArrayList<>();
            for(Map.Entry<ItemCatalog.ArmorSlot,ItemStack> entry:armor.entrySet()) {
                ItemStack stack=entry.getValue();
                if(stack!=null && stack.damageBy(amount)) {
                    entry.setValue(null);
                    broken.add(entry.getKey());
                }
            }
            return Collections.unmodifiableList(broken);
        }

        public Map<String,StackRecord> toRecords() {
            Map<String,StackRecord> records=new LinkedHashMap<>();
            for(ItemCatalog.ArmorSlot slot:ItemCatalog.ArmorSlot.values()) {
                ItemStack stack=armor.get(slot);
                if(stack!=null) records.put(slot.name(),stack.toRecord());
            }
            if(offhand!=null) records.put("OFFHAND",offhand.toRecord());
            return records;
        }

        public void restore(Map<String,StackRecord> records) {
            for(ItemCatalog.ArmorSlot slot:ItemCatalog.ArmorSlot.values()) armor.put(slot,null);
            offhand=null;
            if(records==null) return;
            for(Map.Entry<String,StackRecord> entry:records.entrySet()) {
                if("OFFHAND".equals(entry.getKey())) {
                    offhand=ItemStack.fromRecord(entry.getValue());
                } else {
                    ItemCatalog.ArmorSlot slot;
                    try { slot=ItemCatalog.ArmorSlot.valueOf(entry.getKey()); }
                    catch(IllegalArgumentException error) { throw new IllegalArgumentException("Unknown equipment slot.",error); }
                    ItemStack stack=ItemStack.fromRecord(entry.getValue());
                    ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(stack.getItemId());
                    if(definition==null || definition.getArmorSlot()!=slot || stack.getCount()!=1) {
                        throw new IllegalArgumentException("Saved armor does not fit its equipment slot.");
                    }
                    armor.put(slot,stack);
                }
            }
        }

        private ItemCatalog.ArmorSlot requireSlot(ItemCatalog.ArmorSlot slot) {
            if(slot==null) throw new IllegalArgumentException("Armor slot is required.");
            return slot;
        }
        private static ItemStack copy(ItemStack stack) { return stack==null?null:stack.copy(); }
    }
}
