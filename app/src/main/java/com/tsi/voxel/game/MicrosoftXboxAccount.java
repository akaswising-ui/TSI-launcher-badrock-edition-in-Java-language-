package com.tsi.voxel.game;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Microsoft Account device-code sign-in and Xbox People graph client.
 *
 * This class does not store access tokens. Xbox tokens remain in memory for
 * the current app process and are discarded when that process ends.
 */
public final class MicrosoftXboxAccount {
    private static final String DEVICE_CODE_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
    private static final String TOKEN_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    private static final String XBL_AUTH_URL =
            "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS_URL =
            "https://xsts.auth.xboxlive.com/xsts/authorize";
    private static final String PEOPLE_URL =
            "https://social.xboxlive.com/users/me/people";
    private static final String PROFILE_BATCH_URL =
            "https://profile.xboxlive.com/users/batch/profile/settings";
    private static final String PROFILE_LOOKUP_BASE =
            "https://profile.xboxlive.com/users/gt(";
    private static final String ADD_FRIEND_URL =
            "https://social.xboxlive.com/bulk/users/me/people/friends/v2?method=add";
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 20000;
    private static final int MAX_RESPONSE_BYTES = 1024 * 1024;

    private MicrosoftXboxAccount() { }

    public interface DeviceCodeListener {
        void onDeviceCode(DeviceCode code);
    }

    public static final class DeviceCode {
        private final String userCode;
        private final String verificationUri;
        private final String message;
        private final String deviceCode;
        private final int expiresInSeconds;
        private final int intervalSeconds;

        private DeviceCode(String userCode, String verificationUri, String message,
                           String deviceCode, int expiresInSeconds, int intervalSeconds) {
            this.userCode = userCode;
            this.verificationUri = verificationUri;
            this.message = message;
            this.deviceCode = deviceCode;
            this.expiresInSeconds = expiresInSeconds;
            this.intervalSeconds = intervalSeconds;
        }

        public String getUserCode() { return userCode; }
        public String getVerificationUri() { return verificationUri; }
        public String getMessage() { return message; }
    }

    public static final class Account {
        private final String gamertag;
        private final String xuid;
        private final String userHash;
        private final String xstsToken;

        private Account(String gamertag, String xuid, String userHash, String xstsToken) {
            this.gamertag = gamertag;
            this.xuid = xuid;
            this.userHash = userHash;
            this.xstsToken = xstsToken;
        }

        public String getGamertag() { return gamertag; }
        public String getXuid() { return xuid; }

        private String authorizationHeader() {
            return buildAuthorizationHeader(userHash, xstsToken);
        }
    }

    public static final class Friend {
        private final String xuid;
        private final String gamertag;
        private final String displayName;
        private final String gamerPictureUrl;

        private Friend(String xuid, String gamertag, String displayName, String gamerPictureUrl) {
            this.xuid = xuid;
            this.gamertag = gamertag;
            this.displayName = displayName;
            this.gamerPictureUrl = gamerPictureUrl;
        }

        public String getXuid() { return xuid; }
        public String getGamertag() { return gamertag; }
        public String getDisplayName() { return displayName; }
        public String getGamerPictureUrl() { return gamerPictureUrl; }
    }

