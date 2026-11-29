package com.tsi.voxel.game.network;

import android.content.Context;

import com.tsi.bedrock.sdk.BedrockServerProbe;
import com.tsi.bedrock.sdk.NetherNetPacketFraming;

import org.webrtc.DataChannel;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.security.SecureRandom;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Android NetherNet WebRTC data-channel transport.
 *
 * Call connect() on a worker thread, never on the Android UI thread.
 * A real NetherNetIdentityProvider is mandatory: this class deliberately
 * refuses to send an unauthenticated offer or accept an unverified answer.
 *
 * This is a transport only. A Bedrock protocol codec/session must still handle
 * NetworkSettings, Login, encryption/compression, resource packs, StartGame,
 * chunks, entities, inventory and world synchronization.
 */
public final class NetherNetWebRtcTransport implements Closeable {
    private static final int HTTP_TIMEOUT_MS = 15000;
    private static final int SDP_MAX_BYTES = 1024 * 1024;
    private static final long OPERATION_TIMEOUT_SECONDS = 25L;
    private static final int MAX_SCTP_MESSAGE_BYTES =
            NetherNetPacketFraming.DEFAULT_SCTP_MESSAGE_BYTES;

    private static final AtomicBoolean WEBRTC_INITIALIZED = new AtomicBoolean(false);
    private static final SecureRandom NETWORK_ID_RANDOM = new SecureRandom();

    public enum Delivery {
        RELIABLE,
        UNRELIABLE
    }

    public interface Listener {
        void onState(String state);
        void onPayload(byte[] payload, Delivery delivery);
        void onFailure(String message, Throwable cause);
    }

    private final PeerConnectionFactory factory;
    private final PeerConnection peerConnection;
    private final DataChannel reliableChannel;
    private final DataChannel unreliableChannel;
    private final Listener listener;
    private final NetherNetPacketFraming.ReliableReassembler reliableReassembler =
            new NetherNetPacketFraming.ReliableReassembler();
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Object sendLock = new Object();

    private NetherNetWebRtcTransport(
            PeerConnectionFactory factory,
            PeerConnection peerConnection,
            DataChannel reliableChannel,
            DataChannel unreliableChannel,
            Listener listener) {
        this.factory = factory;
        this.peerConnection = peerConnection;
        this.reliableChannel = reliableChannel;
        this.unreliableChannel = unreliableChannel;
        this.listener = listener;
    }

