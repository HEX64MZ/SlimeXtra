package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.data.ToolType;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ConfigurationManager;
import io.github.thebusybiscuit.slimefun4.api.items.*;
import io.github.thebusybiscuit.slimefun4.api.items.groups.NestedItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.groups.SubItemGroup;
import io.github.thebusybiscuit.slimefun4.libraries.dough.items.CustomItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.api.player.PlayerProfile;
import io.github.thebusybiscuit.slimefun4.core.guide.SlimefunGuide;
import io.github.thebusybiscuit.slimefun4.core.guide.SlimefunGuideMode;
import org.bukkit.entity.Player;
import io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Keeps MineTinker's native item data and exposes acquisition through Slimefun. */
public final class SlimefunIntegration {
    public static final boolean MACHINES_ONLY = true;
    private static SlimefunIntegration instance;
    private final MineTinker plugin;
    private final NestedItemGroup modifiers;
    private final Map<ModifierCategory, SubItemGroup> modifierGroups = new EnumMap<>(ModifierCategory.class);
    private final ItemGroup tools;
    private final TinkerToolsGuide toolsGuide;
    private final RecipeType workstationType;
    private final TinkerWorkstation workstation;
    private final Map<String, SlimefunItem> registered = new HashMap<>();
    private List<ModifierRecipe> recipes = List.of();
    private boolean refreshScheduled;

    private SlimefunIntegration(MineTinker plugin) {
        this.plugin = plugin;
        ItemGroup machines = Objects.requireNonNull(SlimefunItem.getById("ENHANCED_CRAFTING_TABLE"),
            "Slimefun Enhanced Crafting Table must be registered").getItemGroup();
        // Slimefun requires this flag when an addon contributes to a core category.
        machines.setCrossAddonItemGroup(true);
        modifiers = new NestedItemGroup(MineTinker.key("modifiers"),
            new CustomItemStack(Material.ENCHANTED_BOOK, "&6" + ModifierText.text("Groups.Modifiers", null))) {
            @Override public boolean isVisible(Player player, PlayerProfile profile, SlimefunGuideMode mode) {
                return mode == SlimefunGuideMode.CHEAT_MODE || super.isVisible(player, profile, mode);
            }

            @Override public void open(Player player, PlayerProfile profile, SlimefunGuideMode mode) {
                var previous = player.getOpenInventory().getTopInventory();
                super.open(player, profile, mode);
                var current = player.getOpenInventory().getTopInventory();
                if (!current.equals(previous)
                        && current.getHolder() instanceof me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ChestMenu menu) {
                    toolsGuide.bindModifiersBack(menu, profile, mode);
                }
            }

            @Override public String getDisplayName(Player player) {
                return ModifierText.text("Groups.Modifiers", player);
            }
            @Override public ItemStack getItem(Player player) {
                return new CustomItemStack(Material.ENCHANTED_BOOK, "&6" + ModifierText.text("Groups.Modifiers", player));
            }
        };
        modifiers.register(plugin);
        for (ModifierCategory category : ModifierCategory.values()) {
            SubItemGroup subgroup = new SubItemGroup(MineTinker.key(category.key()), modifiers,
                new CustomItemStack(category.icon(), "&6" + category.title())) {
                @Override public String getDisplayName(Player player) {
                    return ModifierText.text("Groups.Category", player).replace("%tools",
                        cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager.getString("ToolType." + category.name(), player));
                }
                @Override public ItemStack getItem(Player player) {
                    ItemStack icon = new CustomItemStack(category.icon(), "&6" + ModifierText.text("Groups.Category", player)
                        .replace("%tools", cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager.getString("ToolType." + category.name(), player)));
                    var meta = icon.getItemMeta();
                    meta.getPersistentDataContainer().set(MineTinker.key("modifier_category_icon"),
                        PersistentDataType.STRING, category.name());
                    icon.setItemMeta(meta);
                    return icon;
                }
            };
            modifierGroups.put(category, subgroup);
        }
        tools = new ItemGroup(MineTinker.key("tools"),
            new CustomItemStack(Material.DIAMOND_PICKAXE, "&6" + ModifierText.text("Groups.Tools", null)));
        tools.register(plugin);
        toolsGuide = new TinkerToolsGuide(tools, modifiers);
        toolsGuide.register(plugin);
        WorkstationLayout workstationLayout = WorkstationLayout.load(plugin);
        SlimefunItemStack station = new SlimefunItemStack("MT_WORKSTATION", Material.SMITHING_TABLE,
            "&6" + cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager.getStringForLanguage("Slimefun.Workstation.Name", "en_US"), "&7" + ModifierText.text("Workstation.Select", null),
            "&7" + ModifierText.text("Workstation.Arrange", null), "&7" + ModifierText.text("Workstation.Tools", null));
        workstationType = new RecipeType(MineTinker.key("workstation"), station);
        Bukkit.getPluginManager().registerEvents(new EnhancedTinkerCrafting(this), plugin);
        workstation = new TinkerWorkstation(machines, station, this, workstationLayout);
        workstation.register(plugin);
    }

