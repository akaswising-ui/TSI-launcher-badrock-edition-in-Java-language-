package com.tsi.bedrock.sdk;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Persistent block-entity inventories and station processing state. */
public final class BlockEntitySystems {
    private BlockEntitySystems() { }
    public static final int MAX_BLOCK_ENTITIES = 1_000_000;
    public static final int INVENTORY_SLOTS = 16;

    public static class BlockEntity {
        private final String typeId;
        private final BlockStateSystems.Position position;
        private final Map<String,String> properties=new LinkedHashMap<>();
        private final Map<Integer,ItemStackSystems.ItemStack> slots=new HashMap<>();

        public BlockEntity(String typeId,int x,int y,int z) {
            if(typeId==null || !typeId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException("Block entity type ID must be namespaced.");
            }
            this.typeId=typeId;
            this.position=new BlockStateSystems.Position(x,y,z);
        }
        public String getTypeId() { return typeId; }
        public BlockStateSystems.Position getPosition() { return position; }
        public synchronized Map<String,String> getProperties() {
            return Collections.unmodifiableMap(new LinkedHashMap<>(properties));
        }
        public synchronized void setProperty(String key,String value) {
            if(key==null || !key.matches("[a-z0-9_.-]{1,64}") || value==null || value.length()>512) {
                throw new IllegalArgumentException("Block entity property is invalid.");
            }
            properties.put(key,value);
        }
        public synchronized String getProperty(String key) { return properties.get(key); }
        public synchronized ItemStackSystems.ItemStack getSlot(int slot) {
            checkSlot(slot);
            ItemStackSystems.ItemStack value=slots.get(slot);
            return value==null?null:value.copy();
        }
        public synchronized void setSlot(int slot,ItemStackSystems.ItemStack stack) {
            checkSlot(slot);
            if(stack==null || stack.isEmpty()) slots.remove(slot);
            else slots.put(slot,stack.copy());
        }
        public synchronized int insert(int slot,ItemStackSystems.ItemStack stack) {
            checkSlot(slot);
            if(stack==null || stack.isEmpty()) return 0;
            ItemStackSystems.ItemStack existing=slots.get(slot);
            if(existing==null) {
                int amount=Math.min(stack.getCount(),stack.getMaximumStack());
                ItemStackSystems.ItemStack added=stack.copy();
                if(amount<added.getCount()) added.remove(added.getCount()-amount);
                slots.put(slot,added);
                return amount;
            }
            if(!existing.canStackWith(stack)) return 0;
            int moved=Math.min(stack.getCount(),existing.getMaximumStack()-existing.getCount());
            if(moved<=0) return 0;
            existing.add(moved);
            return moved;
        }
        public synchronized ItemStackSystems.ItemStack extract(int slot,int amount) {
            checkSlot(slot);
            if(amount<1) throw new IllegalArgumentException("Extraction amount must be positive.");
            ItemStackSystems.ItemStack existing=slots.get(slot);
            if(existing==null) return null;
            int moved=Math.min(amount,existing.getCount());
            ItemStackSystems.ItemStack result=existing.copy();
            if(moved<result.getCount()) result.remove(result.getCount()-moved);
            existing.remove(moved);
            if(existing.isEmpty()) slots.remove(slot);
            return result;
        }
        protected synchronized Map<Integer,ItemStackSystems.StackRecord> copySlotRecords() {
            Map<Integer,ItemStackSystems.StackRecord> result=new LinkedHashMap<>();
            for(Map.Entry<Integer,ItemStackSystems.ItemStack> entry:slots.entrySet()) {
                result.put(entry.getKey(),entry.getValue().toRecord());
            }
            return result;
        }
        protected synchronized void restoreBase(BlockEntityRecord record) {
            properties.clear();
            slots.clear();
            if(record.properties!=null) properties.putAll(record.properties);
            if(record.slots!=null) {
                for(Map.Entry<Integer,ItemStackSystems.StackRecord> entry:record.slots.entrySet()) {
                    checkSlot(entry.getKey());
                    slots.put(entry.getKey(),ItemStackSystems.ItemStack.fromRecord(entry.getValue()));
                }
            }
        }
        public synchronized BlockEntityRecord toRecord() {
            BlockEntityRecord record=new BlockEntityRecord();
            record.typeId=typeId;
            record.x=position.x; record.y=position.y; record.z=position.z;
            record.properties=new LinkedHashMap<>(properties);
            record.slots=copySlotRecords();
            return record;
        }
        protected static void checkSlot(int slot) {
            if(slot<0 || slot>=INVENTORY_SLOTS) throw new IndexOutOfBoundsException("Block entity slot "+slot);
        }
    }

