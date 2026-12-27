package cz.hxteascral.slimextra.presentation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CustomizationTokensTest {
    @Test
    void sizeKeepsItsSeparator() {
        String current = "%sfe_utools_size%x%sfe_utools_size%";
        String loaded = CustomizationTokens.legacy(current);
        assertEquals(loaded, CustomizationTokens.legacy("%sfe_utools_size%sfe_x%sfe_utools_size%"));
        assertEquals("3x3", loaded.replace("%size%", "3"));
        assertEquals(current, CustomizationTokens.modern(loaded));
    }
}
