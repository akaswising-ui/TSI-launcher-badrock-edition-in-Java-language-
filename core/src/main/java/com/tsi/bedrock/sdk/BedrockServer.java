package com.tsi.bedrock.sdk;

/** A validated Bedrock server endpoint stored by the launcher. */
public final class BedrockServer {
    private final String name;
    private final String address;
    private final int port;

    public BedrockServer(String name, String address, int port) {
        String cleanName = name == null ? "" : name.trim();
        String cleanAddress = address == null ? "" : address.trim();

        if (cleanName.isEmpty() || cleanName.length() > 48) {
            throw new IllegalArgumentException("Server name must be between 1 and 48 characters.");
        }
        if (cleanAddress.isEmpty() || cleanAddress.length() > 253
                || !cleanAddress.matches("[A-Za-z0-9.-]+")
                || cleanAddress.startsWith(".") || cleanAddress.endsWith(".")
                || cleanAddress.contains("..")) {
            throw new IllegalArgumentException("Enter a hostname or IP address, without http:// or https://.");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535.");
        }

        this.name = cleanName;
        this.address = cleanAddress;
        this.port = port;
    }

    public String getName() { return name; }
    public String getAddress() { return address; }
    public int getPort() { return port; }
    public String getEndpoint() { return address + ":" + port; }
}
