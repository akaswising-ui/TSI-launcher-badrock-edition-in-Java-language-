package com.tsi.bedrock.sdk;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Crash-conscious, compressed, per-region persistence for generated voxel chunks.
 *
 * <p>Each region stores a 32x32 chunk table. Chunk payloads are independently
 * compressed and checksummed, allowing one region to be loaded without parsing
 * a single world-sized JSON document. A versioned CURRENT manifest selects an
 * immutable snapshot directory; the manifest is the commit point.</p>
 */
public final class ChunkRegionStorage {
    public static final int REGION_CHUNKS = 32;
    public static final int MAX_REGION_ENTRIES = REGION_CHUNKS * REGION_CHUNKS;
    public static final int MAX_CHUNK_EDITS = 100_000;
    public static final int MAX_CHUNK_RAW_BYTES = 1_000_000;
    private static final int REGION_MAGIC = 0x54534952; // TSIR
    private static final int REGION_VERSION = 1;
    private static final int MANIFEST_MAGIC = 0x5453494D; // TSIM
    private static final int MANIFEST_VERSION = 1;
    private static final int MAX_REGION_FILE_BYTES = 64 * 1024 * 1024;
    private static final AtomicLong SNAPSHOT_SEQUENCE = new AtomicLong();

    private ChunkRegionStorage() { }

    private static final class RegionPos {
        final int x;
        final int z;
        RegionPos(int x, int z) { this.x = x; this.z = z; }
        @Override public boolean equals(Object value) {
            if (!(value instanceof RegionPos)) return false;
            RegionPos other=(RegionPos)value;
            return x==other.x && z==other.z;
        }
        @Override public int hashCode() { return 31*x+z; }
    }

    /**
     * Writes a complete immutable snapshot of sparse block edits.
     * The manifest switch happens only after every region file is written and verified.
     */
    public static String save(File worldDirectory, List<ChunkSystems.BlockEdit> edits)
            throws IOException {
        if (worldDirectory==null || edits==null) {
            throw new IllegalArgumentException("World directory and block edits are required.");
        }
        if (edits.size()>1_000_000) {
            throw new IOException("World contains more than one million sparse edits.");
        }

        Map<RegionPos,Map<Integer,List<ChunkSystems.BlockEdit>>> regions=new HashMap<>();
        for (ChunkSystems.BlockEdit edit:edits) {
            if (edit==null || Math.abs((long)edit.x)>30_000_000L
                    || Math.abs((long)edit.z)>30_000_000L
                    || edit.y<ChunkSystems.MIN_Y || edit.y>ChunkSystems.MAX_Y) {
                throw new IOException("Invalid block edit in region snapshot.");
            }
            ChunkSystems.ChunkPos chunk=ChunkSystems.ChunkPos.fromBlock(edit.x,edit.z);
            int rx=Math.floorDiv(chunk.x,REGION_CHUNKS);
            int rz=Math.floorDiv(chunk.z,REGION_CHUNKS);
            int localChunkX=Math.floorMod(chunk.x,REGION_CHUNKS);
            int localChunkZ=Math.floorMod(chunk.z,REGION_CHUNKS);
            int index=localChunkZ*REGION_CHUNKS+localChunkX;
            RegionPos region=new RegionPos(rx,rz);
            regions.computeIfAbsent(region,ignored->new HashMap<>())
                    .computeIfAbsent(index,ignored->new ArrayList<>()).add(edit);
        }

        if (!worldDirectory.exists() && !worldDirectory.mkdirs()) {
            throw new IOException("Could not create the world region directory.");
        }
        String snapshotId="snapshot-"+Long.toUnsignedString(
                System.currentTimeMillis(),36)+"-"+Long.toUnsignedString(
                SNAPSHOT_SEQUENCE.incrementAndGet(),36);
        File snapshotDirectory=new File(worldDirectory,snapshotId);
        if (!snapshotDirectory.mkdirs()) {
            throw new IOException("Could not create the new region snapshot directory.");
        }

        try {
            List<RegionPos> positions=new ArrayList<>(regions.keySet());
            positions.sort(Comparator.comparingInt((RegionPos p)->p.x).thenComparingInt(p->p.z));
            for (RegionPos position:positions) {
                Map<Integer,byte[]> chunkPayloads=new LinkedHashMap<>();
                List<Integer> chunkIndexes=new ArrayList<>(regions.get(position).keySet());
                Collections.sort(chunkIndexes);
                for (Integer chunkIndex:chunkIndexes) {
                    chunkPayloads.put(chunkIndex,encodeEdits(regions.get(position).get(chunkIndex)));
                }
                File regionFile=new File(snapshotDirectory,
                        "r."+position.x+"."+position.z+".tsr");
                writeRegionFile(regionFile,position.x,position.z,chunkPayloads);
                readRegionFile(regionFile,position.x,position.z);
            }

            writeManifestAtomically(worldDirectory,snapshotId,positions.size());
            pruneSnapshots(worldDirectory,snapshotId);
            return snapshotId;
        } catch (IOException | RuntimeException error) {
            deleteRecursively(snapshotDirectory);
            if (error instanceof IOException) throw (IOException)error;
            throw new IOException("Region snapshot failed validation.",error);
        }
    }