    /**
     * Establishes the documented NetherNet HTTP-signaling/WebRTC transport.
     *
     * serverUrl is the NetherNet signalling base URL, not an IP:port RakNet
     * endpoint. HTTP is disabled unless allowInsecureHttpForLan is explicitly
     * true. When HTTP is allowed, identityProvider must enforce a persistent
     * trust-on-first-use policy before returning the cleaned server SDP.
     */
    public static NetherNetWebRtcTransport connect(
            Context context,
            String serverUrl,
            boolean allowInsecureHttpForLan,
            NetherNetIdentityProvider identityProvider,
            Listener listener) throws IOException {
        if (context == null) throw new IOException("Android context is required.");
        if (identityProvider == null) {
            throw new IOException("A genuine Minecraft GameServerToken identity provider is required.");
        }
        if (listener == null) throw new IOException("A network listener is required.");

        URI base = validateSignalingUrl(serverUrl, allowInsecureHttpForLan);
        listener.onState("Checking NetherNet server capability");
        BedrockServerProbe.probe(base.toString());

        initializeWebRtc(context);
        PeerConnectionFactory factory = PeerConnectionFactory.builder()
                .createPeerConnectionFactory();
        if (factory == null) throw new IOException("WebRTC factory initialization failed.");

        PeerConnection peerConnection = null;
        DataChannel reliable = null;
        DataChannel unreliable = null;
        NetherNetWebRtcTransport transport = null;
        try {
            PeerConnection.RTCConfiguration configuration =
                    new PeerConnection.RTCConfiguration(Collections.emptyList());
            configuration.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE;
            configuration.tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.DISABLED;
            configuration.continualGatheringPolicy =
                    PeerConnection.ContinualGatheringPolicy.GATHER_ONCE;
            configuration.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;

            CountDownLatch iceGatheringComplete = new CountDownLatch(1);
            CountDownLatch channelsOpen = new CountDownLatch(2);
            AtomicReference<String> connectionFailure = new AtomicReference<>();

            PeerConnection.Observer observer = new PeerConnection.Observer() {
                @Override public void onSignalingChange(PeerConnection.SignalingState state) { }

                @Override
                public void onIceConnectionChange(PeerConnection.IceConnectionState state) {
                    listener.onState("NetherNet ICE: " + state.name());
                    if (state == PeerConnection.IceConnectionState.FAILED
                            || state == PeerConnection.IceConnectionState.CLOSED) {
                        connectionFailure.compareAndSet(null,
                                "NetherNet ICE connection " + state.name().toLowerCase() + ".");
                    }
                }

                @Override public void onIceConnectionReceivingChange(boolean receiving) { }

                @Override
                public void onIceGatheringChange(PeerConnection.IceGatheringState state) {
                    listener.onState("Gathering ICE candidates: " + state.name());
                    if (state == PeerConnection.IceGatheringState.COMPLETE) {
                        iceGatheringComplete.countDown();
                    }
                }

                @Override public void onIceCandidate(org.webrtc.IceCandidate candidate) { }
                @Override public void onIceCandidatesRemoved(org.webrtc.IceCandidate[] candidates) { }
                @Override public void onAddStream(org.webrtc.MediaStream stream) { }
                @Override public void onRemoveStream(org.webrtc.MediaStream stream) { }
                @Override public void onDataChannel(DataChannel channel) { }
                @Override public void onRenegotiationNeeded() { }
                @Override
                public void onAddTrack(org.webrtc.RtpReceiver receiver,
                                       org.webrtc.MediaStream[] streams) { }
            };

            peerConnection = factory.createPeerConnection(configuration, observer);
            if (peerConnection == null) throw new IOException("Could not create WebRTC peer connection.");

            DataChannel.Init reliableInit = new DataChannel.Init();
            reliableInit.ordered = true;
            reliable = peerConnection.createDataChannel("ReliableDataChannel", reliableInit);
            if (reliable == null) throw new IOException("Could not create reliable NetherNet channel.");

            DataChannel.Init unreliableInit = new DataChannel.Init();
            unreliableInit.ordered = false;
            unreliableInit.maxRetransmits = 0;
            unreliable = peerConnection.createDataChannel("UnreliableDataChannel", unreliableInit);
            if (unreliable == null) throw new IOException("Could not create unreliable NetherNet channel.");

            transport = new NetherNetWebRtcTransport(
                    factory, peerConnection, reliable, unreliable, listener);

            AtomicBoolean reliableCounted = new AtomicBoolean(false);
            AtomicBoolean unreliableCounted = new AtomicBoolean(false);
            transport.observeChannel(reliable, true, channelsOpen, reliableCounted);
            transport.observeChannel(unreliable, false, channelsOpen, unreliableCounted);

            listener.onState("Creating NetherNet SDP offer");
            SessionDescription offer = awaitCreateOffer(peerConnection);
            awaitSetLocalDescription(peerConnection, offer);
            if (peerConnection.iceGatheringState() == PeerConnection.IceGatheringState.COMPLETE) {
                iceGatheringComplete.countDown();
            }
            awaitLatch(iceGatheringComplete, OPERATION_TIMEOUT_SECONDS,
                    "Timed out while collecting full ICE candidates.");

            SessionDescription local = peerConnection.getLocalDescription();
            if (local == null || local.description == null || local.description.trim().isEmpty()) {
                throw new IOException("WebRTC did not produce a complete local SDP offer.");
            }

            String authenticatedOffer =
                    identityProvider.addClientIdentityAssertion(local.description);
            requireExactlyOneIdentityAttribute(authenticatedOffer, "client SDP offer");

            // NetherNet treats NetworkID as an opaque string. Current clients use
            // an unsigned 64-bit decimal value; never bind code to UUID formatting.
            String networkId = Long.toUnsignedString(NETWORK_ID_RANDOM.nextLong());
            listener.onState("Exchanging NetherNet SDP with server");
            String answerSdp = postSdp(base, networkId, authenticatedOffer);

            if (!containsIdentityAttribute(answerSdp)) {
                throw new IOException("NetherNet server answer is missing its required identity assertion.");
            }
            String verifiedAnswer =
                    identityProvider.verifyServerIdentityAndStrip(base.toString(), answerSdp);
            if (containsIdentityAttribute(verifiedAnswer)) {
                throw new IOException("Server identity provider did not strip the verified a=identity line.");
            }
            if (!verifiedAnswer.contains("v=0")) {
                throw new IOException("Verified server SDP answer is malformed.");
            }

            listener.onState("Validating server identity and starting DTLS/SCTP");
            awaitSetRemoteDescription(peerConnection,
                    new SessionDescription(SessionDescription.Type.ANSWER, verifiedAnswer));
            awaitLatch(channelsOpen, OPERATION_TIMEOUT_SECONDS,
                    "Timed out waiting for both NetherNet data channels to open.");

            if (connectionFailure.get() != null) {
                throw new IOException(connectionFailure.get());
            }

            listener.onState("NetherNet data channels connected");
            return transport;
        } catch (IOException error) {
            if (transport != null) {
                transport.close();
            } else {
                safeClose(unreliable);
                safeClose(reliable);
                safeClose(peerConnection);
                safeDispose(factory);
            }
            throw error;
        } catch (RuntimeException error) {
            if (transport != null) {
                transport.close();
            } else {
                safeClose(unreliable);
                safeClose(reliable);
                safeClose(peerConnection);
                safeDispose(factory);
            }
            throw new IOException("NetherNet connection setup failed.", error);
        }
    }

