package cz.hxteascral.slimextra.addons.tinkertools.commands.subs;

import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import cz.hxteascral.slimextra.addons.tinkertools.commands.CommandManager;
import cz.hxteascral.slimextra.addons.tinkertools.data.Lists;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Syntax of /tt convert:
 * /tt convert [name]
 * <p>
 * Legend:
 * { }: not necessary
 * [ ]: necessary
 */
public class NameCommand implements SubCommand {

	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull String[] args) {
		if (args.length < 1) {
			CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.InvalidArguments", sender));
			return true;
		}

		if (!(sender instanceof Player player)) {
			CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.PlayerMissing", sender));
			return true;
		}

		ItemStack tool = player.getInventory().getItemInMainHand();

		if (modManager.isToolViable(tool) || modManager.isArmorViable(tool)) {
			StringBuilder name = new StringBuilder();

			for (int i = 1; i < args.length; i++) {
				name.append(" ").append(args[i].replace('&', '§'));
			}

			//Test given Name with Blacklist
			String name_ = ChatWriter.addColors(name.substring(1));
			for (String pattern : Lists.NAME_COMMAND_BLACKLIST) {
				if (Pattern.compile(pattern).matcher(name_).find()) {
					CommandManager.sendError(sender,
							LanguageManager.getString("Commands.Failure.Cause.NameNotAllowed", sender));
					return true;
				}
			}

			ItemMeta meta = tool.getItemMeta();

			if (meta != null) {
				meta.setDisplayName(name_);
				tool.setItemMeta(meta);
			}
		} else {
			CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.InvalidItem", sender));
		}
		return true;
	}

	@Override
	public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
		return new ArrayList<>();
	}


	@Override
	public @NotNull String getName() {
		return "name";
	}

	@Override
	public @NotNull List<String> getAliases(boolean withName) {
		ArrayList<String> aliases = new ArrayList<>();
		if (withName) aliases.add(getName());
		aliases.add("n");
		return aliases;
	}

	@Override
	public @NotNull String getPermission() {
		return "slimextra.tinkertools.use";
	}

	@Override
	public @NotNull String syntax() {
		return "/tt name [Name] ...";
	}
}
