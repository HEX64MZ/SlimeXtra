package cz.hxteascral.slimextra.addons.headlimiter;

import cz.hxteascral.slimextra.addons.headlimiter.blocklimiter.Group;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.logging.Level;

public final class CountCommand implements TabExecutor {
    private final HeadLimiter plugin;
    public CountCommand(HeadLimiter plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!cz.hxteascral.slimextra.SlimeXtra.allowed(sender,"slimextra.headlimiter.admin")) cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-16","{arg_0}",TextFormatting.format(plugin.message("no-permission")));
            else try {
                plugin.reloadLimits();
                cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-19","{arg_0}",TextFormatting.format(plugin.message("reloaded")));
            } catch (Exception e) {
                cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-21","{arg_0}",TextFormatting.format(plugin.message("reload-failed")));
                plugin.getLogger().log(Level.SEVERE, "Reload failed; previous settings retained", e);
            }
        } else if (args.length == 1 && args[0].equalsIgnoreCase("count")) {
            if (!(sender instanceof Player player)) { cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-25","{arg_0}",TextFormatting.format(plugin.message("players-only"))); return true; }
            var limiter = plugin.getBlockLimiter();
            if (limiter.getGroups().isEmpty()) {
                cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-28","{arg_0}",TextFormatting.format(plugin.message("count-header")));
                cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-29","{arg_0}",TextFormatting.format(plugin.message("no-groups")));
                return true;
            }
            try {
                var counts = limiter.count(player.getChunk(), null);
                cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-34","{arg_0}",TextFormatting.format(plugin.message("count-header")));
                for (Group group : limiter.getGroups()) {
                    int limit = group.getPermissibleAmount(player);
                    String effective = limiter.canBypass(player) ? plugin.message("bypassed") : limit == -1 ? plugin.message("unlimited") : String.valueOf(limit);
                    cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-38","{arg_0}",TextFormatting.format(plugin.message("count-line").replace("{group}", group.getDisplayName())
                        .replace("{count}", String.valueOf(group.count(counts))).replace("{limit}", effective)));
                }
            } catch (RuntimeException e) {
                cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"headlimiter","chat.countcommand-42","{arg_0}",TextFormatting.format(plugin.message("storage-error")));
                plugin.getLogger().log(Level.SEVERE, "Cannot count chunk", e);
            }
        } else {
            cz.hxteascral.slimextra.presentation.Presentation.header(sender,"Head Limiter","block limits per chunk");
            cz.hxteascral.slimextra.presentation.Presentation.command(sender,"/sfe headlimiter count",cz.hxteascral.slimextra.presentation.Presentation.resolve("headlimiter","chat.countcommand-46","Show the block limits in your chunk"));
            if (cz.hxteascral.slimextra.SlimeXtra.allowed(sender,"slimextra.headlimiter.admin")) cz.hxteascral.slimextra.presentation.Presentation.command(sender,"/sfe headlimiter reload",cz.hxteascral.slimextra.presentation.Presentation.resolve("headlimiter","chat.countcommand-47","Reload limits and messages"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        List<String> options = new ArrayList<>(List.of("count"));
        if (cz.hxteascral.slimextra.SlimeXtra.allowed(sender,"slimextra.headlimiter.admin")) options.add("reload");
        return options.stream().filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