    /**
     * Station slot contract: 0-5 ingredient inputs, 6 fuel/blaze powder,
     * 7 output and 8 byproduct. Progress, fuel and charges are world data.
     */
    public static final class StationBlockEntity extends BlockEntity {
        private final StationRecipeSystem.Station station;
        private int remainingFuelTicks;
        private int brewingCharges;
        private int progressTicks;
        private int totalProgressTicks;
        private String activeRecipeId;
        private String activeOutputId;
        private int activeOutputCount;

        public StationBlockEntity(StationRecipeSystem.Station station,int x,int y,int z) {
            super(requireStation(station).getBlockId(),x,y,z);
            this.station=station;
        }

        public StationRecipeSystem.Station getStation() { return station; }
        public synchronized int getRemainingFuelTicks() { return remainingFuelTicks; }
        public synchronized int getBrewingCharges() { return brewingCharges; }
        public synchronized int getProgressTicks() { return progressTicks; }
        public synchronized int getTotalProgressTicks() { return totalProgressTicks; }
        public synchronized boolean isProcessing() { return activeRecipeId!=null; }
        public synchronized String getActiveRecipeId() { return activeRecipeId; }

        public synchronized boolean canStart(StationRecipeSystem.Recipe recipe) {
            if(recipe==null || recipe.getStation()!=station || activeRecipeId!=null) return false;
            ItemCatalog catalog=ItemCatalog.standard();
            int[] available=new int[6];
            for(int i=0;i<6;i++) {
                ItemStackSystems.ItemStack stack=getSlot(i);
                available[i]=stack==null?0:stack.getCount();
            }
            for(Map.Entry<String,Integer> ingredient:recipe.getIngredients().entrySet()) {
                int required=ingredient.getValue();
                for(int i=0;i<6 && required>0;i++) {
                    ItemStackSystems.ItemStack stack=getSlot(i);
                    if(stack!=null && stack.getItemId().equals(ingredient.getKey())) {
                        int take=Math.min(required,available[i]);
                        available[i]-=take;
                        required-=take;
                    }
                }
                if(required>0) return false;
            }
            ItemStackSystems.ItemStack output=getSlot(7);
            if(output!=null) {
                if(!output.getItemId().equals(recipe.getOutputId())
                        || !output.getEnchantments().isEmpty() || !output.getComponents().isEmpty()
                        || output.getDamage()!=0
                        || output.getCount()+recipe.getOutputCount()>output.getMaximumStack()) return false;
            } else if(recipe.getOutputCount()>catalog.getMaxStack(recipe.getOutputId())) return false;

            if(station.usesFuel() && remainingFuelTicks<recipe.getCookTicks()) {
                ItemStackSystems.ItemStack fuel=getSlot(6);
                ItemCatalog.ItemDefinition definition=fuel==null?null:catalog.get(fuel.getItemId());
                if(definition==null || definition.getFuelTicks()<=0) return false;
            }
            if(station==StationRecipeSystem.Station.BREWING_STAND && brewingCharges<=0) {
                ItemStackSystems.ItemStack fuel=getSlot(6);
                if(fuel==null || !"tsi:blaze_powder".equals(fuel.getItemId())) return false;
            }
            return true;
        }

        /** Consumes inputs transactionally and starts a persistent processing job. */
        public synchronized boolean start(StationRecipeSystem.Recipe recipe) {
            if(!canStart(recipe)) return false;
            for(Map.Entry<String,Integer> ingredient:recipe.getIngredients().entrySet()) {
                int remaining=ingredient.getValue();
                for(int i=0;i<6 && remaining>0;i++) {
                    ItemStackSystems.ItemStack stack=getSlot(i);
                    if(stack==null || !stack.getItemId().equals(ingredient.getKey())) continue;
                    int take=Math.min(remaining,stack.getCount());
                    ItemStackSystems.ItemStack mutable=copySlot(i);
                    mutable.remove(take);
                    setSlot(i,mutable.isEmpty()?null:mutable);
                    remaining-=take;
                }
                if(remaining!=0) throw new IllegalStateException("Station input changed during a validated start.");
            }
            if(station.usesFuel() && remainingFuelTicks<recipe.getCookTicks()) {
                consumeFuelFor(recipe.getCookTicks());
            } else if(station==StationRecipeSystem.Station.BREWING_STAND && brewingCharges<=0) {
                consumeOneFromSlot(6);
                brewingCharges=20;
            }
            activeRecipeId=recipe.getId();
            activeOutputId=recipe.getOutputId();
            activeOutputCount=recipe.getOutputCount();
            totalProgressTicks=Math.max(1,recipe.getCookTicks());
            progressTicks=0;
            return true;
        }

