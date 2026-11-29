package com.tsi.voxel.game.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.security.KeyFactory;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Implements the NetherNet a=identity assertion envelope, ES384 fingerprint
 * signatures, server JWT verification and key-pinning checks.
 *
 * This code does not issue GameServerTokens. The client token must be obtained
 * from a legitimate Minecraft authentication provider and cryptographically
 * validated by the supplied GameServerTokenVerifier.
 */
public final class NetherNetIdentityAssertions {
    private static final String JWS_ALGORITHM = "ES384";
    private static final String CURVE = "P-384";
    private static final int EC_COMPONENT_BYTES = 48;
    private static final int JOSE_SIGNATURE_BYTES = EC_COMPONENT_BYTES * 2;
    private static final long CLOCK_SKEW_SECONDS = 60L;

    private NetherNetIdentityAssertions() {
    }

    public interface GameServerTokenVerifier {
        /** Verify the token against the genuine Minecraft auth issuer and return its claims. */
        JsonObject verifyAndReadClaims(String gameServerToken) throws IOException;
    }

    public interface TrustStore {
        boolean isTrusted(String publicKeySha256);
        void pin(String publicKeySha256) throws IOException;
    }

    public static String createClientOffer(
            String offerSdp,
            String authServiceDomain,
            String gameServerToken,
            KeyPair identityKeyPair,
            GameServerTokenVerifier tokenVerifier) throws IOException {
        requireText(offerSdp, "SDP offer");
        requireText(authServiceDomain, "Minecraft auth-service domain");
        requireText(gameServerToken, "GameServerToken");
        if (identityKeyPair == null || tokenVerifier == null) {
            throw new IOException("A client key pair and GameServerToken verifier are required.");
        }
        if (containsIdentityLine(offerSdp)) {
            throw new IOException("SDP offer already contains an identity assertion.");
        }
        requireFingerprintLines(offerSdp);

        JsonObject claims = tokenVerifier.verifyAndReadClaims(gameServerToken);
        if (claims == null || !claims.has("cpk") || !claims.get("cpk").isJsonObject()) {
            throw new IOException("Verified GameServerToken does not contain a cpk public key.");
        }
        ECPublicKey tokenPublicKey = publicKeyFromJwk(claims.getAsJsonObject("cpk"));
        if (!(identityKeyPair.getPublic() instanceof ECPublicKey)
                || !(identityKeyPair.getPrivate() instanceof ECPrivateKey)
                || !samePublicKey(tokenPublicKey, (ECPublicKey) identityKeyPair.getPublic())) {
            throw new IOException("Client private key does not match the GameServerToken cpk claim.");
        }

        String detached = signFingerprintLines(offerSdp, identityKeyPair);
        JsonObject assertion = new JsonObject();
        assertion.addProperty("token", gameServerToken);
        assertion.addProperty("fingerprints", detached);

        JsonObject idp = new JsonObject();
        idp.addProperty("domain", authServiceDomain);
        idp.addProperty("protocol", "default");

        JsonObject envelope = new JsonObject();
        envelope.add("idp", idp);
        envelope.addProperty("assertion", assertion.toString());

        String encoded = base64Url(envelope.toString().getBytes(StandardCharsets.UTF_8));
        int firstMediaLine = firstMediaLineOffset(offerSdp);
        return offerSdp.substring(0, firstMediaLine)
                + "a=identity:" + encoded + "\r\n"
                + offerSdp.substring(firstMediaLine);
    }

