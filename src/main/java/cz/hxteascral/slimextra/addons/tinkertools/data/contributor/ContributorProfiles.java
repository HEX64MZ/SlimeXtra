package cz.hxteascral.slimextra.addons.tinkertools.data.contributor;

import com.destroystokyo.paper.profile.ProfileProperty;
import com.google.gson.*;
import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import org.bukkit.Bukkit;
import org.bukkit.inventory.meta.SkullMeta;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Static credits skins: bundled textures first, durable cache second, bounded HTTP only on demand.
 * No profile completion, update(), offline-player lookup or automatic refresh is used.
 */
public final class ContributorProfiles {
    private static final Map<UUID, JsonObject> profiles = new HashMap<>();
    private static final Map<UUID, Long> failedUntil = new HashMap<>();
    private static boolean loaded;
    private static long blockedUntil;
    private static long backoffMillis = 300_000;

    private ContributorProfiles() {}

    private static Path cacheFile() {
        return MineTinker.getPlugin().dataFile("cache/contributor-profile-cache.json").toPath();
    }

    private static void read(Reader reader) {
        JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
        for (var entry : data.entrySet()) {
            try {
                UUID id = UUID.fromString(entry.getKey());
                JsonObject profile = entry.getValue().getAsJsonObject();
                if (valid(id, profile)) profiles.put(id, profile);
            } catch (RuntimeException ignored) { /* Ignore an invalid entry, retaining other cached skins. */ }
        }
    }

    static boolean valid(UUID id, JsonObject profile) {
        try {
            if (!id.toString().replace("-", "").equals(profile.get("id").getAsString())) return false;
            if (profile.get("name").getAsString().isBlank()) return false;
            for (JsonElement element : profile.getAsJsonArray("properties")) {
                JsonObject property = element.getAsJsonObject();
                if ("textures".equals(property.get("name").getAsString())) {
                    JsonObject texture = JsonParser.parseString(new String(Base64.getDecoder().decode(
                        property.get("value").getAsString()), StandardCharsets.UTF_8)).getAsJsonObject();
                    return texture.getAsJsonObject("textures").has("SKIN");
                }
            }
        } catch (RuntimeException ignored) {}
        return false;
    }

    /** Serialized across all UUIDs so duplicate simultaneous requests cannot occur. */
    public static synchronized JsonObject get(UUID id) {
        if (!loaded) {
            loaded = true;
            try (InputStream in = MineTinker.getPlugin().getResource("contributor-profiles.json")) {
                if (in != null) try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) { read(reader); }
            } catch (IOException | RuntimeException e) { warn("Cannot read bundled credits skins", e); }
            if (Files.exists(cacheFile())) {
                try (Reader reader = Files.newBufferedReader(cacheFile())) { read(reader); }
                catch (IOException | RuntimeException e) { warn("Cannot read credits skin cache", e); }
            }
        }
        JsonObject cached = profiles.get(id);
        if (cached != null) return cached;
        long now = System.currentTimeMillis();
        if (now < blockedUntil || now < failedUntil.getOrDefault(id, 0L)) return null;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create("https://sessionserver.mojang.com/session/minecraft/profile/"
                + id.toString().replace("-", "")).toURL().openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setInstanceFollowRedirects(false);
            int status = connection.getResponseCode();
            if (status == 429) {
                long delay = retryDelay(connection.getHeaderField("Retry-After"), backoffMillis, now);
                blockedUntil = now + delay;
                backoffMillis = Math.min(backoffMillis * 2, 3_600_000);
                MineTinker.getPlugin().getLogger().warning("Mojang rate-limited a missing credits skin; pausing all credits lookups for "
                    + ((delay + 999) / 1000) + " seconds. Cached skins remain available.");
                return null;
            }
            if (status != 200) throw new IOException("HTTP " + status);
            JsonObject profile;
            try (Reader reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                profile = JsonParser.parseReader(reader).getAsJsonObject();
            }
            if (!valid(id, profile)) throw new IOException("Incomplete credits profile for " + id);
            profiles.put(id, profile);
            backoffMillis = 300_000;
            save();
            return profile;
        } catch (IOException | RuntimeException e) {
            failedUntil.put(id, now + 300_000);
            warn("Cannot load missing credits skin " + id + "; retry allowed after five minutes", e);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static long retryDelay(String value, long fallback, long now) {
        if (value != null) {
            try { return Math.max(fallback, Math.multiplyExact(Long.parseLong(value), 1000)); }
            catch (RuntimeException ignored) {
                try { return Math.max(fallback, ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
                    .toInstant().toEpochMilli() - now); }
                catch (RuntimeException ignoredDate) {}
            }
        }
        return fallback;
    }

    private static void save() {
        JsonObject data = new JsonObject();
        profiles.forEach((id, profile) -> data.add(id.toString(), profile));
        try {
            Files.createDirectories(cacheFile().getParent());
            Path temporary = cacheFile().resolveSibling("contributor-profile-cache.json.tmp");
            Files.writeString(temporary, new GsonBuilder().setPrettyPrinting().create().toJson(data));
            Files.move(temporary, cacheFile(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { warn("Cannot save credits skin cache", e); }
    }

    private static void warn(String message, Exception e) {
        MineTinker.getPlugin().getLogger().warning(message + ": " + e.getMessage());
    }

    public static void apply(SkullMeta skull, UUID id, JsonObject data) {
        var profile = Bukkit.createProfileExact(id, data.get("name").getAsString());
        for (JsonElement element : data.getAsJsonArray("properties")) {
            JsonObject property = element.getAsJsonObject();
            if ("textures".equals(property.get("name").getAsString()))
                profile.setProperty(new ProfileProperty("textures", property.get("value").getAsString()));
        }
        skull.setPlayerProfile(profile);
    }
}
