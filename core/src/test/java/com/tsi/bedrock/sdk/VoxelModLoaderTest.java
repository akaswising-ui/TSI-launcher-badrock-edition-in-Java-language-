package com.tsi.bedrock.sdk;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;

public class VoxelModLoaderTest {
    private static final String EMPTY_BLOCKS = "{\"blocks\":[]}";

    @Test
    public void readsNamespacedBlockFromTmodArchive() throws Exception {
        byte[] archive = createArchive(
                "{\"id\":\"example.ruby\",\"name\":\"Ruby Blocks\",\"version\":\"1.0.0\"}",
                "{\"blocks\":[{\"id\":\"example:ruby_ore\",\"name\":\"Ruby Ore\",\"color\":\"#C83F62\",\"hardness\":3.0}]}"
        );

        VoxelModLoader.ModDefinition result = VoxelModLoader.inspect(
                new ByteArrayInputStream(archive), "ruby.tmod");

        assertEquals("example.ruby", result.getId());
        assertEquals(1, result.getBlocks().size());
        assertEquals("example:ruby_ore", result.getBlocks().get(0).getId());
        assertEquals("Ruby Ore", result.getBlocks().get(0).getName());
    }

    @Test
    public void acceptsSingleCharacterModIds() throws Exception {
        byte[] archive = createArchive(
                "{\"id\":\"x\",\"name\":\"X Mod\",\"version\":\"1.0.0\"}",
                EMPTY_BLOCKS);

        VoxelModLoader.ModDefinition result = VoxelModLoader.inspect(
                new ByteArrayInputStream(archive), "x.tmod");

        assertEquals("x", result.getId());
        assertEquals(0, result.getBlocks().size());
    }

    @Test(expected = IOException.class)
    public void rejectsNonTmodFileNames() throws Exception {
        byte[] archive = createArchive(
                "{\"id\":\"example.mod\",\"name\":\"Example\",\"version\":\"1.0.0\"}",
                EMPTY_BLOCKS);
        VoxelModLoader.inspect(new ByteArrayInputStream(archive), "example.zip");
    }

    @Test(expected = IOException.class)
    public void rejectsDuplicateBlockIdentifiers() throws Exception {
        byte[] archive = createArchive(
                "{\"id\":\"example.mod\",\"name\":\"Example\",\"version\":\"1.0.0\"}",
                "{\"blocks\":["
                        + "{\"id\":\"example:ruby\",\"name\":\"Ruby\",\"color\":\"#C83F62\"},"
                        + "{\"id\":\"example:ruby\",\"name\":\"Second Ruby\",\"color\":\"#C83F62\"}"
                        + "]}");
        VoxelModLoader.inspect(new ByteArrayInputStream(archive), "duplicate.tmod");
    }

    @Test(expected = IOException.class)
    public void rejectsArchivesWithTooManyEntries() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            write(zip, "mod.json",
                    "{\"id\":\"example.mod\",\"name\":\"Example\",\"version\":\"1.0.0\"}");
            write(zip, "blocks.json", EMPTY_BLOCKS);
            for (int i = 0; i < 511; i++) {
                write(zip, "data/entry-" + i + ".bin", "");
            }
        }
        VoxelModLoader.inspect(new ByteArrayInputStream(bytes.toByteArray()), "many.tmod");
    }

    @Test(expected = IOException.class)
    public void rejectsArchivesWithExcessiveUncompressedPayload() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] expanded = new byte[8 * 1024 * 1024 + 1];
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            write(zip, "mod.json",
                    "{\"id\":\"example.mod\",\"name\":\"Example\",\"version\":\"1.0.0\"}");
            write(zip, "blocks.json", EMPTY_BLOCKS);
            zip.putNextEntry(new ZipEntry("data/expanded.bin"));
            zip.write(expanded);
            zip.closeEntry();
        }
        VoxelModLoader.inspect(new ByteArrayInputStream(bytes.toByteArray()), "expanded.tmod");
    }

    private static byte[] createArchive(String manifest, String blocks) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            write(zip, "mod.json", manifest);
            write(zip, "blocks.json", blocks);
        }
        return bytes.toByteArray();
    }

    private static void write(ZipOutputStream zip, String path, String value) throws Exception {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
