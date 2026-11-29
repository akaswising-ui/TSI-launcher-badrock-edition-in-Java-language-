package com.tsi.voxel.game.network;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.IOException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;

/**
 * Persistent P-384 identity key pair stored in Android Keystore.
 *
 * This public key must be supplied to the legitimate Minecraft authentication
 * provider when it issues a GameServerToken containing the matching cpk claim.
 * The key pair alone is not a Minecraft login credential.
 */
public final class AndroidNetherNetClientKeyStore {
    private static final String ANDROID_KEY_STORE = "AndroidKeyStore";
    private static final String ALIAS = "tsi_voxel_nethernet_identity_p384";

    private AndroidNetherNetClientKeyStore() {
    }

    public static KeyPair loadOrCreate() throws IOException {
        try {
            KeyStore keyStore = KeyStore.getInstance(ANDROID_KEY_STORE);
            keyStore.load(null);
            if (!keyStore.containsAlias(ALIAS)) {
                KeyPairGenerator generator = KeyPairGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEY_STORE);
                KeyGenParameterSpec specification = new KeyGenParameterSpec.Builder(
                        ALIAS, KeyProperties.PURPOSE_SIGN)
                        .setAlgorithmParameterSpec(new ECGenParameterSpec("secp384r1"))
                        .setDigests(KeyProperties.DIGEST_SHA384)
                        .setUserAuthenticationRequired(false)
                        .build();
                generator.initialize(specification);
                generator.generateKeyPair();
            }

            KeyStore.PrivateKeyEntry entry = (KeyStore.PrivateKeyEntry)
                    keyStore.getEntry(ALIAS, null);
            if (entry == null || entry.getPrivateKey() == null) {
                throw new IOException("Android Keystore did not return the client identity key.");
            }
            Certificate certificate = entry.getCertificate();
            if (certificate == null || !(certificate.getPublicKey() instanceof ECPublicKey)) {
                throw new IOException("Stored NetherNet identity certificate is invalid.");
            }
            ECPublicKey publicKey = (ECPublicKey) certificate.getPublicKey();
            if (publicKey.getParams().getOrder().bitLength() != 384) {
                throw new IOException("Stored NetherNet client identity key is not P-384.");
            }
            PrivateKey privateKey = entry.getPrivateKey();
            return new KeyPair(publicKey, privateKey);
        } catch (IOException error) {
            throw error;
        } catch (Exception error) {
            throw new IOException("Could not load or create the Android NetherNet identity key.", error);
        }
    }

    public static String getPublicJwkJson() throws IOException {
        KeyPair pair = loadOrCreate();
        return NetherNetIdentityAssertions.toPublicJwk((ECPublicKey) pair.getPublic()).toString();
    }
}