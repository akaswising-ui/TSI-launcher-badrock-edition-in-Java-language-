package com.tsi.bedrock.sdk;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * Immutable, checksummed chunk snapshots for local worlds.
 *
 * A world-save JSON file stores player/environment metadata and one snapshot ID.
 * The snapshot contains one binary file per edited chunk, grouped into 32x32-chunk
 * region directories. A snapshot is assembled in a staging directory and renamed
 * into place only after every chunk and the manifest have been synced.
 *
 * Keeping snapshots immutable makes the metadata JSON rename the commit point:
 * the primary save and its .bak can safely refer to different complete snapshots.
 * There is no global edit-count or 64 MiB JSON payload limit.
 */
public final class ChunkRegionStorage {
    public static final int REGION_CHUNKS = 32;
    private static final int MAGIC = 0x54534958; // TSIX
    private static final int META_MAGIC = 0x5453494D; // TSIM
    private static final int FORMAT_VERSION = 1;
    private static final int HEADER_BYTES = 30;
    private static final int MAX_CHUNK_EDITS =
            ChunkSystems.CHUNK_SIZE * ChunkSystems.CHUNK_SIZE * ChunkSystems.WORLD_HEIGHT;
    private static final int MAX_PAYLOAD_BYTES = 4 + MAX_CHUNK_EDITS * 8;
    private static final Pattern SNAPSHOT_ID =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Pattern REGION_NAME = Pattern.compile("r\\.(-?[0-9]+)\\.(-?[0-9]+)");
    private static final Pattern CHUNK_NAME = Pattern.compile("c\\.(-?[0-9]+)\\.(-?[0-9]+)\\.vxc");

    private ChunkRegionStorage() { }

    /**
     * Writes a complete immutable snapshot. The caller must publish snapshotId
     * in the world metadata only after this method returns successfully.
     */
    public static void writeSnapshot(File storageRoot, String snapshotId,
                                     List<ChunkSystems.BlockEdit> edits) throws IOException {
        requireStorageRoot(storageRoot);
        requireSnapshotId(snapshotId);
        if (edits == null) throw new IOException("Chunk edit collection is missing.");

        File snapshots = storageRoot.getAbsoluteFile();
        if (!snapshots.exists() && !snapshots.mkdirs()) {
            throw new IOException("Could not create the chunk snapshot directory.");
        }
        if (!snapshots.isDirectory()) throw new IOException("Chunk snapshot path is not a directory.");

        File destination = new File(snapshots, snapshotId);
        File staging = new File(snapshots, "." + snapshotId + ".tmp");
        if (destination.exists()) throw new IOException("Chunk snapshot ID already exists.");
        if (staging.exists()) deleteRecursively(staging);
        if (!staging.mkdirs()) throw new IOException("Could not create chunk snapshot staging directory.");

        boolean published = false;
        try {
            Map<ChunkSystems.ChunkPos, Map<Integer, Integer>> grouped = new HashMap<>();
            for (ChunkSystems.BlockEdit edit : edits) {
                validateEdit(edit);
                ChunkSystems.ChunkPos position =
                        ChunkSystems.ChunkPos.fromBlock(edit.x, edit.z);
                int localX = Math.floorMod(edit.x, ChunkSystems.CHUNK_SIZE);
                int localZ = Math.floorMod(edit.z, ChunkSystems.CHUNK_SIZE);
                int localY = edit.y - ChunkSystems.MIN_Y;
                int index = (localY * ChunkSystems.CHUNK_SIZE + localZ)
                        * ChunkSystems.CHUNK_SIZE + localX;
                grouped.computeIfAbsent(position, ignored -> new HashMap<>())
                        .put(index, edit.blockId);
            }

            List<ChunkSystems.ChunkPos> positions =
                    new ArrayList<>(grouped.keySet());
            positions.sort(Comparator.comparingInt((ChunkSystems.ChunkPos p) -> p.x)
                    .thenComparingInt(p -> p.z));

            long totalEdits = 0L;
            File regionRoot = new File(staging, "region");
            for (ChunkSystems.ChunkPos position : positions) {
                Map<Integer, Integer> chunkEdits = grouped.get(position);
                if (chunkEdits == null || chunkEdits.isEmpty()) continue;
                if (chunkEdits.size() > MAX_CHUNK_EDITS) {
                    throw new IOException("A chunk contains more edits than its block capacity.");
                }
                int regionX = Math.floorDiv(position.x, REGION_CHUNKS);
                int regionZ = Math.floorDiv(position.z, REGION_CHUNKS);
                File regionDirectory = new File(regionRoot, "r." + regionX + "." + regionZ);
                if (!regionDirectory.exists() && !regionDirectory.mkdirs()) {
                    throw new IOException("Could not create region directory " + regionDirectory.getName());
                }
                File chunkFile = new File(regionDirectory,
                        "c." + position.x + "." + position.z + ".vxc");
                writeChunk(chunkFile, position, chunkEdits);
                totalEdits += chunkEdits.size();
            }

            writeManifest(new File(staging, "snapshot.meta"), snapshotId,
                    positions.size(), totalEdits);
            File manifest = new File(staging, "snapshot.meta");
            if (!manifest.isFile()) throw new IOException("Chunk snapshot manifest was not created.");
            if (!staging.renameTo(destination)) {
                throw new IOException("Could not publish the complete chunk snapshot.");
            }
            published = true;
        } finally {
            if (!published && staging.exists()) deleteRecursively(staging);
        }
    }