    public void sendReliable(byte[] payload) throws IOException {
        ensureOpen();
        List<byte[]> frames = NetherNetPacketFraming.frameReliable(payload, MAX_SCTP_MESSAGE_BYTES);
        synchronized (sendLock) {
            for (byte[] frame : frames) {
                sendFrame(reliableChannel, frame, "reliable");
            }
        }
    }

    public void sendUnreliable(byte[] payload) throws IOException {
        ensureOpen();
        byte[] frame = NetherNetPacketFraming.frameUnreliable(
                payload, MAX_SCTP_MESSAGE_BYTES);
        sendFrame(unreliableChannel, frame, "unreliable");
    }

    public boolean isConnected() {
        return !closed.get()
                && reliableChannel.state() == DataChannel.State.OPEN
                && unreliableChannel.state() == DataChannel.State.OPEN
                && (peerConnection.iceConnectionState()
                        == PeerConnection.IceConnectionState.CONNECTED
                    || peerConnection.iceConnectionState()
                        == PeerConnection.IceConnectionState.COMPLETED);
    }

    private void observeChannel(
            DataChannel channel,
            boolean reliable,
            CountDownLatch channelsOpen,
            AtomicBoolean counted) {
        channel.registerObserver(new DataChannel.Observer() {
            @Override
            public void onBufferedAmountChange(long previousAmount) { }

            @Override
            public void onStateChange() {
                if (channel.state() == DataChannel.State.OPEN && counted.compareAndSet(false, true)) {
                    channelsOpen.countDown();
                }
                listener.onState((reliable ? "Reliable" : "Unreliable")
                        + " data channel: " + channel.state().name());
            }

            @Override
            public void onMessage(DataChannel.Buffer buffer) {
                try {
                    byte[] wire = copyBuffer(buffer.data);
                    byte[] payload;
                    if (reliable) {
                        payload = reliableReassembler.accept(wire);
                        if (payload == null) return;
                    } else {
                        payload = NetherNetPacketFraming.unframeUnreliable(wire);
                    }
                    listener.onPayload(payload,
                            reliable ? Delivery.RELIABLE : Delivery.UNRELIABLE);
                } catch (IOException | RuntimeException error) {
                    listener.onFailure("Invalid NetherNet data-channel frame.", error);
                    Thread shutdown = new Thread(NetherNetWebRtcTransport.this::close, "tsi-nethernet-close");
                    shutdown.setDaemon(true);
                    shutdown.start();
                }
            }
        });
        if (channel.state() == DataChannel.State.OPEN && counted.compareAndSet(false, true)) {
            channelsOpen.countDown();
        }
    }

