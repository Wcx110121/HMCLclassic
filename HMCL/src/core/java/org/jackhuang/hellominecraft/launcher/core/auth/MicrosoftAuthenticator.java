package org.jackhuang.hellominecraft.launcher.core.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import javax.net.ssl.HttpsURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.jackhuang.hellominecraft.util.C;
import org.jackhuang.hellominecraft.util.NetUtils;

// Uses Microsoft's public-client device flow. Tokens only live in memory.
public final class MicrosoftAuthenticator extends IAuthenticator {
    private static final String OAUTH = "https://login.microsoftonline.com/consumers/oauth2/v2.0/";
    private static final String MINECRAFT = "https://api.minecraftservices.com/";
    private static final String APP_ID = "3845d1f5-16e1-482f-8b76-4895b504806b";
    private final String appId = System.getProperty("hmcl.microsoft.clientId", APP_ID);
    private volatile UserProfileProvider profile;
    private final WindowsSessionStore sessionStore = new WindowsSessionStore(appId);
    private volatile String storageNotice;
    private volatile long expiresAt;
    private volatile String refreshToken;
    private volatile String skinUrl;
    private volatile long sessionGeneration;

    public String getSkinUrl() {
        return skinUrl;
    }

    public MicrosoftAuthenticator() {
        super(null);
    }

    @Override public String id() { return "microsoft"; }
    @Override public String getName() { return C.i18n("login.microsoft"); }
    @Override public boolean hasPassword() { return false; }

    public static final class DeviceCode {
        public final URI page;
        public final String userCode;
        private final String deviceCode;
        private final long deadline;
        private final int interval;

        private DeviceCode(JsonObject response) throws IOException {
            page = URI.create(field(response, "verification_uri"));
            if (!"https".equals(page.getScheme())
                || (!"www.microsoft.com".equals(page.getHost()) && !"microsoft.com".equals(page.getHost())))
                throw new IOException("Unexpected Microsoft verification URL");
            userCode = field(response, "user_code");
            deviceCode = field(response, "device_code");
            deadline = System.nanoTime() + response.get("expires_in").getAsLong() * 1000000000L;
            interval = response.has("interval") ? Math.max(1, response.get("interval").getAsInt()) : 5;
        }
    }

    public DeviceCode begin() throws IOException {
        return new DeviceCode(form("devicecode", "client_id", appId, "scope", "XboxLive.signin offline_access"));
    }

    public void complete(DeviceCode code) throws IOException, InterruptedException {
        long generation = sessionGeneration;
        int delay = code.interval;
        while (System.nanoTime() < code.deadline) {
            Thread.sleep(delay * 1000L);
            if (System.nanoTime() >= code.deadline)
                break;
            JsonObject token = form("token", "client_id", appId, "grant_type",
                "urn:ietf:params:oauth:grant-type:device_code", "device_code", code.deviceCode);
            if (token.has("error")) {
                String error = token.get("error").getAsString();
                if ("slow_down".equals(error))
                    delay += 5;
                else if (!"authorization_pending".equals(error))
                    throw new IOException("Microsoft: " + error);
                continue;
            }
            establishSession(token, generation);
            return;
        }
        throw new IOException(C.i18n("login.microsoft_expired"));
    }

    public boolean hasSavedSession() {
        return sessionStore.exists();
    }

    public java.nio.file.Path getPreviewFile() {
        return sessionStore.previewFile();
    }

    public String getStorageNotice() {
        return storageNotice;
    }

    public boolean restore() throws IOException {
        long generation = sessionGeneration;
        checkSession(generation);
        String saved = sessionStore.load();
        if (saved == null)
            return false;
        checkSession(generation);
        establishSession(refresh(saved, generation), generation);
        return true;
    }

    private void checkSession(long generation) throws IOException {
        if (generation != sessionGeneration || Thread.currentThread().isInterrupted())
            throw new IOException("Sign-in cancelled");
    }

