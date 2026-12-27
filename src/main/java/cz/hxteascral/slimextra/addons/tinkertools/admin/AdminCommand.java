package cz.hxteascral.slimextra.addons.tinkertools.admin;

import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import java.util.List;

public final class AdminCommand implements SubCommand {
    public boolean onCommand(CommandSender sender, String[] args) {
        if (sender instanceof Player player) AdminMenu.open(player);
        return true;
    }
    public List<String> onTabComplete(CommandSender sender, String[] args) { return List.of(); }
    public String getName() { return "admin"; }
    public List<String> getAliases(boolean withName) { return withName ? List.of("admin") : List.of(); }
    public String getPermission() { return "slimextra.tinkertools.admin"; }
    public String syntax() { return "/tt admin"; }
}
