package com.tsi.bedrock.sdk;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Probes the documented NetherNet metadata endpoint. This does not authenticate
 * a player or open the WebRTC gameplay channels.
 */
public final class BedrockServerProbe {
    private BedrockServerProbe() { }

    public static final class ServerInfo {
        private final String name;
        private final String version;
        private final int protocol;
        private final int players;
        private final int maxPlayers;
        private final int gameType;

        private ServerInfo(String name,String version,int protocol,int players,int maxPlayers,int gameType) {
            this.name=name; this.version=version; this.protocol=protocol;
            this.players=players; this.maxPlayers=maxPlayers; this.gameType=gameType;
        }
        public String getName() { return name; }
        public String getVersion() { return version; }
        public int getProtocol() { return protocol; }
        public int getPlayers() { return players; }
        public int getMaxPlayers() { return maxPlayers; }
        public int getGameType() { return gameType; }
    }

    public static ServerInfo probe(String baseUrl) throws IOException {
        if (baseUrl==null || !(baseUrl.startsWith("https://")||baseUrl.startsWith("http://"))) {
            throw new IOException("Use an http:// or https:// NetherNet signalling URL.");
        }
        URL base=new URL(baseUrl);
        if (!"http".equals(base.getProtocol()) && !"https".equals(base.getProtocol())) {
            throw new IOException("Unsupported signalling protocol.");
        }
        String path=base.toString();
        while (path.endsWith("/")) path=path.substring(0,path.length()-1);
        URL endpoint=new URL(path+"/v1/join");
        HttpURLConnection connection=(HttpURLConnection)endpoint.openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(4500);
        connection.setReadTimeout(4500);
        connection.setRequestProperty("Accept","application/json");
        try {
            int status=connection.getResponseCode();
            if (status<200||status>=300) throw new IOException(
                    "Server does not expose a NetherNet join endpoint (HTTP "+status+").");
            String body=readBounded(connection.getInputStream(),64*1024);
            JsonObject json=JsonParser.parseString(body).getAsJsonObject();
            String name=string(json,"name","Bedrock Server");
            String version=string(json,"version","unknown");
            int protocol=integer(json,"protocol",-1);
            int players=integer(json,"players",0);
            int maxPlayers=integer(json,"maxPlayers",0);
            int gameType=integer(json,"gameType",-1);
            if (protocol<0||players<0||maxPlayers<players) {
                throw new IOException("NetherNet metadata is missing required server fields.");
            }
            return new ServerInfo(name,version,protocol,players,maxPlayers,gameType);
        } catch (com.google.gson.JsonParseException|IllegalStateException error) {
            throw new IOException("Server returned invalid NetherNet metadata.",error);
        } finally {
            connection.disconnect();
        }
    }

    private static String string(JsonObject json,String key,String fallback) {
        return json.has(key)&&json.get(key).isJsonPrimitive()?json.get(key).getAsString():fallback;
    }
    private static int integer(JsonObject json,String key,int fallback) {
        try { return json.has(key)?json.get(key).getAsInt():fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }
    private static String readBounded(InputStream input,int limit) throws IOException {
        try (InputStream source=input; ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[4096]; int count; int total=0;
            while ((count=source.read(buffer))!=-1) {
                total+=count;
                if (total>limit) throw new IOException("Server metadata response is too large.");
                out.write(buffer,0,count);
            }
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
}
