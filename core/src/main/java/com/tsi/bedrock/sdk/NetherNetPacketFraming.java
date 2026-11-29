package com.tsi.bedrock.sdk;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Implements the one-byte NetherNet data-channel framing layer.
 *
 * Reliable-channel messages may be fragmented. Unreliable-channel messages
 * must fit in one SCTP message and are never reassembled.
 *
 * This class frames Bedrock transport payloads; it does not encode Bedrock
 * game packets, authenticate a player, or establish a WebRTC connection.
 */
public final class NetherNetPacketFraming {
    public static final int HEADER_BYTES = 1;
    public static final int DEFAULT_SCTP_MESSAGE_BYTES = 16 * 1024;
    public static final int MAX_FRAGMENT_COUNT = 256;
    private static final int DEFAULT_FRAGMENT_PAYLOAD_BYTES =
            DEFAULT_SCTP_MESSAGE_BYTES - HEADER_BYTES;
    private static final int MAX_RELIABLE_MESSAGE_BYTES =
            DEFAULT_FRAGMENT_PAYLOAD_BYTES * MAX_FRAGMENT_COUNT;

    private NetherNetPacketFraming() {
    }

    public static List<byte[]> frameReliable(byte[] payload) throws IOException {
        return frameReliable(payload, DEFAULT_SCTP_MESSAGE_BYTES);
    }

    /**
     * Each frame starts with the number of fragments still to follow.
     * The final fragment uses header 0.
     */
    public static List<byte[]> frameReliable(byte[] payload, int maxSctpMessageBytes)
            throws IOException {
        if (payload == null) {
            throw new IOException("Reliable payload cannot be null.");
        }
        if (maxSctpMessageBytes < 2 || maxSctpMessageBytes > 1024 * 1024) {
            throw new IOException("Invalid negotiated SCTP message size.");
        }

        int fragmentPayloadBytes = maxSctpMessageBytes - HEADER_BYTES;
        int fragmentCount = Math.max(1,
                (payload.length + fragmentPayloadBytes - 1) / fragmentPayloadBytes);
        if (fragmentCount > MAX_FRAGMENT_COUNT) {
            throw new IOException("Reliable payload exceeds the NetherNet 256-fragment limit.");
        }

        List<byte[]> frames = new ArrayList<>(fragmentCount);
        int offset = 0;
        for (int index = 0; index < fragmentCount; index++) {
            int length = Math.min(fragmentPayloadBytes, payload.length - offset);
            byte[] frame = new byte[length + HEADER_BYTES];
            frame[0] = (byte) (fragmentCount - index - 1);
            if (length > 0) {
                System.arraycopy(payload, offset, frame, HEADER_BYTES, length);
            }
            frames.add(frame);
            offset += length;
        }
        return Collections.unmodifiableList(frames);
    }

    public static byte[] frameUnreliable(byte[] payload) throws IOException {
        return frameUnreliable(payload, DEFAULT_SCTP_MESSAGE_BYTES);
    }

    /** Unreliable messages must fit in one SCTP message and are never fragmented. */
    public static byte[] frameUnreliable(byte[] payload, int maxSctpMessageBytes)
            throws IOException {
        if (payload == null) {
            throw new IOException("Unreliable payload cannot be null.");
        }
        if (maxSctpMessageBytes < 1 || maxSctpMessageBytes > 1024 * 1024) {
            throw new IOException("Invalid negotiated SCTP message size.");
        }
        if (payload.length + HEADER_BYTES > maxSctpMessageBytes) {
            throw new IOException("Unreliable payload exceeds the SCTP message limit.");
        }
        byte[] frame = new byte[payload.length + HEADER_BYTES];
        frame[0] = 0;
        System.arraycopy(payload, 0, frame, HEADER_BYTES, payload.length);
        return frame;
    }

    public static byte[] unframeUnreliable(byte[] frame) throws IOException {
        if (frame == null || frame.length < HEADER_BYTES) {
            throw new IOException("Unreliable frame is empty or malformed.");
        }
        if ((frame[0] & 0xff) != 0) {
            throw new IOException("Unreliable NetherNet frames must use header 0.");
        }
        byte[] payload = new byte[frame.length - HEADER_BYTES];
        System.arraycopy(frame, HEADER_BYTES, payload, 0, payload.length);
        return payload;
    }

    /**
     * Stateful reliable-channel fragment reassembler. The channel is ordered,
     * so fragments must arrive in descending countdown order.
     */
    public static final class ReliableReassembler {
        private ByteArrayOutputStream fragments;
        private int expectedCountdown = -1;
        private int accumulatedBytes;
        private final int maximumMessageBytes;

        public ReliableReassembler() {
            this(MAX_RELIABLE_MESSAGE_BYTES);
        }

        public ReliableReassembler(int maximumMessageBytes) {
            if (maximumMessageBytes < 0 || maximumMessageBytes > MAX_RELIABLE_MESSAGE_BYTES) {
                throw new IllegalArgumentException("Invalid maximum reliable message size.");
            }
            this.maximumMessageBytes = maximumMessageBytes;
        }

        /** Returns a complete application payload, or null while awaiting fragments. */
        public synchronized byte[] accept(byte[] frame) throws IOException {
            if (frame == null || frame.length < HEADER_BYTES) {
                reset();
                throw new IOException("Reliable frame is empty or malformed.");
            }

            int countdown = frame[0] & 0xff;
            int dataLength = frame.length - HEADER_BYTES;

            if (expectedCountdown < 0) {
                if (countdown == 0) {
                    return copyPayload(frame);
                }
                fragments = new ByteArrayOutputStream(Math.min(maximumMessageBytes, 8192));
                expectedCountdown = countdown - 1;
                append(frame, dataLength);
                return null;
            }

            if (countdown != expectedCountdown) {
                reset();
                throw new IOException("Out-of-order or missing reliable NetherNet fragment.");
            }

            append(frame, dataLength);
            if (countdown == 0) {
                byte[] complete = fragments.toByteArray();
                reset();
                return complete;
            }
            expectedCountdown--;
            return null;
        }

        public synchronized void reset() {
            fragments = null;
            expectedCountdown = -1;
            accumulatedBytes = 0;
        }

        private void append(byte[] frame, int dataLength) throws IOException {
            if (dataLength < 0 || accumulatedBytes > maximumMessageBytes - dataLength) {
                reset();
                throw new IOException("Reliable NetherNet message exceeds the configured limit.");
            }
            fragments.write(frame, HEADER_BYTES, dataLength);
            accumulatedBytes += dataLength;
        }

        private static byte[] copyPayload(byte[] frame) {
            byte[] payload = new byte[frame.length - HEADER_BYTES];
            System.arraycopy(frame, HEADER_BYTES, payload, 0, payload.length);
            return payload;
        }
    }
}
