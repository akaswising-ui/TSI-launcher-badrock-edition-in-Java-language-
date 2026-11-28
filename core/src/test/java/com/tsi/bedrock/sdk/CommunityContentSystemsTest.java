package com.tsi.bedrock.sdk;

import org.junit.Test;
import java.util.Arrays;
import java.util.UUID;
import static org.junit.Assert.*;

public class CommunityContentSystemsTest {
    @Test public void resourcePacksCanBePrioritizedAndDisabled() {
        CommunityContentSystems.PackRegistry registry=new CommunityContentSystems.PackRegistry();
        CommunityContentSystems.PackManifest first=new CommunityContentSystems.PackManifest(
                "creator:stone_pack","Stone Pack","1.0.0",
                CommunityContentSystems.PackType.RESOURCE,
                Arrays.asList(new CommunityContentSystems.Asset("textures/stone.png",2048)));
        CommunityContentSystems.PackManifest second=new CommunityContentSystems.PackManifest(
                "creator:wood_pack","Wood Pack","1.1.0",
                CommunityContentSystems.PackType.RESOURCE,
                Arrays.asList(new CommunityContentSystems.Asset("textures/wood.png",1024)));
        registry.register(first); registry.register(second);
        assertEquals(2,registry.enabled(CommunityContentSystems.PackType.RESOURCE).size());
        assertTrue(registry.move("creator:wood_pack",0));
        assertEquals("creator:wood_pack",
                registry.enabled(CommunityContentSystems.PackType.RESOURCE).get(0).getId());
        assertTrue(registry.setEnabled("creator:stone_pack",false));
        assertEquals(1,registry.enabled(CommunityContentSystems.PackType.RESOURCE).size());
    }

    @Test public void assetPathTraversalIsRejected() {
        try {
            new CommunityContentSystems.Asset("../outside.png",128);
            fail("Path traversal must be rejected.");
        } catch(IllegalArgumentException expected) {
            assertTrue(true);
        }
    }

    @Test public void skinRegistryValidatesAndStores64PixelPngMetadata() {
        byte[] png=new byte[24];
        byte[] signature={(byte)137,80,78,71,13,10,26,10};
        System.arraycopy(signature,0,png,0,signature.length);
        writeInt(png,16,64); writeInt(png,20,64);
        UUID player=UUID.randomUUID();
        CommunityContentSystems.Skin skin=new CommunityContentSystems.Skin(
                player,"Builder","classic",png);
        CommunityContentSystems.SkinRegistry registry=new CommunityContentSystems.SkinRegistry();
        registry.set(skin);
        assertEquals(64,registry.get(player).getWidth());
        assertEquals("classic",registry.get(player).getGeometry());
        assertEquals(24,registry.get(player).copyPng().length);
    }

    private static void writeInt(byte[] value,int offset,int number) {
        value[offset]=(byte)(number>>>24); value[offset+1]=(byte)(number>>>16);
        value[offset+2]=(byte)(number>>>8); value[offset+3]=(byte)number;
    }
}
