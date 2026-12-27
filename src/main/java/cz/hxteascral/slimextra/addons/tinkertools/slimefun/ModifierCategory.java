package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.data.ToolType;
import org.bukkit.Material;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Guide categories for the equipment supported by this addon. */
public enum ModifierCategory {
    PICKAXE(ToolType.PICKAXE, Material.DIAMOND_PICKAXE, "Pickaxe"),
    AXE(ToolType.AXE, Material.DIAMOND_AXE, "Axe"),
    SHOVEL(ToolType.SHOVEL, Material.DIAMOND_SHOVEL, "Shovel"),
    SWORD(ToolType.SWORD, Material.DIAMOND_SWORD, "Sword"),
    BOW(ToolType.BOW, Material.BOW, "Bow"),
    TRIDENT(ToolType.TRIDENT, Material.TRIDENT, "Trident"),
    MACE(ToolType.MACE, Material.MACE, "Mace");

    private final ToolType toolType;
    private final Material icon;
    private final String label;

    ModifierCategory(ToolType toolType, Material icon, String label) {
        this.toolType = toolType;
        this.icon = icon;
        this.label = label;
    }

    public String commandName() { return name().toLowerCase(Locale.ROOT); }

    public static ModifierCategory fromCommand(String name) {
        return Arrays.stream(values()).filter(category -> category.commandName().equalsIgnoreCase(name))
                .findFirst().orElse(null);
    }

    String key() { return "modifiers_" + name().toLowerCase(Locale.ROOT); }
    Material icon() { return icon; }
    String title() { return label + " Modifiers"; }

    public static List<ModifierCategory> compatible(List<ToolType> allowedTools) {
        return Arrays.stream(values()).filter(category -> category.toolType.getToolMaterials().stream()
                .anyMatch(material -> allowedTools.stream().anyMatch(type -> type.contains(material)))).toList();
    }
}
