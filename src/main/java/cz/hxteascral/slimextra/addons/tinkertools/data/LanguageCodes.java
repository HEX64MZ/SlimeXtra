package cz.hxteascral.slimextra.addons.tinkertools.data;

import java.util.Locale;
import java.util.Map;

/** Maps Slimefun language IDs to the translations bundled with MineTinker. */
public final class LanguageCodes {
    private static final Map<String, String> LANGUAGES = Map.of("cs", "cs_CZ", "en", "en_US");

    private LanguageCodes() {}

    public static String mineTinkerLanguage(String id) {
        if (id == null) return null;
        String normalized = id.replace('_', '-').toLowerCase(Locale.ROOT);
        return LANGUAGES.get(normalized.split("-", 2)[0]);
    }
}