    /** Loads the currently committed snapshot, or the previous manifest after interruption. */
    public static List<ChunkSystems.BlockEdit> load(File worldDirectory) throws IOException {
        if (worldDirectory==null) throw new IllegalArgumentException("World directory is required.");
        String snapshotId=readCurrentManifest(worldDirectory);
        if (snapshotId==null) return Collections.emptyList();
        File snapshotDirectory=new File(worldDirectory,snapshotId);
        if (!snapshotDirectory.isDirectory()) {
            String backup=readBackupManifest(worldDirectory);
            if (backup==null) throw new IOException("Current region snapshot directory is missing.");
            snapshotId=backup;
            snapshotDirectory=new File(worldDirectory,snapshotId);
        }

        File[] files=snapshotDirectory.listFiles((directory,name)->
                name.startsWith("r.") && name.endsWith(".tsr"));
        if (files==null) throw new IOException("Could not list region files.");
        List<ChunkSystems.BlockEdit> result=new ArrayList<>();
        for (File file:files) {
            RegionCoordinates coordinates=parseRegionName(file.getName());
            Map<Integer,byte[]> payloads=readRegionFileWithBackup(
                    file,coordinates.x,coordinates.z);
            List<Integer> indexes=new ArrayList<>(payloads.keySet());
            Collections.sort(indexes);
            for (Integer index:indexes) {
                int chunkX=coordinates.x*REGION_CHUNKS+index%REGION_CHUNKS;
                int chunkZ=coordinates.z*REGION_CHUNKS+index/REGION_CHUNKS;
                result.addAll(decodeEdits(payloads.get(index),chunkX,chunkZ));
                if (result.size()>1_000_000) {
                    throw new IOException("Region snapshot contains more than one million edits.");
                }
            }
        }
        result.sort(Comparator.comparingInt((ChunkSystems.BlockEdit e)->e.x)
                .thenComparingInt(e->e.z).thenComparingInt(e->e.y));
        return Collections.unmodifiableList(result);
    }

    public static String currentSnapshot(File worldDirectory) throws IOException {
        return readCurrentManifest(worldDirectory);
    }

