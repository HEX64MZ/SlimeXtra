package cz.hxteascral.slimextra.addons.storage;

import cz.hxteascral.slimextra.presentation.Presentation;
import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems;
import io.github.thebusybiscuit.slimefun4.core.handlers.ItemUseHandler;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.Location;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.UUID;
import java.util.Arrays;

public final class Barrels extends cz.hxteascral.slimextra.core.AddonModule implements SlimefunAddon {
    private static final String DISPLAY_DISTANCE = "options.display-distance";
    private static final int DEFAULT_DISPLAY_DISTANCE = 16;
    private static final int MAX_DISPLAY_DISTANCE = 128;
    private BarrelDisplays displays;

    /** Blocks within which a player must be for displays to spawn; 0 means unlimited. */
    int displayDistance() {
        int distance = getConfig().getInt(DISPLAY_DISTANCE, DEFAULT_DISPLAY_DISTANCE);
        return distance >= 0 && distance <= MAX_DISPLAY_DISTANCE ? distance : DEFAULT_DISPLAY_DISTANCE;
    }

    /** Handles /sfe storage viewdistance [blocks]. The caller checks the permission. */
    public void viewDistanceCommand(CommandSender sender, String[] args) {
        if (args.length == 2) {
            showViewDistance(sender, "chat.storage-view-distance-current", "Barrel display distance is {arg_0}.");
            return;
        }
        int distance = -1;
        if (args.length == 3) {
            try { distance = Integer.parseInt(args[2]); }
            catch (NumberFormatException ignored) { }
        }
        if (distance < 0 || distance > MAX_DISPLAY_DISTANCE) {
            Presentation.chat(sender, "core", "chat.storage-view-distance-usage",
                "<red>Enter a whole number from 0 to {arg_0}. Use 0 for unlimited distance.</red>", MAX_DISPLAY_DISTANCE);
            return;
        }
        FileConfiguration config = getConfig();
        Object previous = config.contains(DISPLAY_DISTANCE, true) ? config.get(DISPLAY_DISTANCE) : null;
        config.set(DISPLAY_DISTANCE, distance);
        try {
            saveConfig();
        } catch (IllegalStateException error) {
            config.set(DISPLAY_DISTANCE, previous);
            getLogger().log(java.util.logging.Level.WARNING, "Could not save barrel display distance", error);
            Presentation.chat(sender, "core", "chat.storage-view-distance-error", "<red>Could not save the barrel display distance.</red>");
            return;
        }
        showViewDistance(sender, "chat.storage-view-distance-saved", "Barrel display distance set to {arg_0}.");
    }

    private void showViewDistance(CommandSender sender, String key, String message) {
        int distance = displayDistance();
        Presentation.chat(sender, "core", key, message, distance == 0 ? "unlimited" : distance + " blocks");
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        displays = new BarrelDisplays(this);
        getServer().getPluginManager().registerEvents(displays, this);
        getServer().getPluginManager().registerEvents(new BarrelInventoryListener(this), this);
        setup();
        getLogger().info("Registered Small, Medium and Big barrels for Paper 1.21.8 / SlimefunUnited.");
    }

    @Override public void onDisable() { if (displays != null) displays.close(); }
    @Override public String getBugTrackerURL() { return null; }
    public BarrelDisplays displays() { return displays; }

    public static String color(String value) { return ChatColor.translateAlternateColorCodes('&', value); }

    public static ItemStack named(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(name));
        if (lore.length > 0) meta.setLore(Arrays.stream(lore).map(Barrels::color).toList());
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack style(String path, ItemStack item) {
        return host().presentation().decorate("storage", path, item);
    }

    public ItemStack style(String path, ItemStack item, Map<String, ?> tokens) {
        return host().presentation().decorate("storage", path, item, tokens);
    }