    /** Loads and validates every chunk in one immutable snapshot. */
    public static List<ChunkSystems.BlockEdit> readSnapshot(File storageRoot,
                                                            String snapshotId) throws IOException {
        requireStorageRoot(storageRoot);
        requireSnapshotId(snapshotId);
        File snapshot = new File(storageRoot.getAbsoluteFile(), snapshotId);
        if (!snapshot.isDirectory()) {
            throw new IOException("Required chunk snapshot is missing: " + snapshotId);
        }

        Manifest manifest = readManifest(new File(snapshot, "snapshot.meta"), snapshotId);
        File regionRoot = new File(snapshot, "region");
        List<ChunkSystems.BlockEdit> result = new ArrayList<>();
        int chunkCount = 0;
        long editCount = 0L;
        if (regionRoot.exists()) {
            if (!regionRoot.isDirectory()) throw new IOException("Chunk region path is not a directory.");
            File[] regions = regionRoot.listFiles();
            if (regions == null) throw new IOException("Could not list chunk region directories.");
            Arrays.sort(regions, Comparator.comparing(File::getName));
            for (File region : regions) {
                if (!region.isDirectory()) throw new IOException("Unexpected file in chunk region directory.");
                int[] regionPosition = parseRegionName(region.getName());
                File[] chunks = region.listFiles();
                if (chunks == null) throw new IOException("Could not list chunk files.");
                Arrays.sort(chunks, Comparator.comparing(File::getName));
                for (File chunkFile : chunks) {
                    if (!chunkFile.isFile()) throw new IOException("Unexpected directory in chunk region.");
                    int[] chunkPosition = parseChunkName(chunkFile.getName());
                    if (Math.floorDiv(chunkPosition[0], REGION_CHUNKS) != regionPosition[0]
                            || Math.floorDiv(chunkPosition[1], REGION_CHUNKS) != regionPosition[1]) {
                        throw new IOException("Chunk file is stored in the wrong region.");
                    }
                    List<ChunkSystems.BlockEdit> chunkEdits = readChunk(
                            chunkFile, chunkPosition[0], chunkPosition[1]);
                    result.addAll(chunkEdits);
                    chunkCount++;
                    editCount += chunkEdits.size();
                }
            }
        }
        if (chunkCount != manifest.chunkCount || editCount != manifest.editCount) {
            throw new IOException("Chunk snapshot manifest does not match its region files.");
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Removes unreferenced UUID snapshots after the caller has committed metadata.
     * Keep IDs referenced by both the primary metadata save and its backup.
     */
    public static void pruneSnapshots(File storageRoot, Set<String> keepIds) throws IOException {
        requireStorageRoot(storageRoot);
        if (keepIds == null) throw new IOException("Snapshot retention set is missing.");
        if (!storageRoot.exists()) return;
        if (!storageRoot.isDirectory()) throw new IOException("Chunk snapshot path is not a directory.");
        File[] entries = storageRoot.listFiles();
        if (entries == null) throw new IOException("Could not list chunk snapshots.");
        Set<String> safeKeep = new HashSet<>();
        for (String id : keepIds) {
            if (id != null && SNAPSHOT_ID.matcher(id).matches()) safeKeep.add(id);
        }
        for (File entry : entries) {
            String name = entry.getName();
            boolean snapshot = SNAPSHOT_ID.matcher(name).matches();
            boolean staging = name.matches("\\.[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.tmp");
            if (entry.isDirectory() && (snapshot || staging)
                    && (!snapshot || !safeKeep.contains(name))) {
                deleteRecursively(entry);
            }
        }
    }

    private static void writeChunk(File destination, ChunkSystems.ChunkPos position,
                                   Map<Integer, Integer> edits) throws IOException {
        List<Integer> indexes = new ArrayList<>(edits.keySet());
        Collections.sort(indexes);
        ByteArrayOutputStream payloadBytes = new ByteArrayOutputStream(4 + indexes.size() * 8);
        try (DataOutputStream payload = new DataOutputStream(payloadBytes)) {
            payload.writeInt(indexes.size());
            for (Integer index : indexes) {
                if (index == null || index < 0 || index >= MAX_CHUNK_EDITS) {
                    throw new IOException("Chunk edit index is outside the chunk bounds.");
                }
                Integer blockId = edits.get(index);
                if (blockId == null || blockId < 0) throw new IOException("Chunk block ID is invalid.");
                payload.writeInt(index);
                payload.writeInt(blockId);
            }
        }
        byte[] bytes = payloadBytes.toByteArray();
        CRC32 crc = new CRC32();
        crc.update(bytes);
        try (FileOutputStream raw = new FileOutputStream(destination);
             DataOutputStream output = new DataOutputStream(new BufferedOutputStream(raw))) {
            output.writeInt(MAGIC);
            output.writeShort(FORMAT_VERSION);
            output.writeInt(position.x);
            output.writeInt(position.z);
            output.writeInt(indexes.size());
            output.writeInt(bytes.length);
            output.writeLong(crc.getValue());
            output.write(bytes);
            output.flush();
            raw.getFD().sync();
        }
    }

    private static List<ChunkSystems.BlockEdit> readChunk(File file, int expectedChunkX,
                                                            int expectedChunkZ) throws IOException {
        long fileLength = file.length();
        if (fileLength < HEADER_BYTES + 4L
                || fileLength > HEADER_BYTES + (long) MAX_PAYLOAD_BYTES) {
            throw new IOException("Chunk file has an invalid size: " + file.getName());
        }
        byte[] all = new byte[(int) fileLength];
        try (FileInputStream source = new FileInputStream(file)) {
            int offset = 0;
            while (offset < all.length) {
                int count = source.read(all, offset, all.length - offset);
                if (count < 0) throw new IOException("Chunk file is truncated: " + file.getName());
                offset += count;
            }
            if (source.read() != -1) throw new IOException("Chunk file grew while being read.");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(all))) {
            if (input.readInt() != MAGIC) throw new IOException("Chunk file magic is invalid.");
            if (input.readUnsignedShort() != FORMAT_VERSION) {
                throw new IOException("Unsupported chunk file version.");
            }
            int chunkX = input.readInt();
            int chunkZ = input.readInt();
            int declaredCount = input.readInt();
            int payloadLength = input.readInt();
            long expectedCrc = input.readLong();
            if (chunkX != expectedChunkX || chunkZ != expectedChunkZ) {
                throw new IOException("Chunk file coordinates do not match its path.");
            }
            if (declaredCount < 1 || declaredCount > MAX_CHUNK_EDITS
                    || payloadLength != 4 + declaredCount * 8
                    || payloadLength > MAX_PAYLOAD_BYTES
                    || all.length != HEADER_BYTES + payloadLength) {
                throw new IOException("Chunk file record count or payload length is invalid.");
            }
            byte[] payloadBytes = new byte[payloadLength];
            input.readFully(payloadBytes);
            if (input.read() != -1) throw new IOException("Chunk file contains trailing data.");
            CRC32 crc = new CRC32();
            crc.update(payloadBytes);
            if (crc.getValue() != expectedCrc) throw new IOException("Chunk file checksum mismatch.");

            List<ChunkSystems.BlockEdit> edits = new ArrayList<>(declaredCount);
            Set<Integer> seen = new HashSet<>();
            try (DataInputStream payload = new DataInputStream(
                    new BufferedInputStream(new ByteArrayInputStream(payloadBytes)))) {
                int count = payload.readInt();
                if (count != declaredCount) throw new IOException("Chunk file count header mismatch.");
                for (int i = 0; i < count; i++) {
                    int index = payload.readInt();
                    int blockId = payload.readInt();
                    if (index < 0 || index >= MAX_CHUNK_EDITS || blockId < 0 || !seen.add(index)) {
                        throw new IOException("Chunk file contains an invalid or duplicate block edit.");
                    }
                    int localX = index % ChunkSystems.CHUNK_SIZE;
                    int localZ = (index / ChunkSystems.CHUNK_SIZE) % ChunkSystems.CHUNK_SIZE;
                    int localY = index / (ChunkSystems.CHUNK_SIZE * ChunkSystems.CHUNK_SIZE);
                    long worldX = (long) chunkX * ChunkSystems.CHUNK_SIZE + localX;
                    long worldZ = (long) chunkZ * ChunkSystems.CHUNK_SIZE + localZ;
                    if (Math.abs(worldX) > 30_000_000L || Math.abs(worldZ) > 30_000_000L) {
                        throw new IOException("Chunk file is outside the supported world border.");
                    }
                    edits.add(new ChunkSystems.BlockEdit((int) worldX,
                            localY + ChunkSystems.MIN_Y, (int) worldZ, blockId));
                }
                if (payload.read() != -1) throw new IOException("Chunk payload contains trailing data.");
            }
            return edits;
        } catch (java.io.EOFException error) {
            throw new IOException("Chunk file is truncated: " + file.getName(), error);
        }
    }

    private static void writeManifest(File file, String snapshotId, int chunks,
                                      long edits) throws IOException {
        try (FileOutputStream raw = new FileOutputStream(file);
             DataOutputStream output = new DataOutputStream(new BufferedOutputStream(raw))) {
            output.writeInt(META_MAGIC);
            output.writeInt(FORMAT_VERSION);
            output.writeUTF(snapshotId);
            output.writeInt(chunks);
            output.writeLong(edits);
            output.flush();
            raw.getFD().sync();
        }
    }

    private static Manifest readManifest(File file, String expectedId) throws IOException {
        if (!file.isFile() || file.length() < 18L || file.length() > 256L) {
            throw new IOException("Chunk snapshot manifest is missing or has an invalid size.");
        }
        try (DataInputStream input = new DataInputStream(
                new BufferedInputStream(new FileInputStream(file)))) {
            if (input.readInt() != META_MAGIC || input.readInt() != FORMAT_VERSION) {
                throw new IOException("Chunk snapshot manifest format is invalid.");
            }
            String id = input.readUTF();
            int chunks = input.readInt();
            long edits = input.readLong();
            if (!expectedId.equals(id) || chunks < 0 || edits < 0L || edits > Integer.MAX_VALUE
                    || input.read() != -1) {
                throw new IOException("Chunk snapshot manifest values are invalid.");
            }
            return new Manifest(chunks, edits);
        } catch (java.io.EOFException error) {
            throw new IOException("Chunk snapshot manifest is truncated.", error);
        }
    }

    private static int[] parseRegionName(String name) throws IOException {
        Matcher matcher = REGION_NAME.matcher(name);
        if (!matcher.matches()) throw new IOException("Invalid region directory name: " + name);
        return new int[]{parseCoordinate(matcher.group(1)), parseCoordinate(matcher.group(2))};
    }

    private static int[] parseChunkName(String name) throws IOException {
        Matcher matcher = CHUNK_NAME.matcher(name);
        if (!matcher.matches()) throw new IOException("Invalid chunk file name: " + name);
        return new int[]{parseCoordinate(matcher.group(1)), parseCoordinate(matcher.group(2))};
    }

    private static int parseCoordinate(String value) throws IOException {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException error) {
            throw new IOException("Chunk coordinate is outside the supported range.", error);
        }
    }

