package cz.hxteascral.slimextra.addons.tinkertools.commands.subs;

import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import cz.hxteascral.slimextra.addons.tinkertools.commands.CommandManager;
import cz.hxteascral.slimextra.addons.tinkertools.data.ToolProgression;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.stream.IntStream;

/** Admin leveling of the held item using the same rewards as gameplay. */
public class SetLevelCommand implements SubCommand {
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.PlayerOnlyCommand", sender));
            return true;
        }
        if (args.length != 2) {
            CommandManager.sendError(sender, "Usage: /tt setlevel <1-" + ToolProgression.MAX_LEVEL + ">");
            return true;
        }
        int target;
        try {
            target = Integer.parseInt(args[1]);
        } catch (NumberFormatException exception) {
            CommandManager.sendError(sender, "Level must be a whole number from 1 to " + ToolProgression.MAX_LEVEL + ".");
            return true;
        }
        if (target < 1 || target > ToolProgression.MAX_LEVEL) {
            CommandManager.sendError(sender, "Level must be between 1 and " + ToolProgression.MAX_LEVEL + ".");
            return true;
        }
        ItemStack tool = player.getInventory().getItemInMainHand();
        if ((!modManager.isToolViable(tool) && !modManager.isArmorViable(tool))
                || modManager.getLevel(tool) < 1 || modManager.getExp(tool) < 0) {
            CommandManager.sendError(sender, LanguageManager.getString("Commands.Failure.Cause.InvalidItem", sender));
            return true;
        }
        int previous = modManager.getLevel(tool);
        modManager.setLevelWithRewards(player, tool, target);
        player.getInventory().setItemInMainHand(tool);
        cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"tinkertools","chat.setlevelcommand-48","{arg_0}Tool level set to {arg_1}. {arg_2}Tool XP reset to 0.",ChatColor.GREEN,target,(target > previous ? "Normal rewards granted for each gained level. " : "Existing upgrades preserved. "));
        return true;
    }

    @Override
    public @NotNull List<String> onTabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
        return args.length == 2 ? IntStream.rangeClosed(1, ToolProgression.MAX_LEVEL).mapToObj(String::valueOf).toList() : List.of();
    }

    @Override public @NotNull String getName() { return "setlevel"; }
    @Override public @NotNull List<String> getAliases(boolean withName) { return withName ? List.of(getName()) : List.of(); }
    @Override public @NotNull String getPermission() { return "slimextra.tinkertools.admin"; }
    @Override public @NotNull String syntax() { return "/tt setlevel <1-" + ToolProgression.MAX_LEVEL + ">"; }
}