    private static byte[] encodeEdits(List<ChunkSystems.BlockEdit> edits) throws IOException {
        if (edits.size()>MAX_CHUNK_EDITS) {
            throw new IOException("A chunk contains too many sparse block edits.");
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try (DataOutputStream output=new DataOutputStream(bytes)) {
            output.writeInt(edits.size());
            for (ChunkSystems.BlockEdit edit:edits) {
                int lx=Math.floorMod(edit.x,ChunkSystems.CHUNK_SIZE);
                int lz=Math.floorMod(edit.z,ChunkSystems.CHUNK_SIZE);
                output.writeByte(lx);
                output.writeByte(lz);
                output.writeShort(edit.y);
                output.writeInt(edit.blockId);
            }
        }
        if (bytes.size()>MAX_CHUNK_RAW_BYTES) {
            throw new IOException("Chunk edit payload exceeds its raw safety limit.");
        }
        return bytes.toByteArray();
    }

    private static List<ChunkSystems.BlockEdit> decodeEdits(byte[] bytes,int chunkX,int chunkZ)
            throws IOException {
        if (bytes==null || bytes.length<4 || bytes.length>MAX_CHUNK_RAW_BYTES) {
            throw new IOException("Chunk edit payload has an invalid length.");
        }
        List<ChunkSystems.BlockEdit> result=new ArrayList<>();
        try (DataInputStream input=new DataInputStream(new ByteArrayInputStream(bytes))) {
            int count=input.readInt();
            if (count<0 || count>MAX_CHUNK_EDITS
                    || bytes.length!=4L+(long)count*8L) {
                throw new IOException("Chunk edit payload count does not match its size.");
            }
            for (int i=0;i<count;i++) {
                int lx=input.readUnsignedByte();
                int lz=input.readUnsignedByte();
                int y=input.readShort();
                int blockId=input.readInt();
                if (lx>=ChunkSystems.CHUNK_SIZE || lz>=ChunkSystems.CHUNK_SIZE
                        || y<ChunkSystems.MIN_Y || y>ChunkSystems.MAX_Y || blockId<0) {
                    throw new IOException("Chunk edit payload contains an out-of-range record.");
                }
                long x=(long)chunkX*ChunkSystems.CHUNK_SIZE+lx;
                long z=(long)chunkZ*ChunkSystems.CHUNK_SIZE+lz;
                if (Math.abs(x)>30_000_000L || Math.abs(z)>30_000_000L) {
                    throw new IOException("Chunk edit coordinate exceeds world border.");
                }
                result.add(new ChunkSystems.BlockEdit((int)x,y,(int)z,blockId));
            }
        } catch (EOFException error) {
            throw new IOException("Chunk edit payload is truncated.",error);
        }
        return result;
    }

    private static void writeRegionFile(File destination,int regionX,int regionZ,
                                        Map<Integer,byte[]> chunks) throws IOException {
        if (chunks.size()>MAX_REGION_ENTRIES) {
            throw new IOException("Region contains more than 1024 chunks.");
        }
        File temporary=new File(destination.getParentFile(),destination.getName()+".tmp");
        File backup=new File(destination.getParentFile(),destination.getName()+".bak");
        if (temporary.exists() && !temporary.delete()) {
            throw new IOException("Could not clear stale region temporary file.");
        }
        boolean committed=false;
        boolean previousMoved=false;
        try {
            try (DataOutputStream output=new DataOutputStream(new FileOutputStream(temporary))) {
                output.writeInt(REGION_MAGIC);
                output.writeInt(REGION_VERSION);
                output.writeInt(regionX);
                output.writeInt(regionZ);
                output.writeInt(chunks.size());
                List<Integer> indexes=new ArrayList<>(chunks.keySet());
                Collections.sort(indexes);
                for (Integer index:indexes) {
                    if (index<0 || index>=MAX_REGION_ENTRIES) {
                        throw new IOException("Invalid local chunk index in region.");
                    }
                    byte[] raw=chunks.get(index);
                    if (raw==null || raw.length>MAX_CHUNK_RAW_BYTES) {
                        throw new IOException("Invalid raw chunk payload.");
                    }
                    byte[] compressed=compress(raw);
                    CRC32 crc=new CRC32();
                    crc.update(raw);
                    output.writeShort(index);
                    output.writeInt(raw.length);
                    output.writeInt(compressed.length);
                    output.writeInt((int)crc.getValue());
                    output.write(compressed);
                }
                output.flush();
            }
            if (temporary.length()>MAX_REGION_FILE_BYTES) {
                throw new IOException("Compressed region file exceeds 64 MiB.");
            }
            readRegionFile(temporary,regionX,regionZ);

            if (destination.exists()) {
                if (backup.exists() && !backup.delete()) {
                    throw new IOException("Could not rotate previous region backup.");
                }
                if (!destination.renameTo(backup)) {
                    throw new IOException("Could not preserve previous region file.");
                }
                previousMoved=true;
            }
            if (!temporary.renameTo(destination)) {
                if (previousMoved && !backup.renameTo(destination)) {
                    throw new IOException("Region commit failed; previous data remains at "
                            +backup.getAbsolutePath());
                }
                previousMoved=false;
                throw new IOException("Could not commit region file.");
            }
            committed=true;
        } finally {
            if (!committed && temporary.exists()) {
                //noinspection ResultOfMethodCallIgnored
                temporary.delete();
            }
        }
    }

    private static Map<Integer,byte[]> readRegionFileWithBackup(File primary,int rx,int rz)
            throws IOException {
        try {
            return readRegionFile(primary,rx,rz);
        } catch (IOException primaryError) {
            File backup=new File(primary.getParentFile(),primary.getName()+".bak");
            if (!backup.exists()) throw primaryError;
            try {
                return readRegionFile(backup,rx,rz);
            } catch (IOException backupError) {
                primaryError.addSuppressed(backupError);
                throw primaryError;
            }
        }
    }

    private static Map<Integer,byte[]> readRegionFile(File file,int expectedX,int expectedZ)
            throws IOException {
        if (!file.isFile() || file.length()<20 || file.length()>MAX_REGION_FILE_BYTES) {
            throw new IOException("Region file is missing or outside safe size limits.");
        }
        Map<Integer,byte[]> chunks=new LinkedHashMap<>();
        Set<Integer> seen=new HashSet<>();
        try (DataInputStream input=new DataInputStream(new FileInputStream(file))) {
            if (input.readInt()!=REGION_MAGIC) throw new IOException("Region magic is invalid.");
            if (input.readInt()!=REGION_VERSION) throw new IOException("Unsupported region version.");
            int rx=input.readInt(), rz=input.readInt();
            if (rx!=expectedX || rz!=expectedZ) throw new IOException("Region coordinates do not match filename.");
            int count=input.readInt();
            if (count<0 || count>MAX_REGION_ENTRIES) throw new IOException("Region chunk count is invalid.");
            for (int i=0;i<count;i++) {
                int index=input.readUnsignedShort();
                int rawLength=input.readInt();
                int compressedLength=input.readInt();
                long expectedCrc=input.readInt()&0xffffffffL;
                if (index>=MAX_REGION_ENTRIES || !seen.add(index)
                        || rawLength<4 || rawLength>MAX_CHUNK_RAW_BYTES
                        || compressedLength<1 || compressedLength>MAX_CHUNK_RAW_BYTES) {
                    throw new IOException("Region chunk directory entry is invalid.");
                }
                byte[] compressed=new byte[compressedLength];
                input.readFully(compressed);
                byte[] raw=decompress(compressed,rawLength);
                CRC32 crc=new CRC32();
                crc.update(raw);
                if (crc.getValue()!=expectedCrc) throw new IOException("Chunk CRC mismatch.");
                chunks.put(index,raw);
            }
            if (input.read()!=-1) throw new IOException("Region file contains trailing bytes.");
        } catch (EOFException error) {
            throw new IOException("Region file is truncated.",error);
        }
        return chunks;
    }

    private static byte[] compress(byte[] raw) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        Deflater deflater=new Deflater(Deflater.BEST_SPEED);
        try (DeflaterOutputStream output=new DeflaterOutputStream(bytes,deflater,8192)) {
            output.write(raw);
        } finally {
            deflater.end();
        }
        return bytes.toByteArray();
    }

