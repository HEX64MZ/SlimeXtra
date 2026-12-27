package cz.hxteascral.slimextra.addons.admin;

import cz.hxteascral.slimextra.presentation.CustomizationTokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MenuTokensTest {
    @TempDir Path directory;

    @Test void replacingTheIconBaseKeepsDefaultNameAndTooltip() {
        for(var material:List.of(org.bukkit.Material.DISPENSER,org.bukkit.Material.BARRIER)) {
            var original=org.mockito.Mockito.mock(org.bukkit.inventory.ItemStack.class);
            var rendered=org.mockito.Mockito.mock(org.bukkit.inventory.ItemStack.class);
            var source=org.mockito.Mockito.mock(org.bukkit.inventory.meta.ItemMeta.class);
            var target=org.mockito.Mockito.mock(org.bukkit.inventory.meta.ItemMeta.class);
            org.mockito.Mockito.when(original.clone()).thenReturn(original);
            org.mockito.Mockito.when(original.getItemMeta()).thenReturn(source);
            org.mockito.Mockito.when(original.getType()).thenReturn(material);
            org.mockito.Mockito.when(original.getAmount()).thenReturn(1);
            org.mockito.Mockito.when(source.hasDisplayName()).thenReturn(true);
            org.mockito.Mockito.when(source.getDisplayName()).thenReturn("§6Admin entry");
            org.mockito.Mockito.when(source.hasLore()).thenReturn(true);
            org.mockito.Mockito.when(source.getLore()).thenReturn(List.of("§7Tooltip"));
            org.mockito.Mockito.when(rendered.getItemMeta()).thenReturn(target);
            var config=new org.bukkit.configuration.file.YamlConfiguration();
            config.set("material",material.name());config.set("name","%default_name%");
            config.set("lore",List.of("%default_lore%"));
            try(var presentation=org.mockito.Mockito.mockStatic(cz.hxteascral.slimextra.presentation.Presentation.class,org.mockito.Mockito.CALLS_REAL_METHODS)) {
                presentation.when(()->cz.hxteascral.slimextra.presentation.Presentation.customBase(config,original)).thenReturn(rendered);
                presentation.when(()->cz.hxteascral.slimextra.presentation.Presentation.component(org.mockito.ArgumentMatchers.anyString())).thenAnswer(call->net.kyori.adventure.text.Component.text((String)call.getArgument(0)));
                MenuConfig.decorate(original,config,Map.of());
                org.mockito.Mockito.verify(target).displayName(cz.hxteascral.slimextra.presentation.Presentation.component("§6Admin entry"));
                org.mockito.Mockito.verify(target).lore(List.of(cz.hxteascral.slimextra.presentation.Presentation.component("§7Tooltip")));
            }
        }
    }

    @Test void publicMenuValuesRenderWithoutTreatingValuesAsMoreTokens() {
        assertEquals("Hi $1\\Player in world", MenuConfig.replace("Hi %sfe_player% in %sfe_world%", Map.of("player","$1\\Player", "world","world")));
        assertEquals("%sfe_world%", MenuConfig.replace("%sfe_player%", Map.of("player","%sfe_world%", "world","server")));
    }

    @Test void timingRanksRespectTheConfiguredLimitForBothNamingSchemes() {
        Map<String,String> values = Map.of("sfadmin_timings_ranks","5", "sfadmin_timings_name_highest_1","Machine");
        assertEquals(List.of("Machine"), MenuConfig.renderLines("%sfe_timings_name_highest_1%\n%sfe_timings_name_highest_100%", values));
    }

    @Test void shippedPublicMenuTemplatesPassTheRealMenuLoader() throws Exception {
        Path target = directory.resolve("menus.yml");
        try (var input = getClass().getResourceAsStream("/addons/Admin Tools/menus.yml")) { Files.copy(input,target); }
        MenuConfig menu = new MenuConfig(target.toFile());
        assertNotNull(menu);
        assertFalse(CustomizationTokens.load(target.toFile()).getValues(true).values().toString().contains("%sfe_"));
    }
}
