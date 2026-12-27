package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import io.github.thebusybiscuit.slimefun4.libraries.dough.items.CustomItemStack;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.io.File;
import java.util.*;
import java.util.regex.Pattern;

/** Immutable for the lifetime of the server: changing storage slots during reload loses items. */
final class WorkstationLayout {
    static final List<String> BUTTONS = List.of("craft", "apply", "reclaim", "remove-selection");
    private final YamlConfiguration config;
    final int size;
    final int[] inputs;
    final int output;

    WorkstationLayout(YamlConfiguration config) {
        this.config = config;
        size = config.getInt("size");
        if (size < 9 || size > 54 || size % 9 != 0) throw new IllegalArgumentException("size must be a multiple of 9 from 9 to 54");
        inputs = config.getIntegerList("inputs").stream().mapToInt(Integer::intValue).toArray();
        if (inputs.length != 9) throw new IllegalArgumentException("inputs must contain nine slots in recipe order");
        output = config.getInt("output", -1);
        Set<Integer> used = new HashSet<>();
        for (int slot : inputs) reserve(used, slot);
        reserve(used, output);
        for (String button : BUTTONS) {
            reserve(used, slot(button));
            validateItem(config.getConfigurationSection("buttons." + button));
        }
        validateItem(config.getConfigurationSection("background"));
        var decorations = config.getConfigurationSection("decorations");
        if (decorations != null) for (String id : decorations.getKeys(false)) {
            var entry = decorations.getConfigurationSection(id);
            if (entry == null) throw new IllegalArgumentException("Invalid decoration: " + id);
            validateItem(entry);
            for (int slot : entry.getIntegerList("slots")) reserve(used, slot);
        }
    }

    private void reserve(Set<Integer> used, int slot) {
        if (slot < 0 || slot >= size || !used.add(slot))
            throw new IllegalArgumentException("Overlapping or out-of-range slot: " + slot);
    }

    private static void validateItem(ConfigurationSection section) {
        if(section!=null && (section.getString("material","").startsWith("nexo:") || section.contains("nexo-item") || section.contains("nexo"))) return;
        Material material = section == null ? null : Material.matchMaterial(section.getString("material", ""));
        if (material == null || material == Material.AIR || material == Material.CAVE_AIR || material == Material.VOID_AIR)
            throw new IllegalArgumentException("Each button/background/decoration needs a valid non-air material");
    }

    static WorkstationLayout load(MineTinker plugin) {
        File file = new File(plugin.getDataFolder(), "workstation.yml");
        if (!file.exists()) plugin.saveResource("workstation.yml", false);
        try {
            var config = new YamlConfiguration();
            config.load(file);cz.hxteascral.slimextra.presentation.CustomizationTokens.normalize(config);
            return new WorkstationLayout(config);
        } catch (Exception error) {
            // Refuse an unsafe layout rather than opening storage at different slots.
            throw new IllegalStateException("Invalid workstation.yml: " + error.getMessage(), error);
        }
    }

    int slot(String button) { return config.getInt("buttons." + button + ".slot", -1); }
    String title() { return title(null); }
    String title(Player player) { return text(config.getString("title", "{lang:Workstation.Name}"), player, Map.of()); }
    ItemStack item(String path, Player player, Map<String, String> values) {
        var section = Objects.requireNonNull(config.getConfigurationSection(path));
        String name = text(section.getString("name", " "), player, values);
        String[] lore = section.getStringList("lore").stream().map(line -> text(line, player, values)).toArray(String[]::new);
        Material material=Material.matchMaterial(section.getString("material","PAPER"));
        ItemStack stack = cz.hxteascral.slimextra.presentation.Presentation.customBase(section,new ItemStack(material==null?Material.PAPER:material));
        if (section.contains("nexo-item")) {
            try { stack = cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport.item(section.getString("nexo-item")); }
            catch (IllegalArgumentException unavailable) { /* Use the configured vanilla fallback. */ }
        }
        var meta = stack.getItemMeta();
        meta.displayName(cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport.component(name));
        meta.lore(Arrays.stream(lore).map(cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport::component).toList());
        stack.setItemMeta(meta);
        return stack;
    }
    ItemStack button(String name, Player player, Map<String, String> values) { return item("buttons." + name, player, values); }
    Map<Integer, ItemStack> decorations() { return decorations(null); }
    Map<Integer, ItemStack> decorations(Player player) {
        Map<Integer, ItemStack> result = new HashMap<>();
        var entries = config.getConfigurationSection("decorations");
        if (entries != null) for (String id : entries.getKeys(false))
            for (int slot : entries.getIntegerList(id + ".slots")) result.put(slot, item("decorations." + id, player, Map.of()));
        return result;
    }
    private static String text(String template, Player player, Map<String, String> values) {
        return renderText(template, key -> ModifierText.text(key, player), values);
    }
    static String renderText(String template, java.util.function.Function<String, String> translations, Map<String, String> values) {
        template=cz.hxteascral.slimextra.presentation.CustomizationTokens.legacy(template);
        var matcher = Pattern.compile("\\{lang:([^}]+)}").matcher(template);
        String result = matcher.replaceAll(match -> java.util.regex.Matcher.quoteReplacement(translations.apply(match.group(1))));
        for (var entry : values.entrySet()) result = result.replace("%" + entry.getKey() + "%", entry.getValue());
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', result);
    }
}