    /**
     * Verifies the partner's self-signed server JWT, detached SDP fingerprint
     * signature, expiry and trust pin. Unknown keys on plaintext HTTP are
     * rejected until the user explicitly pins the displayed key fingerprint.
     */
    public static String verifyServerAnswerAndStrip(
            String signalingBaseUrl,
            String answerSdp,
            TrustStore trustStore) throws IOException {
        requireText(signalingBaseUrl, "Signaling URL");
        requireText(answerSdp, "SDP answer");
        if (trustStore == null) throw new IOException("A persistent server identity trust store is required.");

        String identityValue = exactlyOneIdentityValue(answerSdp);
        JsonObject envelope = parseJsonObject(decodeBase64Url(identityValue), "server identity envelope");
        JsonElement idpElement = envelope.get("idp");
        JsonElement assertionElement = envelope.get("assertion");
        if (idpElement == null || !idpElement.isJsonObject()
                || assertionElement == null || !assertionElement.isJsonPrimitive()) {
            throw new IOException("Server identity envelope is missing idp or assertion.");
        }
        JsonObject idp = idpElement.getAsJsonObject();
        if (!"default".equals(readString(idp, "protocol"))) {
            throw new IOException("Unsupported server identity protocol.");
        }
        JsonObject assertion = parseJsonObject(
                assertionElement.getAsString().getBytes(StandardCharsets.UTF_8),
                "server identity assertion");
        String token = readString(assertion, "token");
        String fingerprints = readString(assertion, "fingerprints");

        JsonObject jwtHeader = new JsonObject();
        JsonObject jwtClaims = new JsonObject();
        ECPublicKey serverPublicKey = verifySelfSignedServerJwt(token, jwtHeader, jwtClaims);
        verifyDetachedFingerprintSignature(answerSdp, fingerprints, serverPublicKey);

        String pin = publicKeySha256(serverPublicKey);
        boolean secureTransport = signalingBaseUrl.regionMatches(true, 0, "https://", 0, 8);
        if (!secureTransport && !trustStore.isTrusted(pin)) {
            throw new UnknownServerIdentityException(pin,
                    "Unknown NetherNet operator key. Confirm this fingerprint in the app before reconnecting.");
        }

        return stripIdentityLine(answerSdp);
    }

    /** Extracts and validates the server key fingerprint for a first-use confirmation UI. */
    public static String inspectServerKeyFingerprint(String answerSdp) throws IOException {
        String identityValue = exactlyOneIdentityValue(answerSdp);
        JsonObject envelope = parseJsonObject(decodeBase64Url(identityValue), "server identity envelope");
        JsonObject assertion = parseJsonObject(
                readString(envelope, "assertion").getBytes(StandardCharsets.UTF_8),
                "server identity assertion");
        String token = readString(assertion, "token");
        JsonObject header = new JsonObject();
        JsonObject claims = new JsonObject();
        ECPublicKey key = verifySelfSignedServerJwt(token, header, claims);
        verifyDetachedFingerprintSignature(answerSdp,
                readString(assertion, "fingerprints"), key);
        return publicKeySha256(key);
    }

    public static final class UnknownServerIdentityException extends IOException {
        private final String publicKeySha256;

        UnknownServerIdentityException(String publicKeySha256, String message) {
            super(message + " SHA-256: " + publicKeySha256);
            this.publicKeySha256 = publicKeySha256;
        }

        public String getPublicKeySha256() {
            return publicKeySha256;
        }
    }

    private static ECPublicKey verifySelfSignedServerJwt(
            String token, JsonObject headerOut, JsonObject claimsOut) throws IOException {
        String[] parts = splitJwt(token);
        JsonObject header = parseJsonObject(decodeBase64Url(parts[0]), "server JWT header");
        JsonObject claims = parseJsonObject(decodeBase64Url(parts[1]), "server JWT claims");
        String algorithm = readString(header, "alg");
        if (!JWS_ALGORITHM.equals(algorithm)) {
            throw new IOException("Server identity JWT must use ES384.");
        }
        JsonElement cpk = claims.get("cpk");
        if (cpk == null || !cpk.isJsonObject()) {
            throw new IOException("Server identity JWT has no cpk public key.");
        }
        ECPublicKey publicKey = publicKeyFromJwk(cpk.getAsJsonObject());

        long now = System.currentTimeMillis() / 1000L;
        if (claims.has("exp") && claims.get("exp").isJsonPrimitive()) {
            long exp = claims.get("exp").getAsLong();
            if (exp + CLOCK_SKEW_SECONDS < now) throw new IOException("Server identity JWT has expired.");
        }
        if (claims.has("iat") && claims.get("iat").isJsonPrimitive()) {
            long iat = claims.get("iat").getAsLong();
            if (iat - CLOCK_SKEW_SECONDS > now) throw new IOException("Server identity JWT issued in the future.");
        }

        byte[] signed = (parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII);
        try {
            Signature verifier = Signature.getInstance("SHA384withECDSA");
            verifier.initVerify(publicKey);
            verifier.update(signed);
            if (!verifier.verify(joseToDer(decodeBase64Url(parts[2])))) {
                throw new IOException("Server identity JWT signature is invalid.");
            }
        } catch (java.security.GeneralSecurityException error) {
            throw new IOException("Could not verify the server identity JWT signature.", error);
        }
        for (Map.Entry<String, JsonElement> entry : header.entrySet()) {
            headerOut.add(entry.getKey(), entry.getValue().deepCopy());
        }
        for (Map.Entry<String, JsonElement> entry : claims.entrySet()) {
            claimsOut.add(entry.getKey(), entry.getValue().deepCopy());
        }
        return publicKey;
    }

