package com.tsi.bedrock.sdk;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;

public class VoxelModLoaderTest {
    @Test
    public void readsNamespacedBlockFromTmodArchive() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            write(zip, "mod.json", "{\"id\":\"example.ruby\",\"name\":\"Ruby Blocks\",\"version\":\"1.0.0\"}");
            write(zip, "blocks.json", "{\"blocks\":[{\"id\":\"example:ruby_ore\",\"name\":\"Ruby Ore\",\"color\":\"#C83F62\",\"hardness\":3.0}]}");
        }

        VoxelModLoader.ModDefinition result = VoxelModLoader.inspect(
                new ByteArrayInputStream(bytes.toByteArray()), "ruby.tmod");

        assertEquals("example.ruby", result.getId());
        assertEquals(1, result.getBlocks().size());
        assertEquals("example:ruby_ore", result.getBlocks().get(0).getId());
        assertEquals("Ruby Ore", result.getBlocks().get(0).getName());
    }

    private static void write(ZipOutputStream zip, String path, String value) throws Exception {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