    private JsonObject refresh(String saved, long generation) throws IOException {
        JsonObject token = form("token", "client_id", appId, "grant_type", "refresh_token",
            "refresh_token", saved, "scope", "XboxLive.signin offline_access");
        if (token.has("error")) {
            String error = token.get("error").getAsString();
            if ("invalid_grant".equals(error) || "interaction_required".equals(error)) {
                synchronized (this) {
                    checkSession(generation);
                    logOut();
                }
                throw new IOException(C.i18n("login.microsoft_expired"));
            }
        }
        field(token, "access_token");
        if (!token.has("refresh_token"))
            token.addProperty("refresh_token", saved);
        return token;
    }

    private void establishSession(JsonObject token, long generation) throws IOException {
        checkSession(generation);
        JsonObject user = post("https://user.auth.xboxlive.com/user/authenticate",
            object("RelyingParty", "http://auth.xboxlive.com", "TokenType", "JWT", "Properties",
                object("AuthMethod", "RPS", "SiteName", "user.auth.xboxlive.com",
                    "RpsTicket", "d=" + field(token, "access_token"))));
        com.google.gson.JsonArray tokens = new com.google.gson.JsonArray();
        tokens.add(new com.google.gson.JsonPrimitive(field(user, "Token")));
        JsonObject xsts = post("https://xsts.auth.xboxlive.com/xsts/authorize",
            object("RelyingParty", "rp://api.minecraftservices.com/", "TokenType", "JWT", "Properties",
                object("SandboxId", "RETAIL", "UserTokens", tokens)));
        String userHash = field(xsts.getAsJsonObject("DisplayClaims").getAsJsonArray("xui").get(0).getAsJsonObject(), "uhs");
        checkSession(generation);
        JsonObject mc = post(MINECRAFT + "authentication/login_with_xbox",
            object("identityToken", "XBL3.0 x=" + userHash + ";" + field(xsts, "Token")));
        String access = field(mc, "access_token");
        JsonObject license = request(MINECRAFT + "entitlements/mcstore", null, null, access, false);
        JsonObject player = request(MINECRAFT + "minecraft/profile", null, null, access, false);
        if (!license.has("items") || !player.has("id") || !player.has("name"))
            throw new IOException(C.i18n("login.minecraft_profile_missing"));
        // The official profile endpoint also supports accounts with an active Game Pass entitlement.
        UserProfileProvider verified = new UserProfileProvider();
        verified.setUserName(field(player, "name"));
        verified.setUserId(field(player, "id"));
        verified.setAccessToken(access);
        verified.setSession("token:" + access + ":" + verified.getUserId());
        verified.setUserType("msa");
        verified.setClientIdentifier(appId);
        checkSession(generation);
        String refresh = token.has("refresh_token") ? token.get("refresh_token").getAsString() : null;
        long expiry = System.nanoTime() + Math.max(0, mc.get("expires_in").getAsLong() - 60) * 1000000000L;
        String skinAddress = null;
        if (player.has("skins") && player.get("skins").isJsonArray()) {
            for (com.google.gson.JsonElement entry : player.getAsJsonArray("skins")) {
                JsonObject skin = entry.getAsJsonObject();
                if (skin.has("state") && "ACTIVE".equals(skin.get("state").getAsString()) && skin.has("url")) {
                    String url = skin.get("url").getAsString();
                    if (url.matches("https?://textures\\.minecraft\\.net/texture/[0-9a-fA-F]+"))
                        skinAddress = url.replaceFirst("^http:", "https:");
                    break;
                }
            }
        }
        // Encrypt off the logout lock. Only publish the result if this session is still current.
        String prepared = null;
        String notice = null;
        try {
            prepared = sessionStore.prepare(refresh);
        } catch (IOException error) {
            notice = C.i18n("login.microsoft_save_failed");
        }
        synchronized (this) {
            checkSession(generation);
            try {
                sessionStore.savePrepared(prepared);
            } catch (IOException error) {
                notice = C.i18n("login.microsoft_save_failed");
            }
            storageNotice = notice;
            refreshToken = refresh;
            expiresAt = expiry;
            skinUrl = skinAddress;
            username = verified.getUserName();
            profile = verified;
        }
    }

