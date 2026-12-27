package me.elie.slimefuntools;

import cz.hxteascral.slimextra.core.AddonModule;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import java.io.File;
import java.io.IOException;
import java.util.List;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;

/** Entry point for the original tool classes, hosted by SlimeXtra's utools module. */
public final class SlimefunToolsPlugin extends AddonModule {
    private PluginSettings settings;
    private FileConfiguration loadedConfig;

    @Override
    public void onEnable() {
        if (getServer().getPluginManager().getPlugin("SlimefunTools") != null) {
            throw new IllegalStateException("Remove the standalone SlimefunTools JAR before enabling utools.");
        }
        PluginSettings config = settings();
        HdbHook heads = new HdbHook(getLogger());
        ItemStack icon = new ItemStack(Material.IRON_AXE);
        icon.editMeta(meta -> meta.setDisplayName(config.groupName));
        ItemGroup group = new ItemGroup(new NamespacedKey(this, "tools"), icon);

        register(new SkullRemover(this, group, stack("SKULL_REMOVER", config.skull, false, Map.of()), heads, false));
        register(new GlassRemover(this, group, stack("GLASS_REMOVER", config.glass, false, Map.of()), false));
        register(new BuildersTool(this, group, stack("BUILDERS_TOOL", config.builder, false, Map.of()), false));
        register(new SkullRemover(this, group, stack("ADMIN_SKULL_REMOVER", config.adminSkull, true, Map.of()), heads, true));
        register(new GlassRemover(this, group, stack("ADMIN_GLASS_REMOVER", config.adminGlass, true, Map.of()), true));
        register(new BuildersTool(this, group, stack("ADMIN_BUILDERS_TOOL", config.adminBuilder, true, Map.of()), true));
        for (int tier = 1; tier <= 3; tier++) {
            int index = tier - 1;
            var tokens = Map.of("autosell", config.autosellOffText, "size", Integer.toString(config.farmerSize[index]));
            register(new FarmersTool(this, group, stack("FARMERS_TOOL_" + tier, config.farmer[index], false, tokens), tier));
        }
        for (int tier = 1; tier <= 2; tier++) {
            int index = tier - 1;
            var tokens = Map.of("multiplier", SellTool.formatMultiplier(config.sellMultiplier[index]));
            register(new SellTool(this, group, stack("SELL_TOOL_" + tier, config.sell[index], false, tokens), tier));
        }
        getCommand("utools").setExecutor(this);
        getCommand("utools").setTabCompleter(this);
    }

    private void register(SFTool tool) {
        tool.register(this);
        tool.setHidden(true);
        getServer().getPluginManager().registerEvents(tool, this);
    }

    private SlimefunItemStack stack(String id, ToolSettings tool, boolean unlimited, Map<String, String> tokens) {
        var replacements = new HashMap<>(tokens);
        replacements.put("uses", unlimited ? settings.unlimitedText : Integer.toString(tool.maxUses()));
        return new SlimefunItemStack(id, tool.material(), tool.name(), meta -> tool.applyMeta(meta, replacements));
    }

    PluginSettings settings() {
        FileConfiguration current = getConfig();
        if (loadedConfig != current) {
            settings = new PluginSettings(current);
            loadedConfig = current;
            for (ToolSettings tool : settings.allTools()) {
                if (tool.invalidMaterial() != null) {
                    getLogger().warning("Invalid utools material " + tool.invalidMaterial() + " for " + tool.name() + "; using " + tool.material());
                }
            }
        }
        return settings;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) {
            cz.hxteascral.slimextra.presentation.Presentation.header(sender, "Utility tools", "commands");
            cz.hxteascral.slimextra.presentation.Presentation.command(sender, "/sfe utools reload", "Reload utility tool settings");
            return true;
        }
        try {
            // Validate before replacing the active settings. Bukkit's convenience loader
            // otherwise treats malformed YAML as an empty configuration.
            new YamlConfiguration().load(new File(getDataFolder(), "config.yml"));
            reloadConfig();
            settings();
            cz.hxteascral.slimextra.presentation.Presentation.chat(sender, "core", "chat.utools", "{prefix}{arg_0}", settings.msgReloaded);
        } catch (IOException | InvalidConfigurationException error) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(sender, "core", "chat.utools-failed", "{prefix}{arg_0}", net.kyori.adventure.text.Component.text(String.valueOf(error.getMessage())));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return args.length == 1 && "reload".startsWith(args[0].toLowerCase(java.util.Locale.ROOT))
            ? List.of("reload") : List.of();
    }
}
