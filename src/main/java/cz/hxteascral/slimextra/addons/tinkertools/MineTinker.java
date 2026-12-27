package cz.hxteascral.slimextra.addons.tinkertools;

import com.google.common.base.Splitter;
import com.google.common.collect.Iterables;
import cz.hxteascral.slimextra.addons.tinkertools.commands.CommandManager;
import cz.hxteascral.slimextra.addons.tinkertools.data.GUIs;
import cz.hxteascral.slimextra.addons.tinkertools.data.Lists;
import cz.hxteascral.slimextra.addons.tinkertools.listeners.*;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.types.*;
import cz.hxteascral.slimextra.addons.tinkertools.utils.*;
import cz.hxteascral.slimextra.addons.tinkertools.utils.playerconfig.GeneralPCOptions;
import cz.hxteascral.slimextra.addons.tinkertools.utils.playerconfig.PlayerConfigurationManager;


import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import java.util.Locale;
import java.io.IOException;
import org.bukkit.block.BlockFace;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class MineTinker extends cz.hxteascral.slimextra.core.AddonModule implements io.github.thebusybiscuit.slimefun4.api.SlimefunAddon {

	/** Preserve persistent IDs across the display name/data folder rename. */
	public static NamespacedKey key(String key) {
		return new NamespacedKey("minetinker", key.toLowerCase(Locale.ROOT));
	}

	@Override
	public String getBugTrackerURL() { return "https://github.com/Flo56958/MineTinker/issues"; }

	private static MineTinker plugin;

	@Contract(pure = true)
	public static MineTinker getPlugin() { // necessary to do getConfig() in other classes
		return plugin;
	}

	private void parseMCVersion() {
		try {
			final String version = Iterables.get(Splitter.on("MC: ").split(Bukkit.getVersion()), 1).replaceAll("\\)", "");
			final List<String> ver = Splitter.on('.').splitToList(version);

			int mayor = Integer.parseInt(ver.getFirst());
			ChatWriter.log(true, "Minecraft Mayor Version: " + mayor);

			int minor = Integer.parseInt(ver.get(1));
			ChatWriter.log(true, "Minecraft Minor Version: " + minor);
		} catch (Exception e) {
			e.printStackTrace();
			ChatWriter.logError("Could not parse the Minecraft Version! Running 1.21 feature set. " +
					"If you are running a higher Version, please report this as an error.");
		}
	}

	@Override
	public void onEnable() {
		plugin = this;
        // Legacy configuration/data imports are owned by SlimeXtra and are copy-only.

		ChatWriter.log(false, "Setting up internals...");
		loadConfig(); //load Main config
		cz.hxteascral.slimextra.addons.tinkertools.utils.MaxLevelBroadcast.reload();

		parseMCVersion();
		LanguageManager.reload(); //Load Language system

		ConfigurationManager.reload();

		PlayerConfigurationManager.getInstance().registerPlayerConfigInterface(GeneralPCOptions.INSTANCE);

		ModManager.instance();
		addCoreMods();

		ChatWriter.reload();


		ChatWriter.logInfo(LanguageManager.getString("StartUp.Commands"));





		Bukkit.getPluginManager().registerEvents(new AnvilListener(), this);
		Bukkit.getPluginManager().registerEvents(new ArmorListener(), this);
		cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport.registerReload();
		Bukkit.getPluginManager().registerEvents(new BlockListener(), this);
		Bukkit.getPluginManager().registerEvents(new cz.hxteascral.slimextra.addons.tinkertools.admin.AdminMenu(), this);
		Bukkit.getPluginManager().registerEvents(new CraftItemListener(), this);
		Bukkit.getPluginManager().registerEvents(new EntityListener(), this);
		Bukkit.getPluginManager().registerEvents(new ItemListener(), this);
		Bukkit.getPluginManager().registerEvents(new ItemLevelCapListener(), this);
		Bukkit.getPluginManager().registerEvents(new PlayerListener(), this);
		Bukkit.getPluginManager().registerEvents(new TinkerListener(), this);
		Bukkit.getPluginManager().registerEvents(new PlayerInfo(), this);
		Bukkit.getPluginManager().registerEvents(new EnchantingListener(), this);
		Bukkit.getPluginManager().registerEvents(new cz.hxteascral.slimextra.addons.tinkertools.slimefun.MachineEnchanting(), this);
		Bukkit.getPluginManager().registerEvents(new GrindstoneListener(), this);
		Bukkit.getPluginManager().registerEvents(new ActionBarListener(), this);
		Bukkit.getPluginManager().registerEvents(PlayerConfigurationManager.getInstance(), this);

		if (getConfig().getBoolean("ItemBehaviour.TrackStatistics", true))
			Bukkit.getPluginManager().registerEvents(new ItemStatisticsHandler(), this);

		ChatWriter.log(false, LanguageManager.getString("StartUp.Events"));



		AddSoftdependMods();
		cz.hxteascral.slimextra.addons.tinkertools.slimefun.SlimefunIntegration.initialize(this);

		ChatWriter.log(false, LanguageManager.getString("StartUp.GUIs"));
		GUIs.reload();

		ChatWriter.log(false, LanguageManager.getString("StartUp.StdLogging"));
		ChatWriter.log(true, LanguageManager.getString("StartUp.DebugLogging"));

		for (final Player current : Bukkit.getServer().getOnlinePlayers()) {
			Lists.BLOCKFACE.put(current, BlockFace.SELF);
		}

		if (getConfig().getBoolean("CheckForUpdates"))
			Bukkit.getScheduler().runTaskLaterAsynchronously(this, (@NotNull Runnable) Updater::checkForUpdate, 20);
	}

	private void addCoreMods() {
		final ModManager modManager = ModManager.instance();
		modManager.register(AutoSmelt.instance());
		modManager.register(Beheading.instance());
		modManager.register(Building.instance());
		modManager.register(Channeling.instance());
		modManager.register(Dense.instance());
		modManager.register(Directing.instance());
		modManager.register(Drilling.instance());
		modManager.register(Ender.instance());
		modManager.register(Experienced.instance());
		modManager.register(Explosive.instance());
		modManager.register(ExtraModifier.instance());
		modManager.register(Farming.instance());
		modManager.register(Fiery.instance());
		modManager.register(Glowing.instance());
		modManager.register(Haste.instance());
		modManager.register(Homing.instance());
		modManager.register(Infinity.instance());
		modManager.register(Knockback.instance());
		modManager.register(Lifesteal.instance());
		modManager.register(Luck.instance());
		modManager.register(Magical.instance());
		modManager.register(Melting.instance());
		modManager.register(MultiShot.instance());
		modManager.register(Mutating.instance());
		modManager.register(Nightseeker.instance());
		modManager.register(Phasing.instance());
		modManager.register(Photosynthesis.instance());
		modManager.register(Piercing.instance());
		modManager.register(Poisonous.instance());
		modManager.register(Power.instance());
		modManager.register(Propelling.instance());
		modManager.register(Reinforced.instance());
		modManager.register(SelfRepair.instance());
		modManager.register(Sharpness.instance());
		modManager.register(Shrouded.instance());
		modManager.register(Shulking.instance());
		modManager.register(SilkTouch.instance());
		modManager.register(Smite.instance());
		modManager.register(Soulbound.instance());
		modManager.register(SpidersBane.instance());
		modManager.register(Sunblazer.instance());
		modManager.register(Sweeping.instance());
		modManager.register(Timber.instance());
		modManager.register(Webbed.instance());
		modManager.register(WildHunt.instance());
		modManager.register(Withered.instance());
		modManager.register(Zealous.instance());
	}

	public void AddSoftdependMods() {
		GUIs.reload();
	}

	@Override
	public void onDisable() {
		ChatWriter.logInfo("Shutting down!");
		LanguageManager.cleanup(); //TODO: Replace with PluginDisableEvent
		PlayerConfigurationManager.getInstance().saveAllPlayerConfigs();
	}

	/**
	 * loads the main config of MineTinker
	 */
	private void loadConfig() {
		getConfig().options().copyDefaults(true);
		saveConfig();

		ChatWriter.log(false, "Main-Configuration loaded!");
	}
}
