package cz.hxteascral.slimextra.addons.cargo;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import cz.hxteascral.slimextra.SlimeXtra;
import cz.hxteascral.slimextra.core.ItemTooltips;
import cz.hxteascral.slimextra.presentation.Presentation;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.attributes.Rechargeable;
import io.github.thebusybiscuit.slimefun4.core.handlers.ItemUseHandler;
import io.github.thebusybiscuit.slimefun4.core.networks.cargo.CargoNet;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems;
import io.github.thebusybiscuit.slimefun4.implementation.items.SimpleSlimefunItem;
import io.github.thebusybiscuit.slimefun4.libraries.dough.protection.Interaction;
import io.github.thebusybiscuit.slimefun4.utils.ChargeUtils;
import io.github.thebusybiscuit.slimefun4.utils.LoreBuilder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/** Adapts the LiteXpansion Cargo Configurator workflow for Slimefun United. */
public final class CargoCloner extends SimpleSlimefunItem<ItemUseHandler> implements Listener, Rechargeable {
    private static final int CAPACITY = 200;
    private static final String INPUT = SlimefunItems.CARGO_INPUT_NODE.getItemId();
    private static final String OUTPUT = SlimefunItems.CARGO_OUTPUT_NODE.getItemId();
    private static final String ADVANCED_OUTPUT = SlimefunItems.CARGO_OUTPUT_NODE_2.getItemId();
    private static final String FREQUENCY = "frequency";
    private static final List<String> FILTER_SETTINGS = List.of("filter-type", "filter-lore", "filter-durability");
    /** Only input nodes have these, and they are off unless a node says otherwise. */
    private static final List<String> INPUT_SETTINGS = List.of("round-robin", "smart-fill");
    private static final String NAME = "&6Cargo Cloner";
    private static final String COPIED_NODE = "%copied_node%";

    private final NamespacedKey nodeType;
    private final NamespacedKey frequency;
    private final List<String> tooltip;

    public static void install(SlimeXtra plugin) {
        NamespacedKey tools = new NamespacedKey(Slimefun.instance(), "tools");
        ItemGroup group = Slimefun.getRegistry().getAllItemGroups().stream()
            .filter(candidate -> candidate.getKey().equals(tools))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Slimefun Tools category is unavailable"));
        group.setCrossAddonItemGroup(true);
        CargoCloner cloner = new CargoCloner(plugin, group, plugin.getConfig().getStringList("cargo-cloner.tooltip"));
        cloner.register(plugin);
        // Its text changes with the copied settings, so Slimefun has to arrange whatever it says
        ItemTooltips.arrange(cloner.getId(), cloner.getItem().getItemMeta());
        plugin.getServer().getPluginManager().registerEvents(cloner, plugin);
    }

    private CargoCloner(SlimeXtra plugin, ItemGroup group, List<String> tooltip) {
        super(group, createItem(plugin, tooltip),
            RecipeType.ENHANCED_CRAFTING_TABLE, new ItemStack[] {
                SlimefunItems.HARDENED_METAL_INGOT, SlimefunItems.BASIC_CIRCUIT_BOARD, SlimefunItems.HARDENED_METAL_INGOT,
                new ItemStack(Material.REDSTONE), SlimefunItems.CARGO_MANAGER, new ItemStack(Material.REDSTONE),
                SlimefunItems.HARDENED_METAL_INGOT, new ItemStack(Material.COMPASS), SlimefunItems.HARDENED_METAL_INGOT
            });
        this.tooltip = List.copyOf(tooltip);
        nodeType = new NamespacedKey(plugin, "cargo_cloner_type");
        frequency = new NamespacedKey(plugin, "cargo_cloner_" + FREQUENCY);
    }

