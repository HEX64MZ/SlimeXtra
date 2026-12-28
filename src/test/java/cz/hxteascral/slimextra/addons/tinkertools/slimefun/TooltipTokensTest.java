package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.data.TooltipLayout;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class TooltipTokensTest {
    @Test void newTooltipNamesResolveInTheExistingRenderer() {
        assertEquals(List.of("Haste: fast mining", "Pickaxe · 5"), TooltipLayout.render(
            List.of("%sfe_modifier_name%: %sfe_short_description%", "%sfe_tools% · %sfe_required_tool_level%"),
            Map.of("modifier","Haste","short_description","fast mining","tools","Pickaxe","tool_level","5"), 0));
    }
    @Test void continuedTextLinesUpWithTheTextAboveIt() {
        assertEquals(List.of("§a§l| §fone two", "  §fthree", "§8⇨ §bone two", "   §bthree"), TooltipLayout.render(
            List.of("&a&l| &fone two three", "&8⇨ &bone two three"), Map.of(), 9));
    }
    @Test void workstationTokensAndTranslationMarkersWorkTogether() {
        assertEquals("Choose Haste 2", WorkstationLayout.renderText("{lang:choose} %sfe_modifier_name% %sfe_modifier_level%", key -> "Choose", Map.of("modifier","Haste","level","2")));
    }
}
