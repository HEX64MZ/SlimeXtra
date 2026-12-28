package cz.hxteascral.slimextra.addons.tinkertools.data;

import org.bukkit.ChatColor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Editable lore templates; wrapping retains colors and never changes item data. */
public final class TooltipLayout {
    private TooltipLayout() {}

    public static List<String> render(List<String> templates, Map<String, String> values, int width) {
        List<String> result = new ArrayList<>();
        for (String template : templates) {
            String rendered = cz.hxteascral.slimextra.presentation.CustomizationTokens.legacy(template);
            for (var entry : values.entrySet()) rendered = rendered.replace("%" + entry.getKey() + "%", entry.getValue());
            rendered = ChatColor.translateAlternateColorCodes('&', rendered);
            for (String paragraph : rendered.split("\\R", -1)) {
                if (width <= 0 || ChatColor.stripColor(paragraph).length() <= width) {
                    result.add(paragraph);
                    continue;
                }
                // Continued text lines up with the text above it, as in Slimefun's own tooltips.
                String plain = ChatColor.stripColor(paragraph);
                String indent = plain.startsWith("| ") ? "  " : plain.startsWith("⇨ ") ? "   " : "";
                String line = "";
                String color = "";
                for (String word : paragraph.split(" ")) {
                    if (!line.isEmpty() && ChatColor.stripColor(line + " " + word).length() > width) {
                        result.add(line);
                        color = ChatColor.getLastColors(line);
                        line = indent + color + word;
                    } else line += (line.isEmpty() ? "" : " ") + word;
                }
                result.add(line);
            }
        }
        return result;
    }
}