    public static void initialize(MineTinker plugin) {
        instance = new SlimefunIntegration(plugin);
        instance.refresh();
        Bukkit.getPluginManager().registerEvents(new GuideLocalization(instance), plugin);
        var command = Objects.requireNonNull(plugin.getCommand("tt"), "Missing tt command in plugin.yml");
        var executor = new TinkerGuideCommand(instance);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    void openModifierGuide(Player player, ModifierCategory category) {
        var profile = PlayerProfile.find(player);
        if (profile.isEmpty()) {
            PlayerProfile.request(player);
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"tinkertools","chat.slimefunintegration-107","{arg_0}{arg_1}",ChatColor.YELLOW,ModifierText.text("Messages.ProfileLoading", player));
            return;
        }
        var history = profile.get().getGuideHistory();
        history.clear();
        toolsGuide.prepareShortcut(profile.get());
        if (category == null) {
            toolsGuide.openModifiers(player, profile.get(), SlimefunGuideMode.SURVIVAL_MODE);
        } else {
            history.add(modifiers, 1);
            SlimefunGuide.openItemGroup(profile.get(), modifierGroups.get(category), SlimefunGuideMode.SURVIVAL_MODE, 1);
        }
    }

    public static void refreshIfReady() {
        if (instance == null || instance.refreshScheduled) return;
        SlimefunIntegration current = instance;
        current.refreshScheduled = true;
        Bukkit.getScheduler().runTask(current.plugin, () -> {
            current.refreshScheduled = false;
            current.refresh();
        });
    }

    public static String modifierId(Modifier modifier) {
        return "MT_MOD_" + modifier.getKey().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_");
    }

    public static String toolId(Material material) { return "MT_TOOL_" + material.name(); }