        /** Advances one game tick; a missing fuel item pauses instead of deleting progress. */
        public synchronized boolean tick() {
            if(activeRecipeId==null) return false;
            if(progressTicks>=totalProgressTicks && !canFitOutput()) return false;
            if(station.usesFuel()) {
                if(remainingFuelTicks<=0 && !consumeFuelFor(1)) return false;
                remainingFuelTicks--;
            } else if(station==StationRecipeSystem.Station.BREWING_STAND) {
                if(brewingCharges<=0) return false;
                brewingCharges--;
            }
            progressTicks=Math.min(totalProgressTicks,progressTicks+1);
            if(progressTicks<totalProgressTicks) return true;
            ItemStackSystems.ItemStack output=getSlot(7);
            if(output==null) setSlot(7,new ItemStackSystems.ItemStack(activeOutputId,activeOutputCount));
            else {
                ItemStackSystems.ItemStack merged=copySlot(7);
                int moved=merged.add(activeOutputCount);
                if(moved!=activeOutputCount) return true;
                setSlot(7,merged);
            }
            activeRecipeId=null; activeOutputId=null; activeOutputCount=0;
            progressTicks=0; totalProgressTicks=0;
            return true;
        }

        private boolean canFitOutput() {
            ItemStackSystems.ItemStack output=getSlot(7);
            if(output==null) return activeOutputCount>0
                    && activeOutputCount<=ItemCatalog.standard().getMaxStack(activeOutputId);
            return output.canStackWith(new ItemStackSystems.ItemStack(activeOutputId,1))
                    && output.getCount()+activeOutputCount<=output.getMaximumStack();
        }

        private boolean consumeFuelFor(int minimumTicks) {
            ItemStackSystems.ItemStack fuel=copySlot(6);
            if(fuel==null) return false;
            ItemCatalog.ItemDefinition definition=ItemCatalog.standard().get(fuel.getItemId());
            if(definition==null || definition.getFuelTicks()<=0) return false;
            fuel.remove(1);
            setSlot(6,fuel.isEmpty()?null:fuel);
            remainingFuelTicks=Math.min(100000,remainingFuelTicks+definition.getFuelTicks());
            return remainingFuelTicks>=minimumTicks;
        }

        private void consumeOneFromSlot(int slot) {
            ItemStackSystems.ItemStack stack=copySlot(slot);
            if(stack==null || stack.getCount()<1) return;
            stack.remove(1);
            setSlot(slot,stack.isEmpty()?null:stack);
        }

        private ItemStackSystems.ItemStack copySlot(int slot) { return getSlot(slot); }

        public synchronized void restoreStationState(int fuelTicks,int charges,int progress,
                int total,String recipeId,String outputId,int outputCount) {
            if(fuelTicks<0 || fuelTicks>100000 || charges<0 || charges>20
                    || progress<0 || total<0 || total>100000 || progress>total
                    || (recipeId==null)!=(outputId==null)
                    || (recipeId==null && outputCount!=0)
                    || (recipeId!=null && (outputCount<1 || outputCount>64 || total<1))) {
                throw new IllegalArgumentException("Saved station processing state is invalid.");
            }
            remainingFuelTicks=fuelTicks; brewingCharges=charges;
            progressTicks=progress; totalProgressTicks=total;
            activeRecipeId=recipeId; activeOutputId=outputId; activeOutputCount=outputCount;
        }

        @Override public synchronized BlockEntityRecord toRecord() {
            BlockEntityRecord record=super.toRecord();
            record.properties.put("fuelTicks",Integer.toString(remainingFuelTicks));
            record.properties.put("brewingCharges",Integer.toString(brewingCharges));
            record.properties.put("progressTicks",Integer.toString(progressTicks));
            record.properties.put("totalProgressTicks",Integer.toString(totalProgressTicks));
            if(activeRecipeId!=null) {
                record.properties.put("activeRecipeId",activeRecipeId);
                record.properties.put("activeOutputId",activeOutputId);
                record.properties.put("activeOutputCount",Integer.toString(activeOutputCount));
            }
            return record;
        }

