package cz.hxteascral.slimextra.addons.tinkertools.commands.subs;

import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import cz.hxteascral.slimextra.addons.tinkertools.commands.CommandManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.playerconfig.PlayerConfigurationManager;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class PlayerConfigurationCommand implements SubCommand {
	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull String[] args) {
		if (!(sender instanceof Player player)) {
			CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.PlayerMissing", sender));
			return true;
		}

		PlayerConfigurationManager.getInstance().getPlayerConfigGUI(player).show(player);
		return true;
	}

	@Override
	public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
		return null;
	}

	@Override
	public @NotNull String getName() {
		return "playerconfiguration";
	}

	@Override
	public @NotNull List<String> getAliases(boolean withName) {
		ArrayList<String> aliases = new ArrayList<>();
		if (withName) aliases.add(getName());
		aliases.add("pc");
		return aliases;
	}

	@Override
	public @NotNull String getPermission() {
		return "slimextra.tinkertools.use";
	}

	@Override
	public @NotNull String syntax() {
		return "/tt playerconfiguration";
	}
}
