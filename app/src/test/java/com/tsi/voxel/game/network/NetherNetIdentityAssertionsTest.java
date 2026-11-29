package com.tsi.voxel.game.network;

import com.google.gson.JsonObject;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

import static org.junit.Assert.*;

public class NetherNetIdentityAssertionsTest {
    private static final String SDP =
            "v=0\r\n"
            + "o=- 1 1 IN IP4 127.0.0.1\r\n"
            + "s=-\r\n"
            + "t=0 0\r\n"
            + "a=fingerprint:sha-256 AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99\r\n"
            + "m=application 9 UDP/DTLS/SCTP webrtc-datachannel\r\n";

    @Test
    public void clientOfferContainsSignedIdentityInSessionLevelPosition() throws Exception {
        KeyPair pair = keyPair();
        JsonObject claims = new JsonObject();
        claims.add("cpk", NetherNetIdentityAssertions.toPublicJwk(
                (java.security.interfaces.ECPublicKey) pair.getPublic()));

        String token = "header.payload.signature";
        String signedOffer = NetherNetIdentityAssertions.createClientOffer(
                SDP, "auth.minecraft.example", token, pair, supplied -> {
                    assertEquals(token, supplied);
                    return claims;
                });

        assertTrue(signedOffer.contains("a=identity:"));
        assertTrue(signedOffer.indexOf("a=identity:")
                < signedOffer.indexOf("m=application"));
        assertTrue(signedOffer.contains("a=fingerprint:sha-256"));
    }

    @Test(expected = java.io.IOException.class)
    public void clientOfferRejectsTokenKeyMismatch() throws Exception {
        KeyPair tokenPair = keyPair();
        KeyPair otherPair = keyPair();
        JsonObject claims = new JsonObject();
        claims.add("cpk", NetherNetIdentityAssertions.toPublicJwk(
                (java.security.interfaces.ECPublicKey) tokenPair.getPublic()));
        NetherNetIdentityAssertions.createClientOffer(
                SDP, "auth.minecraft.example", "header.payload.signature",
                otherPair, supplied -> claims);
    }

    @Test
    public void verifiesSignedServerIdentityAndStripsAttribute() throws Exception {
        KeyPair pair = keyPair();
        String answer = signedServerAnswer(pair);
        String pin = NetherNetIdentityAssertions.inspectServerKeyFingerprint(answer);
        assertEquals(64, pin.length());

        NetherNetIdentityAssertions.TrustStore store = new NetherNetIdentityAssertions.TrustStore() {
            @Override public boolean isTrusted(String fingerprint) { return true; }
            @Override public void pin(String fingerprint) { }
        };
        String cleaned = NetherNetIdentityAssertions.verifyServerAnswerAndStrip(
                "https://server.example", answer, store);
        assertFalse(cleaned.contains("a=identity:"));
        assertTrue(cleaned.contains("a=fingerprint:sha-256"));
        assertTrue(cleaned.contains("m=application"));
    }

    @Test
    public void plaintextServerRequiresPinnedOperatorKey() throws Exception {
        String answer = signedServerAnswer(keyPair());
        final String expectedPin = NetherNetIdentityAssertions.inspectServerKeyFingerprint(answer);
        NetherNetIdentityAssertions.TrustStore untrusted = new NetherNetIdentityAssertions.TrustStore() {
            @Override public boolean isTrusted(String fingerprint) { return false; }
            @Override public void pin(String fingerprint) { }
        };
        try {
            NetherNetIdentityAssertions.verifyServerAnswerAndStrip(
                    "http://192.168.1.10:19132", answer, untrusted);
            fail("Expected first-use key pin rejection.");
        } catch (NetherNetIdentityAssertions.UnknownServerIdentityException error) {
            assertEquals(expectedPin, error.getPublicKeySha256());
        }
    }

    @Test(expected = java.io.IOException.class)
    public void malformedAnswerWithoutIdentityIsRejected() throws Exception {
        NetherNetIdentityAssertions.inspectServerKeyFingerprint(SDP);
    }

