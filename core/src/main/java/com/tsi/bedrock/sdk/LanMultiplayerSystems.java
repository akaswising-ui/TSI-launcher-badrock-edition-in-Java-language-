package com.tsi.bedrock.sdk;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TSI Voxel local-network discovery and gameplay packet foundation.
 *
 * This is an original LAN protocol, not a Bedrock protocol implementation.
 * It provides bounded packet encoding, UDP broadcast/unicast and peer expiry.
 * Account authentication, encryption and authoritative server simulation
 * must be layered on before exposing it to untrusted online networks.
 */
public final class LanMultiplayerSystems {
    public static final int PROTOCOL_VERSION=1;
    public static final int MAX_PACKET_BYTES=2048;
    public static final int DEFAULT_PORT=38571;
    private static final int MAGIC=0x54534956; // TSIV
    private static final int MAX_NAME_BYTES=48;
    private static final int MAX_TEXT_BYTES=512;
    private static final int MAX_BLOCK_ID_BYTES=128;
    private LanMultiplayerSystems() { }

    public enum Type {
        DISCOVER, ADVERTISE, JOIN, WELCOME, PLAYER_STATE, BLOCK_CHANGE, CHAT, LEAVE, HEARTBEAT
    }

    public static final class Message {
        public final Type type;
        public final UUID sessionId;
        public final UUID playerId;
        public final String displayName;
        public final long timestampMillis;
        public final float x,y,z,yaw;
        public final int blockX,blockY,blockZ;
        public final int port;
        public final String blockId;
        public final String text;

        public Message(Type type,UUID sessionId,UUID playerId,String displayName,long timestampMillis,
                       float x,float y,float z,float yaw,int blockX,int blockY,int blockZ,
                       int port,String blockId,String text) {
            if(type==null||sessionId==null||playerId==null) {
                throw new IllegalArgumentException("Packet type, session ID and player ID are required.");
            }
            this.type=type; this.sessionId=sessionId; this.playerId=playerId;
            this.displayName=displayName==null?"":displayName;
            this.timestampMillis=Math.max(0L,timestampMillis);
            this.x=x; this.y=y; this.z=z; this.yaw=yaw;
            this.blockX=blockX; this.blockY=blockY; this.blockZ=blockZ;
            this.port=port; this.blockId=blockId==null?"":blockId;
            this.text=text==null?"":text;
            validateMessage(this);
        }

        public static Message discover(UUID requestId,String playerName,long time) {
            return simple(Type.DISCOVER,new UUID(0L,0L),requestId,playerName,time);
        }
        public static Message advertise(UUID sessionId,UUID hostId,String hostName,int port,long time) {
            return new Message(Type.ADVERTISE,sessionId,hostId,hostName,time,
                    0,0,0,0,0,0,0,port,"","");
        }
        public static Message join(UUID sessionId,UUID playerId,String playerName,long time) {
            return simple(Type.JOIN,sessionId,playerId,playerName,time);
        }
        public static Message welcome(UUID sessionId,UUID hostId,String worldName,long time) {
            return new Message(Type.WELCOME,sessionId,hostId,worldName,time,
                    0,0,0,0,0,0,0,0,"","");
        }
        public static Message playerState(UUID sessionId,UUID playerId,String name,
                                          float x,float y,float z,float yaw,long time) {
            return new Message(Type.PLAYER_STATE,sessionId,playerId,name,time,
                    x,y,z,yaw,0,0,0,0,"","");
        }
        public static Message blockChange(UUID sessionId,UUID playerId,String name,
                                          int x,int y,int z,String blockId,long time) {
            return new Message(Type.BLOCK_CHANGE,sessionId,playerId,name,time,
                    0,0,0,0,x,y,z,0,blockId,"");
        }
        public static Message chat(UUID sessionId,UUID playerId,String name,String text,long time) {
            return new Message(Type.CHAT,sessionId,playerId,name,time,
                    0,0,0,0,0,0,0,0,"",text);
        }
        public static Message leave(UUID sessionId,UUID playerId,String name,long time) {
            return simple(Type.LEAVE,sessionId,playerId,name,time);
        }
        public static Message heartbeat(UUID sessionId,UUID playerId,String name,long time) {
            return simple(Type.HEARTBEAT,sessionId,playerId,name,time);
        }
        private static Message simple(Type type,UUID sessionId,UUID playerId,String name,long time) {
            return new Message(type,sessionId,playerId,name,time,0,0,0,0,0,0,0,0,"","");
        }
    }