    /**
     * Runs the OAuth device-code flow and exchanges the MSA token for an Xbox
     * User Token and an XSTS token intended for Xbox Live services.
     */
    public static Account login(String clientId, DeviceCodeListener listener) throws IOException {
        String cleanClientId = clientId == null ? "" : clientId.trim();
        if (!cleanClientId.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw new IllegalArgumentException("Enter a valid Microsoft Entra Application (Client) ID.");
        }
        if (listener == null) throw new IllegalArgumentException("Device-code listener is required.");

        DeviceCode code = requestDeviceCode(cleanClientId);
        listener.onDeviceCode(code);
        JsonObject msaToken = pollForMicrosoftToken(cleanClientId, code);

        String accessToken = requiredString(msaToken, "access_token");
        JsonObject userTokenResponse = exchangeForXboxUserToken(accessToken);
        String userToken = requiredString(userTokenResponse, "Token");
        JsonObject xstsResponse = exchangeForXboxXsts(userToken);

        String xstsToken = requiredString(xstsResponse, "Token");
        JsonObject claims = firstXuiClaim(xstsResponse);
        String userHash = requiredString(claims, "uhs");
        String xuid = firstNonEmpty(claims, "xid", "xuid");
        String gamertag = firstNonEmpty(claims, "gtg", "gamertag");

        if (xuid.isEmpty()) {
            throw new IOException("Xbox sign-in completed but Xbox did not return a XUID claim.");
        }
        if (gamertag.isEmpty()) gamertag = "Xbox Player";
        return new Account(gamertag, xuid, userHash, xstsToken);
    }

    private static DeviceCode requestDeviceCode(String clientId) throws IOException {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("client_id", clientId);
        form.put("scope", "XboxLive.signin XboxLive.offline_access");
        JsonObject response = requestForm(DEVICE_CODE_URL, form);
        return new DeviceCode(
                requiredString(response, "user_code"),
                firstNonEmpty(response, "verification_uri", "verification_url"),
                firstNonEmpty(response, "message", "verification_uri"),
                requiredString(response, "device_code"),
                integerValue(response, "expires_in", 900),
                integerValue(response, "interval", 5));
    }

    private static JsonObject pollForMicrosoftToken(String clientId, DeviceCode code)
            throws IOException {
        long deadline = System.currentTimeMillis() + code.expiresInSeconds * 1000L;
        int interval = Math.max(2, code.intervalSeconds);
        while (System.currentTimeMillis() < deadline) {
            sleep(interval * 1000L);
            Map<String, String> form = new LinkedHashMap<>();
            form.put("grant_type", "urn:ietf:params:oauth:grant-type:device_code");
            form.put("client_id", clientId);
            form.put("device_code", code.deviceCode);
            try {
                return requestForm(TOKEN_URL, form);
            } catch (HttpFailure failure) {
                String error = failure.errorCode;
                if ("authorization_pending".equals(error)) continue;
                if ("slow_down".equals(error)) {
                    interval = Math.min(30, interval + 5);
                    continue;
                }
                if ("authorization_declined".equals(error)) {
                    throw new IOException("Microsoft sign-in was declined by the account owner.");
                }
                if ("expired_token".equals(error)) {
                    throw new IOException("Microsoft sign-in code expired. Start sign-in again.");
                }
                if ("bad_verification_code".equals(error)) {
                    throw new IOException("Microsoft rejected the device code. Start sign-in again.");
                }
                throw new IOException(safeErrorMessage(failure));
            }
        }
        throw new IOException("Microsoft sign-in timed out. Start sign-in again.");
    }

    private static JsonObject exchangeForXboxUserToken(String msaAccessToken) throws IOException {
        JsonObject properties = new JsonObject();
        properties.addProperty("AuthMethod", "RPS");
        properties.addProperty("SiteName", "user.auth.xboxlive.com");
        properties.addProperty("RpsTicket", "d=" + msaAccessToken);

        JsonObject body = new JsonObject();
        body.addProperty("RelyingParty", "http://auth.xboxlive.com");
        body.addProperty("TokenType", "JWT");
        body.add("Properties", properties);

        return requestJson(XBL_AUTH_URL, "POST", body, contractHeaders());
    }

    private static JsonObject exchangeForXboxXsts(String userToken) throws IOException {
        JsonArray userTokens = new JsonArray();
        userTokens.add(userToken);

        JsonObject properties = new JsonObject();
        properties.addProperty("SandboxId", "RETAIL");
        properties.add("UserTokens", userTokens);

        JsonObject body = new JsonObject();
        body.addProperty("RelyingParty", "http://xboxlive.com");
        body.addProperty("TokenType", "JWT");
        body.add("Properties", properties);

        return requestJson(XSTS_URL, "POST", body, contractHeaders());
    }

