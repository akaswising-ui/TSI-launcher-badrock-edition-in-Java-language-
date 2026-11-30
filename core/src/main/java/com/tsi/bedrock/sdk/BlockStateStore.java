package com.tsi.bedrock.sdk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Sparse side-store for block properties and block entities, keyed by world coordinates. */
public final class BlockStateStore {
    private static final int MAX_RECORDS=1_000_000;

    private static final class Position {
        final int x,y,z;
        Position(int x,int y,int z) { this.x=x; this.y=y; this.z=z; }
        @Override public boolean equals(Object value) {
            if(!(value instanceof Position)) return false;
            Position other=(Position)value;
            return x==other.x && y==other.y && z==other.z;
        }
        @Override public int hashCode() {
            int result=31*x+y;
            return 31*result+z;
        }
    }

    public static final class StateRecord {
        public int x,y,z;
        public String blockId;
        public Map<String,String> properties=new HashMap<>();
        public StateRecord() { }
        public StateRecord(int x,int y,int z,BlockState state) {
            this.x=x; this.y=y; this.z=z;
            this.blockId=state.getBlockId();
            this.properties=new HashMap<>(state.getProperties());
        }
    }

    private final Map<Position,BlockState> states=new HashMap<>();
    private final Map<Position,BlockEntityData> blockEntities=new HashMap<>();

    public synchronized BlockState getState(int x,int y,int z,String blockId) {
        BlockState state=states.get(new Position(x,y,z));
        if(state==null) return BlockState.of(blockId);
        return state.getBlockId().equals(blockId)?state:BlockState.of(blockId);
    }

    public synchronized void setState(int x,int y,int z,BlockState state) {
        if(!validPosition(x,y,z) || state==null) throw new IllegalArgumentException("Invalid block state position.");
        Position position=new Position(x,y,z);
        if(state.getProperties().isEmpty()) states.remove(position);
        else {
            ensureCapacity(states.size()+1);
            states.put(position,state);
        }
    }

    public synchronized void removeBlock(int x,int y,int z) {
        Position position=new Position(x,y,z);
        states.remove(position);
        blockEntities.remove(position);
    }

    public synchronized void putBlockEntity(int x,int y,int z,BlockEntityData data) {
        if(!validPosition(x,y,z) || data==null) throw new IllegalArgumentException("Invalid block entity position.");
        Position position=new Position(x,y,z);
        ensureCapacity(blockEntities.size()+1);
        blockEntities.put(position,data);
    }

    public synchronized BlockEntityData getBlockEntity(int x,int y,int z) {
        return blockEntities.get(new Position(x,y,z));
    }

    public synchronized BlockEntityData removeBlockEntity(int x,int y,int z) {
        return blockEntities.remove(new Position(x,y,z));
    }

    public synchronized List<StateRecord> exportStates() {
        List<StateRecord> result=new ArrayList<>();
        for(Map.Entry<Position,BlockState> entry:states.entrySet()) {
            Position p=entry.getKey();
            result.add(new StateRecord(p.x,p.y,p.z,entry.getValue()));
        }
        result.sort((a,b)->{
            int x=Integer.compare(a.x,b.x);
            if(x!=0) return x;
            int z=Integer.compare(a.z,b.z);
            return z!=0?z:Integer.compare(a.y,b.y);
        });
        return Collections.unmodifiableList(result);
    }

    public synchronized List<BlockEntityData.Record> exportBlockEntities() {
        List<BlockEntityData.Record> result=new ArrayList<>();
        for(Map.Entry<Position,BlockEntityData> entry:blockEntities.entrySet()) {
            Position p=entry.getKey();
            result.add(new BlockEntityData.Record(p.x,p.y,p.z,entry.getValue()));
        }
        result.sort((a,b)->{
            int x=Integer.compare(a.x,b.x);
            if(x!=0) return x;
            int z=Integer.compare(a.z,b.z);
            return z!=0?z:Integer.compare(a.y,b.y);
        });
        return Collections.unmodifiableList(result);
    }

    public synchronized void restore(List<StateRecord> stateRecords,
                                     List<BlockEntityData.Record> entityRecords) {
        if(stateRecords==null || entityRecords==null
                || stateRecords.size()>MAX_RECORDS || entityRecords.size()>MAX_RECORDS) {
            throw new IllegalArgumentException("World state records are missing or exceed safety limits.");
        }
        Map<Position,BlockState> restoredStates=new HashMap<>();
        Map<Position,BlockEntityData> restoredEntities=new HashMap<>();
        for(StateRecord record:stateRecords) {
            if(record==null || !validPosition(record.x,record.y,record.z)) {
                throw new IllegalArgumentException("Saved block state position is invalid.");
            }
            Position position=new Position(record.x,record.y,record.z);
            if(restoredStates.put(position,new BlockState(record.blockId,record.properties))!=null) {
                throw new IllegalArgumentException("Duplicate saved block state position.");
            }
        }
        for(BlockEntityData.Record record:entityRecords) {
            if(record==null || !validPosition(record.x,record.y,record.z)) {
                throw new IllegalArgumentException("Saved block entity position is invalid.");
            }
            Position position=new Position(record.x,record.y,record.z);
            BlockEntityData entity=new BlockEntityData(record.typeId,record.properties,record.inventory);
            if(restoredEntities.put(position,entity)!=null) {
                throw new IllegalArgumentException("Duplicate saved block entity position.");
            }
        }
        states.clear();
        states.putAll(restoredStates);
        blockEntities.clear();
        blockEntities.putAll(restoredEntities);
    }

    public synchronized void clear() {
        states.clear();
        blockEntities.clear();
    }

    private static boolean validPosition(int x,int y,int z) {
        return Math.abs((long)x)<=30_000_000L && Math.abs((long)z)<=30_000_000L
                && y>=ChunkSystems.MIN_Y && y<=ChunkSystems.MAX_Y;
    }

    private static void ensureCapacity(int size) {
        if(size>MAX_RECORDS) throw new IllegalStateException("World state store exceeds one million records.");
    }
}