    public static byte[] encode(Message message) throws IOException {
        if(message==null) throw new IllegalArgumentException("LAN message is required.");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(MAGIC);
        out.writeShort(PROTOCOL_VERSION);
        out.writeByte(message.type.ordinal());
        writeUuid(out,message.sessionId);
        writeUuid(out,message.playerId);
        writeString(out,message.displayName,MAX_NAME_BYTES);
        out.writeLong(message.timestampMillis);
        out.writeFloat(message.x); out.writeFloat(message.y);
        out.writeFloat(message.z); out.writeFloat(message.yaw);
        out.writeInt(message.blockX); out.writeInt(message.blockY); out.writeInt(message.blockZ);
        out.writeInt(message.port);
        writeString(out,message.blockId,MAX_BLOCK_ID_BYTES);
        writeString(out,message.text,MAX_TEXT_BYTES);
        out.flush();
        byte[] result=bytes.toByteArray();
        if(result.length>MAX_PACKET_BYTES) throw new IOException("LAN packet exceeds the safe packet size.");
        return result;
    }

    public static Message decode(byte[] packet,int length) throws IOException {
        if(packet==null||length<7||length>MAX_PACKET_BYTES||length>packet.length) {
            throw new IOException("LAN packet length is invalid.");
        }
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(packet,0,length));
        if(in.readInt()!=MAGIC) throw new IOException("Unknown LAN packet signature.");
        int version=in.readUnsignedShort();
        if(version!=PROTOCOL_VERSION) throw new IOException("Unsupported TSI LAN protocol version: "+version);
        int typeId=in.readUnsignedByte();
        if(typeId<0||typeId>=Type.values().length) throw new IOException("Unknown LAN message type.");
        UUID sessionId=readUuid(in),playerId=readUuid(in);
        String name=readString(in,MAX_NAME_BYTES);
        long timestamp=in.readLong();
        float x=in.readFloat(),y=in.readFloat(),z=in.readFloat(),yaw=in.readFloat();
        int bx=in.readInt(),by=in.readInt(),bz=in.readInt();
        int port=in.readInt();
        String blockId=readString(in,MAX_BLOCK_ID_BYTES);
        String text=readString(in,MAX_TEXT_BYTES);
        if(in.available()!=0) throw new IOException("LAN packet contains trailing bytes.");
        try {
            return new Message(Type.values()[typeId],sessionId,playerId,name,timestamp,
                    x,y,z,yaw,bx,by,bz,port,blockId,text);
        } catch(IllegalArgumentException error) {
            throw new IOException("LAN packet fields are invalid: "+error.getMessage(),error);
        }
    }

    private static void validateMessage(Message message) {
        if(utf8Length(message.displayName)>MAX_NAME_BYTES
                ||utf8Length(message.text)>MAX_TEXT_BYTES
                ||utf8Length(message.blockId)>MAX_BLOCK_ID_BYTES) {
            throw new IllegalArgumentException("LAN message text exceeds its field limit.");
        }
        if(!isFinite(message.x)||!isFinite(message.y)||!isFinite(message.z)||!isFinite(message.yaw)) {
            throw new IllegalArgumentException("LAN coordinates must be finite numbers.");
        }
        if(message.port<0||message.port>65535) throw new IllegalArgumentException("LAN port is invalid.");
        if(message.type==Type.BLOCK_CHANGE && !message.blockId.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Block updates require a namespaced block ID.");
        }
        if(message.type==Type.CHAT && message.text.trim().isEmpty()) {
            throw new IllegalArgumentException("Chat message cannot be empty.");
        }
    }

    private static void writeUuid(DataOutputStream out,UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits()); out.writeLong(id.getLeastSignificantBits());
    }
    private static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(),in.readLong());
    }
    private static void writeString(DataOutputStream out,String value,int maximumBytes) throws IOException {
        byte[] encoded=value.getBytes(StandardCharsets.UTF_8);
        if(encoded.length>maximumBytes) throw new IOException("LAN string exceeds its byte limit.");
        out.writeShort(encoded.length);
        out.write(encoded);
    }
    private static String readString(DataInputStream in,int maximumBytes) throws IOException {
        int length=in.readUnsignedShort();
        if(length>maximumBytes||length>in.available()) throw new IOException("LAN string length is invalid.");
        byte[] encoded=new byte[length];
        in.readFully(encoded);
        return new String(encoded,StandardCharsets.UTF_8);
    }
    private static int utf8Length(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }
    private static boolean isFinite(float value) {
        return !Float.isNaN(value)&&!Float.isInfinite(value);
    }

    public static final class Peer {
        private final UUID playerId,sessionId;
        private final String displayName,address;
        private final int port;
        private final long lastSeenMillis;
        private Peer(UUID playerId,UUID sessionId,String displayName,String address,int port,long lastSeenMillis) {
            this.playerId=playerId; this.sessionId=sessionId; this.displayName=displayName;
            this.address=address; this.port=port; this.lastSeenMillis=lastSeenMillis;
        }
        public UUID getPlayerId() { return playerId; }
        public UUID getSessionId() { return sessionId; }
        public String getDisplayName() { return displayName; }
        public String getAddress() { return address; }
        public int getPort() { return port; }
        public long getLastSeenMillis() { return lastSeenMillis; }
    }

    /** Thread-safe peer list with stale-peer expiry. */
    public static final class PeerDirectory {
        private final Map<UUID,Peer> peers=new LinkedHashMap<>();
        private final int maximumPeers;
        public PeerDirectory() { this(16); }
        public PeerDirectory(int maximumPeers) {
            if(maximumPeers<1||maximumPeers>64) throw new IllegalArgumentException("Peer limit must be 1..64.");
            this.maximumPeers=maximumPeers;
        }
        public synchronized void update(Message message,String address,long nowMillis) {
            if(message==null||address==null||address.trim().isEmpty()) return;
            if(message.type==Type.LEAVE) { peers.remove(message.playerId); return; }
            if(message.type!=Type.ADVERTISE&&message.type!=Type.WELCOME
                    &&message.type!=Type.PLAYER_STATE&&message.type!=Type.HEARTBEAT) return;
            if(!peers.containsKey(message.playerId)&&peers.size()>=maximumPeers) return;
            int peerPort=message.port>0?message.port:DEFAULT_PORT;
            peers.put(message.playerId,new Peer(message.playerId,message.sessionId,
                    message.displayName,address,peerPort,Math.max(0L,nowMillis)));
        }
        public synchronized void expire(long nowMillis,long timeoutMillis) {
            if(timeoutMillis<1) throw new IllegalArgumentException("Peer timeout must be positive.");
            java.util.Iterator<Map.Entry<UUID,Peer>> iterator=peers.entrySet().iterator();
            while(iterator.hasNext()) {
                Peer peer=iterator.next().getValue();
                if(nowMillis-peer.lastSeenMillis>timeoutMillis) iterator.remove();
            }
        }
        public synchronized List<Peer> all() {
            return Collections.unmodifiableList(new ArrayList<>(peers.values()));
        }
        public synchronized int size() { return peers.size(); }
    }

    public interface MessageListener {
        void onMessage(Message message);
    }

    /** UDP endpoint for local subnet discovery and direct peer messages. */
    public static final class UdpEndpoint implements AutoCloseable {
        private final int listenPort;
        private final AtomicBoolean running=new AtomicBoolean(false);
        private volatile DatagramSocket socket;
        private volatile Thread worker;

        public UdpEndpoint(int listenPort) {
            if(listenPort<1||listenPort>65535) throw new IllegalArgumentException("UDP listen port is invalid.");
            this.listenPort=listenPort;
        }

        public synchronized void start(MessageListener listener) throws SocketException {
            if(listener==null) throw new IllegalArgumentException("Packet listener is required.");
            if(running.get()) return;
            DatagramSocket created=new DatagramSocket(listenPort);
            created.setBroadcast(true);
            socket=created;
            running.set(true);
            worker=new Thread(() -> receiveLoop(listener),"tsi-voxel-lan-"+listenPort);
            worker.setDaemon(true);
            worker.start();
        }

        private void receiveLoop(MessageListener listener) {
            byte[] buffer=new byte[MAX_PACKET_BYTES];
            while(running.get()) {
                try {
                    DatagramPacket packet=new DatagramPacket(buffer,buffer.length);
                    socket.receive(packet);
                    Message decoded=decode(packet.getData(),packet.getLength());
                    listener.onMessage(decoded);
                } catch(SocketException closed) {
                    if(running.get()) running.set(false);
                } catch(IOException|RuntimeException malformed) {
                    // Discard malformed datagrams; never terminate discovery for one bad packet.
                }
            }
        }

        public void broadcast(Message message,int targetPort) throws IOException {
            if(targetPort<1||targetPort>65535) throw new IllegalArgumentException("Target UDP port is invalid.");
            DatagramSocket active=requireSocket();
            byte[] data=encode(message);
            active.send(new DatagramPacket(data,data.length,
                    InetAddress.getByName("255.255.255.255"),targetPort));
        }

        public void send(Message message,InetAddress address,int targetPort) throws IOException {
            if(address==null||targetPort<1||targetPort>65535) {
                throw new IllegalArgumentException("Target address and UDP port are required.");
            }
            DatagramSocket active=requireSocket();
            byte[] data=encode(message);
            active.send(new DatagramPacket(data,data.length,address,targetPort));
        }

        private DatagramSocket requireSocket() throws SocketException {
            DatagramSocket active=socket;
            if(!running.get()||active==null||active.isClosed()) {
                throw new SocketException("LAN endpoint is not running.");
            }
            return active;
        }

        public int getListenPort() { return listenPort; }
        public boolean isRunning() { return running.get(); }

        @Override public synchronized void close() {
            running.set(false);
            DatagramSocket active=socket;
            socket=null;
            if(active!=null) active.close();
            Thread thread=worker;
            worker=null;
            if(thread!=null) thread.interrupt();
        }
    }
}
