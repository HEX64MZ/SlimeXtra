package cz.hxteascral.slimextra.addons.headlimiter;

import cz.hxteascral.slimextra.addons.headlimiter.blocklimiter.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.*;
import java.lang.reflect.Method;
import java.util.Objects;

public final class HeadLimiter extends cz.hxteascral.slimextra.core.AddonModule {
    private BlockLimiter limiter;
    private YamlConfiguration settings;
    private Method townyInstance, townyWilderness;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            limiter = new BlockLimiter(new StorageReader());
            reloadLimits();
        } catch (Exception e) {
            getLogger().log(java.util.logging.Level.SEVERE, "HeadLimiter could not load. Fix the configuration/storage API before enabling it.", e);
            throw new IllegalStateException("Addon initialization failed");
        }
        CountCommand command = new CountCommand(this);
        Objects.requireNonNull(getCommand("headlimiter")).setExecutor(command);
        getCommand("headlimiter").setTabCompleter(command);
        getServer().getPluginManager().registerEvents(new BlockListener(this), this);

    }

    public void reloadLimits() throws IOException, InvalidConfigurationException, ReflectiveOperationException {
        YamlConfiguration replacement = new YamlConfiguration();
        replacement.load(new File(getDataFolder(), "config.yml"));cz.hxteascral.slimextra.presentation.CustomizationTokens.normalize(replacement);
        try (Reader defaults = new InputStreamReader(Objects.requireNonNull(getResource("config.yml")), java.nio.charset.StandardCharsets.UTF_8)) {
            YamlConfiguration bundled = cz.hxteascral.slimextra.presentation.CustomizationTokens.load(defaults);
            // Only add message defaults: an intentionally missing block-limits section means no limits.
            for (String key : bundled.getConfigurationSection("messages").getKeys(false))
                if (!replacement.contains("messages." + key)) replacement.set("messages." + key, bundled.get("messages." + key));
        }
        Method newInstance = null, newWilderness = null;
        if (replacement.getBoolean("block-wilderness-cargo", false) && getServer().getPluginManager().isPluginEnabled("Towny")) {
            Class<?> api = Class.forName("com.palmergames.bukkit.towny.TownyAPI");
            newInstance = api.getMethod("getInstance");
            newWilderness = api.getMethod("isWilderness", Block.class);
        }
        limiter.load(replacement, getLogger()::warning);
        settings = replacement;
        townyInstance = newInstance;
        townyWilderness = newWilderness;
        for (String key : new String[]{"amount", "permission", "permissions", "thread-pool-size", "auto-update"})
            if (replacement.contains(key)) getLogger().warning("Obsolete option '" + key + "' is ignored. Use block-limits; custom builds do not auto-update.");
        if (replacement.getBoolean("block-wilderness-cargo", false) && townyWilderness == null)
            getLogger().warning("block-wilderness-cargo is enabled but Towny is unavailable; wilderness protection requires Towny.");
    }

    public boolean isWildernessRestricted(Block block) {
        if (townyWilderness == null) return false;
        try { return (boolean) townyWilderness.invoke(townyInstance.invoke(null), block); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("Cannot check Towny wilderness", e); }
    }
    public BlockLimiter getBlockLimiter() { return limiter; }
    public String message(String key) { return settings.getString("messages." + key, key); }
}
