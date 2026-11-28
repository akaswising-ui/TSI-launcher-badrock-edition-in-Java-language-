package com.tsi.launcher.bedrock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tsi.bedrock.sdk.BedrockToolkit;

import java.io.InputStream;
import java.io.OutputStream;

public final class MainActivity extends Activity {
    private static final int REQUEST_CREATE_FILE = 201;
    private static final int REQUEST_OPEN_PACK = 202;
    private static final String MINECRAFT_PACKAGE = "com.mojang.minecraftpe";
    private TextView status;
    private String pendingExport;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildScreen();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(13, 19, 16));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(28), dp(20), dp(28));
        scroll.addView(page);

        TextView brand = new TextView(this);
        brand.setText("TSI BEDROCK");
        brand.setTextColor(Color.rgb(87, 220, 139));
        brand.setTextSize(13);
        brand.setLetterSpacing(0.12f);
        page.addView(brand);

        TextView title = new TextView(this);
        title.setText("Launcher + Add-on Studio");
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, dp(8), 0, dp(6));
        page.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Build, inspect and export Bedrock packs. The app is written in Java; pack files use Bedrock's supported formats.");
        subtitle.setTextColor(Color.rgb(175, 190, 180));
        subtitle.setTextSize(14);
        subtitle.setLineSpacing(dp(3), 1f);
        page.addView(subtitle);

        addSection(page, "CREATE A STARTER PROJECT");
        addButton(page, "Create Behavior Pack (.mcpack)", view -> beginExport("behavior", "TSI-Starter-Behavior.mcpack"));
        addButton(page, "Create Resource Pack (.mcpack)", view -> beginExport("resource", "TSI-Starter-Resources.mcpack"));
        addButton(page, "Create bundled Add-on (.mcaddon)", view -> beginExport("addon", "TSI-Starter-Addon.mcaddon"));

        addSection(page, "PACK TOOLS");
        addButton(page, "Inspect existing .mcpack / .mcaddon", view -> openPackPicker());

        addSection(page, "GAME");
        addButton(page, "Open installed Minecraft", view -> launchMinecraft());

        status = new TextView(this);
        status.setText("Ready. Choose a pack action above.");
        status.setTextColor(Color.rgb(185, 198, 188));
        status.setTextSize(13);
        status.setPadding(dp(14), dp(14), dp(14), dp(14));
        status.setBackgroundColor(Color.rgb(25, 35, 29));
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(20);
        page.addView(status, statusParams);

        TextView note = new TextView(this);
        note.setText("This app manages Bedrock add-on packages. It does not run Java Edition mods or write into Minecraft's private storage.");
        note.setTextColor(Color.rgb(130, 148, 136));
        note.setTextSize(12);
        note.setPadding(0, dp(14), 0, 0);
        page.addView(note);
        setContentView(scroll);
    }

    private void addSection(LinearLayout parent, String text) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextColor(Color.rgb(110, 205, 145));
        heading.setTextSize(12);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setPadding(0, dp(24), 0, dp(8));
        parent.addView(heading);
    }

    private void addButton(LinearLayout parent, String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(dp(16), dp(12), dp(16), dp(12));
        button.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(35, 51, 41)));
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        parent.addView(button, params);
    }

    private void beginExport(String kind, String fileName) {
        pendingExport = kind;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, fileName);
        try {
            startActivityForResult(intent, REQUEST_CREATE_FILE);
        } catch (Exception error) {
            pendingExport = null;
            showStatus("The Android file picker could not be opened: " + error.getMessage());
        }
    }

    private void openPackPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_OPEN_PACK);
        } catch (Exception error) {
            showStatus("The Android file picker could not be opened: " + error.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            pendingExport = null;
            return;
        }
        if (requestCode == REQUEST_CREATE_FILE) exportPack(data.getData());
        else if (requestCode == REQUEST_OPEN_PACK) inspectPack(data.getData());
    }

    private void exportPack(Uri uri) {
        String kind = pendingExport;
        pendingExport = null;
        if (kind == null) {
            showStatus("No export action was selected.");
            return;
        }
        try (OutputStream output = getContentResolver().openOutputStream(uri)) {
            if (output == null) throw new IllegalStateException("No writable destination was provided.");
            if ("behavior".equals(kind)) {
                BedrockToolkit.PackProjectGenerator.writeStarterPack(output,
                        BedrockToolkit.PackProjectGenerator.PackType.BEHAVIOR);
            } else if ("resource".equals(kind)) {
                BedrockToolkit.PackProjectGenerator.writeStarterPack(output,
                        BedrockToolkit.PackProjectGenerator.PackType.RESOURCE);
            } else {
                BedrockToolkit.PackProjectGenerator.writeStarterAddon(output);
            }
            showStatus("Export complete. Open the saved file with Minecraft to import the pack.");
        } catch (Exception error) {
            showStatus("Export failed: " + error.getMessage());
        }
    }

    private void inspectPack(Uri uri) {
        String fileName = displayName(uri);
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Android could not open this file.");
            BedrockToolkit.PackageSummary summary = BedrockToolkit.AddonArchiveInspector.inspect(input, fileName);
            showStatus("Inspection complete: " + summary.getPacks().size() + " pack(s) found.");
            new AlertDialog.Builder(this).setTitle("Add-on inspection")
                    .setMessage(summary.toDisplayText()).setPositiveButton("Close", null).show();
        } catch (Exception error) {
            showStatus("Inspection failed: " + error.getMessage());
            new AlertDialog.Builder(this).setTitle("Could not inspect pack")
                    .setMessage(error.getMessage() == null ? "Unknown archive error." : error.getMessage())
                    .setPositiveButton("Close", null).show();
        }
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String value = cursor.getString(index);
                    if (value != null && !value.trim().isEmpty()) return value;
                }
            }
        } catch (Exception ignored) {
            // Fall back when the document provider has no display name.
        }
        String last = uri.getLastPathSegment();
        return last == null ? "selected-pack" : last;
    }

    private void launchMinecraft() {
        PackageManager manager = getPackageManager();
        Intent launch = manager.getLaunchIntentForPackage(MINECRAFT_PACKAGE);
        if (launch == null) {
            showStatus("Minecraft Bedrock was not found. Install the official app first.");
            return;
        }
        try {
            startActivity(launch);
        } catch (Exception error) {
            showStatus("Minecraft could not be opened: " + error.getMessage());
        }
    }

    private void showStatus(String message) {
        if (status != null) status.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
