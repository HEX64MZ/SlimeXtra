package cz.hxteascral.slimextra.addons.tinkertools.data;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Configurable skill titles and the shared default tooltip structure. */
public final class ToolDisplay {
    public static final Map<Integer, String> DEFAULT_TIERS = Map.of(
            1, "&7Novice", 10, "&aApprentice", 20, "&2Adept", 30, "&bSkilled",
            40, "&3Expert", 50, "&9Master", 60, "&5Grandmaster", 70, "&6Legendary", 80, "&dMythic");

    private ToolDisplay() {}

    /** Expand in place so enchantments precede the title, including with an empty enchantment list. */
    public static void expandEnchantments(List<String> lore, List<String> enchantments) {
        for (int i = lore.size() - 1; i >= 0; i--) {
            if (!lore.get(i).contains("%ENCHANTMENTS%")) continue;
            String template = lore.remove(i);
            for (int j = 0; j < enchantments.size(); j++)
                lore.add(i + j, template.replace("%ENCHANTMENTS%", enchantments.get(j)));
        }
    }

    /** Replace configured XP rows only; leave custom tooltips without XP rows alone. */
    public static void showMaxedBy(List<String> lore, int level, String template, String playerName) {
        if (level < ToolProgression.MAX_LEVEL) return;
        String maxed = template.replace("%MAXED_BY%", playerName);
        lore.replaceAll(line -> line.contains("%EXP%") || line.contains("%NEXT_LEVEL_EXP%") ? maxed : line);
    }

    public static String skillTier(int level, Map<Integer, String> tiers) {
        // A missing section, a reload without defaults, or a custom first threshold
        // above this level must not erase the title from the tooltip.
        var usable = new TreeMap<Integer, String>();
        tiers.forEach((threshold, title) -> {
            if (title != null && !title.isBlank()) usable.put(threshold, title);
        });
        var entry = usable.floorEntry(level);
        if (entry != null) return entry.getValue();
        var fallback = new TreeMap<>(DEFAULT_TIERS).floorEntry(Math.max(1, level));
        return fallback.getValue();
    }
}
