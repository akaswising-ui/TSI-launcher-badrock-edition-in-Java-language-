package com.tsi.voxel.game;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.widget.TextView;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.tsi.voxel.game.VoxelGame;
import com.tsi.bedrock.sdk.BedrockToolkit;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends AndroidApplication {
    private static final int REQUEST_IMPORT_MOD = 704;
    private static final String ACCOUNT_PREFERENCES = "tsi_xbox_account";
    private static final String PREF_CLIENT_ID = "microsoft_client_id";
    private static final String PREF_LAST_GAMERTAG = "last_gamertag";
    private static final String PREF_LAST_RESOURCE_PACK = "last_resource_pack";
    private static final long MAX_RESOURCE_PACK_BYTES = 256L * 1024L * 1024L;
    private final ExecutorService accountExecutor = Executors.newSingleThreadExecutor();
    private SharedPreferences accountPreferences;
    private MicrosoftXboxAccount.Account xboxAccount;
    private Button xboxAccountButton;
    private Button xboxFriendsButton;
    private VoxelGame game;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useAccelerometer = false;
        config.useCompass = false;
        config.useImmersiveMode = true;
        config.numSamples = 0;
        config.useGL30 = false;

        accountPreferences = getSharedPreferences(ACCOUNT_PREFERENCES, MODE_PRIVATE);
        game = new VoxelGame();
        String lastResourcePack = accountPreferences.getString(PREF_LAST_RESOURCE_PACK, "");
        if (lastResourcePack != null && !lastResourcePack.trim().isEmpty()) {
            game.setResourcePackStatus(lastResourcePack);
        }
        View gameView = initializeForView(game, config);
        clearAppOwnedScreenshotProtection(gameView);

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
        importMod.setOnClickListener(view -> chooseModArchive());

        xboxAccountButton = new Button(this);
        xboxAccountButton.setText("MICROSOFT / XBOX");
        xboxAccountButton.setAllCaps(false);
        xboxAccountButton.setTextColor(Color.WHITE);
        xboxAccountButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.rgb(44, 72, 112)));
        FrameLayout.LayoutParams accountParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        accountParams.topMargin = dp(60);
        accountParams.rightMargin = dp(12);
        xboxAccountButton.setOnClickListener(view -> showMicrosoftAccountSetup());

        xboxFriendsButton = new Button(this);
        xboxFriendsButton.setText("XBOX FRIENDS");
        xboxFriendsButton.setAllCaps(false);
        xboxFriendsButton.setTextColor(Color.WHITE);
        xboxFriendsButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.rgb(48, 86, 64)));
        FrameLayout.LayoutParams friendsParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        friendsParams.topMargin = dp(108);
        friendsParams.rightMargin = dp(12);
        xboxFriendsButton.setOnClickListener(view -> loadXboxFriends());

        game.setMenuActionListener(new VoxelGame.MenuActionListener() {
            @Override public void onAccount() {
                runOnUiThread(() -> xboxAccountButton.performClick());
            }

            @Override public void onFriends() {
                runOnUiThread(() -> xboxFriendsButton.performClick());
            }

            @Override public void onImportPack() {
                runOnUiThread(() -> importMod.performClick());
            }
        });

        TextView rendererStatus = new TextView(this);
        rendererStatus.setText("Starting TSI Voxel 3D renderer…");
        rendererStatus.setTextColor(Color.WHITE);
        rendererStatus.setTextSize(18f);
        rendererStatus.setGravity(Gravity.CENTER);
        rendererStatus.setPadding(dp(24), dp(24), dp(24), dp(24));
        rendererStatus.setBackgroundColor(Color.argb(232, 10, 16, 12));
        FrameLayout.LayoutParams rendererStatusParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        root.addView(rendererStatus, rendererStatusParams);
        game.setStartupListener(new VoxelGame.StartupListener() {
            @Override
            public void onReady() {
                runOnUiThread(() -> rendererStatus.setVisibility(View.GONE));
            }

            @Override
            public void onFailure(String message) {
                runOnUiThread(() -> {
                    rendererStatus.setText("TSI VOXEL RENDERER FAILED\n\n"
                            + message + "\n\nClose and reopen the app after reporting this error.");
                    rendererStatus.setVisibility(View.VISIBLE);
                });
            }
        });

        String lastGamertag = accountPreferences.getString(PREF_LAST_GAMERTAG, "");
        if (lastGamertag != null && !lastGamertag.trim().isEmpty()) {
            xboxAccountButton.setText("XBOX: " + lastGamertag);
        }

        setContentView(root);
    }

    /**
     * TSI Voxel is not a protected-content viewer. Clear only flags owned by this
     * Activity and its LibGDX SurfaceView so normal Android screenshots work.
     * Device-owner / organisation screen-capture policies remain enforced by Android.
     */
    private void clearAppOwnedScreenshotProtection(View gameView) {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (gameView instanceof SurfaceView) {
            ((SurfaceView) gameView).setSecure(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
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

    private void showMicrosoftAccountSetup() {
        String savedClientId = accountPreferences.getString(PREF_CLIENT_ID, "");
        EditText clientIdInput = new EditText(this);
        clientIdInput.setSingleLine(true);
        clientIdInput.setInputType(InputType.TYPE_CLASS_TEXT);
        clientIdInput.setHint("Application (client) ID");
        clientIdInput.setText(savedClientId == null ? "" : savedClientId);

        String explanation = "Use your own Microsoft Entra app registration for personal Microsoft accounts. "
                + "Select a public client/device-code flow and copy its Application (client) ID. "
                + "TSI Voxel never asks for or stores your Microsoft password.";
        new AlertDialog.Builder(this)
                .setTitle("Microsoft / Xbox account")
                .setMessage(explanation)
                .setView(clientIdInput)
                .setPositiveButton("SIGN IN", (dialog, which) -> {
                    String clientId = clientIdInput.getText().toString().trim();
                    if (clientId.isEmpty()) {
                        Toast.makeText(this, "Microsoft Client ID is required.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    accountPreferences.edit().putString(PREF_CLIENT_ID, clientId).apply();
                    beginMicrosoftSignIn(clientId);
                })
                .setNeutralButton("CANCEL", null)
                .show();
    }

    private void beginMicrosoftSignIn(String clientId) {
        Toast.makeText(this, "Starting Microsoft device-code sign-in...", Toast.LENGTH_SHORT).show();
        accountExecutor.execute(() -> {
            try {
                MicrosoftXboxAccount.Account signedIn = MicrosoftXboxAccount.login(
                        clientId,
                        code -> runOnUiThread(() -> showMicrosoftDeviceCode(code)));
                xboxAccount = signedIn;
                accountPreferences.edit()
                        .putString(PREF_LAST_GAMERTAG, signedIn.getGamertag())
                        .apply();
                runOnUiThread(() -> {
                    if (xboxAccountButton != null) xboxAccountButton.setText("XBOX: " + signedIn.getGamertag());
                    Toast.makeText(this, "Signed in to Xbox as " + signedIn.getGamertag(),
                            Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                String message = safeUiError(error);
                runOnUiThread(() -> Toast.makeText(this, "Microsoft sign-in failed: " + message,
                        Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showMicrosoftDeviceCode(MicrosoftXboxAccount.DeviceCode code) {
        String message = "Open " + code.getVerificationUri() + " in a browser and enter this code:\n\n"
                + code.getUserCode()
                + "\n\nSign in with the Microsoft account linked to your Xbox / Minecraft profile.";
        new AlertDialog.Builder(this)
                .setTitle("Complete Microsoft sign-in")
                .setMessage(message)
                .setPositiveButton("OPEN SIGN-IN", (dialog, which) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW,
                                Uri.parse(code.getVerificationUri())));
                    } catch (Exception error) {
                        Toast.makeText(this, "Could not open the sign-in page: " + error.getMessage(),
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton("COPY CODE", (dialog, which) -> {
                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("Microsoft device code",
                                code.getUserCode()));
                        Toast.makeText(this, "Device code copied.", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("CLOSE", null)
                .show();
    }

    private void loadXboxFriends() {
        MicrosoftXboxAccount.Account current = xboxAccount;
        if (current == null) {
            new AlertDialog.Builder(this)
                    .setTitle("Xbox friends")
                    .setMessage("Sign in to your Microsoft / Xbox account first. Your last Gamertag is not an active login session.")
                    .setPositiveButton("SIGN IN", (dialog, which) -> showMicrosoftAccountSetup())
                    .setNegativeButton("CLOSE", null)
                    .show();
            return;
        }
        Toast.makeText(this, "Loading Xbox friends...", Toast.LENGTH_SHORT).show();
        accountExecutor.execute(() -> {
            try {
                List<MicrosoftXboxAccount.Friend> friends =
                        MicrosoftXboxAccount.getFriends(current);
                runOnUiThread(() -> showXboxFriendsDialog(friends));
            } catch (Exception error) {
                String message = safeUiError(error);
                runOnUiThread(() -> Toast.makeText(this, "Could not load Xbox friends: " + message,
                        Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showXboxFriendsDialog(List<MicrosoftXboxAccount.Friend> friends) {
        StringBuilder message = new StringBuilder();
        if (friends.isEmpty()) {
            message.append("No Xbox Live friends were returned for this account.");
        } else {
            for (MicrosoftXboxAccount.Friend friend : friends) {
                message.append("• ").append(friend.getGamertag());
                if (!friend.getDisplayName().equals(friend.getGamertag())) {
                    message.append("  (").append(friend.getDisplayName()).append(')');
                }
                message.append('\n');
            }
        }
        message.append("\nThese are Xbox Live relationships, not TSI LAN peers.");
        new AlertDialog.Builder(this)
                .setTitle("Xbox friends (" + friends.size() + ")")
                .setMessage(message.toString())
                .setPositiveButton("ADD GAMERTAG", (dialog, which) -> showAddXboxFriendDialog())
                .setNegativeButton("CLOSE", null)
                .show();
    }

    private void showAddXboxFriendDialog() {
        EditText gamertagInput = new EditText(this);
        gamertagInput.setSingleLine(true);
        gamertagInput.setInputType(InputType.TYPE_CLASS_TEXT);
        gamertagInput.setHint("Minecraft / Xbox Gamertag");
        new AlertDialog.Builder(this)
                .setTitle("Add Xbox friend")
                .setMessage("Enter the friend's Xbox Gamertag. Their official Xbox profile will open so you can send the Add Friend / Follow request there.")
                .setView(gamertagInput)
                .setPositiveButton("OPEN XBOX PROFILE", (dialog, which) -> {
                    String gamertag = gamertagInput.getText().toString().trim();
                    if (gamertag.isEmpty()) {
                        Toast.makeText(this, "Enter a Gamertag.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        String profileUrl = MicrosoftXboxAccount.getOfficialProfileUrl(gamertag);
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(profileUrl)));
                        Toast.makeText(this,
                                "On the Xbox profile, choose Add Friend or Follow.",
                                Toast.LENGTH_LONG).show();
                    } catch (Exception error) {
                        Toast.makeText(this, "Could not open Xbox profile: " + safeUiError(error),
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private String safeUiError(Exception error) {
        String message = error == null ? "Unknown error" : error.getMessage();
        if (message == null || message.trim().isEmpty()) message = "Unknown error";
        if (message.length() > 180) message = message.substring(0, 180);
        return message;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_IMPORT_MOD || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;

        Uri uri = data.getData();
        String name = safeModName(queryDisplayName(uri));
        String lowerName = name.toLowerCase(Locale.ROOT);
        try {
            if (lowerName.endsWith(".tmod")) {
                importTmodArchive(uri, name);
            } else if (lowerName.endsWith(".mcpack") || lowerName.endsWith(".mcaddon")) {
                importBedrockResourceArchive(uri, name);
            } else {
                Toast.makeText(this,
                        "Supported files: .tmod, .mcpack and .mcaddon.",
                        Toast.LENGTH_LONG).show();
            }
        } catch (Exception error) {
            Toast.makeText(this, "Import failed: " + safeUiError(error),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void importTmodArchive(Uri uri, String name) throws Exception {
        File folder = new File(getFilesDir(), "mods");
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IllegalStateException("Could not create the mods folder.");
        }
        File destination = new File(folder, name);
        try (InputStream input = getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(destination)) {
            if (input == null) throw new IllegalStateException("Could not read selected file.");
            copyBounded(input, output, 8L * 1024L * 1024L, "Mod archive is larger than 8 MiB.");
        } catch (Exception error) {
            //noinspection ResultOfMethodCallIgnored
            destination.delete();
            throw error;
        }
        game.reloadMods();
        Toast.makeText(this, "Mod imported. World reloaded.", Toast.LENGTH_LONG).show();
    }

    /**
     * Validates a Bedrock pack manifest before storing the original archive.
     * The current LibGDX renderer does not execute Bedrock .uidx UI definitions;
     * imported packs are retained for the resource-pack compatibility layer.
     */
    private void importBedrockResourceArchive(Uri uri, String name) throws Exception {
        BedrockToolkit.PackageSummary summary;
        try (InputStream validation = getContentResolver().openInputStream(uri)) {
            if (validation == null) throw new IllegalStateException("Could not read selected file.");
            summary = BedrockToolkit.AddonArchiveInspector.inspect(validation, name);
        }
        if (summary.getPacks().isEmpty()) {
            throw new IllegalStateException("The archive contains no readable resource pack.");
        }

        File folder = new File(getFilesDir(), "resource_packs");
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IllegalStateException("Could not create the resource_packs folder.");
        }
        File destination = new File(folder, name);
        try (InputStream input = getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(destination)) {
            if (input == null) throw new IllegalStateException("Could not reopen selected file.");
            copyBounded(input, output, MAX_RESOURCE_PACK_BYTES,
                    "Bedrock resource pack archive exceeds 256 MiB.");
        } catch (Exception error) {
            //noinspection ResultOfMethodCallIgnored
            destination.delete();
            throw error;
        }

        BedrockToolkit.PackSummary first = summary.getPacks().get(0);
        String status = "Imported and stored: " + first.getName() + " v"
                + first.getVersionString() + ". Not active yet; Bedrock UI scripts are not executed.";
        accountPreferences.edit().putString(PREF_LAST_RESOURCE_PACK, status).apply();
        game.setResourcePackStatus(status);
        Toast.makeText(this, status, Toast.LENGTH_LONG).show();
    }

    private void copyBounded(InputStream input, FileOutputStream output,
                             long maximumBytes, String limitMessage) throws Exception {
        byte[] buffer = new byte[16 * 1024];
        int count;
        long total = 0L;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > maximumBytes) throw new IllegalStateException(limitMessage);
            output.write(buffer, 0, count);
        }
        output.flush();
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameColumn >= 0) {
                    String displayName = cursor.getString(nameColumn);
                    if (displayName != null && !displayName.trim().isEmpty()) {
                        return displayName;
                    }
                }
            }
        } catch (RuntimeException error) {
            Toast.makeText(this, "Could not read mod file name: " + safeUiError(error),
                    Toast.LENGTH_LONG).show();
        }
        String fallback = uri.getLastPathSegment();
        return fallback == null ? "imported-mod.tmod" : Uri.decode(fallback);
    }

    private String safeModName(String name) {
        if (name == null) return "imported-mod.tmod";
        String clean = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (clean.length() > 80) clean = clean.substring(clean.length() - 80);
        return clean.isEmpty() ? "imported-mod.tmod" : clean;
    }

    @Override
    protected void onDestroy() {
        accountExecutor.shutdownNow();
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
