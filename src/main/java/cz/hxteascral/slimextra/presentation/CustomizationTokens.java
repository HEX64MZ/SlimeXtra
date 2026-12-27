package cz.hxteascral.slimextra.presentation;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Public customization names with a compatibility boundary for existing addon renderers. */
public final class CustomizationTokens {
    private static final Map<String, String> MODERN;
    private static final Map<String, String> LEGACY;
    private static final Pattern OLD_NAMES;
    private static final Pattern NEW_NAMES;
    // Older configs saved the "x" between two sizes as if it were the %x% token.
    private static final String BROKEN_SIZE = "%sfe_utools_size%sfe_x%sfe_utools_size%";
    private static final String SIZE = "%sfe_utools_size%x%sfe_utools_size%";

    static {
        Properties properties = new Properties();
        try (Reader input = new InputStreamReader(Objects.requireNonNull(
                CustomizationTokens.class.getResourceAsStream("/customization-tokens.properties")), StandardCharsets.UTF_8)) {
            properties.load(input);
        } catch (IOException failure) {
            throw new ExceptionInInitializerError(failure);
        }
        Map<String, String> modern = new HashMap<>(), legacy = new HashMap<>();
        properties.forEach((oldName, newName) -> {
            modern.put((String) oldName, (String) newName);
            if (legacy.put((String) newName, (String) oldName) != null)
                throw new IllegalStateException("Duplicate customization token: " + newName);
        });
        MODERN = Map.copyOf(modern);
        LEGACY = Map.copyOf(legacy);
        OLD_NAMES = Pattern.compile("%sfe_[a-zA-Z0-9_]+%|" + names(MODERN).pattern());
        NEW_NAMES = names(LEGACY);
    }

    private CustomizationTokens() {}

    private static Pattern names(Map<String, String> aliases) {
        return Pattern.compile(aliases.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed())
            .map(Pattern::quote).collect(java.util.stream.Collectors.joining("|")));
    }

    private static String replace(String text, Pattern pattern, Map<String, String> aliases) {
        return pattern.matcher(text).replaceAll(match -> Matcher.quoteReplacement(aliases.getOrDefault(match.group(), match.group())));
    }

    /** Internal renderers keep their old keys; both old and new saved templates remain usable. */
    public static String legacy(String text) {
        if (text == null || !text.contains("%sfe_")) return text;
        return replace(text.replace("%sfe_timings_", "%sfadmin_timings_").replace(BROKEN_SIZE, SIZE), NEW_NAMES, LEGACY);
    }

    /** Write public names on save, without changing identifiers, keys, player records or item data. */
    public static String modern(String text) {
        if (text == null) return null;
        return replace(text.replace("%sfadmin_timings_", "%sfe_timings_"), OLD_NAMES, MODERN);
    }

    public static <T extends ConfigurationSection> T normalize(T configuration) {
        for (String key : configuration.getKeys(false)) {
            Object value = configuration.get(key);
            if (value instanceof ConfigurationSection section) normalize(section);
            else configuration.set(key, normalizeValue(value));
        }
        return configuration;
    }

    private static Object normalizeValue(Object value) {
        if (value instanceof String text) return legacy(text);
        if (value instanceof List<?> list) return list.stream().map(CustomizationTokens::normalizeValue).toList();
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> result = new LinkedHashMap<>();
            map.forEach((key, entry) -> result.put(key, normalizeValue(entry)));
            return result;
        }
        return value;
    }

    public static YamlConfiguration load(File file) {
        return normalize(YamlConfiguration.loadConfiguration(file));
    }

    public static YamlConfiguration load(Reader reader) {
        return normalize(YamlConfiguration.loadConfiguration(reader));
    }

    public static void save(FileConfiguration configuration, File file) throws IOException {
        Path target = file.toPath().toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "slimextra-", ".yml");
        try {
            Files.writeString(temporary, modern(configuration.saveToString()), StandardCharsets.UTF_8);
            try { Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ignored) { Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }
}
