package cz.hxteascral.slimextra.addons.headlimiter.blocklimiter;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.function.Consumer;

public final class BlockLimiter {
    private final StorageReader storage;
    private List<Group> groups = List.of();
    private Map<String, List<Group>> groupsByItem = Map.of();

    public BlockLimiter(StorageReader storage) { this.storage = storage; }

    public void load(ConfigurationSection config, Consumer<String> warning) {
        List<Group> replacement = new ArrayList<>();
        ConfigurationSection section = config.getConfigurationSection("block-limits");
        if (section != null) for (String name : section.getKeys(false)) {
            ConfigurationSection groupSection = section.getConfigurationSection(name);
            if (groupSection == null) throw new IllegalArgumentException("block-limits." + name + " must be a section");
            if (!groupSection.getBoolean("enabled", true)) continue;
            if (!groupSection.isInt("items-amount")) throw new IllegalArgumentException(name + ": items-amount must be an integer");
            Group group = new Group(groupSection);
            if (group.getItems().isEmpty()) warning.accept("Skipping empty group: " + name);
            else replacement.add(group);
        }
        Map<String, List<Group>> index = new HashMap<>();
        for (Group group : replacement)
            for (String id : group.getItems()) index.computeIfAbsent(id, ignored -> new ArrayList<>()).add(group);
        index.replaceAll((id, matches) -> List.copyOf(matches));
        groups = List.copyOf(replacement);
        groupsByItem = Map.copyOf(index);
    }

    public List<Group> getGroups() { return groups; }
    public Map<String, Integer> count(Chunk chunk, Location excluded) { return storage.count(chunk, excluded); }
    public boolean canBypass(Player player) { return player.hasPermission("slimextra.headlimiter.bypass"); }

    /** Overlapping groups are all enforced, rather than selecting an arbitrary HashSet entry. */
    public Group exceeded(String item, Player player, Map<String, Integer> counts) {
        if (canBypass(player)) return null;
        for (Group group : groupsByItem.getOrDefault(item, List.of())) {
            int limit = group.getPermissibleAmount(player);
            if (limit >= 0 && group.count(counts) >= limit) return group;
        }
        return null;
    }
    public boolean isLimited(String item) { return groupsByItem.containsKey(item); }
}
