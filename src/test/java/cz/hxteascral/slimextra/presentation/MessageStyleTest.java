package cz.hxteascral.slimextra.presentation;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class MessageStyleTest {
    private static java.io.InputStream resource(String path) { return MessageStyleTest.class.getResourceAsStream("/" + path); }
    private static YamlConfiguration yaml(Path file) { return YamlConfiguration.loadConfiguration(file.toFile()); }

    @Test void upgradesOldDefaultsOnceAndKeepsEdits(@TempDir Path folder) throws Exception {
        for (var list : java.util.List.of(MessageStyle.MESSAGES, MessageStyle.CONFIGS)) for (String path : list) {
            Path file = folder.resolve(path);
            Files.createDirectories(file.getParent());
            try (var input = resource("message-defaults/v1/" + path)) { Files.copy(input, file); }
        }
        Path core = folder.resolve("messages.yml"), limits = folder.resolve("addons/Head Limiter/config.yml");
        var edited = yaml(core); edited.set("chat.root-12", "my own text"); edited.save(core.toFile());
        var config = yaml(limits); config.set("block-limits.cargo_input.items-amount", 7); config.set("messages.wilderness", ""); config.save(limits.toFile());

        var marker = folder.resolve("marker.yml").toFile();
        MessageStyle.upgrade(folder, marker, MessageStyleTest::resource);

        assertEquals("my own text", yaml(core).getString("chat.root-12"));
        assertTrue(yaml(core).getString("chat.root-7").startsWith("{prefix}"));
        assertFalse(yaml(core).contains("chat.root-4"));
        assertTrue(yaml(core).isString("prefix"));
        assertEquals(7, yaml(limits).getInt("block-limits.cargo_input.items-amount"));
        assertEquals("", yaml(limits).getString("messages.wilderness"));
        assertTrue(yaml(limits).getString("messages.reloaded").startsWith("&#"));
        assertTrue(Files.exists(folder.resolve("backups/messages-before-style-2/messages.yml")));

        // A later run must not touch the files again, even if an old text is put back on purpose.
        var restored = yaml(core); restored.set("chat.root-2", "TinkerTools is disabled."); restored.save(core.toFile());
        MessageStyle.upgrade(folder, marker, MessageStyleTest::resource);
        assertEquals("TinkerTools is disabled.", yaml(core).getString("chat.root-2"));
    }
}