    private static SlimefunItemStack createItem(SlimeXtra plugin, List<String> tooltip) {
        var item = new SlimefunItemStack("SLIMEXTRA_CARGO_CLONER", Material.SHEARS, NAME);
        var meta = item.getItemMeta();
        String name = plugin.getConfig().getString("cargo-cloner.name", NAME);
        meta.displayName(Presentation.component(name.isBlank() ? NAME : name));
        var lore = new ArrayList<>(renderTooltip(tooltip, null));
        lore.add(LegacyComponentSerializer.legacyAmpersand().deserialize(LoreBuilder.powerCharged(0, CAPACITY)));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public float getMaxItemCharge(ItemStack item) {
        return CAPACITY;
    }

    private static void tell(Player player, String key, String fallback) {
        cz.hxteascral.slimextra.presentation.Presentation.chat(player, "core", "chat.cargo-" + key, fallback);
    }

    private boolean consumeEnergy(ItemStack tool, Player player) {
        if (removeItemCharge(tool, 1)) return true;
        tell(player, "charge", "§cCharge the Cargo Cloner in a Charging Bench first.");
        return false;
    }

    @Override
    public ItemUseHandler getItemHandler() {
        return event -> {
            if (interact(event.getInteractEvent(), true)) {
                event.cancel();
            }
        };
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onLeftClick(PlayerInteractEvent event) {
        if (event.getAction() == Action.LEFT_CLICK_BLOCK
            && event.useInteractedBlock() != Event.Result.DENY
            && event.useItemInHand() != Event.Result.DENY
            && event.getHand() == EquipmentSlot.HAND
            && (event.getMaterial() == Material.SHEARS || event.getMaterial() == Material.COMPASS)
            && isItem(event.getItem())
            && canUse(event.getPlayer(), true)
            && interact(event, false)) {
            event.setCancelled(true);
        }
    }

    private boolean interact(PlayerInteractEvent event, boolean copying) {
        if (event.getHand() != EquipmentSlot.HAND) return false;
        var player = event.getPlayer();
        ItemStack tool = event.getItem();
        if (tool == null) return false;
        if (copying && player.isSneaking()) {
            if (!tool.getItemMeta().getPersistentDataContainer().has(nodeType, PersistentDataType.STRING)) {
                tell(player, "nothing", "§eThere are no copied settings to clear.");
                return true;
            }
            if (!consumeEnergy(tool, player)) return true;
            save(tool, null, null, List.of(), List.of());
            tell(player, "cleared", "§eCleared copied cargo settings.");
            return true;
        }

        var block = event.getClickedBlock();
        if (block == null || event.useInteractedBlock() == Event.Result.DENY) return false;
        var location = block.getLocation();
        var data = StorageCacheUtils.getBlock(location);
        if (data == null || data.isPendingRemove()) return false;
        String id = data.getSfId();
        if (!id.equals(INPUT) && !id.equals(OUTPUT) && !id.equals(ADVANCED_OUTPUT)) return false;
        if (!player.hasPermission("slimefun.cargo.bypass")
            && !Slimefun.getProtectionManager().hasPermission(player, location, Interaction.INTERACT_BLOCK)) {
            Slimefun.getLocalization().sendMessage(player, "inventory.no-access", true);
            return true;
        }
        var node = SlimefunItem.getById(id);
        if (node == null || !node.canUse(player, true)) return true;
        if (!data.isDataLoaded()) {
            StorageCacheUtils.requestLoad(data);
            tell(player, "loading", "§eThis cargo node is loading. Try again in a moment.");
            return true;
        }

        if (copying) {
            if (!consumeEnergy(tool, player)) return true;
            List<String> filters = id.equals(OUTPUT) ? List.of() : FILTER_SETTINGS.stream()
                .map(data::getData).toList();
            List<String> modes = !id.equals(INPUT) ? List.of() : INPUT_SETTINGS.stream()
                .map(setting -> String.valueOf(Boolean.parseBoolean(data.getData(setting)))).toList();
            save(tool, id, data.getData(FREQUENCY), filters, modes);
            tell(player, "copied", "§aCopied cargo node settings.");
            return true;
        }

        var stored = tool.getItemMeta().getPersistentDataContainer();
        String copiedType = stored.get(nodeType, PersistentDataType.STRING);
        if (copiedType == null || !copiedType.equals(id)) {
            if (copiedType == null) tell(player, "copy-first", "§cCopy a cargo node's settings first.");
            else tell(player, "type", "§cUse a cargo node of the same type.");
            return true;
        }
        if (!consumeEnergy(tool, player)) return true;
        data.setData(FREQUENCY, stored.getOrDefault(frequency, PersistentDataType.STRING, "0"));
        if (!id.equals(OUTPUT)) {
            for (String setting : FILTER_SETTINGS) {
                String value = stored.get(settingKey(setting), PersistentDataType.STRING);
                if (value == null) {
                    data.removeData(setting);
                } else {
                    data.setData(setting, value);
                }
            }
        }
        if (id.equals(INPUT)) {
            for (String setting : INPUT_SETTINGS) {
                // Copies made before these settings were supported leave them alone
                String value = stored.get(settingKey(setting), PersistentDataType.STRING);
                if (value != null) data.setData(setting, value);
            }
        }
        var menu = data.getBlockMenu();
        if (menu != null) {
            menu.getPreset().newInstance(menu, block);
        }
        var network = CargoNet.getNetworkFromLocation(location);
        if (network != null) network.markCargoNodeConfigurationDirty(location);
        tell(player, "applied", "§aApplied cargo node settings.");
        return true;
    }

    private void save(ItemStack tool, String type, String channel, List<String> filters, List<String> modes) {
        var meta = tool.getItemMeta();
        var stored = meta.getPersistentDataContainer();
        stored.remove(nodeType);
        stored.remove(frequency);
        FILTER_SETTINGS.forEach(setting -> stored.remove(settingKey(setting)));
        INPUT_SETTINGS.forEach(setting -> stored.remove(settingKey(setting)));
        if (type != null) {
            stored.set(nodeType, PersistentDataType.STRING, type);
            if (channel != null) stored.set(frequency, PersistentDataType.STRING, channel);
            for (int index = 0; index < filters.size(); index++) {
                String value = filters.get(index);
                if (value != null) stored.set(settingKey(FILTER_SETTINGS.get(index)), PersistentDataType.STRING, value);
            }
            for (int index = 0; index < modes.size(); index++) {
                stored.set(settingKey(INPUT_SETTINGS.get(index)), PersistentDataType.STRING, modes.get(index));
            }
        }
        String copiedName = type == null ? null : ChatColor.stripColor(SlimefunItem.getById(type).getItemName());
        float charge = ChargeUtils.getCharge(meta);
        meta.lore(renderTooltip(tooltip, copiedName));
        ChargeUtils.setCharge(meta, charge, CAPACITY);
        ItemTooltips.arrange(getId(), meta);
        tool.setItemMeta(meta);
    }

    private static List<Component> renderTooltip(List<String> tooltip, String copiedName) {
        return tooltip.stream()
            .filter(line -> copiedName != null || !line.contains(COPIED_NODE))
            .map(line -> Presentation.component(copiedName == null ? line : line.replace(COPIED_NODE, copiedName)))
            .toList();
    }

    private NamespacedKey settingKey(String setting) {
        return new NamespacedKey(frequency.namespace(), "cargo_cloner_" + setting);
    }
}
