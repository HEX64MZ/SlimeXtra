package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import org.bukkit.persistence.PersistentDataType;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.List;
import java.util.stream.Collectors;

/** Changes presentation only; modifier identity and all other item data survive. */
public final class ModifierText {
    private ModifierText() {}

    public static String text(String key, Player player) {
        if (key.equals("Groups.Tools")) return "Tinker Tools";
        if (key.equals("Groups.Modifiers")) return "Modifiers";
        return LanguageManager.getString("Slimefun." + key, player);
    }

    /** Owned stacks may have a custom anvil name. Keep it when refreshing lore. */
    public static ItemStack renderOwned(ItemStack original, Modifier modifier, Player player) {
        var oldMeta = original.getItemMeta();
        String lastName = oldMeta.getPersistentDataContainer().get(MineTinker.key("translated_modifier_name"),
            PersistentDataType.STRING);
        String current = oldMeta.getDisplayName();
        boolean custom = lastName != null ? !lastName.equals(current)
            : !current.equals(modifier.getModItem().getItemMeta().getDisplayName())
                && !current.equals(modifier.getColor() + LanguageManager.getStringForLanguage(
                    "Modifier." + modifier.getKey() + ".ModifierItemName", "en_US"));
        ItemStack result = render(original, modifier, player);
        if (custom) {
            var meta = result.getItemMeta();
            meta.setDisplayName(current);
            // Keep the previous generated name so later refreshes still recognize the custom name.
            meta.getPersistentDataContainer().set(MineTinker.key("translated_modifier_name"),
                PersistentDataType.STRING, lastName == null ? "" : lastName);
            result.setItemMeta(meta);
        }
        return result;
    }

    /** Stored modifiers only stack in one language. Other items are returned as they are. */
    public static ItemStack inServerLanguage(ItemStack item) {
        if (MineTinker.getPlugin() == null || !MineTinker.getPlugin().isEnabled() || !ModManager.instance().isModifierItem(item)) return item;
        Modifier modifier = ModManager.instance().getModifierFromItem(item);
        return modifier == null ? item : renderOwned(item, modifier, null);
    }

    public static String summary(Modifier modifier,Player player) {
        String summary=LanguageManager.getString("Modifier."+modifier.getKey()+".ShortDescription",player);
        return summary.isBlank()?modifier.getDescription(player):summary;
    }

    public static ItemStack render(ItemStack original, Modifier modifier, Player player) {
        ItemStack result = original.clone();
        var meta = result.getItemMeta();
        if (meta == null) return result;
        // Item names stay stable across Slimefun language selections; only lore is localized.
        if (modifier.getSource().equals(MineTinker.getPlugin())) {
            String name = LanguageManager.getStringForLanguage("Modifier." + modifier.getKey() + ".ModifierItemName", "en_US");
            if (!name.isEmpty()) meta.setDisplayName(modifier.getColor() + name);
        }
        String compatible = ModifierCategory.compatible(modifier.getAllowedTools()).stream()
            .map(category -> LanguageManager.getString("ToolType." + category.name(), player))
            .collect(Collectors.joining(", "));
        // Label placeholders retain the existing editable translations. Raw values
        // also let a server write its own labels, add lines, or remove any section.
        java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
        values.put("header", text("Tooltip.Modifier", player).replace("%modifier", modifier.getName(player)));
        values.put("works_on", text("Tooltip.WorksOn", player).replace("%tools", compatible));
        values.put("tool_level_line", text("Tooltip.ToolLevel", player).replace("%level", "&e" + modifier.getMinimumLevelRequirement()));
        values.put("slots_line", text("Tooltip.Slots", player).replace("%slots", "&e" + Math.max(0, modifier.getSlotCost())));
        values.put("max_level_line", text("Tooltip.MaxLevel", player).replace("%level", "&e" + modifier.getMaxLvl()));
        for (String key : List.of("Apply", "ToolSlot", "ModifierSlot", "EmptySlots", "RightClick"))
            values.put(key, text("Tooltip." + key, player));
        values.put("modifier", modifier.getName(player));
        values.put("description", modifier.getDescription(player));
        values.put("short_description", summary(modifier,player));
        values.put("tools", compatible);
        values.put("tool_level", String.valueOf(modifier.getMinimumLevelRequirement()));
        values.put("slots", String.valueOf(Math.max(0, modifier.getSlotCost())));
        values.put("max_level", String.valueOf(modifier.getMaxLvl()));
        List<String> templates = LanguageManager.getStringList("Modifier." + modifier.getKey() + ".Tooltip", player);
        if (templates == null) templates = LanguageManager.getStringList("Slimefun.Tooltip.Layout", player);
        int width = 46;
        try { width = Integer.parseInt(text("Tooltip.WrapWidth", player)); }
        catch (NumberFormatException ignored) { /* Missing or malformed custom setting uses the default. */ }
        List<String> lore = cz.hxteascral.slimextra.addons.tinkertools.data.TooltipLayout.render(
            templates == null ? List.of("&7%description%") : templates, values, width);
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(MineTinker.key("translated_modifier_name"), PersistentDataType.STRING,
            meta.getDisplayName());
        result.setItemMeta(meta);
        return cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport.render(result);
    }
}
