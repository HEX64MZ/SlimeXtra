package cz.hxteascral.slimextra.addons.tinkertools.compat;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import java.util.regex.Pattern;

public final class NexoSupport {
    private static final Pattern GLYPH = Pattern.compile("<glyph:([a-zA-Z0-9_./-]+)>|%nexo_([a-zA-Z0-9_./-]+)%");
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private NexoSupport() {}
    private static boolean enabled() { return Bukkit.getPluginManager().isPluginEnabled("Nexo"); }
    public static ItemStack item(String id) {
        if (!enabled()) throw new IllegalArgumentException("Nexo is unavailable: " + id);
        try {
            Object builder = Class.forName("com.nexomc.nexo.api.NexoItems").getMethod("itemFromId",String.class).invoke(null,id);
            if (builder == null) throw new IllegalArgumentException("Unknown Nexo item: " + id);
            return ((ItemStack)builder.getClass().getMethod("build").invoke(builder)).clone();
        } catch (ReflectiveOperationException error) { throw new IllegalArgumentException("Cannot load Nexo item: " + id,error); }
    }
    public static String id(ItemStack item) {
        if (item == null || !enabled()) return null;
        try {
            return (String)Class.forName("com.nexomc.nexo.api.NexoItems").getMethod("idFromItem",ItemStack.class).invoke(null,item);
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot identify Nexo item",error); }
    }
    public static Component component(String text) {
        return cz.hxteascral.slimextra.presentation.Presentation.component(text);
    }
    public static Component glyphs(Component base) {
        if (Bukkit.getServer() == null || !enabled()) return base;
        return base.replaceText(TextReplacementConfig.builder().match(GLYPH).replacement((match,builder) -> {
            String name=match.group(1)!=null ? match.group(1) : match.group(2);
            try {
                Object manager=Class.forName("com.nexomc.nexo.NexoPlugin").getMethod("fontManager").invoke(null);
                Object glyph=manager.getClass().getMethod("glyphFromID",String.class).invoke(manager,name);
                if (glyph!=null) return (Component)glyph.getClass().getMethod("glyphComponent").invoke(glyph);
            } catch (ReflectiveOperationException error) {
                MineTinker.getPlugin().getLogger().warning("Cannot resolve Nexo glyph: "+name+" ("+error.getClass().getSimpleName()+")");
            }
            return Component.text(match.group());
        }).build());
    }
    public static ItemStack render(ItemStack item) {
        var meta=item.getItemMeta();
        if (meta==null) return item;
        if (meta.hasDisplayName()) meta.displayName(glyphs(meta.displayName()));
        if (meta.hasLore()) meta.lore(meta.lore().stream().map(NexoSupport::glyphs).toList());
        item.setItemMeta(meta);
        return item;
    }
    @SuppressWarnings("unchecked")
    public static void registerReload() {
        if (!enabled()) return;
        try {
            Class<? extends org.bukkit.event.Event> type=(Class<? extends org.bukkit.event.Event>)Class.forName("com.nexomc.nexo.api.events.NexoItemsLoadedEvent");
            Bukkit.getPluginManager().registerEvent(type,new org.bukkit.event.Listener(){},org.bukkit.event.EventPriority.MONITOR,
                (listener,event) -> Bukkit.getScheduler().runTask(MineTinker.getPlugin(), () -> cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager.instance().reload()),MineTinker.getPlugin());
        } catch (ClassNotFoundException error) {
            MineTinker.getPlugin().getLogger().warning("Nexo item reload event unavailable: "+error.getMessage());
        }
    }
}
