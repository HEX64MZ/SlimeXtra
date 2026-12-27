package cz.hxteascral.slimextra.addons.tinkertools.commands.subs;

import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import cz.hxteascral.slimextra.addons.tinkertools.data.GUIs;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Syntax of /tt modifiers:
 * /tt modifiers {-t}
 * -t will paste information in the chat instead of using the GUI
 * <p>
 * Legend:
 * { }: not necessary
 * [ ]: necessary
 */
public class ModifierListCommand implements SubCommand {
	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull String[] args) {
		if (sender instanceof Player) {
			if (!(args.length >= 2 && args[1].equalsIgnoreCase("-t"))) {
				GUIs.getModGUI((Player) sender).show((Player) sender);
				return true;
			}
		}

		ChatWriter.sendMessage(sender, ChatColor.GOLD, LanguageManager.getString("Commands.ModList", sender));

		for (Modifier m : modManager.getAllowedMods()) {
			ChatWriter.sendLine(sender, m.getColor() + m.getName(sender instanceof Player player ? player : null)
																		+ ChatColor.WHITE + ": " + m.getDescription(sender instanceof Player player ? player : null));
		}
		return true;
	}

	@Override
	public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
		List<String> result = new ArrayList<>();
		if (args.length == 2) {
			result.add("-t");
		}
		return result;
	}

	@Override
	public @NotNull String getName() {
		return "modifiers";
	}

	@Override
	public @NotNull List<String> getAliases(boolean withName) {
		ArrayList<String> aliases = new ArrayList<>();
		if (withName) aliases.add(getName());
		aliases.add("mods");
		return aliases;
	}

	@Override
	public @NotNull String getPermission() {
		return "slimextra.tinkertools.use";
	}

	@Override
	public @NotNull String syntax() {
		return "/tt modifiers {-t}";
	}
}
