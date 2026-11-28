package com.tsi.voxel.game;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.tsi.voxel.game.VoxelGame;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;

public final class MainActivity extends AndroidApplication {
    private static final int REQUEST_IMPORT_MOD = 704;
    private VoxelGame game;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useAccelerometer = false;
        config.useCompass = false;
        config.useImmersiveMode = true;
        config.numSamples = 2;

        game = new VoxelGame();
        View gameView = initializeForView(game, config);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.addView(gameView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        Button importMod = new Button(this);
        importMod.setText("IMPORT .TMOD");
        importMod.setAllCaps(false);
        importMod.setTextColor(Color.WHITE);
        importMod.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.rgb(44, 91, 54)));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        params.topMargin = dp(12);
        params.rightMargin = dp(12);
        root.addView(importMod, params);
        importMod.setOnClickListener(view -> chooseModArchive());

        setContentView(root);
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
                || data == null || data.getData() == null) return;

        Uri uri = data.getData();
        String name = safeModName(uri.getLastPathSegment());
        if (!name.toLowerCase(Locale.ROOT).endsWith(".tmod")) {
            Toast.makeText(this, "Select a .tmod archive.", Toast.LENGTH_LONG).show();
            return;
        }

        File folder = new File(getFilesDir(), "mods");
        if (!folder.exists() && !folder.mkdirs()) {
            Toast.makeText(this, "Could not create the mods folder.", Toast.LENGTH_LONG).show();
            return;
        }

        File destination = new File(folder, name);
        try (InputStream input = getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(destination)) {
            if (input == null) throw new IllegalStateException("Could not read selected file.");
            byte[] buffer = new byte[8192];
            int count;
            long total = 0;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > 16L * 1024L * 1024L) {
                    throw new IllegalStateException("Mod archive is larger than 16 MiB.");
                }
                output.write(buffer, 0, count);
            }
            output.flush();
            game.reloadMods();
            Toast.makeText(this, "Mod imported. World reloaded.", Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            // Remove a partial archive so it cannot be loaded accidentally.
            //noinspection ResultOfMethodCallIgnored
            destination.delete();
            Toast.makeText(this, "Mod import failed: " + error.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private String safeModName(String name) {
        if (name == null) return "imported-mod.tmod";
        String clean = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (clean.length() > 80) clean = clean.substring(clean.length() - 80);
        return clean.isEmpty() ? "imported-mod.tmod" : clean;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
