package cz.hxteascral.slimextra.addons.holograms;

import java.lang.invoke.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

final class GuideAppearance {
    private static final LegacyComponentSerializer TEXT = LegacyComponentSerializer.legacyAmpersand();
    static ConfigurationSection settings(ConfigurationSection config, boolean enabled) {
        var result = new org.bukkit.configuration.file.YamlConfiguration();
        var common = config.getConfigurationSection("guide-toggle");
        if (common != null) for (String key : common.getKeys(false)) {
            if (!key.equals("states")) result.set(key, common.get(key));
        }
        var state = config.getConfigurationSection("guide-toggle.states." + (enabled ? "enabled" : "disabled"));
        if (state != null) for (String key : state.getKeys(false)) result.set(key, state.get(key));
        return result;
    }
    static ItemStack build(ConfigurationSection config, boolean enabled, boolean cs,
                           Function<String, ItemStack> nexo, Consumer<String> warning) {
        var style = settings(config, enabled);
        Material fallback = enabled ? Material.LIME_DYE : Material.GRAY_DYE;
        String material = style.getString("material", fallback.name());
        String nexoId = cz.hxteascral.slimextra.presentation.Presentation.nexoIconId(style);
        ItemStack icon = null;
        if (!nexoId.isBlank()) {
            try {
                icon = nexo.apply(nexoId);
                if (icon == null || icon.isEmpty()) throw new IllegalArgumentException("Item not found or not loaded");
                icon = icon.clone();
            } catch (RuntimeException | LinkageError error) {
                icon = new ItemStack(Material.BARRIER);
                warning.accept("Cannot load Nexo guide icon '" + nexoId + "': " + error);
            }
        }
        if (icon == null) {
            Material type = Material.matchMaterial(material);
            if (type == null || !type.isItem() || type.isAir()) type = Material.BARRIER;
            icon = new ItemStack(type);
        }
        var meta = icon.getItemMeta();
        String title = cs ? "Hologramy" : "Holograms";
        String state = enabled ? (cs ? "&aZapnuto" : "&aEnabled") : (cs ? "&7Vypnuto" : "&7Disabled");
        String hint = cs ? "&7Kliknutím přepneš hologramy jen pro sebe." : "&7Click to toggle holograms for yourself.";
        Function<String,String> render = s -> s.replace("{title}",title).replace("{state}",state).replace("{hint}",hint).replace("{enabled}",Boolean.toString(enabled));
        meta.displayName(cz.hxteascral.slimextra.presentation.Presentation.component(render.apply(style.getString("name", "&e{title}"))));
        List<String> lore = style.contains("lore") ? style.getStringList("lore") : List.of("{state}", "{hint}");
        meta.lore(lore.stream().map(render).map(cz.hxteascral.slimextra.presentation.Presentation::component).toList());
        icon.setItemMeta(meta);
        return icon.getType()==Material.BARRIER ? icon : cz.hxteascral.slimextra.presentation.Presentation.models(style,icon);
    }
    static ItemStack nexo(String id) {
        var plugin = Bukkit.getPluginManager().getPlugin("Nexo");
        if (plugin == null || !plugin.isEnabled()) throw new IllegalStateException("Nexo is not enabled");
        try {
            var loader = plugin.getClass().getClassLoader();
            Class<?> api = Class.forName("com.nexomc.nexo.api.NexoItems", true, loader);
            Class<?> builderType = Class.forName("com.nexomc.nexo.items.ItemBuilder", false, loader);
            var lookup = MethodHandles.publicLookup();
            Object builder = lookup.findStatic(api, "itemFromId", MethodType.methodType(builderType, String.class)).invoke(id);
            if (builder == null) throw new IllegalArgumentException("Unknown Nexo item: " + id);
            return (ItemStack) lookup.findVirtual(builderType, "build", MethodType.methodType(ItemStack.class)).invoke(builder);
        } catch (RuntimeException | Error error) { throw error;
        } catch (Throwable error) { throw new IllegalStateException("Nexo API error", error); }
    }
}
