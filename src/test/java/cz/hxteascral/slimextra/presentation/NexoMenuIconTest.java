package cz.hxteascral.slimextra.presentation;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class NexoMenuIconTest {
    @Test
    void keepsTheNexoStackWhenTheMenuAlsoConfiguresModelOverrides() throws Exception {
        var config = new YamlConfiguration();
        config.loadFromString("""
                material: "nexo:cute_icons_sfx_for_guis_home"
                custom-model-data: 42
                item-model: minecraft:barrier
                model-data:
                  strings: [override]
                """);
        var nexoStack = mock(ItemStack.class);

        assertEquals("cute_icons_sfx_for_guis_home", Presentation.nexoIconId(config));
        assertSame(nexoStack, Presentation.models(config, nexoStack));
        verifyNoInteractions(nexoStack);
    }
}
