package cz.hxteascral.slimextra.addons.tinkertools.commands.subs;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import cz.hxteascral.slimextra.addons.tinkertools.data.GUIs;
import cz.hxteascral.slimextra.addons.tinkertools.data.Lists;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ConfigurationManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.MaxLevelBroadcast;
import cz.hxteascral.slimextra.addons.tinkertools.utils.Updater;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class ReloadCommand implements SubCommand {
	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull String[] args) {
        return reload(sender, false);
    }

    public boolean reload(@NotNull CommandSender sender, boolean quiet) {
		Player player = null;

		if (sender instanceof Player) {
			player = (Player) sender;
		}

		MineTinker.getPlugin().reloadConfig();
		MaxLevelBroadcast.reload();
        MineTinker.getPlugin().host().presentation().load();
		ChatWriter.reload();
		ConfigurationManager.reload();
		Lists.reload();

		LanguageManager.reload();
        cz.hxteascral.slimextra.addons.tinkertools.admin.MenuMessages.reload();

		modManager.reload();

		GUIs.reload();

		if (!quiet) ChatWriter.sendMessage(sender, ChatColor.WHITE,
				LanguageManager.getString("Commands.Reload.Finish", player)
						+ "\n&#aebaca  ↳ &#c0cad8" + LanguageManager.getString("Commands.Reload.Note1", player));

		if (MineTinker.getPlugin().getConfig().getBoolean("CheckForUpdates")) {
			Bukkit.getScheduler().runTaskLaterAsynchronously(MineTinker.getPlugin(), (Runnable) Updater::checkForUpdate, 20);
		}
		return true;
	}

	@Override
	public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
		return null;
	}

	@Override
	public @NotNull String getName() {
		return "reload";
	}

	@Override
	public @NotNull List<String> getAliases(boolean withName) {
		ArrayList<String> aliases = new ArrayList<>();
		if (withName) aliases.add(getName());
		aliases.add("r");
		return aliases;
	}

	@Override
	public @NotNull String getPermission() {
		return "slimextra.tinkertools.admin";
	}

	@Override
	public @NotNull String syntax() {
		return "/tt reload";
	}
}
