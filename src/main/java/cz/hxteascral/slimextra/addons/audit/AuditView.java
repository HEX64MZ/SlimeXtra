package cz.hxteascral.slimextra.addons.audit;

import cz.hxteascral.slimextra.SlimeXtra;
import cz.hxteascral.slimextra.presentation.Presentation;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;

/** Chat output of the audit commands. The texts are defaults for addons/Slimefun Audit/messages.yml. */
final class AuditView {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);
    static final Map<String, String> TEXT = Map.ofEntries(
        Map.entry("header-block", "\n&#4fc3f7&lSlimeXtra &r&#aebaca› &#ffffff&lBlock history &r&#c0cad8{arg_0} &#aebaca· &#c0cad8{arg_1}"),
        Map.entry("header-lookup", "\n&#4fc3f7&lSlimeXtra &r&#aebaca› &#ffffff&lAudit lookup &r&#c0cad8newest first"),
        Map.entry("header-preview", "\n&#4fc3f7&lSlimeXtra &r&#aebaca› &#ffffff&lPreview &r&#c0cad8nothing has been changed"),
        Map.entry("place", "&#aebaca{arg_0} &#85ebb1+ &#ffffff{arg_1} &#c0cad8placed &#85ebb1{arg_3}"),
        Map.entry("break", "&#aebaca{arg_0} &#ff7885- &#ffffff{arg_1} &#c0cad8broke &#ff7885{arg_3}"),
        Map.entry("open", "&#aebaca{arg_0} &#ffd37a» &#ffffff{arg_1} &#c0cad8opened &#ffd37a{arg_3}"),
        Map.entry("deposit", "&#aebaca{arg_0} &#85ebb1+ &#ffffff{arg_1} &#c0cad8put in &#85ebb1{arg_2}x {arg_3}"),
        Map.entry("withdraw", "&#aebaca{arg_0} &#ff7885- &#ffffff{arg_1} &#c0cad8took out &#ff7885{arg_2}x {arg_3}"),
        Map.entry("pickup", "&#aebaca{arg_0} &#85ebb1+ &#ffffff{arg_1} &#c0cad8picked up &#85ebb1{arg_2}x {arg_3}"),
        Map.entry("drop", "&#aebaca{arg_0} &#ff7885- &#ffffff{arg_1} &#c0cad8dropped &#ff7885{arg_2}x {arg_3}"),
        Map.entry("location", "&#aebaca  ↳ &#c0cad8{arg_0} &#aebaca· &#c0cad8{arg_1}"),
        Map.entry("details", "&#4fc3f7Entry #{arg_0}\n&#c0cad8Time: &#ffffff{arg_1}\n&#c0cad8Item: &#ffffff{arg_2}\n&#c0cad8Location: &#ffffff{arg_3}"),
        Map.entry("details-rolled-back", "&#ffd37aThis change was rolled back."),
        Map.entry("details-click", "&#aebacaClick to prepare a {arg_0}"),
        Map.entry("previous", "&#4fc3f7‹ Previous"),
        Map.entry("next", "&#4fc3f7Next ›"),
        Map.entry("page", "&#c0cad8Page &#ffffff{arg_0}"),
        Map.entry("empty", "&#d0d8e3No Slimefun history found."),
        Map.entry("inspect-on", "{prefix}Inspector &#85ebb1on&#d0d8e3. Click a block to see its history."),
        Map.entry("inspect-off", "{prefix}Inspector &#ffd37aoff&#d0d8e3."),
        Map.entry("info", "{prefix}{arg_0}"),
        Map.entry("error", "{prefix}&#ff7885{arg_0}"),
        Map.entry("help-filters", "&#aebaca  ↳ &#c0cad8Filters: &#ffffffu:&#c0cad8player &#fffffft:&#c0cad830m, 12h, 7d &#ffffffr:&#c0cad8radius &#ffffffa:&#c0cad8action &#ffffffi:&#c0cad8Slimefun ID"));

    private AuditView() {}

    static void info(CommandSender sender, String text) { send(sender, "info", text); }
    static void error(CommandSender sender, String text) { send(sender, "error", text); }

    static void send(CommandSender sender, String key, Object... arguments) {
        var line = message(key, arguments);
        if (line != null) sender.sendMessage(line);
    }

    /** Recorded names are inserted as components so they are never parsed as formatting. */
    private static Component message(String key, Object... arguments) {
        for (int i = 0; i < arguments.length; i++) {
            if (!(arguments[i] instanceof Component)) arguments[i] = Component.text(String.valueOf(arguments[i]));
        }
        return Presentation.message("audit", "chat." + key, TEXT.get(key), arguments);
    }

    static void help(CommandSender sender) {
        Presentation.header(sender, "Audit", "Slimefun history");
        Presentation.command(sender, "/sfe audit inspect", "Click blocks to see their history");
        Presentation.command(sender, "/sfe audit lookup <filters>", "Search the history");
        if (SlimeXtra.allowed(sender, "slimextra.audit.rollback")) {
            Presentation.command(sender, "/sfe audit rollback <entry or filters> [#preview]", "Undo block changes");
            Presentation.command(sender, "/sfe audit restore <entry or filters> [#preview]", "Undo a rollback");
        }
        send(sender, "help-filters");
    }

    /** One page of results. A block is the exact position being inspected, or null for a lookup. */
    static void page(CommandSender sender, List<AuditLog.Entry> entries, AuditLog.Position block, int page, boolean more) {
        if (block == null) send(sender, "header-lookup");
        else send(sender, "header-block", coordinates(block), block.worldName());
        if (entries.isEmpty()) send(sender, "empty");
        for (var entry : entries) entry(sender, entry, block == null, false);
        if (page == 1 && !more) return;
        var footer = Component.text();
        if (page > 1) button(footer, "previous", page - 1);
        var current = message("page", page);
        if (current != null) footer.append(current);
        if (more) {
            footer.append(Component.text("   "));
            button(footer, "next", page + 1);
        }
        sender.sendMessage(footer.build());
    }

    private static void button(TextComponent.Builder footer, String key, int page) {
        var label = message(key);
        if (label == null) return;
        footer.append(label.clickEvent(ClickEvent.runCommand("/sfe audit page " + page)));
        if (key.equals("previous")) footer.append(Component.text("   "));
    }

    static void entry(CommandSender sender, AuditLog.Entry entry, boolean showLocation, boolean previewed) {
        var line = message(entry.action(), age(System.currentTimeMillis() - entry.time()), playerName(entry),
            entry.amount(), itemName(entry.item()));
        if (line == null) return;
        if (entry.rolledBack()) line = line.decorate(TextDecoration.STRIKETHROUGH);
        String location = coordinates(entry.position());
        if (showLocation) {
            var where = message("location", location, entry.position().worldName());
            if (where != null) line = Component.text().append(line).append(Component.newline()).append(where).build();
        }
        var details = Component.text();
        var facts = message("details", entry.id(), STAMP.format(Instant.ofEpochMilli(entry.time())), entry.item(),
            location + " (" + entry.position().worldName() + ")");
        if (facts != null) details.append(facts);
        if (entry.rolledBack()) line(details, message("details-rolled-back"));
        if (entry.isBlock() && SlimeXtra.allowed(sender, "slimextra.audit.rollback")) {
            String operation = entry.rolledBack() ? "restore" : "rollback";
            line(details, message("details-click", operation));
            // Only typed into the chat box, never run by clicking, and starting with a preview.
            line = line.clickEvent(ClickEvent.suggestCommand("/sfe audit " + operation + " " + entry.id() + (previewed ? "" : " #preview")));
        }
        sender.sendMessage(line.hoverEvent(details.build()));
    }

    private static void line(TextComponent.Builder text, Component line) {
        if (line != null) text.append(Component.newline()).append(line);
    }

    /** Names are stored in lower case for searching; show the real spelling when the player is online. */
    private static String playerName(AuditLog.Entry entry) {
        var player = Bukkit.getPlayer(entry.actor());
        return player != null && player.getName().equalsIgnoreCase(entry.name()) ? player.getName() : entry.name();
    }

    private static Component itemName(String id) {
        var item = SlimefunItem.getById(id);
        if (item != null) return Component.text(ChatColor.stripColor(item.getItemName()));
        var material = id.contains(":") ? Material.matchMaterial(id.toLowerCase(Locale.ROOT)) : null;
        return material == null ? Component.text(id) : Component.translatable(material.translationKey());
    }

    private static String coordinates(AuditLog.Position position) {
        return position.x() + ", " + position.y() + ", " + position.z();
    }

    static String age(long millis) {
        var time = Duration.ofMillis(Math.max(0, millis));
        if (time.toDays() > 0) return time.toDays() + "d " + time.toHoursPart() + "h ago";
        if (time.toHours() > 0) return time.toHours() + "h " + time.toMinutesPart() + "m ago";
        if (time.toMinutes() > 0) return time.toMinutes() + "m ago";
        return time.toSeconds() + "s ago";
    }
}
