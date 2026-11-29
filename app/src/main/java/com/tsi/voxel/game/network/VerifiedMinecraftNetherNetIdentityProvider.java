package com.tsi.voxel.game.network;

import java.io.IOException;
import java.security.KeyPair;

/**
 * Concrete NetherNet assertion adapter for a genuine Minecraft GameServerToken.
 *
 * Obtain the token through a supported Minecraft authentication integration;
 * Microsoft/Xbox XSTS tokens are not accepted as GameServerTokens.
 */
public final class VerifiedMinecraftNetherNetIdentityProvider
        implements NetherNetIdentityProvider {
    private final String authServiceDomain;
    private final String gameServerToken;
    private final KeyPair identityKeyPair;
    private final NetherNetIdentityAssertions.GameServerTokenVerifier tokenVerifier;
    private final NetherNetIdentityAssertions.TrustStore trustStore;

    public VerifiedMinecraftNetherNetIdentityProvider(
            String authServiceDomain,
            String gameServerToken,
            KeyPair identityKeyPair,
            NetherNetIdentityAssertions.GameServerTokenVerifier tokenVerifier,
            NetherNetIdentityAssertions.TrustStore trustStore) {
        this.authServiceDomain = authServiceDomain;
        this.gameServerToken = gameServerToken;
        this.identityKeyPair = identityKeyPair;
        this.tokenVerifier = tokenVerifier;
        this.trustStore = trustStore;
    }

    @Override
    public String addClientIdentityAssertion(String offerSdp) throws IOException {
        return NetherNetIdentityAssertions.createClientOffer(
                offerSdp, authServiceDomain, gameServerToken,
                identityKeyPair, tokenVerifier);
    }

    @Override
    public String verifyServerIdentityAndStrip(
            String signalingBaseUrl, String answerSdp) throws IOException {
        return NetherNetIdentityAssertions.verifyServerAnswerAndStrip(
                signalingBaseUrl, answerSdp, trustStore);
    }

    /** Validate a first-use answer and return the key SHA-256 for confirmation UI. */
    public String inspectServerKeyFingerprint(String answerSdp) throws IOException {
        return NetherNetIdentityAssertions.inspectServerKeyFingerprint(answerSdp);
    }

    /** Persist only after the player explicitly accepts that fingerprint. */
    public void acceptServerKey(String fingerprint) throws IOException {
        trustStore.pin(fingerprint);
    }
}