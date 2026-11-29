package com.tsi.voxel.game.network;

import java.io.IOException;

/**
 * Security boundary for Bedrock's authenticated NetherNet identity assertions.
 *
 * Implementations must obtain a genuine GameServerToken from Minecraft
 * authorization services, bind the generated WebRTC DTLS certificate
 * fingerprints to the token's cpk private key, and verify the remote
 * operator assertion before accepting an SDP answer.
 *
 * Microsoft/Xbox XSTS tokens are not interchangeable with GameServerToken.
 */
public interface NetherNetIdentityProvider {
    /**
     * Returns a complete SDP offer containing exactly one valid session-level
     * a=identity attribute derived from the genuine player token and this
     * offer's DTLS fingerprint lines.
     */
    String addClientIdentityAssertion(String offerSdp) throws IOException;

    /**
     * Validates the remote server identity assertion, including its JWT,
     * fingerprint signature and configured trust policy, then returns the
     * SDP with the a=identity attribute removed for WebRTC.
     */
    String verifyServerIdentityAndStrip(String signalingBaseUrl, String answerSdp)
            throws IOException;
}