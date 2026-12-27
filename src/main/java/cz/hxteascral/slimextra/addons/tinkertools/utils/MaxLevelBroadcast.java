package cz.hxteascral.slimextra.addons.tinkertools.utils;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.data.ToolProgression;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Level;

/** Server-wide announcement when a TinkerTools item reaches its level cap. */
public final class MaxLevelBroadcast {
    private static final String CONFIG_FILE = "max-level-broadcast.yml";
    // Previews and unfinished workstation edits, compared by identity, must not be announced.
    private static final Set<ItemStack> UNCOMMITTED_ITEMS = Collections.newSetFromMap(new IdentityHashMap<>());
    private static String template = "";

    private MaxLevelBroadcast() {}

    public static void reload() {
        MineTinker plugin = MineTinker.getPlugin();
        File file = new File(plugin.getDataFolder(), CONFIG_FILE);
        YamlConfiguration config = new YamlConfiguration();
        try {
            if (!file.isFile()) plugin.saveResource(CONFIG_FILE, false);
            config.load(file);
            template = config.getBoolean("enabled", true) ? config.getString("message", "") : "";
        } catch (IOException | InvalidConfigurationException | IllegalStateException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not load max-level-broadcast.yml", failure);
        }
    }

    /** Runs an edit without announcing it; the caller announces once the item is really handed over. */
    public static <T> T defer(ItemStack item, Supplier<T> edit) {
        boolean added = UNCOMMITTED_ITEMS.add(item);
        try {
            return edit.get();
        } finally {
            if (added) UNCOMMITTED_ITEMS.remove(item);
        }
    }

    public static void announceIfReached(Player player, ItemStack item, int previousLevel) {
        if (template.isBlank() || player == null || previousLevel < 1 || previousLevel >= ToolProgression.MAX_LEVEL
            || UNCOMMITTED_ITEMS.contains(item) || ModManager.instance().getLevel(item) != ToolProgression.MAX_LEVEL) return;
        MineTinker plugin = MineTinker.getPlugin();
        String message = template;
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                message = PlaceholderAPI.setPlaceholders(player, message);
            } catch (RuntimeException | LinkageError failure) {
                plugin.getLogger().log(Level.WARNING, "Could not resolve PlaceholderAPI tokens in max-level-broadcast.yml", failure);
            }
        }
        try {
            Bukkit.getServer().broadcast(TextFormatting.component(
                message.replace("{player}", "<sfe_player>").replace("{item}", "<sfe_item>").replace("{level}", "<sfe_level>"),
                Placeholder.unparsed("sfe_player", player.getName()),
                Placeholder.component("sfe_item", item.effectiveName()),
                Placeholder.unparsed("sfe_level", Integer.toString(ToolProgression.MAX_LEVEL))));
        } catch (RuntimeException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not send the max-level broadcast", failure);
        }
    }
}