    /** Reads the current user's Xbox People list, then resolves gamertags in one batch. */
    public static List<Friend> getFriends(Account account) throws IOException {
        requireAccount(account);
        Map<String, String> headers = xboxHeaders(account);
        String url = PEOPLE_URL + "?view=LegacyXboxLiveFriends&maxItems=100";
        JsonObject peopleResponse = requestJson(url, "GET", null, headers);
        JsonArray people = peopleResponse.has("people")
                && peopleResponse.get("people").isJsonArray()
                ? peopleResponse.getAsJsonArray("people") : new JsonArray();

        List<String> xuids = new ArrayList<>();
        for (JsonElement item : people) {
            if (!item.isJsonObject()) continue;
            String xuid = firstNonEmpty(item.getAsJsonObject(), "xuid");
            if (!xuid.isEmpty() && !xuid.equals(account.xuid)) xuids.add(xuid);
        }
        if (xuids.isEmpty()) return Collections.emptyList();

        JsonArray idArray = new JsonArray();
        for (String xuid : xuids) idArray.add(xuid);
        JsonArray settings = new JsonArray();
        settings.add("Gamertag");
        settings.add("GameDisplayName");
        settings.add("GameDisplayPicRaw");

        JsonObject request = new JsonObject();
        request.add("userIds", idArray);
        request.add("settings", settings);

        Map<String, String> profileHeaders = xboxHeaders(account);
        profileHeaders.put("x-xbl-contract-version", "2");
        JsonObject profileResponse = requestJson(
                PROFILE_BATCH_URL, "POST", request, profileHeaders);

        JsonArray users = profileResponse.has("profileUsers")
                && profileResponse.get("profileUsers").isJsonArray()
                ? profileResponse.getAsJsonArray("profileUsers") : new JsonArray();
        Map<String, Friend> byXuid = new LinkedHashMap<>();
        for (JsonElement userElement : users) {
            if (!userElement.isJsonObject()) continue;
            JsonObject user = userElement.getAsJsonObject();
            String xuid = firstNonEmpty(user, "id", "xuid");
            if (xuid.isEmpty()) continue;
            Map<String, String> values = parseSettings(user);
            String gamertag = values.get("Gamertag");
            if (gamertag == null || gamertag.trim().isEmpty()) gamertag = "Xbox friend";
            String displayName = values.get("GameDisplayName");
            if (displayName == null || displayName.trim().isEmpty()) displayName = gamertag;
            byXuid.put(xuid, new Friend(xuid, gamertag, displayName,
                    values.get("GameDisplayPicRaw")));
        }

        List<Friend> result = new ArrayList<>();
        for (String xuid : xuids) {
            Friend friend = byXuid.get(xuid);
            if (friend != null) result.add(friend);
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Sends an Xbox People add/follow request by Gamertag. Xbox distinguishes
     * following from a mutual friend relationship; the other player may need
     * to approve the request before the relationship becomes a mutual friend.
     */
    public static void addFriendByGamertag(Account account, String gamertag) throws IOException {
        requireAccount(account);
        String clean = validateGamertag(gamertag);
        String encoded = encodePathSegment(clean);
        String lookupUrl = PROFILE_LOOKUP_BASE + encoded + ")/profile/settings?settings=Gamertag";
        Map<String, String> headers = xboxHeaders(account);
        headers.put("x-xbl-contract-version", "2");

        JsonObject lookup = requestJson(lookupUrl, "GET", null, headers);
        String targetXuid = findLookupXuid(lookup);
        if (targetXuid.isEmpty()) {
            throw new IOException("Xbox could not resolve that Gamertag. Check its spelling and privacy settings.");
        }
        if (targetXuid.equals(account.xuid)) {
            throw new IOException("You cannot add your own Gamertag.");
        }

        JsonArray xuids = new JsonArray();
        xuids.add(targetXuid);
        JsonObject body = new JsonObject();
        body.add("xuids", xuids);

        requestJson(ADD_FRIEND_URL, "POST", body, xboxHeaders(account));
    }

    static String buildAuthorizationHeader(String userHash, String xstsToken) {
        if (userHash == null || userHash.trim().isEmpty()
                || xstsToken == null || xstsToken.trim().isEmpty()) {
            throw new IllegalArgumentException("Xbox user hash and XSTS token are required.");
        }
        return "XBL3.0 x=" + userHash + ";" + xstsToken;
    }

    static JsonObject firstXuiClaim(JsonObject response) throws IOException {
        if (response == null || !response.has("DisplayClaims")
                || !response.get("DisplayClaims").isJsonObject()) {
            throw new IOException("Xbox XSTS response does not contain user claims.");
        }
        JsonObject displayClaims = response.getAsJsonObject("DisplayClaims");
        if (!displayClaims.has("xui") || !displayClaims.get("xui").isJsonArray()
                || displayClaims.getAsJsonArray("xui").size() == 0
                || !displayClaims.getAsJsonArray("xui").get(0).isJsonObject()) {
            throw new IOException("Xbox XSTS response does not contain an XUID claim.");
        }
        return displayClaims.getAsJsonArray("xui").get(0).getAsJsonObject();
    }

    static String parseGamertag(JsonObject profileUser) {
        Map<String, String> values = parseSettings(profileUser);
        return values.get("Gamertag");
    }

    private static Map<String, String> parseSettings(JsonObject profileUser) {
        Map<String, String> result = new LinkedHashMap<>();
        if (profileUser == null || !profileUser.has("settings")
                || !profileUser.get("settings").isJsonArray()) return result;
        for (JsonElement settingElement : profileUser.getAsJsonArray("settings")) {
            if (!settingElement.isJsonObject()) continue;
            JsonObject setting = settingElement.getAsJsonObject();
            String key = firstNonEmpty(setting, "id", "name");
            String value = firstNonEmpty(setting, "value");
            if (!key.isEmpty()) result.put(key, value);
        }
        return result;
    }

    private static String findLookupXuid(JsonObject response) {
        if (response == null) return "";
        if (response.has("profileUsers") && response.get("profileUsers").isJsonArray()) {
            JsonArray users = response.getAsJsonArray("profileUsers");
            if (users.size() == 1 && users.get(0).isJsonObject()) {
                return firstNonEmpty(users.get(0).getAsJsonObject(), "id", "xuid");
            }
        }
        if (response.has("id")) return firstNonEmpty(response, "id");
        if (response.has("xuid")) return firstNonEmpty(response, "xuid");
        return "";
    }

    private static Map<String, String> xboxHeaders(Account account) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", account.authorizationHeader());
        headers.put("Accept", "application/json");
        headers.put("X-RequestedServiceVersion", "1");
        return headers;
    }

    private static Map<String, String> contractHeaders() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-xbl-contract-version", "1");
        headers.put("Accept", "application/json");
        return headers;
    }