    static ItemStack tag(ItemStack item, String id) {
        var meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(Slimefun.getItemDataService().getKey(), PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    public static void updateToolIdentity(ItemStack item) {
        if (instance == null || item == null) return;
        String id = toolId(item.getType());
        if (instance.registered.containsKey(id)
            && (ModManager.instance().isToolViable(item) || ModManager.instance().isArmorViable(item))) tag(item, id);
    }

    private void registerOrUpdate(ItemGroup group, String id, ItemStack output, ItemStack[] recipe) {
        SlimefunItem previous = registered.get(id);
        if (previous == null) {
            // Slimefun permits anvil/grindstone interactions for VanillaItem subclasses.
            // Block crafting-table use independently to keep acquisition machine-only.
            SlimefunItem item = new io.github.thebusybiscuit.slimefun4.implementation.items.VanillaItem(
                group, new SlimefunItemStack(id, output), id, id.startsWith("MT_TOOL_") ? workstationType : RecipeType.ENHANCED_CRAFTING_TABLE, recipe).setUseableInWorkbench(false);
            item.register(plugin);
            registered.put(id, item);
        } else {
            previous.setItemGroup(group);
            group.add(previous);
            previous.setHidden(false);
            previous.setRecipe(recipe);
            previous.setRecipeOutput(new SlimefunItemStack(id, output));
        }
    }

    /** Apply the requested v1 recipes once, including installations with saved recipes. */
    static void updateCompressedRecipes(org.bukkit.configuration.ConfigurationSection config) {
        String migration = "RecipeUpdates.CompressedBlocksSlimefunIngredients";
        if (config.getBoolean(migration)) return;
        config.set("Luck.Shape", List.of("GLG", "LLL", "GLG"));
        config.set("Luck.Materials", null);
        config.set("Luck.Materials.G", "SLIMEFUN:GOLD_24K");
        config.set("Luck.Materials.L", "SLIMEFUN:SYNTHETIC_SAPPHIRE");
        config.set("Haste.Shape", List.of("RDR", "GRG", "RDR"));
        config.set("Haste.Materials", null);
        config.set("Haste.Materials.G", "SLIMEFUN:GOLD_24K");
        config.set("Haste.Materials.D", "SLIMEFUN:SYNTHETIC_DIAMOND");
        config.set("Haste.Materials.R", Material.REDSTONE_BLOCK.name());
        config.set(migration, true);
    }

    private void refresh() {
        File file = new File(plugin.getDataFolder(), "slimefun-recipes.yml");
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        updateCompressedRecipes(config);
        // Rebuild membership on reload so compatibility changes and disabled recipes
        // cannot leave stale entries. Each modifier retains one Slimefun ID and recipe.
        modifierGroups.values().forEach(group -> new ArrayList<>(group.getItems()).forEach(group::remove));
        List<ModifierRecipe> updated = new ArrayList<>();
        Set<String> live = new HashSet<>();
        for (Modifier modifier : ModManager.instance().getAllowedMods()) {
            String id = modifierId(modifier);
            if (!live.add(id)) throw new IllegalStateException("Duplicate Slimefun modifier ID: " + id);
            String path = modifier.getKey();
            if (!config.contains(path + ".Enabled")) config.set(path + ".Enabled", true);
            if (!config.getBoolean(path + ".Enabled")) continue;
            var original = ConfigurationManager.getConfig(modifier);
            // Copy existing shapes/alternatives; provide a machine recipe for formerly enchant/loot-only modifiers.
            if (!config.contains(path + ".Shape")) {
                if (original.contains("Recipe.Top")) {
                    config.set(path + ".Shape", List.of(original.getString("Recipe.Top", "   "),
                        original.getString("Recipe.Middle", "   "), original.getString("Recipe.Bottom", "   ")));
                    var materials = original.getConfigurationSection("Recipe.Materials");
                    if (materials != null) for (String key : materials.getKeys(false))
                        config.set(path + ".Materials." + key, materials.getString(key));
                } else {
                    config.set(path + ".Shape", List.of("MMM", "MIM", "MMM"));
                    config.set(path + ".Materials.M", "SLIMEFUN:MAGIC_LUMP_3");
                    config.set(path + ".Materials.I", modifier.getModItem().getType().name());
                }
            }
            try {
                ModifierRecipe recipe = ModifierRecipe.read(modifier, config.getConfigurationSection(path));
                // A dispenser has no recipe selector. Give overlapping recipes a distinct
                // top-left ingredient and persist the exact layout shown in the guide.
                var section = config.getConfigurationSection(path);
                List<String> shape = new ArrayList<>(section.getStringList("Shape"));
                String symbol = "!#$%&*?@".chars().mapToObj(c -> String.valueOf((char) c))
                    .filter(candidate -> shape.stream().noneMatch(row -> row.contains(candidate)))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("No free recipe symbol"));
                for (Material ingredient : List.of(Material.AMETHYST_SHARD, Material.COPPER_INGOT,
                    Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND, Material.EMERALD,
                    Material.LAPIS_LAZULI, Material.QUARTZ, Material.REDSTONE, Material.PRISMARINE_SHARD,
                    Material.FLINT, Material.BRICK, Material.CLAY_BALL, Material.SLIME_BALL,
                    Material.BLAZE_POWDER, Material.GHAST_TEAR, Material.ENDER_PEARL)) {
                    ModifierRecipe candidate = recipe;
                    if (updated.stream().noneMatch(candidate::overlaps)) break;
                    shape.set(0, symbol + shape.getFirst().substring(1));
                    section.set("Shape", shape);
                    section.set("Materials." + symbol, ingredient.name());
                    recipe = ModifierRecipe.read(modifier, section);
                }
                ModifierRecipe unique = recipe;
                if (updated.stream().anyMatch(unique::overlaps))
                    throw new IllegalArgumentException("Recipe overlaps another modifier; configure a unique shape");
                List<ModifierCategory> categories = ModifierCategory.compatible(modifier.getAllowedTools());
                if (categories.isEmpty()) throw new IllegalArgumentException("No compatible guide category");
                registerOrUpdate(modifierGroups.get(categories.getFirst()), id, modifier.getModItem().clone(), recipe.display());
                SlimefunItem item = registered.get(id);
                for (ModifierCategory category : categories) modifierGroups.get(category).add(item);
                updated.add(recipe);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Invalid Slimefun recipe for " + modifier.getKey() + ": " + e.getMessage());
            }
        }
        recipes = List.copyOf(updated);
        Set<String> craftable = new HashSet<>();
        updated.forEach(recipe -> craftable.add(modifierId(recipe.modifier())));
        registered.forEach((id, item) -> {
            if (id.startsWith("MT_MOD_")) item.setHidden(!craftable.contains(id));
        });
        try { config.save(file); } catch (IOException e) { throw new IllegalStateException("Cannot save Slimefun recipes", e); }
        for (Material material : ToolType.ALL.getToolMaterials().stream().sorted().toList()) {
            ItemStack output = new ItemStack(material);
            if (!ModManager.instance().convertItemStack(output, null)) continue;
            ItemStack[] inputs = new ItemStack[9];
            inputs[0] = new ItemStack(material);
            inputs[4] = SlimefunItems.BASIC_CIRCUIT_BOARD.clone();
            registerOrUpdate(tools, toolId(material), output, inputs);
        }
        // The guide opens these groups from Tinker Tools in both guide modes.
        var guideGroups = Slimefun.getRegistry().getAllItemGroups();
        guideGroups.remove(tools);
        guideGroups.remove(modifiers);
        guideGroups.removeAll(modifierGroups.values());
        plugin.getLogger().info("Slimefun: " + recipes.size() + " modifier recipes; tool recipes use the TinkerTools Workstation.");
    }

    boolean refreshWorkstation(me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ChestMenu menu, Player player) {
        if (!(menu instanceof me.mrCookieSlime.Slimefun.api.inventory.BlockMenu blockMenu)
            || !blockMenu.getPreset().getID().equals("MT_WORKSTATION")) return false;
        workstation.refreshLabels(blockMenu, player);
        return true;
    }

    RecipeType workstationType() { return workstationType; }

    List<ModifierRecipe> recipes() { return recipes; }
    SlimefunItem registered(String id) { return registered.get(id); }
}
