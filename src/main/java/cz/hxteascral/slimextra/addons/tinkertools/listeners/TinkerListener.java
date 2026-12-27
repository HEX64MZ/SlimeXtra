package cz.hxteascral.slimextra.addons.tinkertools.listeners;

import com.google.common.base.Splitter;
import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.api.events.ModifierApplyEvent;
import cz.hxteascral.slimextra.addons.tinkertools.api.events.ModifierFailEvent;
import cz.hxteascral.slimextra.addons.tinkertools.api.events.ToolLevelUpEvent;
import cz.hxteascral.slimextra.addons.tinkertools.api.events.ToolUpgradeEvent;
import cz.hxteascral.slimextra.addons.tinkertools.data.Lists;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ConfigurationManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.jetbrains.annotations.NotNull;

import java.util.Random;

public class TinkerListener implements Listener {

	private static final ModManager modManager = ModManager.instance();

	@EventHandler
	public void onToolUpgrade(@NotNull final ToolUpgradeEvent event) {
		final Player player = event.getPlayer();
		final ItemStack tool = event.getTool();

		final FileConfiguration config = MineTinker.getPlugin().getConfig();

		if (event.isSuccessful()) {
			if (config.getBoolean("Sound.OnUpgrade")) {
				player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1.0F, 0.5F);
			}

			ChatWriter.sendActionBar(player,
					LanguageManager.getString("TinkerListener.ToolUpgrade", player)
							.replace("%tool", ChatWriter.getDisplayName(tool) + ChatColor.WHITE)
							.replace("%type", ChatWriter.toCamel(Splitter.on('_')
									.splitToStream(tool.getType().toString()).findFirst().orElse(""))));
			ChatWriter.log(false, player.getDisplayName() + " upgraded " + ChatWriter.getDisplayName(tool)
					+ ChatColor.WHITE + " (" + tool.getType() + ") to " + tool.getType() + "!");
		} else {
			if (config.getBoolean("Sound.OnUpgrade")) {
				player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_BREAK, 1.0F, 0.5F);
			}
			ChatWriter.sendActionBar(player, LanguageManager.getString("Alert.ToolUpgradeFailure", player));
		}
	}

	@EventHandler
	public void onModifierApply(@NotNull final ModifierApplyEvent event) {
		final Player player = event.getPlayer();
		final ItemStack tool = event.getTool();
		final Modifier mod = event.getMod();

		if (MineTinker.getPlugin().getConfig().getBoolean("Sound.OnModding"))
			player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1.0F, 0.5F);

		ChatWriter.sendActionBar(player,
				LanguageManager.getString("TinkerListener.ModifierApply", player)
						.replace("%tool", ChatWriter.getDisplayName(tool) + ChatColor.WHITE)
						.replace("%mod", mod.getColor() + mod.getName(player) + ChatColor.WHITE)
						.replace("%slots", String.valueOf(event.getSlotsRemaining())));
		ChatWriter.log(false, player.getDisplayName() + " modded " + ChatWriter.getDisplayName(tool)
				+ ChatColor.GRAY + " (" + tool.getType() + ") with " + mod.getColor() + mod.getName()
				+ ChatColor.GRAY + " " + modManager.getModLevel(tool, mod) + "!");
	}

	@EventHandler
	public void onModifierFail(@NotNull final ModifierFailEvent event) {
		final Player player = event.getPlayer();
		final ItemStack tool = event.getTool();
		final Modifier mod = event.getMod();

		if (MineTinker.getPlugin().getConfig().getBoolean("Sound.OnFail"))
			player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_BREAK, 1.0F, 0.5F);
		if (event.isCommand()) return;

		ChatWriter.sendActionBar(player,
				LanguageManager.getString("TinkerListener.ModifierFail", player)
						.replace("%mod", mod.getColor() + mod.getName(player) + ChatColor.WHITE)
						.replace("%tool", ChatWriter.getDisplayName(tool) + ChatColor.WHITE)
						.replace("%cause", event.getFailCause().toString(player)));
		ChatWriter.log(false, player.getDisplayName() + " failed to apply " + mod.getColor()
				+ mod.getName() + ChatColor.GRAY + " " + (modManager.getModLevel(tool, mod) + 1) + " on "
				+ ChatWriter.getDisplayName(tool) + ChatColor.GRAY + " (" + tool.getType() + ") ("
				+ event.getFailCause().toString() + ")");
	}

	@EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
	public void onToolLevelUp(@NotNull final ToolLevelUpEvent event) {
		final Player player = event.getPlayer();
		final ItemStack tool = event.getTool();

		final FileConfiguration config = ConfigurationManager.getConfig("config.yml");

		if (player != null) {
			if (config.getBoolean("LevelUpEvents.enabled")) {
				final Random rand = new Random();

				if (config.getBoolean("LevelUpEvents.DurabilityRepair.enabled")) {
					final int n = rand.nextInt(100);

					if (n <= config.getInt("LevelUpEvents.DurabilityRepair.percentage")) {
						if (tool.getItemMeta() instanceof final Damageable dam) {
							dam.setDamage(0);
							tool.setItemMeta(dam);
						}
					}
				}

				if (config.getBoolean("LevelUpEvents.DropLoot.enabled")) {
					final int n = rand.nextInt(100);

					if (n <= config.getInt("LevelUpEvents.DropLoot.percentage")) {
						final int index = rand.nextInt(Lists.DROPLOOT.size());
						final Material m = Material.getMaterial(Lists.DROPLOOT.get(index));

						if (m != null) {
							int max = config.getInt("LevelUpEvents.DropLoot.maximumDrop");
							int min = config.getInt("LevelUpEvents.DropLoot.minimumDrop");
							int amount = 0;

							if (max == min) {
								amount = min;
							} else if (max < min) { //if the user has configured the options wrongly
								config.set("LevelUpEvents.DropLoot.maximumDrop", min);
								config.set("LevelUpEvents.DropLoot.minimumDrop", max);
								ConfigurationManager.saveConfig(config);

								int temp = min;
								min = max;
								max = temp;
							}

							if (amount == 0 && max - min > 0) {
								amount = rand.nextInt(max - min) + min;
							}

							final ItemStack drop = new ItemStack(m, amount);

							if (!player.getInventory().addItem(drop).isEmpty()) { //adds items to (full) inventory
								player.getWorld().dropItem(player.getLocation(), drop); //drops item when inventory is full
							} // no else as it gets added in if
						}
					}
				}

				if (config.getBoolean("LevelUpEvents.DropXP.enabled")) {
					final int n = rand.nextInt(100);

					if (n <= config.getInt("LevelUpEvents.DropXP.percentage")) {
						final ExperienceOrb orb = player.getWorld().spawn(player.getLocation(), ExperienceOrb.class);
						orb.setExperience(config.getInt("LevelUpEvents.DropXP.amount"));
					}
				}
			}

			if (config.getBoolean("Sound.OnLevelUp")) {
				player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0F, 0.5F);
			}

			final String toolName = ChatWriter.getDisplayName(tool);
			final String level = String.valueOf(modManager.getLevel(tool));
			final FileConfiguration messageConfig = MineTinker.getPlugin().getConfig();
			final String chat = messageConfig.getString("LevelUpMessages.Chat", "");
			if (!chat.isBlank()) {
				player.sendMessage(ChatWriter.addColors(chat).replace("%level", level).replace("%tool", toolName));
			}
			if (messageConfig.getBoolean("LevelUpMessages.ActionBarEnabled", true)) {
				final String template = messageConfig.getString("LevelUpMessages.ActionBar", "");
				final String actionBar = template.isBlank()
						? LanguageManager.getString("TinkerListener.ToolLevelUp", player)
						: ChatWriter.addColors(template);
				ChatWriter.sendActionBar(player, actionBar.replace("%level", level).replace("%tool", toolName));
			}
			ChatWriter.log(false, player.getDisplayName() + " leveled up " + toolName + ChatColor.WHITE + " (" + tool.getType() + ")!");
		}

		event.setNewSlots(event.getNewSlots() + config.getInt("AddModifierSlotsPerLevel"));
	}
}