    private static void validateEdit(ChunkSystems.BlockEdit edit) throws IOException {
        if (edit == null || edit.y < ChunkSystems.MIN_Y || edit.y > ChunkSystems.MAX_Y
                || edit.blockId < 0 || Math.abs((long) edit.x) > 30_000_000L
                || Math.abs((long) edit.z) > 30_000_000L) {
            throw new IOException("Snapshot contains an invalid world edit.");
        }
    }

    private static void requireStorageRoot(File root) throws IOException {
        if (root == null) throw new IOException("Chunk storage root is required.");
    }

    private static void requireSnapshotId(String id) throws IOException {
        if (id == null || !SNAPSHOT_ID.matcher(id).matches()) {
            throw new IOException("Chunk snapshot ID must be a canonical lowercase UUID.");
        }
    }

    private static void deleteRecursively(File file) throws IOException {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw new IOException("Could not inspect " + file.getName());
            for (File child : children) deleteRecursively(child);
        }
        if (file.exists() && !file.delete()) {
            throw new IOException("Could not delete " + file.getAbsolutePath());
        }
    }

    private static final class Manifest {
        final int chunkCount;
        final long editCount;
        Manifest(int chunkCount, long editCount) {
            this.chunkCount = chunkCount;
            this.editCount = editCount;
        }
    }
}
