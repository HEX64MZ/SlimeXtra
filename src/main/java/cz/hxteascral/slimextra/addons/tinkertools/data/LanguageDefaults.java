package cz.hxteascral.slimextra.addons.tinkertools.data;

import org.bukkit.configuration.file.YamlConfiguration;

/** Upgrade unchanged bundled strings; administrator translations remain authoritative. */
public final class LanguageDefaults {
    private LanguageDefaults() {}

    public static void migrate(YamlConfiguration current, YamlConfiguration previous, YamlConfiguration updated) {
        for (String path : previous.getKeys(true)) {
            if ((previous.isString(path) || previous.isList(path)) && updated.contains(path)
                && java.util.Objects.equals(previous.get(path), current.get(path))) {
                current.set(path, updated.get(path));
            }
        }
    }
}
