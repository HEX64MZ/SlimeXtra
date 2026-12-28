package cz.hxteascral.slimextra.addons.tinkertools.utils;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.data.LanguageCodes;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import org.bukkit.command.CommandSender;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.*;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public class LanguageManager {

	private static YamlConfiguration langFile;
	private static YamlConfiguration langBackup;

	public static String getLang() {
		return lang;
	}

	private static String lang = "en_US";
	private static boolean usingFallback = false;
	private static long completenessPercent = 10_000;

	private static final Map<String, YamlConfiguration> languages = new ConcurrentHashMap<>();

	private LanguageManager() {
	} //only to make it impossible to instantiate an object

	static {
		//Saving all languages to disk
		try {
			final File jarFile = new File(LanguageManager.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			final JarFile jar = new JarFile(jarFile);
			final Enumeration<JarEntry> entries = jar.entries(); //gives ALL entries in jar
			while (entries.hasMoreElements()) {
				String lang = entries.nextElement().getName();
				if (lang.equals("addons/Tinker Tools/lang/en_US.yml") || lang.equals("addons/Tinker Tools/lang/cs_CZ.yml")) {
					lang = lang.replace("addons/Tinker Tools/lang/", "").replaceAll("\\.yml", "");
					loadLanguage(lang);
				}
			}
			jar.close();
		} catch (URISyntaxException | IOException e) {
			e.printStackTrace();
		}
	}

	public static void reload() {
		languages.clear();
		usingFallback = false;
		completenessPercent = 10_000;
		String defaultId = LanguageCodes.mineTinkerLanguage(Slimefun.getLocalization().getDefaultLanguage().getId());
		lang = defaultId != null ? defaultId : MineTinker.getPlugin().getConfig().getString("Language", "en_US");

		final String backup = "en_US";

		langFile = loadLanguage(lang);
		langBackup = loadLanguage(backup);

		if (langFile == null && langBackup == null) {
			ChatWriter.logError("Can not load any language! Shutting down...");
			throw new IllegalStateException("TinkerTools language initialization failed");
		}


		if (langFile == null) {
			langFile = langBackup;
			usingFallback = true;
			ChatWriter.logError(lang + " is currently not supported. If you want TinkerTools to support this language you" +
					" can help translating on Transifex!");
			lang = backup;
		} else {
			if (!lang.equals("en_US") && !lang.equals("de_DE"))
				ChatWriter.logInfo("You are using a community translation. Therefore the translation is not 100% reviewed" +
						" and checked! Use with caution!");

			double percentage = langFile.getKeys(true).size() / (double) langBackup.getKeys(true).size();
			if (percentage < 1.0) {
				completenessPercent = Math.round(percentage * 10_000);
				ChatWriter.logColor(ChatColor.RED + "The translation you are using is only "
						+ completenessPercent / 100 + "." + completenessPercent % 100
						+ "% complete. The missing strings will be loaded from the Language 'en_US'!");
			}
			ChatWriter.logInfo(getString("LanguageManager.LoadedLanguage").replaceFirst("%lang", lang));
		}
	}

	public static void cleanup() {
		langFile = null;
		langBackup = null;
		languages.clear();
	}

	/**
	 * @param path the Path to the Strings location
	 * @return "" on failure (empty String)
	 * the requested String on success
	 */
	@NotNull
	public static String getString(@NotNull String path) {
		String ret = langFile.getString(path, "");
		if (ret.isEmpty())
			ret = langBackup.getString(path, "");

		return cz.hxteascral.slimextra.addons.tinkertools.data.Branding.text(ChatWriter.addColors(ret));
	}

	/**
	 * This function has the same effect as getString(String path) if the Player in null.
	 *
	 * @param path the Path to the Strings location
	 * @return "" on failure (empty String)
	 * the requested String on success
	 */
	@NotNull
	public static String getString(@NotNull String path, @Nullable Player player) {
		if (player == null) return getString(path);
		return getStringForLanguage(path, getLang(player));
	}

    private static YamlConfiguration language(String code) {
        return code.equals(lang) ? langFile : languages.computeIfAbsent(code, LanguageManager::loadLanguage);
    }

    @Nullable
    public static java.util.List<String> getStringList(String path, @Nullable Player player) {
        YamlConfiguration selected = language(getLang(player));
        if (selected == null || !selected.isList(path)) selected = langBackup;
        return selected.isList(path)
            ? selected.getStringList(path).stream().map(cz.hxteascral.slimextra.addons.tinkertools.data.Branding::text).toList()
            : null;
    }

    public static String getStringForLanguage(String path, String code) {
        YamlConfiguration selected = language(code);
        String value = selected == null ? "" : selected.getString(path, "");
        if (value.isEmpty()) value = langBackup.getString(path, "");
        return cz.hxteascral.slimextra.addons.tinkertools.data.Branding.text(ChatWriter.addColors(value));
    }

	public static String getLang(@Nullable Player player) {
		if (player == null) return lang;
		String code = LanguageCodes.mineTinkerLanguage(Slimefun.getLocalization().getLanguage(player).getId());
		return code == null ? lang : code;
	}

	public static String getString(@NotNull String path, @Nullable CommandSender sender) {
		return getString(path, sender instanceof Player player ? player : null);
	}

	@SuppressWarnings("ResultOfMethodCallIgnored")
	@Nullable
	private static YamlConfiguration loadLanguage(@NotNull String lang) {
		if (!lang.equals("en_US") && !lang.equals("cs_CZ")) return null;
		//Load default language file from jar
		InputStream stream = LanguageManager.class.getResourceAsStream("/addons/Tinker Tools/lang/" + lang + ".yml");
		YamlConfiguration def = null;
		if (stream != null) {
			InputStreamReader ir = new InputStreamReader(stream, StandardCharsets.UTF_8);
			def = cz.hxteascral.slimextra.presentation.CustomizationTokens.load(ir);
			try {
				ir.close();
				stream.close();
			} catch (IOException e) {
				e.printStackTrace();
			}
		}

		//Load language file from Folder
		File file = new File(MineTinker.getPlugin().getDataFolder(), "lang" + File.separator + lang + ".yml");
		if (def == null && !file.isFile()) return null;
		try {
			file.getParentFile().mkdirs();
			file.createNewFile();
			InputStreamReader fileReader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8);
			YamlConfiguration langConfig = cz.hxteascral.slimextra.presentation.CustomizationTokens.load(fileReader);
            if (def != null) {
                for (String revision : (lang.equals("cs_CZ") ? java.util.List.of("v1", "v2", "v3", "v4", "v5", "v6") : java.util.List.of("v3", "v5", "v6"))) {
                try (InputStream previous = LanguageManager.class.getResourceAsStream("/addons/Tinker Tools/lang-migrations/" + lang + "-" + revision + ".yml")) {
                    if (previous != null) {
                        try (InputStreamReader reader = new InputStreamReader(previous, StandardCharsets.UTF_8)) {
                            cz.hxteascral.slimextra.addons.tinkertools.data.LanguageDefaults.migrate(langConfig,
                                cz.hxteascral.slimextra.presentation.CustomizationTokens.load(reader), def);
                        }
                    }
                }
                }
            }
			if (def != null) langConfig.setDefaults(def);
			langConfig.options().copyDefaults(true);

			try {
				cz.hxteascral.slimextra.presentation.CustomizationTokens.save(langConfig,file);
				return langConfig;
			} catch (IOException e) {
				e.printStackTrace();
			}
		} catch (IOException e) {
			e.printStackTrace();
		}
		return null;
	}

	@Contract(pure = true)
	public static boolean isUsingFallback() {
		return usingFallback;
	}

	@Contract(pure = true)
	public static boolean isComplete() {
		return completenessPercent == 10_000;
	}

	/**
	 * @return the completeness of the used language file in percent * 100. So range is [0, 10000]
	 */
	@Contract(pure = true)
	public static Long getCompleteness() {
		return completenessPercent;
	}
}
