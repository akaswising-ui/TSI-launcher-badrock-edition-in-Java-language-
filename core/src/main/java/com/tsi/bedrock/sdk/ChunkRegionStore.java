package com.tsi.bedrock.sdk;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Append-only, crash-recoverable region storage for generated voxel chunks.
 *
 * A region contains 32 x 32 chunk indexes. Chunk payloads are compressed and
 * checksummed. Every index entry has two independently checksummed generations;
 * a torn index update therefore falls back to its previous valid generation.
 * No LibGDX or Android APIs are used, so the store is usable by the desktop JVM.
 */
public final class ChunkRegionStore implements AutoCloseable {
    public static final int REGION_CHUNKS = 32;
    public static final int MAX_RAW_CHUNK_BYTES = 4 * 1024 * 1024;
    private static final int MAGIC = 0x54534952; // TSIR
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 8;
    private static final int COPIES_PER_CHUNK = 2;
    private static final int INDEX_RECORD_BYTES = 32;
    private static final int INDEX_SLOT_BYTES = COPIES_PER_CHUNK * INDEX_RECORD_BYTES;
    private static final int ENTRY_COUNT = REGION_CHUNKS * REGION_CHUNKS;
    private static final long HEADER_SIZE = HEADER_BYTES + (long) ENTRY_COUNT * INDEX_SLOT_BYTES;
    private static final int MAX_COMPRESSED_CHUNK_BYTES = MAX_RAW_CHUNK_BYTES + 1024 * 64;

    /** World chunk coordinates, not region-local coordinates. */
    public static final class ChunkCoordinate {
        public final int x;
        public final int z;

        public ChunkCoordinate(int x, int z) {
            this.x = x;
            this.z = z;
        }

        @Override public boolean equals(Object value) {
            if (this == value) return true;
            if (!(value instanceof ChunkCoordinate)) return false;
            ChunkCoordinate other = (ChunkCoordinate) value;
            return x == other.x && z == other.z;
        }

        @Override public int hashCode() { return 31 * x + z; }
        @Override public String toString() { return x + "," + z; }
    }

    private static final class IndexRecord {
        final boolean valid;
        final long generation;
        final long offset;
        final int compressedLength;
        final int rawLength;
        final int payloadCrc;

        IndexRecord(boolean valid, long generation, long offset,
                    int compressedLength, int rawLength, int payloadCrc) {
            this.valid = valid;
            this.generation = generation;
            this.offset = offset;
            this.compressedLength = compressedLength;
            this.rawLength = rawLength;
            this.payloadCrc = payloadCrc;
        }

        boolean isLive() { return valid && offset > 0L; }
    }

    private final Path root;
    private boolean closed;

    public ChunkRegionStore(Path root) throws IOException {
        if (root == null) throw new IllegalArgumentException("Region directory is required.");
        this.root = root.toAbsolutePath().normalize();
        Files.createDirectories(this.root);
        if (!Files.isDirectory(this.root)) throw new IOException("Region path is not a directory.");
    }

    public synchronized Path getRoot() { return root; }

    /** Writes or replaces a chunk. A zero-length payload is not allowed; use removeChunk. */
    public synchronized void writeChunk(int chunkX, int chunkZ, byte[] raw) throws IOException {
        ensureOpen();
        if (raw == null || raw.length == 0 || raw.length > MAX_RAW_CHUNK_BYTES) {
            throw new IOException("Chunk payload is empty or exceeds the 4 MiB safety limit.");
        }
        byte[] compressed = compress(raw);
        if (compressed.length > MAX_COMPRESSED_CHUNK_BYTES) {
            throw new IOException("Compressed chunk payload exceeds the storage limit.");
        }
        Path path = regionPath(chunkX, chunkZ);
        try (RandomAccessFile file = openRegion(path)) {
            int index = localIndex(chunkX, chunkZ);
            IndexRecord first = readIndex(file, index, 0);
            IndexRecord second = readIndex(file, index, 1);
            int targetCopy = !first.valid ? 0 : !second.valid ? 1
                    : first.generation <= second.generation ? 0 : 1;
            long generation = Math.max(first.valid ? first.generation : 0L,
                    second.valid ? second.generation : 0L) + 1L;
            long offset = Math.max(file.length(), HEADER_SIZE);
            file.seek(offset);
            file.write(compressed);
            file.getFD().sync();

            long indexOffset = indexOffset(index, targetCopy);
            writeIndex(file, indexOffset, new IndexRecord(true, generation, offset,
                    compressed.length, raw.length, (int) crc(raw)));
            file.getFD().sync();
        }
    }

