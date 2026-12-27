package cz.hxteascral.slimextra.addons.headlimiter;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import java.util.Locale;
import java.util.regex.Pattern;

/** Converts legacy codes before MiniMessage parsing; preserves tag arguments such as URLs. */
public final class TextFormatting {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Pattern TOKENS = Pattern.compile(
        "<(?:(?:\\\\.|[^'\"<>])|'(?:\\\\.|[^'\\\\])*'|\"(?:\\\\.|[^\"\\\\])*\")*>"
        + "|[&§]x(?:[&§][0-9a-fA-F]){6}|(?:[&§])?#[0-9a-fA-F]{6}|[&§][0-9a-fA-Fk-oK-OrR]");
    private static final String[] COLORS = {"black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
        "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"};

    private TextFormatting() {}

    public static Component format(String input) {
        var matcher = TOKENS.matcher(input);
        StringBuilder converted = new StringBuilder();
        while (matcher.find()) {
            String token = matcher.group();
            String replacement;
            if (token.startsWith("<")) replacement = token;
            else if (token.indexOf('#') >= 0) replacement = "<" + token.substring(token.indexOf('#')) + ">";
            else if (Character.toLowerCase(token.charAt(1)) == 'x') {
                StringBuilder hex = new StringBuilder("<#");
                for (int i = 3; i < token.length(); i += 2) hex.append(token.charAt(i));
                replacement = hex.append('>').toString();
            } else {
                char code = token.toLowerCase(Locale.ROOT).charAt(1);
                int color = Character.digit(code, 16);
                replacement = color >= 0 ? "<reset><" + COLORS[color] + ">" : switch (code) {
                    case 'k' -> "<obfuscated>";
                    case 'l' -> "<bold>";
                    case 'm' -> "<strikethrough>";
                    case 'n' -> "<underlined>";
                    case 'o' -> "<italic>";
                    default -> "<reset>";
                };
            }
            matcher.appendReplacement(converted, java.util.regex.Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(converted);
        return MINI.deserialize(converted.toString());
    }
}