    private static void verifyDetachedFingerprintSignature(
            String sdp, String compactJws, ECPublicKey publicKey) throws IOException {
        String[] parts = compactJws.split("\\.", -1);
        if (parts.length != 3 || !parts[1].isEmpty()) {
            throw new IOException("Server fingerprint signature is not a detached JWS.");
        }
        JsonObject header = parseJsonObject(decodeBase64Url(parts[0]), "fingerprint JWS header");
        if (!JWS_ALGORITHM.equals(readString(header, "alg"))) {
            throw new IOException("Fingerprint JWS must use ES384.");
        }
        String payload = base64Url(canonicalFingerprintJson(sdp).getBytes(StandardCharsets.UTF_8));
        byte[] signed = (parts[0] + "." + payload).getBytes(StandardCharsets.US_ASCII);
        try {
            Signature verifier = Signature.getInstance("SHA384withECDSA");
            verifier.initVerify(publicKey);
            verifier.update(signed);
            if (!verifier.verify(joseToDer(decodeBase64Url(parts[2])))) {
                throw new IOException("Server SDP fingerprint signature is invalid.");
            }
        } catch (java.security.GeneralSecurityException error) {
            throw new IOException("Could not verify the server SDP fingerprint signature.", error);
        }
    }

    private static String signFingerprintLines(String sdp, KeyPair keyPair) throws IOException {
        if (!(keyPair.getPrivate() instanceof ECPrivateKey)) {
            throw new IOException("NetherNet client identity key must be an EC P-384 key.");
        }
        String header = base64Url("{\"alg\":\"ES384\"}".getBytes(StandardCharsets.UTF_8));
        String payload = base64Url(canonicalFingerprintJson(sdp).getBytes(StandardCharsets.UTF_8));
        String signingInput = header + "." + payload;
        try {
            Signature signer = Signature.getInstance("SHA384withECDSA");
            signer.initSign(keyPair.getPrivate());
            signer.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            byte[] jose = derToJose(signer.sign());
            return header + ".." + base64Url(jose);
        } catch (Exception error) {
            throw new IOException("Could not sign the NetherNet SDP fingerprints.", error);
        }
    }

    private static String canonicalFingerprintJson(String sdp) throws IOException {
        List<JsonObject> values = new ArrayList<>();
        for (String line : sdp.split("\\r?\\n")) {
            if (!line.startsWith("a=fingerprint:")) continue;
            String value = line.substring("a=fingerprint:".length()).trim();
            int separator = value.indexOf(' ');
            if (separator <= 0 || separator == value.length() - 1) {
                throw new IOException("Malformed SDP fingerprint line.");
            }
            String algorithm = value.substring(0, separator).trim();
            String digest = value.substring(separator + 1).trim();
            if (!algorithm.matches("[A-Za-z0-9-]{1,32}")
                    || !digest.matches("[0-9A-Fa-f:]{32,128}")) {
                throw new IOException("Invalid SDP fingerprint value.");
            }
            JsonObject fingerprint = new JsonObject();
            fingerprint.addProperty("algorithm", algorithm);
            fingerprint.addProperty("digest", digest);
            values.add(fingerprint);
        }
        if (values.isEmpty()) throw new IOException("SDP has no DTLS fingerprints.");
        JsonArray array = new JsonArray();
        for (JsonObject value : values) array.add(value);
        JsonObject root = new JsonObject();
        root.add("fingerprint", array);
        return root.toString();
    }