    private static byte[] decompress(byte[] compressed,int expectedLength) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(expectedLength);
        try (InflaterInputStream input=new InflaterInputStream(new ByteArrayInputStream(compressed))) {
            byte[] buffer=new byte[8192];
            int count;
            while ((count=input.read(buffer))!=-1) {
                if (bytes.size()+count>expectedLength) {
                    throw new IOException("Decompressed chunk exceeds its declared size.");
                }
                bytes.write(buffer,0,count);
            }
        }
        if (bytes.size()!=expectedLength) throw new IOException("Decompressed chunk size is incorrect.");
        return bytes.toByteArray();
    }

    private static void writeManifestAtomically(File directory,String snapshotId,int regionCount)
            throws IOException {
        File current=new File(directory,"CURRENT");
        File temporary=new File(directory,"CURRENT.tmp");
        File backup=new File(directory,"CURRENT.bak");
        String body="TSIM\n"+MANIFEST_VERSION+"\n"+snapshotId+"\n"+regionCount+"\n";
        try (FileOutputStream output=new FileOutputStream(temporary)) {
            output.write(body.getBytes(StandardCharsets.UTF_8));
            output.flush();
            output.getFD().sync();
        }
        boolean previousMoved=false;
        if (current.exists()) {
            if (backup.exists() && !backup.delete()) throw new IOException("Could not rotate region manifest backup.");
            if (!current.renameTo(backup)) throw new IOException("Could not preserve current region manifest.");
            previousMoved=true;
        }
        if (!temporary.renameTo(current)) {
            if (previousMoved) backup.renameTo(current);
            throw new IOException("Could not commit region manifest.");
        }
    }

    private static String readCurrentManifest(File directory) throws IOException {
        File current=new File(directory,"CURRENT");
        File backup=new File(directory,"CURRENT.bak");
        if (!current.isFile() && !backup.isFile()) return null;
        if (current.isFile()) {
            try {
                return parseManifest(current);
            } catch (IOException currentError) {
                if (!backup.isFile()) throw currentError;
                try { return parseManifest(backup); }
                catch (IOException backupError) {
                    currentError.addSuppressed(backupError);
                    throw currentError;
                }
            }
        }
        return parseManifest(backup);
    }

    private static String readBackupManifest(File directory) throws IOException {
        File backup=new File(directory,"CURRENT.bak");
        return backup.isFile()?parseManifest(backup):null;
    }

    private static String parseManifest(File file) throws IOException {
        if (file.length()>1024) throw new IOException("Region manifest is too large.");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try (FileInputStream input=new FileInputStream(file)) {
            byte[] buffer=new byte[256];
            int count;
            while ((count=input.read(buffer))!=-1) {
                if (bytes.size()+count>1024) throw new IOException("Region manifest is too large.");
                bytes.write(buffer,0,count);
            }
        }
        String[] lines=new String(bytes.toByteArray(),StandardCharsets.UTF_8).split("\\r?\\n");
        if (lines.length<4 || !"TSIM".equals(lines[0])) {
            throw new IOException("Region manifest is invalid.");
        }
        int version,regions;
        try {
            version=Integer.parseInt(lines[1]);
            regions=Integer.parseInt(lines[3]);
        } catch (NumberFormatException error) {
            throw new IOException("Region manifest contains an invalid number.",error);
        }
        if (version!=MANIFEST_VERSION || !lines[2].matches("snapshot-[a-z0-9-]{1,80}")) {
            throw new IOException("Region manifest is invalid.");
        }
        if (regions<0 || regions>100_000) throw new IOException("Region manifest count is invalid.");
        return lines[2];
    }

    private static final class RegionCoordinates {
        final int x,z;
        RegionCoordinates(int x,int z) { this.x=x; this.z=z; }
    }

    private static RegionCoordinates parseRegionName(String name) throws IOException {
        if (!name.matches("r.-?[0-9]+.-?[0-9]+\\.tsr")) {
            throw new IOException("Invalid region file name: "+name);
        }
        String[] parts=name.substring(2,name.length()-4).split("\\.");
        try {
            return new RegionCoordinates(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]));
        } catch (NumberFormatException error) {
            throw new IOException("Region coordinates are invalid.",error);
        }
    }

    private static void pruneSnapshots(File directory,String keep) {
        File[] snapshots=directory.listFiles(file->file.isDirectory()
                && file.getName().startsWith("snapshot-") && !file.getName().equals(keep));
        if (snapshots==null) return;
        java.util.Arrays.sort(snapshots,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        for (int i=1;i<snapshots.length;i++) deleteRecursively(snapshots[i]);
    }

    private static void deleteRecursively(File file) {
        if (file==null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children=file.listFiles();
            if (children!=null) for (File child:children) deleteRecursively(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
