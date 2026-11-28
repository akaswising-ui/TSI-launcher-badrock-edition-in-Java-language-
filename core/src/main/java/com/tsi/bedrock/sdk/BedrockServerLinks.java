package com.tsi.bedrock.sdk;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Creates Android deep links handled by an installed Minecraft Bedrock client.
 * These are hand-off URIs, not a native Bedrock networking implementation.
 */
public final class BedrockServerLinks {
    private BedrockServerLinks() { }

    public static String connect(BedrockServer server) {
        return "minecraft://connect?serverUrl=" + encode(server.getAddress())
                + "&serverPort=" + server.getPort();
    }

    public static String addExternalServer(BedrockServer server) {
        String value = server.getName() + "|" + server.getAddress() + ":" + server.getPort();
        return "minecraft://?addExternalServer=" + encode(value);
    }

    public static String openServersTab() {
        return "minecraft://openServersTab";
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
