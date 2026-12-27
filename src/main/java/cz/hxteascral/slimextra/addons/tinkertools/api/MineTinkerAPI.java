package cz.hxteascral.slimextra.addons.tinkertools.api;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ConfigurationManager;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

/**
 * This class is the interface for customization of Modifiers
 * and other features of MineTinker.
 * The methods used in this API are mostly just wrappers around
 * other methods only with better documentation.
 * <p>
 * It is possible to mess with Modifiers outside this API with
 * MineTinker-Methods, but it is recommended to do everything
 * with this class.
 * <p>
 * This API is in a very unfinished state.
 *
 * @author Flo56958
 * @version 2020/07/05
 * @apiNote USE AT OWN RISK. MAY CHANGE WITH FUTURE UPDATES.
 * @see cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier
 * <p>
 * MineTinker-Events:
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.ModifierApplyEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.ModifierFailEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.MTBlockBreakEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.MTEntityDamageByEntityEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.MTEntityDamageEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.MTEntityDeathEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.MTPlayerInteractEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.MTProjectileHitEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.ToolLevelUpEvent
 * @see cz.hxteascral.slimextra.addons.tinkertools.api.events.ToolUpgradeEvent
 */
public class MineTinkerAPI {

	private static final ModManager modManager = ModManager.instance();
	private static MineTinkerAPI api;

	private MineTinkerAPI() {}

	public static MineTinkerAPI instance() {
		if (api == null)
			api = new MineTinkerAPI();

		return api;
	}

	public void registerModifier(final Modifier mod) {
		modManager.register(mod);
	}

	public void unregisterModifier(final Modifier mod) {
		modManager.unregister(mod);
	}

	/**
	 * Gets the specified Configuration
	 *
	 * @param folder the folder in the MineTinker-Data directory; empty string if in main directory
	 * @param name   the name of the file with extension
	 * @return the configuration
	 */
	public FileConfiguration getConfig(final String folder, final String name) {
		ConfigurationManager.loadConfig(folder, name);

		return ConfigurationManager.getConfig(name);
	}

	/**
	 * Saves the specified Configuration
	 *
	 * @param config the config you got through getConfig()
	 */
	public void saveConfig(final FileConfiguration config) {
		ConfigurationManager.saveConfig(config);
	}

	public Plugin getPlugin() {
		return MineTinker.getPlugin();
	}
}
