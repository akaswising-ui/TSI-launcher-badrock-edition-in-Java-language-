package com.tsi.bedrock.sdk;

import org.junit.Test;
import static org.junit.Assert.*;

public class BedrockServerProbeTest {
    @Test(expected=java.io.IOException.class)
    public void rejectsNonHttpAddress() throws Exception {
        BedrockServerProbe.probe("play.example.org:19132");
    }
}
