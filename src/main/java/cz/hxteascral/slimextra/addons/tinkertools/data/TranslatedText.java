package cz.hxteascral.slimextra.addons.tinkertools.data;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Reuses values substituted by modifier implementations in a translated description. */
public final class TranslatedText {
    private static final Pattern PLACEHOLDER = Pattern.compile("%[a-zA-Z][a-zA-Z0-9_]*%?");
    private TranslatedText() {}

    public static String render(String original, String rendered, String translated,
                                List<String> originalSuffixes, List<String> translatedSuffixes) {
        String source = original;
        for (String suffix : originalSuffixes) source += " " + suffix;
        String target = translated;
        for (String suffix : translatedSuffixes) target += " " + suffix;
        return render(source, rendered, target);
    }

    public static String render(String original, String rendered, String translated) {
        var tokens = PLACEHOLDER.matcher(original);
        List<String> keys = new ArrayList<>();
        StringBuilder regex = new StringBuilder("\\A");
        int end = 0;
        while (tokens.find()) {
            regex.append(Pattern.quote(original.substring(end, tokens.start()))).append("(.*?)");
            keys.add(tokens.group());
            end = tokens.end();
        }
        regex.append(Pattern.quote(original.substring(end))).append("\\z");
        var values = Pattern.compile(regex.toString(), Pattern.DOTALL).matcher(rendered);
        if (!values.matches()) return rendered;
        for (int i = 0; i < keys.size(); i++) translated = translated.replace(keys.get(i), values.group(i + 1));
        return PLACEHOLDER.matcher(translated).find() ? rendered : translated;
    }
}
