package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Direct shortcuts to the same survival guide categories used by the Slimefun guide. */
final class TinkerGuideCommand implements TabExecutor {
    private final SlimefunIntegration integration;
    private final TabExecutor commands;

    TinkerGuideCommand(SlimefunIntegration integration) {
        this(integration, new cz.hxteascral.slimextra.addons.tinkertools.commands.CommandManager());
    }

    TinkerGuideCommand(SlimefunIntegration integration, TabExecutor commands) {
        this.integration = integration;
        this.commands = commands;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length > 0 && ModifierCategory.fromCommand(args[0]) == null)
            return commands.onCommand(sender, command, label, args);
        if (!sender.hasPermission("slimextra.tinkertools.use")) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"tinkertools","chat.tinkerguidecommand-34","{arg_0}{arg_1}",ChatColor.RED,cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager.getString("Slimefun.Messages.NoPermission", sender));
            return true;
        }
        if (!(sender instanceof Player player)) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"tinkertools","chat.tinkerguidecommand-38","{arg_0}",cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager.getString("Slimefun.Messages.PlayerOnly", sender));
            return true;
        }
        if (args.length == 0) {
            integration.openModifierGuide(player, null);
            return true;
        }
        ModifierCategory category = ModifierCategory.fromCommand(args[0]);
        if (args.length != 1 || category == null) {
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.tinkerguidecommand-47","{arg_0}{arg_1} /{arg_2} [{arg_3}]",ChatColor.YELLOW,ModifierText.text("Messages.Usage", player),label,String.join("|", suggestions("")));
            return true;
        }
        integration.openModifierGuide(player, category);
        return true;
    }

    static List<String> suggestions(String prefix) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        return Arrays.stream(ModifierCategory.values()).map(ModifierCategory::commandName)
            .filter(name -> name.startsWith(normalized)).toList();
    }

    @Override
    public @NotNull List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                               @NotNull String alias, @NotNull String[] args) {
        var result = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        List<String> commandSuggestions = commands.onTabComplete(sender, command, alias, args);
        if (commandSuggestions != null) result.addAll(commandSuggestions);
        if (sender instanceof Player && sender.hasPermission("slimextra.tinkertools.use") && args.length == 1)
            result.addAll(suggestions(args[0]));
        return List.copyOf(result);
    }
}
