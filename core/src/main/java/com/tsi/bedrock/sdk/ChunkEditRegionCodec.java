package com.tsi.bedrock.sdk;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Compact, validated binary codec for the sparse edits belonging to one chunk. */
public final class ChunkEditRegionCodec {
    private static final int MAGIC = 0x54534943; // TSIC
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 20;
    private static final int EDIT_BYTES = 8;
    private static final int MAX_EDITS = ChunkSystems.CHUNK_SIZE
            * ChunkSystems.CHUNK_SIZE * ChunkSystems.WORLD_HEIGHT;

    private ChunkEditRegionCodec() { }

    public static byte[] encode(int chunkX, int chunkZ,
                                List<ChunkSystems.BlockEdit> edits) throws IOException {
        if (edits == null || edits.size() > MAX_EDITS) {
            throw new IOException("Chunk edit list is missing or exceeds its cell capacity.");
        }
        ByteBuffer buffer = ByteBuffer.allocate(HEADER_BYTES + edits.size() * EDIT_BYTES)
                .order(ByteOrder.BIG_ENDIAN);
        buffer.putInt(MAGIC).putInt(VERSION).putInt(chunkX).putInt(chunkZ).putInt(edits.size());
        for (ChunkSystems.BlockEdit edit : edits) {
            if (edit == null || ChunkSystems.ChunkPos.fromBlock(edit.x, edit.z).x != chunkX
                    || ChunkSystems.ChunkPos.fromBlock(edit.x, edit.z).z != chunkZ
                    || edit.y < ChunkSystems.MIN_Y || edit.y > ChunkSystems.MAX_Y
                    || edit.blockId < 0) {
                throw new IOException("Chunk edit does not belong to its region record.");
            }
            int localX = Math.floorMod(edit.x, ChunkSystems.CHUNK_SIZE);
            int localZ = Math.floorMod(edit.z, ChunkSystems.CHUNK_SIZE);
            buffer.put((byte) localX).putShort((short) edit.y).put((byte) localZ)
                    .putInt(edit.blockId);
        }
        return buffer.array();
    }

    public static List<ChunkSystems.BlockEdit> decode(int expectedChunkX, int expectedChunkZ,
                                                       byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < HEADER_BYTES
                || bytes.length > HEADER_BYTES + MAX_EDITS * EDIT_BYTES) {
            throw new IOException("Chunk edit record is truncated or too large.");
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);
        if (buffer.getInt() != MAGIC || buffer.getInt() != VERSION) {
            throw new IOException("Chunk edit record magic or version is invalid.");
        }
        int chunkX = buffer.getInt();
        int chunkZ = buffer.getInt();
        int count = buffer.getInt();
        if (chunkX != expectedChunkX || chunkZ != expectedChunkZ
                || count < 0 || count > MAX_EDITS
                || bytes.length != HEADER_BYTES + count * EDIT_BYTES) {
            throw new IOException("Chunk edit record coordinates, count or length are invalid.");
        }

        List<ChunkSystems.BlockEdit> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int localX = buffer.get() & 0xff;
            int y = buffer.getShort();
            int localZ = buffer.get() & 0xff;
            int blockId = buffer.getInt();
            if (localX >= ChunkSystems.CHUNK_SIZE || localZ >= ChunkSystems.CHUNK_SIZE
                    || y < ChunkSystems.MIN_Y || y > ChunkSystems.MAX_Y || blockId < 0) {
                throw new IOException("Chunk edit record contains an invalid cell.");
            }
            int x;
            int z;
            try {
                x = Math.addExact(Math.multiplyExact(chunkX, ChunkSystems.CHUNK_SIZE), localX);
                z = Math.addExact(Math.multiplyExact(chunkZ, ChunkSystems.CHUNK_SIZE), localZ);
            } catch (ArithmeticException overflow) {
                throw new IOException("Chunk edit coordinates overflow world bounds.", overflow);
            }
            result.add(new ChunkSystems.BlockEdit(x, y, z, blockId));
        }
        return Collections.unmodifiableList(result);
    }
}
