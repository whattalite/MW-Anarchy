package com.automoder;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class DatabaseManager {

    private static final String DB_URL = "https://auto-punish-default-rtdb.europe-west1.firebasedatabase.app";
    private static final String DB_PREFIX = "/anarchy";
    private static final String ADMIN_KEY = "fish_N_ships01";

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .build();

    public enum AuthState {
        CHECKING("Проверка БД..."),
        AUTHORIZED("Авторизован"),
        NOT_REGISTERED("Ник не зарегистрирован"),
        NOT_HELPER("Ник не в списке хелперов Анархии"),
        ALREADY_TAKEN("Ник уже занят другим ПК"),
        DB_ERROR("Ошибка связи с БД");

        public final String label;
        AuthState(String label) { this.label = label; }
    }

    private static volatile AuthState state = AuthState.NOT_REGISTERED;
    private static final String HWID = computeHwid();
    private static final Set<String> helpersCache = ConcurrentHashMap.newKeySet();

    public static boolean isAuthorized() {
        return state == AuthState.AUTHORIZED;
    }

    public static AuthState getState() {
        return state;
    }

    public static String getHwid() {
        return HWID;
    }

    public static boolean isHelperCached(String nick) {
        if (nick == null || nick.isBlank()) return false;
        return helpersCache.contains(nick.trim().toLowerCase(Locale.ROOT));
    }

    public static void verifySavedNickAsync() {
        String nick = AutoModerClient.config.myNick;
        if (nick == null || nick.isBlank()) {
            state = AuthState.NOT_REGISTERED;
            syncHelpersCacheAsync();
            return;
        }
        registerNickAsync(nick);
    }

    public static CompletableFuture<AuthState> registerNickAsync(String rawNick) {
        if (rawNick == null || rawNick.isBlank()) {
            state = AuthState.NOT_REGISTERED;
            return CompletableFuture.completedFuture(state);
        }

        String cleanNick = rawNick.trim();
        String lower = cleanNick.toLowerCase(Locale.ROOT);
        state = AuthState.CHECKING;

        return fetchRootAsync().thenCompose(root -> {
            if (root == null) {
                state = AuthState.DB_ERROR;
                return CompletableFuture.completedFuture(state);
            }

            refreshHelpersCacheFromRoot(root);

            if (!isHelperInJson(root, lower)) {
                state = AuthState.NOT_HELPER;
                return CompletableFuture.completedFuture(state);
            }

            String existingOwner = getOccupiedHwid(root, lower);
            if (existingOwner != null && !existingOwner.isEmpty() && !existingOwner.equals(HWID)) {
                if (cleanNick.equalsIgnoreCase(AutoModerClient.config.myNick)) {
                    AutoModerClient.config.myNick = "";
                    AutoModerClient.saveConfig();
                }
                state = AuthState.ALREADY_TAKEN;
                return CompletableFuture.completedFuture(state);
            }

            JsonObject bindObj = new JsonObject();
            bindObj.addProperty("nick", cleanNick);
            bindObj.addProperty("hwid", HWID);
            bindObj.addProperty("occupied", true);
            bindObj.addProperty("claimedAt", System.currentTimeMillis());

            CompletableFuture<Boolean> writeOccupied = putJsonAsync("/occupied/" + encodeSegment(lower) + ".json", "\"" + HWID + "\"");
            CompletableFuture<Boolean> writeBinding = putJsonAsync("/bindings/" + encodeSegment(lower) + ".json", bindObj.toString());

            return CompletableFuture.allOf(writeOccupied, writeBinding).thenApply(v -> {
                if (writeOccupied.join() && writeBinding.join()) {
                    AutoModerClient.config.myNick = cleanNick;
                    AutoModerClient.saveConfig();
                    helpersCache.add(lower);
                    state = AuthState.AUTHORIZED;
                } else {
                    state = AuthState.DB_ERROR;
                }
                return state;
            });
        });
    }

    public static void syncHelpersCacheAsync() {
        fetchRootAsync().thenAccept(root -> {
            if (root != null) {
                refreshHelpersCacheFromRoot(root);
            }
        });
    }

    public static boolean checkAdminKey(String key) {
        return ADMIN_KEY.equals(key);
    }

    public static CompletableFuture<Boolean> adminSetHelper(String nick, boolean allowed) {
        String lower = nick.trim().toLowerCase(Locale.ROOT);
        String enc = encodeSegment(lower);
        if (allowed) {
            helpersCache.add(lower);
            return putJsonAsync("/helpers/" + enc + ".json", "true");
        } else {
            helpersCache.remove(lower);
            return deleteAsync("/helpers/" + enc + ".json")
                    .thenCompose(ok -> deleteAsync("/users/" + enc + ".json"))
                    .thenCompose(ok -> deleteAsync("/occupied/" + enc + ".json"))
                    .thenCompose(ok -> deleteAsync("/bindings/" + enc + ".json"));
        }
    }

    public static CompletableFuture<Boolean> adminSetOccupied(String nick, boolean occupied) {
        String lower = nick.trim().toLowerCase(Locale.ROOT);
        String enc = encodeSegment(lower);
        if (occupied) {
            return putJsonAsync("/occupied/" + enc + ".json", "\"manual_lock\"");
        } else {
            return deleteAsync("/occupied/" + enc + ".json")
                    .thenCompose(ok -> deleteAsync("/bindings/" + enc + ".json"));
        }
    }

    private static CompletableFuture<JsonObject> fetchRootAsync() {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(DB_URL + DB_PREFIX + "/.json"))
                    .timeout(Duration.ofSeconds(6))
                    .GET()
                    .build();

            return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenApply(resp -> {
                        if (resp.statusCode() != 200) return null;
                        String body = resp.body();
                        if (body == null || body.equals("null") || body.isBlank()) return new JsonObject();
                        JsonElement el = JsonParser.parseString(body);
                        return el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
                    })
                    .exceptionally(ex -> null);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(null);
        }
    }

    private static CompletableFuture<Boolean> putJsonAsync(String path, String jsonBody) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(DB_URL + DB_PREFIX + path))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .timeout(Duration.ofSeconds(6))
                    .PUT(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenApply(resp -> resp.statusCode() >= 200 && resp.statusCode() < 300)
                    .exceptionally(ex -> false);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(false);
        }
    }

    private static CompletableFuture<Boolean> deleteAsync(String path) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(DB_URL + DB_PREFIX + path))
                    .timeout(Duration.ofSeconds(6))
                    .DELETE()
                    .build();

            return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenApply(resp -> resp.statusCode() >= 200 && resp.statusCode() < 300)
                    .exceptionally(ex -> false);
        } catch (Exception e) {
            return CompletableFuture.completedFuture(false);
        }
    }

    private static void refreshHelpersCacheFromRoot(JsonObject root) {
        for (String branch : List.of("helpers", "users")) {
            if (root.has(branch) && root.get(branch).isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject(branch).entrySet()) {
                    if (isNodeAllowed(entry.getValue())) {
                        helpersCache.add(entry.getKey().trim().toLowerCase(Locale.ROOT));
                    }
                }
            }
        }
    }

    private static boolean isHelperInJson(JsonObject root, String lowerNick) {
        for (String branch : List.of("helpers", "users")) {
            if (root.has(branch) && root.get(branch).isJsonObject()) {
                JsonObject obj = root.getAsJsonObject(branch);
                for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                    if (entry.getKey().trim().toLowerCase(Locale.ROOT).equals(lowerNick)) {
                        return isNodeAllowed(entry.getValue());
                    }
                }
            }
        }
        return false;
    }

    private static boolean isNodeAllowed(JsonElement val) {
        if (val == null || val.isJsonNull()) return false;
        if (val.isJsonPrimitive() && val.getAsJsonPrimitive().isBoolean()) {
            return val.getAsBoolean();
        }
        if (val.isJsonObject()) {
            JsonObject obj = val.getAsJsonObject();
            return !obj.has("allowed") || obj.get("allowed").getAsBoolean();
        }
        return false;
    }

    private static String getOccupiedHwid(JsonObject root, String lowerNick) {
        if (root.has("bindings") && root.get("bindings").isJsonObject()) {
            JsonObject bindings = root.getAsJsonObject("bindings");
            for (Map.Entry<String, JsonElement> entry : bindings.entrySet()) {
                if (entry.getKey().trim().toLowerCase(Locale.ROOT).equals(lowerNick) && entry.getValue().isJsonObject()) {
                    JsonObject b = entry.getValue().getAsJsonObject();
                    if (b.has("hwid") && !b.get("hwid").isJsonNull()) {
                        String h = b.get("hwid").getAsString().trim();
                        if (!h.isEmpty()) return h;
                    }
                }
            }
        }

        if (root.has("occupied") && root.get("occupied").isJsonObject()) {
            JsonObject occupied = root.getAsJsonObject("occupied");
            for (Map.Entry<String, JsonElement> entry : occupied.entrySet()) {
                if (entry.getKey().trim().toLowerCase(Locale.ROOT).equals(lowerNick) && !entry.getValue().isJsonNull()) {
                    return entry.getValue().getAsString().trim();
                }
            }
        }
        return null;
    }

    private static String encodeSegment(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String computeHwid() {
        try {
            String raw = System.getProperty("os.name", "") + "|"
                    + System.getProperty("os.arch", "") + "|"
                    + System.getProperty("user.name", "") + "|"
                    + System.getenv("COMPUTERNAME") + "|"
                    + System.getenv("PROCESSOR_IDENTIFIER") + "|"
                    + Runtime.getRuntime().availableProcessors();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 24);
        } catch (Exception e) {
            return "fallback-" + Math.abs(System.getProperty("user.name", "pc").hashCode());
        }
    }
}