    @Override
    public boolean isLoggedIn() {
        return profile != null && (System.nanoTime() < expiresAt || refreshToken != null);
    }

    @Override public UserProfileProvider login(LoginInfo info) throws AuthenticationException { return loginBySettings(); }

    @Override
    public synchronized UserProfileProvider loginBySettings() throws AuthenticationException {
        if (profile == null)
            throw new AuthenticationException(C.i18n("login.microsoft_prompt"));
        if (System.nanoTime() >= expiresAt) {
            try {
                if (refreshToken == null)
                    throw new IOException(C.i18n("login.microsoft_expired"));
                establishSession(refresh(refreshToken, sessionGeneration), sessionGeneration);
            } catch (IOException | RuntimeException error) {
                throw new AuthenticationException(error.getMessage(), error);
            }
        }
        return profile;
    }

    @Override
    public synchronized void logOut() {
        sessionGeneration++;
        profile = null;
        refreshToken = null;
        skinUrl = null;
        username = null;
        storageNotice = null;
        try {
            sessionStore.clear();
        } catch (IOException error) {
            storageNotice = C.i18n("login.microsoft_clear_failed");
        }
    }

    private static String field(JsonObject object, String name) throws IOException {
        if (!object.has(name) || object.get(name).isJsonNull() || object.get(name).getAsString().isEmpty()) {
            String code = object.has("error") && object.get("error").isJsonPrimitive()
                ? object.get("error").getAsString() : "missing " + name;
            throw new IOException("Microsoft sign-in: " + code);
        }
        return object.get(name).getAsString();
    }

    private static JsonObject object(Object... pairs) {
        JsonObject object = new JsonObject();
        for (int i = 0; i < pairs.length; i += 2) {
            String key = (String) pairs[i];
            if (pairs[i + 1] instanceof com.google.gson.JsonElement)
                object.add(key, (com.google.gson.JsonElement) pairs[i + 1]);
            else
                object.addProperty(key, (String) pairs[i + 1]);
        }
        return object;
    }

    private static JsonObject form(String endpoint, String... fields) throws IOException {
        StringBuilder data = new StringBuilder();
        for (int i = 0; i < fields.length; i += 2) {
            if (i > 0)
                data.append('&');
            data.append(fields[i]).append('=').append(URLEncoder.encode(fields[i + 1], "UTF-8"));
        }
        return request(OAUTH + endpoint, "application/x-www-form-urlencoded", data.toString(), null, true);
    }

    private static JsonObject post(String url, JsonObject body) throws IOException {
        return request(url, "application/json", body.toString(), null, false);
    }

    private static JsonObject request(String url, String type, String body, String token, boolean oauth) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(12000);
        connection.setRequestProperty("Accept", "application/json");
        if (token != null)
            connection.setRequestProperty("Authorization", "Bearer " + token);
        try {
            if (body != null) {
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", type);
                try (java.io.OutputStream stream = connection.getOutputStream()) {
                    stream.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = connection.getResponseCode();
            boolean success = status >= 200 && status < 300;
            try (InputStream stream = success ? connection.getInputStream() : connection.getErrorStream()) {
                JsonObject response = stream == null ? new JsonObject()
                    : new JsonParser().parse(NetUtils.getStreamContent(stream, "UTF-8")).getAsJsonObject();
                if (!success && !oauth) {
                    if (url.endsWith("minecraft/profile") && status == 404)
                        throw new IOException(C.i18n("login.minecraft_profile_missing"));
                    String error = response.has("XErr") ? " Xbox " + response.get("XErr").getAsString() : "";
                    throw new IOException(connection.getURL().getHost() + " HTTP " + status + error);
                }
                return response;
            } catch (RuntimeException error) {
                throw new IOException(connection.getURL().getHost() + " HTTP " + status + " (invalid response)");
            }
        } finally {
            connection.disconnect();
        }
    }
}