    boolean canDestroyInResidence(Block block, Player player) {
        var residence = getServer().getPluginManager().getPlugin("Residence");
        if (residence == null || !residence.isEnabled()) return false;
        try {
            var loader = residence.getClass().getClassLoader();
            Class<?> managerType = loader.loadClass("com.bekvon.bukkit.residence.protection.ResidenceManager");
            Class<?> claimType = loader.loadClass("com.bekvon.bukkit.residence.protection.ClaimedResidence");
            Class<?> permissionsType = loader.loadClass("com.bekvon.bukkit.residence.protection.ResidencePermissions");
            Class<?> flagsType = loader.loadClass("com.bekvon.bukkit.residence.protection.FlagPermissions");
            var lookup = MethodHandles.publicLookup();
            // Exact method lookup avoids loading Residence's other optional integrations.
            Object manager = lookup.findVirtual(residence.getClass(), "getResidenceManager", MethodType.methodType(managerType)).invoke(residence);
            Object claim = lookup.findVirtual(managerType, "getByLoc", MethodType.methodType(claimType, Location.class))
                .invoke(manager, block.getLocation());
            if (claim == null) return false;
            Object permissions = lookup.findVirtual(claimType, "getPermissions", MethodType.methodType(permissionsType)).invoke(claim);
            UUID playerId = player.getUniqueId();
            boolean member = playerId.equals(lookup.findVirtual(claimType, "getOwnerUUID", MethodType.methodType(UUID.class)).invoke(claim));
            var parent = lookup.findVirtual(flagsType, "getParent", MethodType.methodType(flagsType));
            var flagsById = lookup.findVirtual(flagsType, "getPlayerFlags", MethodType.methodType(Map.class, UUID.class));
            var flagsByName = lookup.findVirtual(flagsType, "getPlayerFlags", MethodType.methodType(Map.class, String.class));
            for (Object flags = permissions; !member && flags != null; flags = parent.invoke(flags)) {
                Map<?, ?> playerFlags = (Map<?, ?>) flagsById.invoke(flags, playerId);
                Map<?, ?> namedFlags = (Map<?, ?>) flagsByName.invoke(flags, player.getName());
                member = (playerFlags != null && !playerFlags.isEmpty()) || (namedFlags != null && !namedFlags.isEmpty());
            }
            return member && (boolean) lookup.findVirtual(permissionsType, "playerHas",
                MethodType.methodType(boolean.class, Player.class, String.class, boolean.class))
                .invoke(permissions, player, "destroy", false);
        } catch (VirtualMachineError | ThreadDeath fatal) {
            throw fatal;
        } catch (Throwable failure) {
            getLogger().log(java.util.logging.Level.WARNING, "Cannot check Residence barrel removal at " + block.getLocation(), failure);
            return false;
        }
    }

    public String menuTitle(String title){var section=host().presentation().menu("storage","menu");return color(section==null?title:section.getString("title","%default_title%").replace("%default_title%",title));}
    private static ItemStack vanilla(Material m) { return new ItemStack(m); }

