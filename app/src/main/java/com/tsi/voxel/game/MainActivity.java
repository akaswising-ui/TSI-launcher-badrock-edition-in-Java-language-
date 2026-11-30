package com.tsi.voxel.game;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.tsi.bedrock.sdk.VoxelModLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;

/** Android host for TSI Voxel and its validated, data-only .tmod import flow. */
public final class MainActivity extends AndroidApplication {
    private static final int REQUEST_IMPORT_MOD = 704;
    private static final long MAX_MOD_BYTES = 8L * 1024L * 1024L;

    private VoxelGame game;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        File modFolder = new File(getFilesDir(), "mods");
        recoverModBackups(modFolder);

        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useAccelerometer = false;
        config.useCompass = false;
        config.useImmersiveMode = true;
        config.numSamples = 2;

        game = new VoxelGame();
        game.setModImportAction(() -> runOnUiThread(this::chooseModArchive));
        setContentView(initializeForView(game, config));
    }

    private void chooseModArchive() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_IMPORT_MOD);
        } catch (Exception error) {
            Toast.makeText(this, "Could not open file picker: " + error.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT_MOD || resultCode != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }
        importModArchive(data.getData());
    }

    private void importModArchive(Uri uri) {
        String name = safeModName(readDisplayName(uri));
        if (!name.toLowerCase(Locale.ROOT).endsWith(".tmod")) {
            Toast.makeText(this, "Select a .tmod archive.", Toast.LENGTH_LONG).show();
            return;
        }

        File folder = new File(getFilesDir(), "mods");
        if ((!folder.exists() && !folder.mkdirs()) || !folder.isDirectory()) {
            Toast.makeText(this, "Could not create the mods folder.", Toast.LENGTH_LONG).show();
            return;
        }

        File staging = null;
        try {
            staging = File.createTempFile("mod-import-", ".part", folder);
            copyBounded(uri, staging);

            VoxelModLoader.ModDefinition definition;
            try (InputStream validation = new FileInputStream(staging)) {
                definition = VoxelModLoader.inspect(validation, name);
            }

            File destination = new File(folder, name);
            File backup = new File(folder, name + ".bak");
            replaceArchiveAtomically(staging, destination, backup);
            staging = null;

            if (game != null) game.reloadMods();
            Toast.makeText(this, "Validated and imported " + definition.getName()
                    + ". World reload queued.", Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, "Mod import failed: " + error.getMessage(),
                    Toast.LENGTH_LONG).show();
        } finally {
            if (staging != null && staging.exists()) {
                //noinspection ResultOfMethodCallIgnored
                staging.delete();
            }
        }
    }

    private void copyBounded(Uri uri, File destination) throws Exception {
        try (InputStream input = getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(destination, false)) {
            if (input == null) throw new IllegalStateException("Could not read selected file.");
            byte[] buffer = new byte[8192];
            long total = 0L;
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_MOD_BYTES) {
                    throw new IllegalStateException("Mod archive is larger than 8 MiB.");
                }
                output.write(buffer, 0, count);
            }
            output.flush();
            output.getFD().sync();
        }
    }

    private void replaceArchiveAtomically(File staging, File destination, File backup)
            throws Exception {
        boolean movedPrevious = false;
        if (destination.exists()) {
            if (backup.exists() && !backup.delete()) {
                throw new IllegalStateException("Could not rotate the previous mod backup.");
            }
            if (!destination.renameTo(backup)) {
                throw new IllegalStateException("Could not preserve the previous working mod.");
            }
            movedPrevious = true;
        }

        if (!staging.renameTo(destination)) {
            if (movedPrevious && !backup.renameTo(destination)) {
                throw new IllegalStateException("Import failed; the previous mod is preserved at "
                        + backup.getAbsolutePath());
            }
            throw new IllegalStateException("Could not commit the validated mod archive.");
        }
    }

    private String readDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0) {
                    String value = cursor.getString(column);
                    if (value != null && !value.trim().isEmpty()) return value;
                }
            }
        } catch (RuntimeException ignored) {
            // Some document providers do not expose display-name metadata.
        }
        String fallback = uri.getLastPathSegment();
        return fallback == null ? "" : fallback;
    }

    private String safeModName(String name) {
        if (name == null) return "";
        String clean = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (clean.length() > 80) {
            boolean hasSuffix = clean.toLowerCase(Locale.ROOT).endsWith(".tmod");
            String suffix = hasSuffix ? ".tmod" : "";
            String stem = hasSuffix ? clean.substring(0, clean.length() - 5) : clean;
            clean = stem.substring(0, Math.min(stem.length(), 80 - suffix.length())) + suffix;
        }
        if (clean.toLowerCase(Locale.ROOT).endsWith(".tmod")) {
            clean = clean.substring(0, clean.length() - 5) + ".tmod";
        }
        return clean;
    }

    /**
     * Completes the interrupted states of the same-directory rename transaction:
     * restore a backup when the target is missing, or remove a stale backup after commit.
     */
    private void recoverModBackups(File folder) {
        if (!folder.exists() || !folder.isDirectory()) return;
        File[] backups = folder.listFiles((directory, fileName) -> fileName.endsWith(".tmod.bak"));
        if (backups == null) return;
        for (File backup : backups) {
            String targetName = backup.getName().substring(0, backup.getName().length() - 4);
            File target = new File(folder, targetName);
            if (target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                backup.delete();
            } else {
                //noinspection ResultOfMethodCallIgnored
                backup.renameTo(target);
            }
        }
    }
}
