package com.tsi.bedrock.sdk;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BedrockServerLinksTest {
    @Test
    public void buildsDirectConnectUri() {
        BedrockServer server = new BedrockServer("My Server", "play.example.net", 19132);
        assertEquals("minecraft://connect?serverUrl=play.example.net&serverPort=19132",
                BedrockServerLinks.connect(server));
    }

    @Test
    public void buildsAddExternalServerUri() {
        BedrockServer server = new BedrockServer("My Server", "play.example.net", 19132);
        assertEquals("minecraft://?addExternalServer=My%20Server%7Cplay.example.net%3A19132",
                BedrockServerLinks.addExternalServer(server));
    }

    @Test
    public void opensServersTab() {
        assertEquals("minecraft://openServersTab", BedrockServerLinks.openServersTab());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidPort() {
        new BedrockServer("Server", "example.net", 70000);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUrlSchemeInAddress() {
        new BedrockServer("Server", "https://example.net", 19132);
    }
}
