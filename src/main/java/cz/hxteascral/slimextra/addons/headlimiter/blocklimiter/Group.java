package cz.hxteascral.slimextra.addons.headlimiter.blocklimiter;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import java.util.*;

/** Immutable configured group. Permission keys are literal, without an added prefix. */
public final class Group {
    private final String name;
    private final String displayName;
    private final int defaultAmount;
    private final Set<String> items;
    private final Map<String, Integer> permissions;

    public Group(ConfigurationSection section) {
        name = section.getName();
        displayName = section.getString("display-name", name);
        defaultAmount = section.getInt("items-amount", 0);
        if (defaultAmount < -1) throw new IllegalArgumentException(name + ": items-amount must be -1 or greater");
        items = new LinkedHashSet<>(section.getStringList("items"));
        items.removeIf(String::isBlank);
        permissions = new LinkedHashMap<>();
        ConfigurationSection overrides = section.getConfigurationSection("permission-amount");
        if (overrides != null) readPermissions(overrides, "");
    }

    // Bukkit parses dots in YAML keys as path separators. Reassemble full permission nodes.
    private void readPermissions(ConfigurationSection section, String prefix) {
        for (String key : section.getKeys(false)) {
            String permission = prefix + key;
            ConfigurationSection nested = section.getConfigurationSection(key);
            if (nested != null) readPermissions(nested, permission + ".");
            else {
                if (!section.isInt(key) || section.getInt(key) < -1)
                    throw new IllegalArgumentException(name + ": invalid limit for " + permission);
                permissions.put(permission, section.getInt(key));
            }
        }
    }

    public String getGroupName() { return name; }
    public String getDisplayName() { return displayName; }
    public Set<String> getItems() { return Collections.unmodifiableSet(items); }
    public boolean contains(String id) { return items.contains(id); }
    public int getPermissibleAmount(Player player) {
        int limit = defaultAmount;
        for (var entry : permissions.entrySet()) {
            if (player.hasPermission(entry.getKey())) {
                if (entry.getValue() == -1) return -1;
                if (limit != -1) limit = Math.max(limit, entry.getValue());
            }
        }
        return limit;
    }
    public int count(Map<String, Integer> counts) {
        return items.stream().mapToInt(id -> counts.getOrDefault(id, 0)).sum();
    }
}