    private static ECPublicKey publicKeyFromJwk(JsonObject jwk) throws IOException {
        if (!"EC".equals(readString(jwk, "kty"))
                || !"P-384".equals(readString(jwk, "crv"))) {
            throw new IOException("NetherNet cpk must be an EC P-384 JWK.");
        }
        byte[] xBytes = decodeBase64Url(readString(jwk, "x"));
        byte[] yBytes = decodeBase64Url(readString(jwk, "y"));
        if (xBytes.length != EC_COMPONENT_BYTES || yBytes.length != EC_COMPONENT_BYTES) {
            throw new IOException("NetherNet P-384 JWK coordinates must be 48 bytes.");
        }
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp384r1"));
            ECParameterSpec spec = parameters.getParameterSpec(ECParameterSpec.class);
            ECPoint point = new ECPoint(new BigInteger(1, xBytes), new BigInteger(1, yBytes));
            return (ECPublicKey) KeyFactory.getInstance("EC")
                    .generatePublic(new ECPublicKeySpec(point, spec));
        } catch (Exception error) {
            throw new IOException("Could not construct the NetherNet P-384 public key.", error);
        }
    }

    public static JsonObject toPublicJwk(ECPublicKey key) throws IOException {
        if (key == null || key.getParams() == null
                || key.getParams().getOrder().bitLength() != 384
                || key.getW().getAffineX().bitLength() > 384
                || key.getW().getAffineY().bitLength() > 384) {
            throw new IOException("A valid P-384 public key is required.");
        }
        JsonObject jwk = new JsonObject();
        jwk.addProperty("kty", "EC");
        jwk.addProperty("crv", "P-384");
        jwk.addProperty("x", base64Url(fixedUnsigned(key.getW().getAffineX(), EC_COMPONENT_BYTES)));
        jwk.addProperty("y", base64Url(fixedUnsigned(key.getW().getAffineY(), EC_COMPONENT_BYTES)));
        return jwk;
    }

    private static boolean samePublicKey(ECPublicKey left, ECPublicKey right) {
        return left.getW().getAffineX().equals(right.getW().getAffineX())
                && left.getW().getAffineY().equals(right.getW().getAffineY());
    }

    private static String publicKeySha256(ECPublicKey key) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
            return hex(digest);
        } catch (Exception error) {
            throw new IOException("Could not fingerprint the server identity key.", error);
        }
    }

    private static byte[] fixedUnsigned(BigInteger value, int length) throws IOException {
        byte[] raw = value.toByteArray();
        int offset = raw.length > 1 && raw[0] == 0 ? 1 : 0;
        int size = raw.length - offset;
        if (size > length) throw new IOException("EC coordinate is too large.");
        byte[] result = new byte[length];
        System.arraycopy(raw, offset, result, length - size, size);
        return result;
    }

    private static byte[] derToJose(byte[] der) throws IOException {
        int[] offset = {0};
        if (readByte(der, offset) != 0x30) throw new IOException("Invalid DER ECDSA sequence.");
        int sequenceLength = readLength(der, offset);
        if (sequenceLength != der.length - offset[0]) throw new IOException("Invalid DER ECDSA length.");
        if (readByte(der, offset) != 0x02) throw new IOException("Invalid DER ECDSA r value.");
        byte[] r = readInteger(der, offset);
        if (readByte(der, offset) != 0x02) throw new IOException("Invalid DER ECDSA s value.");
        byte[] s = readInteger(der, offset);
        if (offset[0] != der.length) throw new IOException("Unexpected trailing DER signature bytes.");
        byte[] result = new byte[JOSE_SIGNATURE_BYTES];
        copyInteger(r, result, 0);
        copyInteger(s, result, EC_COMPONENT_BYTES);
        return result;
    }

    private static byte[] joseToDer(byte[] jose) throws IOException {
        if (jose.length != JOSE_SIGNATURE_BYTES) throw new IOException("ES384 signature must be 96 bytes.");
        byte[] r = derInteger(jose, 0);
        byte[] s = derInteger(jose, EC_COMPONENT_BYTES);
        int contentLength = 2 + r.length + 2 + s.length;
        ByteArrayBuilder out = new ByteArrayBuilder();
        out.write(0x30);
        out.write(contentLength);
        out.write(0x02);
        out.write(r.length);
        out.write(r);
        out.write(0x02);
        out.write(s.length);
        out.write(s);
        return out.toByteArray();
    }

    private static byte[] derInteger(byte[] source, int offset) {
        int first = offset;
        while (first < offset + EC_COMPONENT_BYTES - 1
                && source[first] == 0 && (source[first + 1] & 0x80) == 0) first++;
        boolean prefix = (source[first] & 0x80) != 0;
        int length = offset + EC_COMPONENT_BYTES - first;
        byte[] result = new byte[length + (prefix ? 1 : 0)];
        System.arraycopy(source, first, result, prefix ? 1 : 0, length);
        return result;
    }

    private static byte[] readInteger(byte[] der, int[] offset) throws IOException {
        int length = readLength(der, offset);
        if (length < 1 || length > EC_COMPONENT_BYTES + 1 || offset[0] > der.length - length) {
            throw new IOException("Invalid DER ECDSA integer length.");
        }
        byte[] value = new byte[length];
        System.arraycopy(der, offset[0], value, 0, length);
        offset[0] += length;
        return value;
    }

    private static void copyInteger(byte[] value, byte[] target, int offset) throws IOException {
        int start = value.length > 1 && value[0] == 0 ? 1 : 0;
        int length = value.length - start;
        if (length > EC_COMPONENT_BYTES) throw new IOException("ECDSA integer exceeds 384 bits.");
        System.arraycopy(value, start, target, offset + EC_COMPONENT_BYTES - length, length);
    }

    private static int readByte(byte[] data, int[] offset) throws IOException {
        if (offset[0] >= data.length) throw new IOException("Truncated DER signature.");
        return data[offset[0]++] & 0xff;
    }

    private static int readLength(byte[] data, int[] offset) throws IOException {
        int length = readByte(data, offset);
        if ((length & 0x80) == 0) return length;
        int count = length & 0x7f;
        if (count < 1 || count > 2) throw new IOException("Unsupported DER length.");
        int value = 0;
        for (int i = 0; i < count; i++) value = (value << 8) | readByte(data, offset);
        return value;
    }

    private static String[] splitJwt(String token) throws IOException {
        if (token == null || token.length() > 32768) throw new IOException("Invalid JWT size.");
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || parts[0].isEmpty() || parts[1].isEmpty() || parts[2].isEmpty()) {
            throw new IOException("Malformed compact JWT.");
        }
        return parts;
    }

    private static String exactlyOneIdentityValue(String sdp) throws IOException {
        String result = null;
        for (String line : sdp.split("\\r?\\n")) {
            if (line.startsWith("a=identity:")) {
                if (result != null) throw new IOException("SDP contains multiple a=identity attributes.");
                result = line.substring("a=identity:".length()).trim();
            }
        }
        if (result == null || result.isEmpty() || result.length() > 65536) {
            throw new IOException("SDP is missing a valid a=identity attribute.");
        }
        return result;
    }

    private static String stripIdentityLine(String sdp) {
        StringBuilder result = new StringBuilder(sdp.length());
        for (String line : sdp.split("\\r?\\n", -1)) {
            if (!line.startsWith("a=identity:")) result.append(line).append("\r\n");
        }
        if (!sdp.endsWith("\n") && result.length() >= 2) {
            result.setLength(result.length() - 2);
        }
        return result.toString();
    }

    private static boolean containsIdentityLine(String sdp) {
        for (String line : sdp.split("\\r?\\n")) if (line.startsWith("a=identity:")) return true;
        return false;
    }

    private static List<String> requireFingerprintLines(String sdp) throws IOException {
        canonicalFingerprintJson(sdp);
        List<String> fingerprints = new ArrayList<>();
        for (String line : sdp.split("\\r?\\n")) {
            if (line.startsWith("a=fingerprint:")) fingerprints.add(line);
        }
        return Collections.unmodifiableList(fingerprints);
    }

    private static int firstMediaLineOffset(String sdp) throws IOException {
        int lineStart = 0;
        while (lineStart <= sdp.length()) {
            int lineEnd = sdp.indexOf('\n', lineStart);
            if (lineEnd < 0) lineEnd = sdp.length();
            if (sdp.regionMatches(lineStart, "m=", 0, 2)) return lineStart;
            if (lineEnd == sdp.length()) break;
            lineStart = lineEnd + 1;
        }
        throw new IOException("SDP offer has no media section.");
    }

    private static JsonObject parseJsonObject(byte[] bytes, String label) throws IOException {
        if (bytes == null || bytes.length == 0 || bytes.length > 65536) {
            throw new IOException("Invalid " + label + " size.");
        }
        try {
            JsonElement element = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            if (!element.isJsonObject()) throw new IOException("Invalid " + label + ".");
            return element.getAsJsonObject();
        } catch (com.google.gson.JsonParseException error) {
            throw new IOException("Invalid " + label + ".", error);
        }
    }

    private static String readString(JsonObject object, String name) throws IOException {
        JsonElement element = object.get(name);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IOException("Missing or invalid " + name + " field.");
        }
        return element.getAsString();
    }

    private static byte[] decodeBase64Url(String value) throws IOException {
        try {
            return Base64.getUrlDecoder().decode(value);
        } catch (IllegalArgumentException error) {
            throw new IOException("Invalid base64url data in identity assertion.", error);
        }
    }

    private static String base64Url(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private static void requireText(String value, String label) throws IOException {
        if (value == null || value.trim().isEmpty()) throw new IOException(label + " is required.");
    }

    private static String hex(byte[] data) {
        StringBuilder result = new StringBuilder(data.length * 2);
        for (byte value : data) result.append(String.format(java.util.Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    private static final class ByteArrayBuilder {
        private final java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        void write(int value) { output.write(value); }
        void write(byte[] value) { output.write(value, 0, value.length); }
        byte[] toByteArray() { return output.toByteArray(); }
    }
}
