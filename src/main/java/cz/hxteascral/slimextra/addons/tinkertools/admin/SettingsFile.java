package cz.hxteascral.slimextra.addons.tinkertools.admin;

import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.Map;

final class SettingsFile {
    private SettingsFile() {}
    static void save(File file, Map<String, ?> changes) throws Exception {
        var config = new YamlConfiguration();
        config.load(file);
        changes.forEach(config::set);
        var destination = file.toPath().toAbsolutePath();
        var temporary = Files.createTempFile(destination.getParent(), "tinkertools-", ".yml");
        try {
            cz.hxteascral.slimextra.presentation.CustomizationTokens.save(config,temporary.toFile());
            try { Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException unsupported) { Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }
}