    private static JsonObject requestForm(String address, Map<String, String> fields)
            throws IOException {
        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, String> field : fields.entrySet()) {
            if (body.length() > 0) body.append('&');
            body.append(encodeForm(field.getKey())).append('=')
                    .append(encodeForm(field.getValue()));
        }
        return request(address, "POST", body.toString(), "application/x-www-form-urlencoded",
                Collections.<String, String>emptyMap());
    }

    private static JsonObject requestJson(String address, String method, JsonObject body,
                                          Map<String, String> headers) throws IOException {
        return request(address, method, body == null ? null : body.toString(),
                "application/json", headers);
    }

    private static JsonObject request(String address, String method, String body,
                                      String contentType, Map<String, String> headers)
            throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            if (contentType != null) connection.setRequestProperty("Content-Type", contentType);
            for (Map.Entry<String, String> header : headers.entrySet()) {
                connection.setRequestProperty(header.getKey(), header.getValue());
            }
            if (body != null) {
                connection.setDoOutput(true);
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(bytes);
                    output.flush();
                }
            }
            int status = connection.getResponseCode();
            InputStream input = status >= 200 && status < 400
                    ? connection.getInputStream() : connection.getErrorStream();
            String responseText = input == null ? "" : readBounded(input);
            JsonObject response = responseText.trim().isEmpty()
                    ? new JsonObject() : parseJsonObject(responseText);
            if (status < 200 || status >= 300) {
                throw new HttpFailure(status,
                        firstNonEmpty(response, "error", "code"),
                        firstNonEmpty(response, "error_description", "message", "Message"));
            }
            return response;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static JsonObject parseJsonObject(String text) throws IOException {
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) throw new IOException("Service returned an unexpected JSON response.");
            return parsed.getAsJsonObject();
        } catch (RuntimeException error) {
            throw new IOException("Service returned invalid JSON.", error);
        }
    }

    private static String readBounded(InputStream input) throws IOException {
        try (InputStream source = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            int total = 0;
            while ((count = source.read(buffer)) != -1) {
                total += count;
                if (total > MAX_RESPONSE_BYTES) {
                    throw new IOException("Xbox service response exceeded the 1 MiB safety limit.");
                }
                output.write(buffer, 0, count);
            }
            return output.toString("UTF-8");
        }
    }

    private static void sleep(long millis) throws IOException {
        try {
            Thread.sleep(Math.max(1000L, millis));
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Microsoft sign-in was cancelled.", error);
        }
    }

    private static String requiredString(JsonObject object, String key) throws IOException {
        String value = firstNonEmpty(object, key);
        if (value.isEmpty()) throw new IOException("Microsoft/Xbox response is missing " + key + ".");
        return value;
    }

    private static String firstNonEmpty(JsonObject object, String... keys) {
        if (object == null) return "";
        for (String key : keys) {
            if (object.has(key) && !object.get(key).isJsonNull()) {
                String value;
                try {
                    value = object.get(key).getAsString();
                } catch (RuntimeException ignored) {
                    continue;
                }
                if (value != null && !value.trim().isEmpty()) return value.trim();
            }
        }
        return "";
    }

    private static int integerValue(JsonObject object, String key, int fallback) {
        try {
            return object.get(key).getAsInt();
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static String encodeForm(String value) throws IOException {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new IOException("UTF-8 form encoding is unavailable.", impossible);
        }
    }

    private static String encodePathSegment(String value) throws IOException {
        return encodeForm(value).replace("+", "%20").replace("%28", "(").replace("%29", ")");
    }

    private static String validateGamertag(String gamertag) throws IOException {
        if (gamertag == null) throw new IOException("Enter a Gamertag.");
        String value = gamertag.trim();
        if (value.isEmpty() || value.length() > 32
                || !value.matches("[A-Za-z0-9 _.-]+")) {
            throw new IOException("Gamertag contains unsupported characters or is too long.");
        }
        return value;
    }

    private static String safeErrorMessage(HttpFailure failure) {
        if (failure.errorDescription != null && !failure.errorDescription.trim().isEmpty()) {
            String description = failure.errorDescription.replaceAll("[\\r\\n]+", " ");
            if (description.length() > 240) description = description.substring(0, 240);
            return "Xbox service rejected the request (" + failure.status + "): " + description;
        }
        return "Xbox service rejected the request with HTTP " + failure.status + ".";
    }

    private static void requireAccount(Account account) throws IOException {
        if (account == null) throw new IOException("Sign in to your Microsoft/Xbox account first.");
    }

    private static final class HttpFailure extends IOException {
        private final int status;
        private final String errorCode;
        private final String errorDescription;

        private HttpFailure(int status, String errorCode, String errorDescription) {
            super("HTTP " + status + (errorCode == null || errorCode.isEmpty() ? "" : " " + errorCode));
            this.status = status;
            this.errorCode = errorCode == null ? "" : errorCode;
            this.errorDescription = errorDescription == null ? "" : errorDescription;
        }
    }
}
