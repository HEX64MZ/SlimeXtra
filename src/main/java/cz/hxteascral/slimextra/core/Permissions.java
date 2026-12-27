package cz.hxteascral.slimextra.core;

import java.util.Set;

/** Resolve old names in custom menu configuration, without importing external permission grants. */
public final class Permissions {
    private Permissions() {}

    private static final Set<String> TINKER_ADMIN_COMMANDS = Set.of(
        "addexp", "setlevel", "addmod", "removemod", "give", "givemodifieritem",
        "convert", "checkupdate", "editconfig", "editconfigbroadcast", "reload", "itemstatisticsother", "*");
    private static final Set<String> TINKER_PLAYER_COMMANDS = Set.of(
        "main", "guide", "help", "info", "itemstatistics", "modifiers", "name", "playerconfiguration");
    private static final Set<String> ADMIN_TOOLS_ACTIONS = Set.of(
        "cheat", "timings", "androids", "teleport", "players", "items", "items.disable", "items.enable", "reload", "console");

    public static String canonical(String permission) {
        if (permission == null || permission.isBlank()) return permission;
        if (permission.equals("slimextra.tinkertools.modifiers.ender.prohibittp"))
            return "slimextra.tinkertools.prevent-ender-teleport";
        if (permission.startsWith("slimextra.tinkertools.commands.")) {
            String command = permission.substring("slimextra.tinkertools.commands.".length());
            if (TINKER_ADMIN_COMMANDS.contains(command)) return "slimextra.tinkertools.admin";
            if (TINKER_PLAYER_COMMANDS.contains(command)) return "slimextra.tinkertools.use";
            return permission;
        }
        if (permission.startsWith("slimextra.tinkertools.modifiers.")
            || permission.startsWith("slimextra.tinkertools.tool.")) return "slimextra.tinkertools.use";
        if (permission.equals("slimextra.tinkertools.*")
            || permission.startsWith("slimextra.tinkertools.update.")) return "slimextra.tinkertools.admin";
        if (permission.equals("slimextra.admin-tools.panel")) return "slimextra.admin-tools.use";
        if (permission.startsWith("slimextra.admin-tools.")
            && ADMIN_TOOLS_ACTIONS.contains(permission.substring("slimextra.admin-tools.".length())))
            return "slimextra.admin-tools.admin";
        if (permission.equals("slimextra.headlimiter.reload")) return "slimextra.headlimiter.admin";
        return permission;
    }
}