        private static StationRecipeSystem.Station requireStation(StationRecipeSystem.Station station) {
            if(station==null) throw new IllegalArgumentException("Station type is required.");
            return station;
        }
    }

    /** Gson-friendly record shared by normal containers and station block entities. */
    public static final class BlockEntityRecord {
        public String typeId;
        public int x;
        public int y;
        public int z;
        public Map<String,String> properties=new LinkedHashMap<>();
        public Map<Integer,ItemStackSystems.StackRecord> slots=new LinkedHashMap<>();
        public BlockEntityRecord() { }
    }

    public static final class Store {
        private final Map<BlockStateSystems.Position,BlockEntity> entities=new HashMap<>();

        public synchronized BlockEntity get(int x,int y,int z) {
            return entities.get(new BlockStateSystems.Position(x,y,z));
        }
        public synchronized BlockEntity createContainer(String typeId,int x,int y,int z) {
            BlockEntity entity=new BlockEntity(typeId,x,y,z);
            entities.put(entity.getPosition(),entity);
            return entity;
        }
        public synchronized StationBlockEntity createStation(StationRecipeSystem.Station station,
                                                              int x,int y,int z) {
            StationBlockEntity entity=new StationBlockEntity(station,x,y,z);
            entities.put(entity.getPosition(),entity);
            return entity;
        }
        public synchronized void remove(int x,int y,int z) {
            entities.remove(new BlockStateSystems.Position(x,y,z));
        }
        public synchronized int size() { return entities.size(); }
        public synchronized List<BlockEntityRecord> exportRecords() {
            List<BlockEntity> ordered=new ArrayList<>(entities.values());
            ordered.sort((a,b)->a.getPosition().compareTo(b.getPosition()));
            List<BlockEntityRecord> records=new ArrayList<>(ordered.size());
            for(BlockEntity entity:ordered) records.add(entity.toRecord());
            return Collections.unmodifiableList(records);
        }
        public synchronized void restoreRecords(List<BlockEntityRecord> records,
                                                StationRecipeSystem recipeSystem) throws IOException {
            if(records==null || records.size()>MAX_BLOCK_ENTITIES || recipeSystem==null) {
                throw new IOException("Block-entity records are missing or exceed the safety limit.");
            }
            Map<BlockStateSystems.Position,BlockEntity> restored=new HashMap<>();
            for(BlockEntityRecord record:records) {
                try {
                    if(record==null || record.typeId==null) throw new IllegalArgumentException("Missing block entity type.");
                    BlockStateSystems.Position position=new BlockStateSystems.Position(record.x,record.y,record.z);
                    BlockEntity entity=stationForType(record.typeId,record.x,record.y,record.z);
                    entity.restoreBase(record);
                    if(entity instanceof StationBlockEntity) {
                        Map<String,String> p=record.properties==null?Collections.emptyMap():record.properties;
                        StationBlockEntity station=(StationBlockEntity)entity;
                        station.restoreStationState(parseInt(p,"fuelTicks",0),
                                parseInt(p,"brewingCharges",0),parseInt(p,"progressTicks",0),
                                parseInt(p,"totalProgressTicks",0),p.get("activeRecipeId"),
                                p.get("activeOutputId"),parseInt(p,"activeOutputCount",0));
                        if(p.get("activeRecipeId")!=null
                                && recipeSystem.getRecipeById(p.get("activeRecipeId"))==null) {
                            throw new IllegalArgumentException("Unknown active station recipe.");
                        }
                    }
                    if(restored.put(position,entity)!=null) {
                        throw new IllegalArgumentException("Duplicate block entity position.");
                    }
                } catch(RuntimeException error) {
                    throw new IOException("Saved block entity is invalid.",error);
                }
            }
            entities.clear();
            entities.putAll(restored);
        }

        private static BlockEntity stationForType(String typeId,int x,int y,int z) {
            for(StationRecipeSystem.Station station:StationRecipeSystem.Station.values()) {
                if(station.getBlockId().equals(typeId)) return new StationBlockEntity(station,x,y,z);
            }
            return new BlockEntity(typeId,x,y,z);
        }
        private static int parseInt(Map<String,String> values,String key,int fallback) {
            String value=values.get(key);
            return value==null?fallback:Integer.parseInt(value);
        }
    }
}
