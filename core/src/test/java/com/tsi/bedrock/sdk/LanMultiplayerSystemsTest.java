package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.net.InetAddress;
import java.util.UUID;
import static org.junit.Assert.*;

public class LanMultiplayerSystemsTest {
    @Test public void discoveryChatAndBlockPacketsRoundTrip() throws Exception {
        UUID session=UUID.randomUUID(),player=UUID.randomUUID();
        LanMultiplayerSystems.Message discovery=LanMultiplayerSystems.Message.discover(
                player,"Local player",100L);
        LanMultiplayerSystems.Message decodedDiscovery=LanMultiplayerSystems.decode(
                LanMultiplayerSystems.encode(discovery),
                LanMultiplayerSystems.encode(discovery).length);
        assertEquals(LanMultiplayerSystems.Type.DISCOVER,decodedDiscovery.type);
        assertEquals(player,decodedDiscovery.playerId);

        LanMultiplayerSystems.Message chat=LanMultiplayerSystems.Message.chat(
                session,player,"Local player","Hello LAN",200L);
        byte[] chatBytes=LanMultiplayerSystems.encode(chat);
        LanMultiplayerSystems.Message decodedChat=LanMultiplayerSystems.decode(chatBytes,chatBytes.length);
        assertEquals("Hello LAN",decodedChat.text);

        LanMultiplayerSystems.Message block=LanMultiplayerSystems.Message.blockChange(
                session,player,"Local player",4,5,6,"tsi:diamond_ore",300L);
        byte[] blockBytes=LanMultiplayerSystems.encode(block);
        LanMultiplayerSystems.Message decodedBlock=LanMultiplayerSystems.decode(blockBytes,blockBytes.length);
        assertEquals("tsi:diamond_ore",decodedBlock.blockId);
        assertEquals(6,decodedBlock.blockZ);
    }

    @Test public void malformedPacketsAreRejected() throws Exception {
        byte[] bad={0,1,2,3,4,5,6,7};
        try {
            LanMultiplayerSystems.decode(bad,bad.length);
            fail("Unknown packet signature should fail.");
        } catch(java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("signature"));
        }
    }

    @Test public void peerDirectoryUpdatesAndExpiresPeers() {
        LanMultiplayerSystems.PeerDirectory directory=new LanMultiplayerSystems.PeerDirectory(2);
        UUID session=UUID.randomUUID(),player=UUID.randomUUID();
        LanMultiplayerSystems.Message advertisement=LanMultiplayerSystems.Message.advertise(
                session,player,"LAN World",LanMultiplayerSystems.DEFAULT_PORT,100L);
        directory.update(advertisement,"192.168.1.20",100L);
        assertEquals(1,directory.size());
        assertEquals("LAN World",directory.all().get(0).getDisplayName());
        directory.expire(9000L,5000L);
        assertEquals(0,directory.size());
    }

    @Test public void peerDirectoryHonorsConfiguredLimit() {
        LanMultiplayerSystems.PeerDirectory directory=new LanMultiplayerSystems.PeerDirectory(1);
        UUID session=UUID.randomUUID();
        directory.update(LanMultiplayerSystems.Message.advertise(
                session,UUID.randomUUID(),"Host One",38571,1L),"127.0.0.1",1L);
        directory.update(LanMultiplayerSystems.Message.advertise(
                session,UUID.randomUUID(),"Host Two",38571,2L),"127.0.0.2",2L);
        assertEquals(1,directory.size());
    }
}
