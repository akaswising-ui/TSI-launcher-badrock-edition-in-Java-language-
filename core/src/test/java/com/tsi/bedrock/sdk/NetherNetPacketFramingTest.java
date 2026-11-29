package com.tsi.bedrock.sdk;

import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class NetherNetPacketFramingTest {
    @Test
    public void unfragmentedReliableMessageUsesZeroHeader() throws Exception {
        byte[] payload = new byte[] {1, 2, 3, 4};
        List<byte[]> frames = NetherNetPacketFraming.frameReliable(payload, 8);
        assertEquals(1, frames.size());
        assertEquals(0, frames.get(0)[0] & 0xff);
        assertArrayEquals(payload,
                new NetherNetPacketFraming.ReliableReassembler().accept(frames.get(0)));
    }

    @Test
    public void fragmentedReliableMessageUsesDescendingCountdown() throws Exception {
        byte[] payload = new byte[17];
        for (int i = 0; i < payload.length; i++) payload[i] = (byte) i;

        List<byte[]> frames = NetherNetPacketFraming.frameReliable(payload, 8);
        assertEquals(3, frames.size());
        assertEquals(2, frames.get(0)[0] & 0xff);
        assertEquals(1, frames.get(1)[0] & 0xff);
        assertEquals(0, frames.get(2)[0] & 0xff);

        NetherNetPacketFraming.ReliableReassembler reassembler =
                new NetherNetPacketFraming.ReliableReassembler();
        assertNull(reassembler.accept(frames.get(0)));
        assertNull(reassembler.accept(frames.get(1)));
        assertArrayEquals(payload, reassembler.accept(frames.get(2)));
    }

    @Test
    public void emptyReliableMessageIsValid() throws Exception {
        List<byte[]> frames = NetherNetPacketFraming.frameReliable(new byte[0]);
        assertEquals(1, frames.size());
        assertArrayEquals(new byte[0],
                new NetherNetPacketFraming.ReliableReassembler().accept(frames.get(0)));
    }

    @Test
    public void unreliableMessagesAreNeverFragmented() throws Exception {
        byte[] payload = new byte[] {9, 8, 7};
        assertArrayEquals(payload, NetherNetPacketFraming.unframeUnreliable(
                NetherNetPacketFraming.frameUnreliable(payload, 4)));
    }

    @Test(expected = IOException.class)
    public void oversizedUnreliableMessageIsRejected() throws Exception {
        NetherNetPacketFraming.frameUnreliable(new byte[8], 8);
    }

    @Test(expected = IOException.class)
    public void outOfOrderFragmentsAreRejected() throws Exception {
        NetherNetPacketFraming.ReliableReassembler reassembler =
                new NetherNetPacketFraming.ReliableReassembler();
        reassembler.accept(new byte[] {2, 10});
        reassembler.accept(new byte[] {0, 11});
    }

    @Test
    public void largeMessageRoundTrips() throws Exception {
        byte[] payload = new byte[100_000];
        for (int i = 0; i < payload.length; i++) payload[i] = (byte) (i * 31);

        List<byte[]> frames = NetherNetPacketFraming.frameReliable(payload, 1024);
        NetherNetPacketFraming.ReliableReassembler reassembler =
                new NetherNetPacketFraming.ReliableReassembler(120_000);
        byte[] result = null;
        for (byte[] frame : frames) {
            byte[] candidate = reassembler.accept(frame);
            if (candidate != null) result = candidate;
        }
        assertNotNull(result);
        assertTrue(Arrays.equals(payload, result));
    }
}