    /** Reads a chunk or returns null when no live record exists. */
    public synchronized byte[] readChunk(int chunkX, int chunkZ) throws IOException {
        ensureOpen();
        Path path = regionPath(chunkX, chunkZ);
        if (!Files.exists(path)) return null;
        try (RandomAccessFile file = openRegion(path)) {
            IndexRecord record = bestIndex(file, localIndex(chunkX, chunkZ));
            return record == null || !record.isLive() ? null : readPayload(file, record);
        }
    }

    /** Writes a tombstone; the old payload remains on disk until compaction. */
    public synchronized void removeChunk(int chunkX, int chunkZ) throws IOException {
        ensureOpen();
        Path path = regionPath(chunkX, chunkZ);
        if (!Files.exists(path)) return;
        try (RandomAccessFile file = openRegion(path)) {
            int index = localIndex(chunkX, chunkZ);
            IndexRecord first = readIndex(file, index, 0);
            IndexRecord second = readIndex(file, index, 1);
            int targetCopy = !first.valid ? 0 : !second.valid ? 1
                    : first.generation <= second.generation ? 0 : 1;
            long generation = Math.max(first.valid ? first.generation : 0L,
                    second.valid ? second.generation : 0L) + 1L;
            writeIndex(file, indexOffset(index, targetCopy),
                    new IndexRecord(true, generation, 0L, 0, 0, 0));
            file.getFD().sync();
        }
    }

