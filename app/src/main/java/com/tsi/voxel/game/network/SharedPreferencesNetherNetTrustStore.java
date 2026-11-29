package com.tsi.voxel.game.network;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/** Persistent trust-on-first-use pins for NetherNet operator public keys. */
public final class SharedPreferencesNetherNetTrustStore
        implements NetherNetIdentityAssertions.TrustStore {
    private static final String PREFS = "tsi_nethernet_trust";
    private static final String KEY_PINS = "operator_key_sha256";
    private final SharedPreferences preferences;

    public SharedPreferencesNetherNetTrustStore(Context context) {
        if (context == null) throw new IllegalArgumentException("Context is required.");
        preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @Override
    public synchronized boolean isTrusted(String publicKeySha256) {
        if (!isValidFingerprint(publicKeySha256)) return false;
        Set<String> pins = preferences.getStringSet(KEY_PINS, java.util.Collections.emptySet());
        return pins != null && pins.contains(publicKeySha256);
    }

    /** Call only after the user explicitly accepts the first-use key confirmation. */
    @Override
    public synchronized void pin(String publicKeySha256) throws IOException {
        if (!isValidFingerprint(publicKeySha256)) {
            throw new IOException("Invalid NetherNet operator SHA-256 fingerprint.");
        }
        Set<String> pins = new HashSet<>(preferences.getStringSet(
                KEY_PINS, java.util.Collections.emptySet()));
        pins.add(publicKeySha256);
        if (!preferences.edit().putStringSet(KEY_PINS, pins).commit()) {
            throw new IOException("Could not persist the NetherNet operator trust pin.");
        }
    }

    public synchronized void removePin(String publicKeySha256) throws IOException {
        if (!isValidFingerprint(publicKeySha256)) {
            throw new IOException("Invalid NetherNet operator SHA-256 fingerprint.");
        }
        Set<String> pins = new HashSet<>(preferences.getStringSet(
                KEY_PINS, java.util.Collections.emptySet()));
        pins.remove(publicKeySha256);
        if (!preferences.edit().putStringSet(KEY_PINS, pins).commit()) {
            throw new IOException("Could not remove the NetherNet operator trust pin.");
        }
    }

    private static boolean isValidFingerprint(String value) {
        return value != null && value.matches("[0-9a-f]{64}");
    }
}