package cz.hxteascral.slimextra;

import cz.hxteascral.slimextra.presentation.CustomizationTokens;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CustomizationTokensTest {
    @TempDir Path directory;

    @Test void everyAliasRoundTripsWithoutChangingLegacyTemplates() throws Exception {
        Properties aliases = new Properties();
        try (Reader input = new InputStreamReader(getClass().getResourceAsStream("/customization-tokens.properties"), StandardCharsets.UTF_8)) {
            aliases.load(input);
        }
        for (String oldName : aliases.stringPropertyNames()) {
            String original = "A " + oldName + " B $1 \\keep";
            assertEquals(original, CustomizationTokens.legacy(CustomizationTokens.modern(original)), oldName);
        }
    }

    @Test void savesPublicNamesWhilePreservingInMemoryRenderKeys() throws Exception {
        var yaml = new YamlConfiguration();
        yaml.set("tooltip.lore", List.of("Level %LEVEL%", "%EXP% / %NEXT_LEVEL_EXP%", "%amountmax%"));
        yaml.set("custom-permission", "example.allowed");
        yaml.set("item-id", "CARGO_MANAGER");
        Path target = directory.resolve("layout.yml");
        CustomizationTokens.save(yaml, target.toFile());
        String saved = Files.readString(target);
        assertTrue(saved.contains("%sfe_tool_level%"));
        assertFalse(saved.contains("%LEVEL%"));
        assertEquals("Level %LEVEL%", yaml.getStringList("tooltip.lore").getFirst());
        assertEquals(yaml.saveToString(), CustomizationTokens.load(target.toFile()).saveToString());
    }

    @Test void normalizesNestedSectionsAndListMapsWithoutChangingKeys() {
        var yaml = new YamlConfiguration();
        yaml.set("nested.lines", List.of("%sfe_player%", "%sfe_chunk_count%/%sfe_chunk_limit%", Map.of("text", "%sfe_tool_level%")));
        CustomizationTokens.normalize(yaml);
        assertEquals(List.of("%player%", "{count}/{limit}", Map.of("text", "%LEVEL%")), yaml.getList("nested.lines"));
    }

    @Test void rankedTimingsAndExternalTokensStayInTheirOwnNamespaces() {
        String old = "%sfadmin_timings_name_highest_100% %nexo_icon% <glyph:icon> {arg_1}";
        String modern = CustomizationTokens.modern(old);
        assertEquals("%sfe_timings_name_highest_100% %nexo_icon% <glyph:icon> {arg_1}", modern);
        assertEquals(old, CustomizationTokens.legacy(modern));
    }

    @Test void activeBundledTemplatesAreAlreadyCanonical() throws Exception {
        try (var files = Files.walk(Path.of("src/main/resources"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".yml") && !p.toString().contains("lang-migrations")).toList()) {
                String original = Files.readString(path);
                assertEquals(original, CustomizationTokens.modern(original), path.toString());
                new YamlConfiguration().loadFromString(original);
            }
        }
    }
}
