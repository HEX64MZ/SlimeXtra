package cz.hxteascral.slimextra.addons.audit;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;

class AuditViewTest {
    @Test void agesUseTheTwoLargestUnits() {
        assertEquals("0s ago", AuditView.age(-5));
        assertEquals("59s ago", AuditView.age(59_999));
        assertEquals("5m ago", AuditView.age(5 * 60_000L));
        assertEquals("3h 20m ago", AuditView.age(200 * 60_000L));
        assertEquals("2d 4h ago", AuditView.age(52 * 3_600_000L));
    }

    @Test void bundledMessagesMatchTheBuiltInDefaults() throws Exception {
        try (var input = new InputStreamReader(getClass().getResourceAsStream("/addons/Slimefun Audit/messages.yml"), StandardCharsets.UTF_8)) {
            var chat = YamlConfiguration.loadConfiguration(input).getConfigurationSection("chat");
            assertEquals(AuditView.TEXT, chat.getValues(false));
        }
    }

    @Test void corruptHistoryIsKeptAndReplaced(@TempDir Path directory) throws Exception {
        Path database = directory.resolve("history.mv.db");
        byte[] broken = "not a database".repeat(1000).getBytes(StandardCharsets.UTF_8);
        Files.write(database, broken);
        try (var log = AuditLog.open(directory.resolve("history"), Logger.getAnonymousLogger())) {
            var position = new AuditLog.Position(UUID.randomUUID(), "world", 1, 2, 3);
            log.append(new AuditLog.Entry(0, 1, UUID.randomUUID(), "Tester", position, "open", "TEST", 1, null, null, null, false));
            assertEquals(1, log.lookup(0, "tester", null, null, position, 0, 1).size());
        }
        try (var folders = Files.list(directory).filter(Files::isDirectory)) {
            assertArrayEquals(broken, Files.readAllBytes(folders.findFirst().orElseThrow().resolve("history.mv.db")));
        }
    }
}
