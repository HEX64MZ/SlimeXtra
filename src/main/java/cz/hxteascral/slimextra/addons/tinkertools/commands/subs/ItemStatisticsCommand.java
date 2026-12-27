package cz.hxteascral.slimextra.addons.tinkertools.commands.subs;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import cz.hxteascral.slimextra.addons.tinkertools.api.gui.ButtonAction;
import cz.hxteascral.slimextra.addons.tinkertools.api.gui.GUI;
import cz.hxteascral.slimextra.addons.tinkertools.commands.ArgumentType;
import cz.hxteascral.slimextra.addons.tinkertools.commands.CommandManager;
import cz.hxteascral.slimextra.addons.tinkertools.data.GUIs;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ItemStatisticsHandler;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.block.BlockState;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class ItemStatisticsCommand implements SubCommand {
	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull String[] args) {
		Player player;
		if (args.length < 2) {
			if (!(sender instanceof Player)) {
				CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.PlayerMissing", sender));
				return true;
			}
			player = (Player) sender;
		} else {
			player = Bukkit.getPlayer(args[1]);
		}
		if (player == null) {
			CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.PlayerNotFound", sender)
					.replace("%p", args[1]));
			return true;
		}

		if (!player.equals(sender) && !sender.hasPermission("slimextra.tinkertools.admin")) {
			CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.NoPermission", sender));
			return true;
		}

		List<ItemStack> items = new ArrayList<>();
		for (ItemStack stack : player.getInventory().getContents()) {
			if (!modManager.isToolViable(stack) && !modManager.isArmorViable(stack)) continue;
			items.add(stack);
		}
		items.sort(Comparator.comparing(modManager::getExp)); //Sorting

		if (sender instanceof Player && MineTinker.getPlugin().getConfig().getBoolean("EnableLore", true)) { //GUI instead of Wall of Text through chat
			int amount = items.size();
			GUI gui = new GUI(MineTinker.getPlugin());
			Bukkit.getScheduler().runTaskLater(MineTinker.getPlugin(), gui::close, 5 * 60 * 20);
			GUI.Window window = gui.addWindow("itemstatisticscommand-1", Math.min(Math.max((int) Math.ceil(amount / 9.0), 1), 6), player.getDisplayName());
			for (int i = 0; i < amount; i++) {
				GUI.Window.Button button = window.addButton(i, items.get(i));
				GUI statisticGUI = ItemStatisticsHandler.getGUI(items.get(i));
				button.addAction(ClickType.LEFT, new ButtonAction.PAGE_GOTO(button, Objects.requireNonNull(statisticGUI.getWindow(0))));
				GUI.Window.Button backButton = statisticGUI.getWindow(0).addButton(8, GUIs.backStack);
				backButton.addAction(ClickType.LEFT, new ButtonAction.PAGE_GOTO(backButton, window));
			}
			gui.show((Player) sender);
		} else {
			for (final ItemStack stack : items) {
				ChatWriter.sendMessage(sender, ChatColor.WHITE, LanguageManager.getString("Commands.ItemStatistics.Head", sender)
						.replaceFirst("%toolname", ChatWriter.getDisplayName(stack) + ChatColor.WHITE
								+ " (" + stack.getType() + ")"));
				ChatWriter.sendLine(sender, LanguageManager.getString("Commands.ItemStatistics.Level", sender)
						.replaceFirst("%level", String.valueOf(modManager.getLevel(stack))));
				ChatWriter.sendLine(sender, LanguageManager.getString("Commands.ItemStatistics.Exp", sender)
						.replaceFirst("%current", String.valueOf(modManager.getExp(stack)))
						.replaceFirst("%nextlevel", String.valueOf(modManager.getNextLevelReq(modManager.getLevel(stack)))));
				ChatWriter.sendLine(sender, LanguageManager.getString("Commands.ItemStatistics.FreeSlots", sender)
						.replaceFirst("%slots", String.valueOf(modManager.getFreeSlots(stack))));
				ChatWriter.sendLine(sender, LanguageManager.getString("Commands.ItemStatistics.Modifiers", sender));

				for (final Modifier mod : modManager.getAllowedMods()) {
					if (modManager.hasMod(stack, mod)) {
						ChatWriter.sendLine(sender, mod.getColor() + mod.getName() + ChatColor.WHITE
								+ " " + modManager.getModLevel(stack, mod));
					}
				}
			}
		}
		return true;
	}

	@Override
	public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
		List<String> result = new ArrayList<>();
		if (args.length == 2 && sender.hasPermission("slimextra.tinkertools.admin")) {
			for (Player player : Bukkit.getOnlinePlayers()) {
				result.add(player.getName());
			}
			result.add("@a");
			result.add("@r");

			if (sender instanceof Entity || sender instanceof BlockState) {
				result.add("@aw");
				result.add("@p");
				result.add("@rw");
			}
		}
		return result;
	}

	@Override
	public @NotNull String getName() {
		return "itemstatistics";
	}

	@Override
	public @NotNull List<String> getAliases(boolean withName) {
		ArrayList<String> aliases = new ArrayList<>();
		if (withName) aliases.add(getName());
		aliases.add("is");
		aliases.add("itemstats");
		return aliases;
	}

	@Override
	public @NotNull String getPermission() {
		return "slimextra.tinkertools.use";
	}

	@Override
	public @NotNull Map<Integer, List<ArgumentType>> getArgumentsToParse() {
		Map<Integer, List<ArgumentType>> argumentsToParse = new HashMap<>();
		argumentsToParse.put(1, Collections.singletonList(ArgumentType.PLAYER));
		return argumentsToParse;
	}

	@Override
	public @NotNull String syntax() {
		return "/tt itemstatistics";
	}
}
