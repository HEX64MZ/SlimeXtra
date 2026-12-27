package cz.hxteascral.slimextra.addons.tinkertools.commands.subs;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.Updater;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Syntax of /tt checkupdate:
 * /tt checkupdate
 * <p>
 * Legend:
 * { }: not necessary
 * [ ]: necessary
 */
public class CheckUpdateCommand implements SubCommand {
	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull String[] args) {
		Player player = null;
		if (sender instanceof Player) {
			player = (Player) sender;
		}
		if (MineTinker.getPlugin().getConfig().getBoolean("CheckForUpdates")) {
			ChatWriter.sendMessage(sender, ChatColor.WHITE,
					LanguageManager.getString("Commands.CheckUpdate.Start", player));

			new BukkitRunnable() {
				@Override
				public void run() {
					Updater.checkForUpdate(sender);
				}
			}.runTaskLater(MineTinker.getPlugin(), 20);
		} else {
			ChatWriter.sendMessage(sender, ChatColor.RED,
					LanguageManager.getString("Commands.CheckUpdate.Disabled", player));
		}
		return true;
	}

	@Override
	public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
		return null;
	}

	@Override
	public @NotNull String getName() {
		return "checkupdate";
	}

	@Override
	public @NotNull List<String> getAliases(boolean withName) {
		ArrayList<String> aliases = new ArrayList<>();
		if (withName) aliases.add(getName());
		aliases.add("cu");
		return aliases;
	}

	@Override
	public @NotNull String getPermission() {
		return "slimextra.tinkertools.admin";
	}

	@Override
	public @NotNull String syntax() {
		return "/tt checkupdate";
	}
}