    private void setup() {
        ItemStack guideIcon = named(Material.BARREL, "&aStorage", "", "&a> Click to open");
        ItemGroup group = new ItemGroup(new NamespacedKey(this, "barrels"), style("guide.category", guideIcon), 2) {
            @Override public ItemStack getItem(Player player) {
                return style("guide.category", super.getItem(player));
            }
        };
        String[] ids = {"BARREL_SMALL", "BARREL_MEDIUM", "BARREL_BIG", "BARREL_LARGE", "BARREL_GIGANTIC"};
        String[] names = {"&9Barrel &7- &eSmall", "&9Barrel &7- &eMedium", "&9Barrel &7- &eBig", "&9Barrel &7- &eLarge", "&3Deep Storage Unit"};
        Material[] materials = {Material.OAK_LOG, Material.SPRUCE_LOG, Material.DARK_OAK_LOG, Material.ACACIA_LOG, Material.DIAMOND_BLOCK};
        int[] capacities = {4096, 8192, 16384, 32768, 1048576};
        SlimefunItemStack[] barrels = new SlimefunItemStack[5];
        for (int i = 0; i < 5; i++) {
            String capacity = "&8⇨ &7Capacity: " + (capacities[i] / 64) + " Stacks";
            ItemStack appearance = i == 4
                ? named(materials[i], names[i], "", "&4End-Game Storage Solution", "", capacity)
                : named(materials[i], names[i], "", "&fStores a lot of a single item", "", capacity);
            barrels[i] = new SlimefunItemStack(ids[i], host().presentation().decorateText("storage", "items." + ids[i], appearance));
            ItemStack[] recipe;
            if (i < 4) {
                ItemStack slab = vanilla(Material.OAK_SLAB);
                ItemStack liner = getConfig().getBoolean("options.plastic-recipe", true) ? SlimefunItems.PLASTIC_SHEET : vanilla(Material.CAULDRON);
                recipe = new ItemStack[] {slab, liner, slab, slab, i == 0 ? vanilla(Material.CHEST) : barrels[i - 1], slab, slab, SlimefunItems.MAGNESIUM_INGOT, slab};
            } else {
                recipe = new ItemStack[] {SlimefunItems.REINFORCED_PLATE, vanilla(Material.ENDER_CHEST), SlimefunItems.REINFORCED_PLATE,
                    SlimefunItems.PLASTIC_SHEET, barrels[3], SlimefunItems.PLASTIC_SHEET,
                    SlimefunItems.REINFORCED_PLATE, SlimefunItems.BLISTERING_INGOT_3, SlimefunItems.REINFORCED_PLATE};
            }
            Barrel barrel = new Barrel(this, group, barrels[i], i < 3 ? recipe : new ItemStack[9], capacities[i], barrels[i].getItemMeta().getDisplayName());
            if (i >= 3) {
                // Retain handlers for already placed blocks so removing these tiers cannot delete contents.
                barrel.setHidden(true);
                barrel.setRecipeType(RecipeType.NULL);
            }
            barrel.register(this);
            if (i >= 3) barrel.setHidden(true); // Override old hide-in-guide: false settings too.
        }
        ItemStack redstone = vanilla(Material.REDSTONE);
        for (int i = 1; i <= 3; i++) {
            ItemStack lead = SlimefunItems.LEAD_INGOT, steel = SlimefunItems.DAMASCUS_STEEL_INGOT;
            String[] roman = {"I", "II", "III"};
            String[] tiers = {"&bSmall &8⇨ &bMedium", "&bMedium &8⇨ &bBig", "&bBig &8⇨ &bLarge"};
            module(group, "STRUCT_UPGRADE_" + i, Material.ITEM_FRAME, "&9Structural Upgrade &7- &e" + roman[i - 1], new String[] {tiers[i - 1]},
                new ItemStack[] {lead, steel, lead, steel, barrels[i], steel, lead, steel, lead});
        }
        ItemStack diamond = vanilla(Material.DIAMOND), paper = vanilla(Material.PAPER);
        module(group, "BIO_PROTECTION", Material.ITEM_FRAME, "&9Biometric Protection", new String[] {"", "&fPrevents other people", "&ffrom accessing your barrel."},
            new ItemStack[] {redstone, diamond, redstone, diamond, paper, diamond, redstone, diamond, redstone});
    }

    private void module(ItemGroup group, String id, Material material, String name, String[] lore, ItemStack[] recipe) {
        ItemStack appearance = host().presentation().decorateText("storage", "items." + id, named(material, name, lore));
        SlimefunItem item = new SlimefunItem(group, new SlimefunItemStack(id, appearance), RecipeType.ENHANCED_CRAFTING_TABLE, recipe);
        item.addItemHandler((ItemUseHandler) event -> BarrelModules.use(id, event));
        if (id.equals("STRUCT_UPGRADE_3")) {
            item.setHidden(true);
            item.setRecipeType(RecipeType.NULL);
            item.setRecipe(new ItemStack[9]);
        }
        item.register(this);
        if (id.equals("STRUCT_UPGRADE_3")) item.setHidden(true);
    }
}