    /** Lists live chunk coordinates without inflating their payloads. */
    public synchronized List<ChunkCoordinate> listStoredChunks() throws IOException {
        ensureOpen();
        List<ChunkCoordinate> result = new ArrayList<>();
        try (java.util.stream.Stream<Path> files = Files.list(root)) {
            Path[] paths = files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().matches("r\\.-?[0-9]+\\.-?[0-9]+\\.treg"))
                    .toArray(Path[]::new);
            for (Path path : paths) {
                int[] region = parseRegionName(path);
                try (RandomAccessFile file = openRegion(path)) {
                    for (int index = 0; index < ENTRY_COUNT; index++) {
                        IndexRecord record = bestIndex(file, index);
                        if (record == null || !record.isLive()) continue;
                        int localX = index % REGION_CHUNKS;
                        int localZ = index / REGION_CHUNKS;
                        result.add(new ChunkCoordinate(region[0] * REGION_CHUNKS + localX,
                                region[1] * REGION_CHUNKS + localZ));
                    }
                }
            }
        }
        result.sort((a, b) -> {
            int x = Integer.compare(a.x, b.x);
            return x != 0 ? x : Integer.compare(a.z, b.z);
        });
        return Collections.unmodifiableList(result);
    }

    /** Reads all persisted chunks; useful when rebuilding a world from region storage. */
    public synchronized List<StoredChunk> readAllChunks() throws IOException {
        ensureOpen();
        List<StoredChunk> result = new ArrayList<>();
        for (ChunkCoordinate coordinate : listStoredChunks()) {
            byte[] bytes = readChunk(coordinate.x, coordinate.z);
            if (bytes != null) result.add(new StoredChunk(coordinate, bytes));
        }
        return Collections.unmodifiableList(result);
    }

    public static final class StoredChunk {
        private final ChunkCoordinate coordinate;
        private final byte[] data;

        private StoredChunk(ChunkCoordinate coordinate, byte[] data) {
            this.coordinate = coordinate;
            this.data = data;
        }

        public ChunkCoordinate getCoordinate() { return coordinate; }
        public byte[] getData() { return data.clone(); }
    }

    /**
     * Rewrites a region into a compact temporary file, then atomically replaces
     * the original. This bounds append-only growth after many edits to one chunk.
     */
    public synchronized void compactRegion(int regionX, int regionZ) throws IOException {
        ensureOpen();
        Path source = root.resolve(fileName(regionX, regionZ));
        if (!Files.exists(source)) return;
        Path temporary = root.resolve(fileName(regionX, regionZ) + ".compact");
        Files.deleteIfExists(temporary);
        initializeRegion(temporary);
        try (RandomAccessFile input = openRegion(source);
             RandomAccessFile output = new RandomAccessFile(temporary.toFile(), "rw")) {
            for (int index = 0; index < ENTRY_COUNT; index++) {
                IndexRecord record = bestIndex(input, index);
                if (record == null || !record.isLive()) continue;
                byte[] raw = readPayload(input, record);
                appendPayload(output, index, raw);
            }
            output.getFD().sync();
        } catch (Exception error) {
            Files.deleteIfExists(temporary);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Region compaction failed.", error);
        }
        try {
            Files.move(temporary, source, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temporary, source, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException error) {
            Files.deleteIfExists(temporary);
            throw error;
        }
    }

    private void appendPayload(RandomAccessFile file, int index, byte[] raw) throws IOException {
        byte[] compressed = compress(raw);
        long offset = Math.max(file.length(), HEADER_SIZE);
        file.seek(offset);
        file.write(compressed);
        writeIndex(file, indexOffset(index, 0),
                new IndexRecord(true, 1L, offset, compressed.length, raw.length, (int) crc(raw)));
    }

    private static byte[] readPayload(RandomAccessFile file, IndexRecord record) throws IOException {
        if (record.compressedLength < 1 || record.compressedLength > MAX_COMPRESSED_CHUNK_BYTES
                || record.rawLength < 1 || record.rawLength > MAX_RAW_CHUNK_BYTES
                || record.offset < HEADER_SIZE
                || record.offset + record.compressedLength > file.length()) {
            throw new IOException("Region index points to an invalid chunk payload.");
        }
        byte[] compressed = new byte[record.compressedLength];
        file.seek(record.offset);
        file.readFully(compressed);
        byte[] raw = decompress(compressed, record.rawLength);
        if (raw.length != record.rawLength || crc(raw) != record.payloadCrc) {
            throw new IOException("Chunk payload failed its length or CRC check.");
        }
        return raw;
    }

    private static byte[] compress(byte[] raw) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DeflaterOutputStream output = new DeflaterOutputStream(bytes)) {
            output.write(raw);
        }
        return bytes.toByteArray();
    }

    private static byte[] decompress(byte[] compressed, int expectedLength) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.min(expectedLength, 65536));
        try (InflaterInputStream input = new InflaterInputStream(new ByteArrayInputStream(compressed))) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (bytes.size() + count > MAX_RAW_CHUNK_BYTES
                        || bytes.size() + count > expectedLength) {
                    throw new IOException("Inflated chunk exceeds its declared size.");
                }
                bytes.write(buffer, 0, count);
            }
        }
        return bytes.toByteArray();
    }

    private static long crc(byte[] value) {
        CRC32 crc = new CRC32();
        crc.update(value);
        return crc.getValue();
    }

    private static void initializeRegion(Path path) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            file.setLength(HEADER_SIZE);
            file.seek(0L);
            file.writeInt(MAGIC);
            file.writeInt(VERSION);
            file.getFD().sync();
        }
    }

    private static RandomAccessFile openRegion(Path path) throws IOException {
        if (!Files.exists(path) || Files.size(path) == 0L) initializeRegion(path);
        RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw");
        if (file.length() < HEADER_SIZE) {
            file.close();
            throw new IOException("Region file header is truncated.");
        }
        file.seek(0L);
        if (file.readInt() != MAGIC || file.readInt() != VERSION) {
            file.close();
            throw new IOException("Region file magic or version is invalid.");
        }
        return file;
    }

    private static IndexRecord bestIndex(RandomAccessFile file, int index) throws IOException {
        IndexRecord first = readIndex(file, index, 0);
        IndexRecord second = readIndex(file, index, 1);
        if (!first.valid && !second.valid) return null;
        if (!first.valid) return second;
        if (!second.valid) return first;
        return first.generation >= second.generation ? first : second;
    }

    private static IndexRecord readIndex(RandomAccessFile file, int index, int copy)
            throws IOException {
        file.seek(indexOffset(index, copy));
        byte[] bytes = new byte[INDEX_RECORD_BYTES];
        file.readFully(bytes);
        boolean allZero = true;
        for (byte value : bytes) if (value != 0) { allZero = false; break; }
        if (allZero) return new IndexRecord(true, 0L, 0L, 0, 0, 0);

        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        long generation = buffer.getLong();
        long offset = buffer.getLong();
        int compressedLength = buffer.getInt();
        int rawLength = buffer.getInt();
        int payloadCrc = buffer.getInt();
        int metadataCrc = buffer.getInt();
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, INDEX_RECORD_BYTES - Integer.BYTES);
        if (metadataCrc != (int) crc.getValue() || generation <= 0L) {
            return new IndexRecord(false, 0L, 0L, 0, 0, 0);
        }
        boolean tombstone = offset == 0L && compressedLength == 0
                && rawLength == 0 && payloadCrc == 0;
        boolean live = offset >= HEADER_SIZE && compressedLength > 0
                && compressedLength <= MAX_COMPRESSED_CHUNK_BYTES
                && rawLength > 0 && rawLength <= MAX_RAW_CHUNK_BYTES
                && offset + compressedLength <= file.length();
        if (!tombstone && !live) return new IndexRecord(false, 0L, 0L, 0, 0, 0);
        return new IndexRecord(true, generation, offset, compressedLength, rawLength, payloadCrc);
    }

    private static void writeIndex(RandomAccessFile file, long offset, IndexRecord record)
            throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(INDEX_RECORD_BYTES);
        buffer.putLong(record.generation).putLong(record.offset)
                .putInt(record.compressedLength).putInt(record.rawLength).putInt(record.payloadCrc);
        CRC32 crc = new CRC32();
        crc.update(buffer.array(), 0, INDEX_RECORD_BYTES - Integer.BYTES);
        buffer.putInt((int) crc.getValue());
        file.seek(offset);
        file.write(buffer.array());
    }

    private static long indexOffset(int index, int copy) {
        if (index < 0 || index >= ENTRY_COUNT || copy < 0 || copy >= COPIES_PER_CHUNK) {
            throw new IllegalArgumentException("Region index slot is outside bounds.");
        }
        return HEADER_BYTES + (long) index * INDEX_SLOT_BYTES
                + (long) copy * INDEX_RECORD_BYTES;
    }

    private Path regionPath(int chunkX, int chunkZ) {
        int regionX = Math.floorDiv(chunkX, REGION_CHUNKS);
        int regionZ = Math.floorDiv(chunkZ, REGION_CHUNKS);
        return root.resolve(fileName(regionX, regionZ));
    }

    private static String fileName(int regionX, int regionZ) {
        return "r." + regionX + "." + regionZ + ".treg";
    }

    private static int localIndex(int chunkX, int chunkZ) {
        return Math.floorMod(chunkZ, REGION_CHUNKS) * REGION_CHUNKS
                + Math.floorMod(chunkX, REGION_CHUNKS);
    }

    private static int[] parseRegionName(Path path) throws IOException {
        String name = path.getFileName().toString();
        String[] parts = name.substring(0, name.length() - ".treg".length()).split("\\.");
        if (parts.length != 3 || !"r".equals(parts[0])) {
            throw new IOException("Invalid region file name: " + name);
        }
        try {
            return new int[]{Integer.parseInt(parts[1]), Integer.parseInt(parts[2])};
        } catch (NumberFormatException error) {
            throw new IOException("Invalid region coordinates in file name: " + name, error);
        }
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Chunk region store is closed.");
    }

    @Override public synchronized void close() { closed = true; }
}