    private void sendFrame(DataChannel channel, byte[] frame, String channelName)
            throws IOException {
        if (channel.state() != DataChannel.State.OPEN) {
            throw new IOException("NetherNet " + channelName + " data channel is not open.");
        }
        boolean accepted = channel.send(new DataChannel.Buffer(ByteBuffer.wrap(frame), true));
        if (!accepted) throw new IOException("WebRTC rejected a " + channelName + " data frame.");
    }

    private void ensureOpen() throws IOException {
        if (closed.get()) throw new IOException("NetherNet transport is closed.");
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        reliableReassembler.reset();
        safeClose(unreliableChannel);
        safeClose(reliableChannel);
        safeClose(peerConnection);
        safeDispose(factory);
        listener.onState("NetherNet disconnected");
    }

    private static void initializeWebRtc(Context context) throws IOException {
        if (WEBRTC_INITIALIZED.compareAndSet(false, true)) {
            try {
                PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions
                                .builder(context.getApplicationContext())
                                .createInitializationOptions());
            } catch (RuntimeException error) {
                WEBRTC_INITIALIZED.set(false);
                throw new IOException("Could not initialize Android WebRTC.", error);
            }
        }
    }

    private static URI validateSignalingUrl(String value, boolean allowHttp)
            throws IOException {
        if (value == null || value.trim().isEmpty()) {
            throw new IOException("Enter a NetherNet signalling base URL.");
        }
        try {
            URI uri = new URI(value.trim());
            String scheme = uri.getScheme();
            boolean secure = "https".equalsIgnoreCase(scheme);
            boolean localHttpAllowed = allowHttp && "http".equalsIgnoreCase(scheme);
            if ((!secure && !localHttpAllowed) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getQuery() != null
                    || uri.getFragment() != null) {
                throw new IOException("Use an HTTPS NetherNet signalling URL. HTTP is allowed only when explicitly enabled for LAN.");
            }
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            while (path.endsWith("/") && !path.isEmpty()) path = path.substring(0, path.length() - 1);
            return new URI(scheme.toLowerCase(), null, uri.getHost(), uri.getPort(),
                    path, null, null);
        } catch (java.net.URISyntaxException error) {
            throw new IOException("Invalid NetherNet signalling URL.", error);
        }
    }

    private static String postSdp(URI base, String networkId, String offer)
            throws IOException {
        String baseText = base.toString();
        while (baseText.endsWith("/")) baseText = baseText.substring(0, baseText.length() - 1);
        URL endpoint = new URL(baseText + "/v1/join/" + networkId);
        HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setConnectTimeout(HTTP_TIMEOUT_MS);
        connection.setReadTimeout(HTTP_TIMEOUT_MS);
        connection.setRequestProperty("Content-Type", "application/sdp");
        connection.setRequestProperty("Accept", "application/sdp");
        byte[] body = offer.getBytes(StandardCharsets.UTF_8);
        if (body.length > SDP_MAX_BYTES) throw new IOException("NetherNet SDP offer is too large.");
        connection.setFixedLengthStreamingMode(body.length);
        try {
            try (java.io.OutputStream output = connection.getOutputStream()) {
                output.write(body);
                output.flush();
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = stream == null ? "" : readBounded(stream, SDP_MAX_BYTES);
            if (status < 200 || status >= 300) {
                throw new IOException("NetherNet signalling failed with HTTP " + status
                        + (response.isEmpty() ? "." : ": " + response));
            }
            if (response.trim().isEmpty()) throw new IOException("NetherNet server returned an empty SDP answer.");
            return response;
        } finally {
            connection.disconnect();
        }
    }

    private static String readBounded(InputStream input, int maximumBytes) throws IOException {
        try (InputStream source = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            int total = 0;
            while ((count = source.read(buffer)) != -1) {
                total += count;
                if (total > maximumBytes) throw new IOException("NetherNet SDP response is too large.");
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static SessionDescription awaitCreateOffer(PeerConnection peerConnection)
            throws IOException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<SessionDescription> value = new AtomicReference<>();
        AtomicReference<String> failure = new AtomicReference<>();
        peerConnection.createOffer(new SdpObserver() {
            @Override public void onCreateSuccess(SessionDescription description) {
                value.set(description);
                latch.countDown();
            }
            @Override public void onSetSuccess() { }
            @Override public void onCreateFailure(String error) {
                failure.set(error);
                latch.countDown();
            }
            @Override public void onSetFailure(String error) { }
        }, new MediaConstraints());
        awaitLatch(latch, OPERATION_TIMEOUT_SECONDS, "Timed out creating the SDP offer.");
        if (failure.get() != null) throw new IOException("Could not create SDP offer: " + failure.get());
        if (value.get() == null) throw new IOException("WebRTC returned no SDP offer.");
        return value.get();
    }

    private static void awaitSetLocalDescription(
            PeerConnection peerConnection, SessionDescription description) throws IOException {
        awaitSdpOperation(observer -> peerConnection.setLocalDescription(observer, description),
                "Could not set local SDP offer.");
    }

    private static void awaitSetRemoteDescription(
            PeerConnection peerConnection, SessionDescription description) throws IOException {
        awaitSdpOperation(observer -> peerConnection.setRemoteDescription(observer, description),
                "Could not set remote SDP answer.");
    }

    private interface SdpAction {
        void run(SdpObserver observer);
    }

    private static void awaitSdpOperation(SdpAction action, String failureMessage)
            throws IOException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> failure = new AtomicReference<>();
        action.run(new SdpObserver() {
            @Override public void onCreateSuccess(SessionDescription description) { }
            @Override public void onCreateFailure(String error) {
                failure.set(error);
                latch.countDown();
            }
            @Override public void onSetSuccess() { latch.countDown(); }
            @Override public void onSetFailure(String error) {
                failure.set(error);
                latch.countDown();
            }
        });
        awaitLatch(latch, OPERATION_TIMEOUT_SECONDS, failureMessage);
        if (failure.get() != null) throw new IOException(failureMessage + " " + failure.get());
    }

    private static void awaitLatch(CountDownLatch latch, long seconds, String timeoutMessage)
            throws IOException {
        try {
            if (!latch.await(seconds, TimeUnit.SECONDS)) throw new IOException(timeoutMessage);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted during NetherNet connection setup.", error);
        }
    }

    private static void requireExactlyOneIdentityAttribute(String sdp, String label)
            throws IOException {
        if (sdp == null) throw new IOException("Identity provider returned an empty " + label + ".");
        int first = sdp.indexOf("a=identity:");
        if (first < 0 || sdp.indexOf("a=identity:", first + 1) >= 0) {
            throw new IOException("Identity provider must add exactly one a=identity line to the " + label + ".");
        }
    }

    private static boolean containsIdentityAttribute(String sdp) {
        if (sdp == null) return false;
        for (String line : sdp.split("\\r?\\n")) {
            if (line.startsWith("a=identity:")) return true;
        }
        return false;
    }

    private static byte[] copyBuffer(ByteBuffer source) {
        ByteBuffer copy = source.slice();
        byte[] bytes = new byte[copy.remaining()];
        copy.get(bytes);
        return bytes;
    }

    private static void safeClose(DataChannel channel) {
        if (channel != null) {
            try { channel.close(); } catch (RuntimeException ignored) { }
            try { channel.dispose(); } catch (RuntimeException ignored) { }
        }
    }

    private static void safeClose(PeerConnection connection) {
        if (connection != null) {
            try { connection.close(); } catch (RuntimeException ignored) { }
            try { connection.dispose(); } catch (RuntimeException ignored) { }
        }
    }

    private static void safeDispose(PeerConnectionFactory factory) {
        if (factory != null) {
            try { factory.dispose(); } catch (RuntimeException ignored) { }
        }
    }
}
