package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import static org.junit.Assert.assertEquals;

public class BedrockToolkitTest {
    @Test
    public void unsignedVarIntValuesRoundTrip() throws Exception {
        long[] values = {0L, 1L, 127L, 128L, 255L, 16384L, 0xFFFF_FFFFL};
        for (long value : values) {
            byte[] bytes = BedrockToolkit.BedrockVarInt.encodeUnsigned(value);
            BedrockToolkit.BedrockVarInt.DecodeResult result =
                    BedrockToolkit.BedrockVarInt.decodeUnsigned(bytes, 0);
            assertEquals(value, result.getValue());
            assertEquals(bytes.length, result.getBytesRead());
        }
    }

    @Test
    public void generatedAddonContainsBehaviorAndResourcePacks() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        BedrockToolkit.PackProjectGenerator.writeStarterAddon(output);
        BedrockToolkit.PackageSummary summary = BedrockToolkit.AddonArchiveInspector.inspect(
                new ByteArrayInputStream(output.toByteArray()), "tsi-starter.mcaddon");
        assertEquals(2, summary.getPacks().size());
        assertEquals("TSI Starter Behavior Pack", summary.getPacks().get(0).getName());
        assertEquals("TSI Starter Resource Pack", summary.getPacks().get(1).getName());
    }

    @Test
    public void behaviorPackCanBeInspected() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        BedrockToolkit.PackProjectGenerator.writeStarterPack(output,
                BedrockToolkit.PackProjectGenerator.PackType.BEHAVIOR);
        BedrockToolkit.PackageSummary summary = BedrockToolkit.AddonArchiveInspector.inspect(
                new ByteArrayInputStream(output.toByteArray()), "behavior.mcpack");
        assertEquals("data", summary.getPacks().get(0).getModuleTypes().get(0));
    }

    @Test(expected = IOException.class)
    public void unsupportedExtensionIsRejected() throws Exception {
        BedrockToolkit.AddonArchiveInspector.inspect(new ByteArrayInputStream(new byte[0]), "test.zip");
    }
}
