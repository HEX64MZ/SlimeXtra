package cz.hxteascral.slimextra.addons.tinkertools.utils;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;

import java.util.regex.Pattern;

/** Shared config formatting, serialized to the legacy strings used by Bukkit callers. */
public final class TextFormatting {
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('§').hexColors().useUnusualXRepeatedCharacterHexFormat().build();
    private static final Pattern COLORS = Pattern.compile(
            "(?i)<[^>]*>|[&§]x(?:[&§][0-9a-f]){6}|(?:[&§]#|#)[0-9a-f]{6}|[&§][0-9a-fk-or]");
    private static final String[] NAMES = {"black", "dark_blue", "dark_green", "dark_aqua",
            "dark_red", "dark_purple", "gold", "gray", "dark_gray", "blue", "green",
            "aqua", "red", "light_purple", "yellow", "white"};

    private TextFormatting() {}

    public static String format(String input) {
        String rendered = LEGACY.serialize(component(input + "\uE000"));
        return rendered.substring(0, rendered.length() - 1);
    }

    public static net.kyori.adventure.text.Component component(String input) {
        return MINI_MESSAGE.deserialize(normalize(input));
    }

    public static net.kyori.adventure.text.Component component(String input, TagResolver... resolvers) {
        return MINI_MESSAGE.deserialize(normalize(input), resolvers);
    }

    private static String normalize(String input) {
        String text = input;
        for (ChatColor color : ChatColor.values()) {
            text = text.replace("%" + color.name() + "%", color.toString());
        }
        text = text.replace("%UNDERLINE%", "§n").replace("%STRIKE%", "§m");
        // Normalize legacy codes before MiniMessage parses the string. Color codes reset
        // decorations, as they do in vanilla; formatting codes accumulate until reset.
        text = COLORS.matcher(text).replaceAll(match -> {
            String code = match.group();
            if (code.startsWith("<")) return java.util.regex.Matcher.quoteReplacement(code);
            if (code.startsWith("#") || code.charAt(1) == '#') {
                return "<reset><" + code.substring(code.indexOf('#')) + ">";
            }
            char c = Character.toLowerCase(code.charAt(1));
            if (c == 'x') return "<reset><#" + code.substring(2).replace("&", "").replace("§", "") + ">";
            int color = Character.digit(c, 16);
            if (color >= 0) return "<reset><" + NAMES[color] + ">";
            return switch (c) {
                case 'k' -> "<obfuscated>";
                case 'l' -> "<bold>";
                case 'm' -> "<strikethrough>";
                case 'n' -> "<underlined>";
                case 'o' -> "<italic>";
                default -> "<reset>";
            };
        });
        return text;
    }
}
