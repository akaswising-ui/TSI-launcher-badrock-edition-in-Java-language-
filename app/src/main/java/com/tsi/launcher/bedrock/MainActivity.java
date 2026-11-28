package com.tsi.launcher.bedrock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tsi.bedrock.sdk.BedrockServer;
import com.tsi.bedrock.sdk.BedrockServerLinks;
import com.tsi.bedrock.sdk.BedrockToolkit;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Java Android companion launcher and Bedrock add-on workshop.
 * Minecraft itself is opened through the official installed app.
 */
public final class MainActivity extends Activity {
    private static final int REQUEST_CREATE_FILE = 201;
    private static final int REQUEST_OPEN_PACK = 202;
    private static final String MINECRAFT_PACKAGE = "com.mojang.minecraftpe";
    private static final String PREFS = "tsi_bedrock_launcher";
    private static final String SERVERS_KEY = "saved_servers";

    private final List<BedrockServer> servers = new ArrayList<>();
    private LinearLayout serverList;
    private TextView status;
    private String pendingExport;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadServers();
        buildScreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (serverList != null) renderServers();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(13, 18, 17));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(24), dp(18), dp(32));
        scroll.addView(page);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(header);

        LinearLayout pixelMark = new LinearLayout(this);
        pixelMark.setOrientation(LinearLayout.VERTICAL);
        LinearLayout pixelTop = new LinearLayout(this);
        pixelTop.addView(pixel(0xFF75C84B, 13));
        pixelTop.addView(pixel(0xFF3E963F, 13));
        LinearLayout pixelBottom = new LinearLayout(this);
        pixelBottom.addView(pixel(0xFF8A633D, 13));
        pixelBottom.addView(pixel(0xFF5C412D, 13));
        pixelMark.addView(pixelTop);
        pixelMark.addView(pixelBottom);
        header.addView(pixelMark);

        LinearLayout brandColumn = new LinearLayout(this);
        brandColumn.setOrientation(LinearLayout.VERTICAL);
        brandColumn.setPadding(dp(10), 0, 0, 0);
        TextView brand = text("TSI BEDROCK", 16, Color.WHITE, true);
        brand.setLetterSpacing(0.08f);
        brandColumn.addView(brand);
        brandColumn.addView(text("JAVA EDITION OF THE TOOLKIT", 9, 0xFF9EADA4, true));
        header.addView(brandColumn, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView version = text("v0.2.0", 11, 0xFFB9C8BD, true);
        version.setPadding(dp(10), dp(6), dp(10), dp(6));
        version.setBackground(roundRect(0xFF26352B, 8, 0));
        header.addView(version);

        View gap = new View(this);
        page.addView(gap, new LinearLayout.LayoutParams(1, dp(20)));

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(18), dp(20), dp(18), dp(18));
        hero.setBackground(roundRect(0xFF263D2D, 14, 0xFF456448));
        page.addView(hero);

        TextView eyebrow = text("BUILD  •  EXPLORE  •  CONNECT", 10, 0xFFB4E3A0, true);
        eyebrow.setLetterSpacing(0.08f);
        hero.addView(eyebrow);

        TextView headline = text("Your Bedrock world starts here.", 25, Color.WHITE, true);
        headline.setPadding(0, dp(9), 0, dp(7));
        hero.addView(headline);

        TextView description = text(
                "Create add-ons, manage your servers, then hand off to Minecraft.",
                13, 0xFFD3DED5, false);
        description.setLineSpacing(dp(3), 1f);
        hero.addView(description);

        Button play = button("PLAY  •  OPEN MINECRAFT", 0xFF6BAE42);
        LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        playParams.topMargin = dp(17);
        hero.addView(play, playParams);
        play.setOnClickListener(view -> openMinecraftServers());

        section(page, "SERVERS", "BEDROCK MULTIPLAYER");
        Button addServer = button("+  ADD SERVER", 0xFF3C7048);
        page.addView(addServer, matchWrap(dp(48)));
        addServer.setOnClickListener(view -> showAddServerDialog());

        serverList = new LinearLayout(this);
        serverList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        listParams.topMargin = dp(9);
        page.addView(serverList, listParams);
        renderServers();

        section(page, "ADD-ON STUDIO", "THIRD-PARTY BEDROCK CONTENT");
        TextView studioHint = text(
                "Start with a pack template. Edit its JSON, assets and supported Bedrock scripts in your own tools.",
                12, 0xFFB7C2BB, false);
        studioHint.setLineSpacing(dp(3), 1f);
        page.addView(studioHint);

        addAction(page, "Create Behavior Pack  (.mcpack)", 0xFF536A3B,
                view -> beginExport("behavior", "TSI-Behavior-Pack.mcpack"));
        addAction(page, "Create Resource Pack  (.mcpack)", 0xFF465E66,
                view -> beginExport("resource", "TSI-Resource-Pack.mcpack"));
        addAction(page, "Create Combined Add-on  (.mcaddon)", 0xFF62543A,
                view -> beginExport("addon", "TSI-Starter-Addon.mcaddon"));
        addAction(page, "Inspect an existing add-on", 0xFF454B54,
                view -> openPackPicker());

        status = text("READY  •  Java toolkit loaded", 11, 0xFFB5C8BB, false);
        status.setPadding(dp(12), dp(13), dp(12), dp(13));
        status.setBackground(roundRect(0xFF202A25, 8, 0));
        LinearLayout.LayoutParams statusParams = matchWrap(dp(46));
        statusParams.topMargin = dp(18);
        page.addView(status, statusParams);

        TextView note = text(
                "This is an original block-style companion app, not a copy of Minecraft's artwork or game client. Java builds the app; Bedrock add-ons still use Bedrock formats and APIs.",
                10, 0xFF829087, false);
        note.setPadding(dp(2), dp(12), dp(2), 0);
        note.setLineSpacing(dp(2), 1f);
        page.addView(note);

        setContentView(scroll);
    }

    private View pixel(int color, int sizeDp) {
        View view = new View(this);
        view.setBackgroundColor(color);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
        view.setLayoutParams(params);
        return view;
    }

    private void section(LinearLayout parent, String title, String subtitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(24), 0, dp(9));
        TextView titleView = text(title, 16, Color.WHITE, true);
        row.addView(titleView);
        TextView subView = text(subtitle, 9, 0xFF84958A, true);
        subView.setLetterSpacing(0.08f);
        subView.setPadding(0, dp(3), 0, 0);
        row.addView(subView);
        parent.addView(row);
    }

    private void addAction(LinearLayout parent, String label, int color,
                           View.OnClickListener listener) {
        Button action = button(label, color);
        LinearLayout.LayoutParams params = matchWrap(dp(48));
        params.topMargin = dp(7);
        parent.addView(action, params);
        action.setOnClickListener(listener);
    }

    private void renderServers() {
        if (serverList == null) return;
        serverList.removeAllViews();

        if (servers.isEmpty()) {
            TextView empty = text(
                    "No saved servers yet. Add an address and port to connect through Minecraft.",
                    12, 0xFF9EADA4, false);
            empty.setPadding(dp(14), dp(15), dp(14), dp(15));
            empty.setBackground(roundRect(0xFF202A25, 9, 0));
            serverList.addView(empty);
            return;
        }

        for (int index = 0; index < servers.size(); index++) {
            final BedrockServer server = servers.get(index);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(13), dp(14), dp(12));
            card.setBackground(roundRect(0xFF202B25, 9, 0xFF35463B));
            LinearLayout.LayoutParams cardParams = matchWrap(LinearLayout.LayoutParams.WRAP_CONTENT);
            cardParams.bottomMargin = dp(8);
            serverList.addView(card, cardParams);

            TextView serverName = text(server.getName(), 15, Color.WHITE, true);
            card.addView(serverName);
            TextView endpoint = text(server.getEndpoint(), 12, 0xFF9FB4A4, false);
            endpoint.setPadding(0, dp(4), 0, dp(10));
            card.addView(endpoint);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            card.addView(actions);

            Button join = compactButton("JOIN", 0xFF4E8B45);
            Button add = compactButton("ADD TO MINECRAFT", 0xFF4A5962);
            Button remove = compactButton("REMOVE", 0xFF663F3B);
            actions.addView(join, new LinearLayout.LayoutParams(0, dp(42), 1));
            LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(0, dp(42), 1.4f);
            addParams.leftMargin = dp(5);
            actions.addView(add, addParams);
            LinearLayout.LayoutParams removeParams = new LinearLayout.LayoutParams(0, dp(42), 0.85f);
            removeParams.leftMargin = dp(5);
            actions.addView(remove, removeParams);

            join.setOnClickListener(view -> connectToServer(server));
            add.setOnClickListener(view -> addServerToMinecraft(server));
            remove.setOnClickListener(view -> confirmRemoveServer(index, server));
        }
    }

    private void showAddServerDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(4), dp(8), dp(4), 0);

        EditText name = field("Server name");
        EditText address = field("Address or hostname (example.org)");
        EditText port = field("Port (default 19132)");
        port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        port.setText("19132");
        form.addView(name);
        form.addView(address);
        form.addView(port);

        new AlertDialog.Builder(this)
                .setTitle("Add Bedrock server")
                .setView(form)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("SAVE", (dialog, which) -> {
                    try {
                        int portValue = Integer.parseInt(port.getText().toString().trim());
                        BedrockServer server = new BedrockServer(
                                name.getText().toString(),
                                address.getText().toString(),
                                portValue);
                        for (BedrockServer existing : servers) {
                            if (existing.getAddress().equalsIgnoreCase(server.getAddress())
                                    && existing.getPort() == server.getPort()) {
                                throw new IllegalArgumentException("That server is already saved.");
                            }
                        }
                        servers.add(server);
                        saveServers();
                        renderServers();
                        setStatus("Saved " + server.getName());
                    } catch (Exception error) {
                        showMessage("Cannot save server", error.getMessage());
                    }
                })
                .show();
    }

    private EditText field(String hint) {
        EditText edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setTextSize(14);
        edit.setHint(hint);
        edit.setHintTextColor(0xFF86958B);
        edit.setTextColor(Color.WHITE);
        edit.setPadding(dp(12), dp(9), dp(12), dp(9));
        edit.setBackground(roundRect(0xFF202A25, 8, 0xFF3B4B40));
        LinearLayout.LayoutParams params = matchWrap(dp(48));
        params.bottomMargin = dp(9);
        edit.setLayoutParams(params);
        return edit;
    }

    private void confirmRemoveServer(int index, BedrockServer server) {
        new AlertDialog.Builder(this)
                .setTitle("Remove server?")
                .setMessage("Remove " + server.getName() + " from this launcher's saved list?")
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("REMOVE", (dialog, which) -> {
                    if (index >= 0 && index < servers.size()) {
                        servers.remove(index);
                        saveServers();
                        renderServers();
                    }
                })
                .show();
    }

    private void connectToServer(BedrockServer server) {
        handOffToMinecraft(BedrockServerLinks.connect(server),
                "Minecraft did not open the connection screen. Enter this server in Minecraft manually.",
                server.getEndpoint());
    }

    private void addServerToMinecraft(BedrockServer server) {
        handOffToMinecraft(BedrockServerLinks.addExternalServer(server),
                "Minecraft did not accept the add-server link. Add this address manually.",
                server.getEndpoint());
    }

    private void openMinecraftServers() {
        handOffToMinecraft(BedrockServerLinks.openServersTab(),
                "Open Minecraft manually, then select Play > Servers.", null);
    }

    private void handOffToMinecraft(String link, String fallback, String copyValue) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
            startActivity(intent);
            setStatus("Sent request to Minecraft. The game may show its own confirmation.");
        } catch (ActivityNotFoundException | SecurityException error) {
            AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                    .setTitle("Minecraft hand-off unavailable")
                    .setMessage(fallback);
            if (copyValue != null) {
                dialog.setPositiveButton("COPY ADDRESS", (ignored, which) -> {
                    ClipboardManager clipboard =
                            (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText("Server address", copyValue));
                    Toast.makeText(this, "Address copied", Toast.LENGTH_SHORT).show();
                });
                dialog.setNegativeButton("CLOSE", null);
            } else {
                dialog.setPositiveButton("CLOSE", null);
            }
            dialog.show();
        } catch (Exception error) {
            setStatus("Could not open Minecraft: " + error.getMessage());
        }
    }

    private void loadServers() {
        servers.clear();
        SharedPreferences preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        String raw = preferences.getString(SERVERS_KEY, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int index = 0; index < array.length(); index++) {
                JSONObject item = array.getJSONObject(index);
                servers.add(new BedrockServer(
                        item.optString("name"),
                        item.optString("address"),
                        item.optInt("port", 19132)));
            }
        } catch (Exception error) {
            servers.clear();
        }
    }

    private void saveServers() {
        JSONArray array = new JSONArray();
        for (BedrockServer server : servers) {
            JSONObject item = new JSONObject();
            try {
                item.put("name", server.getName());
                item.put("address", server.getAddress());
                item.put("port", server.getPort());
                array.put(item);
            } catch (Exception ignored) {
                // Validated server values should always serialize.
            }
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(SERVERS_KEY, array.toString())
                .apply();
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
            setStatus("Could not open Android file picker: " + error.getMessage());
        }
    }

    private void openPackPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_OPEN_PACK);
        } catch (Exception error) {
            setStatus("Could not open Android file picker: " + error.getMessage());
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
        if (kind == null) return;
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
            setStatus("Export complete. Open the file with Minecraft to import the pack.");
        } catch (Exception error) {
            setStatus("Export failed: " + error.getMessage());
        }
    }

    private void inspectPack(Uri uri) {
        String fileName = displayName(uri);
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Android could not open this file.");
            BedrockToolkit.PackageSummary summary =
                    BedrockToolkit.AddonArchiveInspector.inspect(input, fileName);
            new AlertDialog.Builder(this)
                    .setTitle("Add-on inspection")
                    .setMessage(summary.toDisplayText())
                    .setPositiveButton("CLOSE", null)
                    .show();
            setStatus("Inspection complete: " + summary.getPacks().size() + " pack(s) found.");
        } catch (Exception error) {
            showMessage("Could not inspect add-on", error.getMessage());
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
            // Fall back to the document URI.
        }
        String last = uri.getLastPathSegment();
        return last == null ? "selected-pack" : last;
    }

    private void showMessage(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message == null ? "Unknown error." : message)
                .setPositiveButton("CLOSE", null)
                .show();
    }

    private void setStatus(String message) {
        if (status != null) status.setText(message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(String label, int color) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        view.setTextSize(14);
        view.setTextColor(Color.WHITE);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setGravity(Gravity.CENTER);
        view.setBackground(roundRect(color, 8, 0));
        view.setPadding(dp(12), 0, dp(12), 0);
        return view;
    }

    private Button compactButton(String label, int color) {
        Button view = button(label, color);
        view.setTextSize(10);
        view.setPadding(dp(3), 0, dp(3), 0);
        return view;
    }

    private GradientDrawable roundRect(int color, int radiusDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    private LinearLayout.LayoutParams matchWrap(int height) {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, height);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