    private static KeyPair keyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp384r1"));
        return generator.generateKeyPair();
    }

    private static String signedServerAnswer(KeyPair pair) throws Exception {
        JsonObject header = new JsonObject();
        header.addProperty("alg", "ES384");
        header.addProperty("typ", "JWT");
        String encodedHeader = b64(header.toString().getBytes(StandardCharsets.UTF_8));

        JsonObject claims = new JsonObject();
        claims.add("cpk", NetherNetIdentityAssertions.toPublicJwk(
                (java.security.interfaces.ECPublicKey) pair.getPublic()));
        long now = System.currentTimeMillis() / 1000L;
        claims.addProperty("iat", now);
        claims.addProperty("exp", now + 3600L);
        String encodedClaims = b64(claims.toString().getBytes(StandardCharsets.UTF_8));

        String jwtInput = encodedHeader + "." + encodedClaims;
        Signature jwtSigner = Signature.getInstance("SHA384withECDSA");
        jwtSigner.initSign(pair.getPrivate());
        jwtSigner.update(jwtInput.getBytes(StandardCharsets.US_ASCII));
        String jwt = jwtInput + "." + b64(derToJose(jwtSigner.sign()));

        String canonicalFingerprints =
                "{\"fingerprint\":[{\"algorithm\":\"sha-256\",\"digest\":"
                + "\"AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:"
                + "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99\"}]}";
        String jwsHeader = b64("{\"alg\":\"ES384\"}".getBytes(StandardCharsets.UTF_8));
        String jwsPayload = b64(canonicalFingerprints.getBytes(StandardCharsets.UTF_8));
        String jwsInput = jwsHeader + "." + jwsPayload;
        Signature fingerprintSigner = Signature.getInstance("SHA384withECDSA");
        fingerprintSigner.initSign(pair.getPrivate());
        fingerprintSigner.update(jwsInput.getBytes(StandardCharsets.US_ASCII));
        String detached = jwsHeader + ".." + b64(derToJose(fingerprintSigner.sign()));

        JsonObject assertion = new JsonObject();
        assertion.addProperty("token", jwt);
        assertion.addProperty("fingerprints", detached);
        JsonObject envelope = new JsonObject();
        JsonObject idp = new JsonObject();
        idp.addProperty("domain", "example.org");
        idp.addProperty("protocol", "default");
        envelope.add("idp", idp);
        envelope.addProperty("assertion", assertion.toString());

        int media = SDP.indexOf("m=application");
        return SDP.substring(0, media) + "a=identity:"
                + b64(envelope.toString().getBytes(StandardCharsets.UTF_8))
                + "\r\n" + SDP.substring(media);
    }

    private static byte[] derToJose(byte[] der) {
        int offset = 0;
        if ((der[offset++] & 0xff) != 0x30) throw new IllegalArgumentException("Not an ECDSA DER signature.");
        int sequenceLength = der[offset++] & 0xff;
        if ((der[offset++] & 0xff) != 0x02) throw new IllegalArgumentException("Missing r.");
        int rLength = der[offset++] & 0xff;
        byte[] r = new byte[rLength];
        System.arraycopy(der, offset, r, 0, rLength);
        offset += rLength;
        if ((der[offset++] & 0xff) != 0x02) throw new IllegalArgumentException("Missing s.");
        int sLength = der[offset++] & 0xff;
        byte[] s = new byte[sLength];
        System.arraycopy(der, offset, s, 0, sLength);
        byte[] result = new byte[96];
        copyComponent(r, result, 0);
        copyComponent(s, result, 48);
        return result;
    }

    private static void copyComponent(byte[] value, byte[] target, int targetOffset) {
        int sourceOffset = value.length > 1 && value[0] == 0 ? 1 : 0;
        int length = value.length - sourceOffset;
        System.arraycopy(value, sourceOffset, target,
                targetOffset + 48 - length, length);
    }

    private static String b64(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }
}