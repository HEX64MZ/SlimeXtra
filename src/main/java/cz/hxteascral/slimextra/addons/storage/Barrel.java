package cz.hxteascral.slimextra.addons.storage;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.attributes.WitherProof;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockBreakHandler;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockPlaceHandler;
import io.github.thebusybiscuit.slimefun4.utils.itemstack.ItemStackWrapper;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.libraries.dough.protection.Interaction;
import me.mrCookieSlime.Slimefun.Objects.handlers.BlockTicker;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenuPreset;
import me.mrCookieSlime.Slimefun.api.inventory.DirtyChestMenu;
import me.mrCookieSlime.Slimefun.api.item_transport.ItemTransportFlow;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.persistence.PersistentDataType;
import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ChestMenu.AdvancedMenuClickHandler;
import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ClickAction;
import cz.hxteascral.slimextra.addons.tinkertools.slimefun.ModifierText;
import cz.hxteascral.slimextra.core.ItemTooltips;
import cz.hxteascral.slimextra.presentation.Presentation;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public final class Barrel extends SlimefunItem implements WitherProof {
    @FunctionalInterface
    private interface BarrelClickHandler extends AdvancedMenuClickHandler {
        @Override default boolean onClick(Player player, int slot, ItemStack item, ClickAction action) {
            return false;
        }
    }

    private static final class DropLimitException extends IllegalStateException {
        DropLimitException() { super("Too many barrel stacks to drop safely at once"); }
    }
    public static final int INPUT = 10, OUTPUT = 11, TEMPLATE = 22, STATUS = 16;
    private static final int SYPHON = 14;
    private static final NamespacedKey TEMPLATE_DATA = new NamespacedKey("slimextra", "barrel_template");
    private static final NamespacedKey CAPACITY_ICON = new NamespacedKey("slimextra", "barrel_capacity");
    private static final java.util.Map<BlockMenu, ItemStack> templates = new java.util.WeakHashMap<>();
    private static final java.util.Map<BlockMenu, ItemStack> refreshedTemplates = new java.util.WeakHashMap<>();
    private static final int[] INPUT_BORDER = {0, 1, 9, 18, 19};
    private static final int[] OUTPUT_BORDER = {2, 3, 12, 20, 21};
    private static final int[] CONTROLS = {4, 5, 6, 7, 8, 13, 15, 17, 23, 24, 25, 26};
    public static final String LEGACY_MARKER = "§b§a§r§r§e§l";
    private static final String TEMPLATE_FORMAT = "template-format";
    private static final String PLAIN_TEMPLATE = "plain-v1";
    private final Barrels plugin;
    private final int baseCapacity;
    private record StatusState(int count,int capacity,int revision){}
    private final java.util.Map<BlockMenu,StatusState> statusStates=new java.util.WeakHashMap<>();

    public Barrel(Barrels plugin, ItemGroup group, SlimefunItemStack item, ItemStack[] recipe, int capacity, String title) {
        super(group, item, RecipeType.ENHANCED_CRAFTING_TABLE, recipe);
        this.plugin = plugin;
        baseCapacity = capacity;
        new BlockMenuPreset(item.getItemId(), plugin.menuTitle(title)) {
            @Override public void init() {
                setSize(27);
                drawBackground(controlPane(), CONTROLS);
                drawBackground(plugin.style("menu.input-border", Barrels.named(Material.BLUE_STAINED_GLASS_PANE, " ")), INPUT_BORDER);
                drawBackground(plugin.style("menu.output-border", Barrels.named(Material.RED_STAINED_GLASS_PANE, " ")), OUTPUT_BORDER);
                addItem(SYPHON, syphonIcon());
                // Slot 16 was the output in older menus. Let the saved item load before drawing it.
                addMenuClickHandler(STATUS, (p, s, i, a) -> false);
                addMenuClickHandler(TEMPLATE, (p, s, i, a) -> false);
                addMenuClickHandler(OUTPUT, (BarrelClickHandler) (event, p, s, i, a) ->
                    !event.isCancelled() && event.getView().getTopInventory().getHolder(false) instanceof BlockMenu menu
                        && !menu.locked() && canAccess(menu.getBlock(), p) && canTakeOutput(event));
                addMenuClickHandler(SYPHON, (BarrelClickHandler) (event, player, s, i, a) -> {
                    if (!event.isCancelled() && event.getView().getTopInventory().getHolder(false) instanceof BlockMenu menu
                            && !menu.locked() && canAccess(menu.getBlock(), player)) {
                        if (event.getClick() == ClickType.RIGHT) syphon(menu, player, true);
                        else if (event.getClick() == ClickType.LEFT) syphon(menu, player, false);
                    }
                    return false;
                });
            }
            @Override public boolean canOpen(Block b, Player p) {
                if (!Barrel.canAccess(b, p)) return false;
                if (data(b, "display-facing") == null) {
                    double dx = p.getLocation().getX() - b.getX() - .5;
                    double dz = p.getLocation().getZ() - b.getZ() - .5;
                    BarrelDisplays.setFacing(b, Math.abs(dx) > Math.abs(dz)
                        ? (dx > 0 ? org.bukkit.block.BlockFace.EAST : org.bukkit.block.BlockFace.WEST)
                        : (dz > 0 ? org.bukkit.block.BlockFace.SOUTH : org.bukkit.block.BlockFace.NORTH));
                }
                return true;
            }
            @Override public void newInstance(BlockMenu menu, Block b) { refreshStatus(b, menu); }
            @Override public int[] getSlotsAccessedByItemTransport(ItemTransportFlow flow) {
                return flow == ItemTransportFlow.WITHDRAW ? new int[] {OUTPUT} : new int[0];
            }
            @Override public int[] getSlotsAccessedByItemTransport(DirtyChestMenu menu, ItemTransportFlow flow, ItemStack item) {
                if (flow == ItemTransportFlow.WITHDRAW) return new int[] {OUTPUT};
                if (!(menu instanceof BlockMenu blockMenu)) return new int[0];
                return acceptsInput(blockMenu, item) ? new int[] {INPUT} : new int[0];
            }
        };
        addItemHandler(new BlockPlaceHandler(false) {
            @Override public void onPlayerPlace(BlockPlaceEvent e) {
                if (getId().equals("BARREL_LARGE") || getId().equals("BARREL_GIGANTIC")) {
                    e.setCancelled(true);
                    cz.hxteascral.slimextra.presentation.Presentation.chat(e.getPlayer(),"storage","chat.barrel-78","&cOnly Small, Medium and Big barrels are available.");
                    return;
                }
                data(e.getBlockPlaced(), "owner", e.getPlayer().getUniqueId().toString());
                data(e.getBlockPlaced(), "whitelist", "");
                data(e.getBlockPlaced(), "capacity", Integer.toString(baseCapacity));
                BarrelDisplays.setFacing(e.getBlockPlaced(), e.getPlayer().getFacing().getOppositeFace());
            }
        }, breakHandler(), new BlockTicker() {
            @Override public boolean isSynchronized() { return true; }
            @Override public void tick(Block b, SlimefunItem item, SlimefunBlockData data) {
                Barrel.this.update(b);
                plugin.displays().update(b, getCapacity(b));
            }
        });
    }

    BlockBreakHandler breakHandler() {
        return new BlockBreakHandler(false, true) {
            @Override public boolean isExplosionAllowed(Block b) {
                return false;
            }
            @Override public void onPlayerBreak(BlockBreakEvent e, ItemStack tool, List<ItemStack> drops) {
                Block block = e.getBlock();
                Player player = e.getPlayer();
                try {
                    if (!canBreak(block, player)) {
                        e.setCancelled(true);
                        Presentation.chat(player, "storage", "chat.break-denied", "&cYou cannot break this barrel.");
                        return;
                    }
                    // Slimefun's creative filter suppresses every item in its drops list,
                    // including stored contents. Preserve those contents like a vanilla container.
                    collectDrops(e.getBlock(), drops, e.getPlayer().getGameMode() == GameMode.CREATIVE && e.isDropItems());
                } catch (DropLimitException tooMany) {
                    e.setCancelled(true);
                    cz.hxteascral.slimextra.presentation.Presentation.chat(e.getPlayer(),"storage","chat.barrel-114","&cWithdraw some items before breaking this barrel: too many stacks would drop at once.");
                } catch (RuntimeException failure) {
                    // Slimefun catches handler errors and would otherwise still remove the block data.
                    e.setCancelled(true);
                    plugin.getLogger().log(Level.SEVERE, "Cannot safely recover barrel contents at " + e.getBlock().getLocation(), failure);
                }
            }
            @Override public void onExplode(Block b, List<ItemStack> drops) { collectDrops(b, drops); }
        };
    }

    /** WitherProof also keeps barrels out of every other explosion; withers need no extra reaction. */
    @Override public void onAttack(Block block, Wither wither) { }

    private boolean canBreak(Block block, Player player) {
        String owner = data(block, "owner");
        if (owner == null || owner.equals(player.getUniqueId().toString()) || player.hasPermission("slimextra.admin")) {
            return true;
        }
        BlockMenu menu = StorageCacheUtils.getMenu(block.getLocation());
        if (menu == null || stored(block) > 0 || !empty(menu.getItemInSlot(INPUT))) return false;
        migrateOutput(menu);
        return empty(menu.getItemInSlot(OUTPUT)) && plugin.canDestroyInResidence(block, player);
    }

    public static String data(Block b, String key) { return StorageCacheUtils.getData(b.getLocation(), key); }
    public static void data(Block b, String key, String value) {
        if (value == null) StorageCacheUtils.removeData(b.getLocation(), key);
        else StorageCacheUtils.setData(b.getLocation(), key, value);
    }
    public static int stored(Block b) {
        String value = data(b, "storedItems");
        return value == null ? 0 : readNumber(value, "storedItems", 0);
    }
    public int getCapacity(Block b) {
        String value = data(b, "capacity");
        if (value == null) {
            int capacity = baseCapacity;
            for (int tier = 1; tier <= 3; tier++) if (data(b, "STRUCT_" + tier) != null) capacity += 4096 << tier;
            data(b, "capacity", Integer.toString(capacity));
            return capacity;
        }
        return readNumber(value, "capacity", 1);
    }
    private static int readNumber(String value, String key, int minimum) {
        try {
            int result = Integer.parseInt(value);
            if (result >= minimum) return result;
        } catch (NumberFormatException ignored) { }
        throw new IllegalStateException("Invalid barrel " + key + ": " + value);
    }
    static boolean retired(String id) {
        return "BARREL_LARGE".equals(id) || "BARREL_GIGANTIC".equals(id);
    }
    static int percentage(int amount, int capacity) {
        if (capacity <= 0) throw new IllegalStateException("Invalid barrel capacity: " + capacity);
        return (int) Math.clamp(Math.round(amount * 100.0 / capacity), 0L, 100L);
    }
    public static boolean canAccess(Block b, Player p) {
        if (!Slimefun.getProtectionManager().hasPermission(p, b.getLocation(), Interaction.INTERACT_BLOCK)) return false;
        if (p.hasPermission("slimefun.inventory.bypass") || data(b, "protected") == null) return true;
        String uuid = p.getUniqueId().toString();
        if (uuid.equals(data(b, "owner"))) return true;
        String whitelist = data(b, "whitelist");
        return whitelist != null && List.of(whitelist.split(";")).contains(uuid);
    }
    public static boolean empty(ItemStack item) {
        if (item == null || item.getAmount() <= 0) return true;
        Material type = item.getType();
        return type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR;
    }

    /** Remove only the original plugin's reserved template marker, preserving all actual item metadata. */
    public static ItemStack cleanTemplate(ItemStack template) {
        return copyTemplate(template, true);
    }
    private static ItemStack copyTemplate(ItemStack template, boolean legacy) {
        if (empty(template)) return null;
        ItemStack item = template.clone();
        item.setAmount(1);
        if (!legacy) return item;
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasLore()) {
            List<String> lore = new ArrayList<>(meta.getLore());
            // Paper canonicalizes the old formatting-only marker to an empty lore line.
            int last = lore.size() - 1;
            if (last >= 0 && (lore.get(last).equals(LEGACY_MARKER) || lore.get(last).isEmpty())) {
                lore.remove(last);
                meta.setLore(lore.isEmpty() ? null : lore);
                item.setItemMeta(meta);
            }
        }
        return item;
    }
    public static boolean matches(ItemStack item, ItemStack template) {
        return !empty(item) && !empty(template) && item.isSimilar(cleanTemplate(template));
    }
    public static ItemStack storedTemplate(Block b, ItemStack template) {
        String format = data(b, TEMPLATE_FORMAT);
        if (format != null && !PLAIN_TEMPLATE.equals(format)) throw new IllegalStateException("Unknown barrel template format: " + format);
        return copyTemplate(template, format == null);
    }
    private static boolean matchesStored(Block b, ItemStack item, ItemStack template) {
        if (empty(item) || empty(template)) return false;
        return item.isSimilar(PLAIN_TEMPLATE.equals(data(b, TEMPLATE_FORMAT)) ? template : storedTemplate(b, template));
    }
    private static ItemStack repairLegacyOutput(ItemStack output, ItemStack reference) {
        if (empty(output) || empty(reference) || output.isSimilar(reference)) return output;
        ItemStack repaired = cleanTemplate(output);
        if (!repaired.isSimilar(reference)) return output;
        repaired.setAmount(output.getAmount());
        return repaired;
    }
    private void migrateTemplate(Block b, BlockMenu menu) {
        String format = data(b, TEMPLATE_FORMAT);
        if (PLAIN_TEMPLATE.equals(format)) return;
        if (format != null) throw new IllegalStateException("Unknown barrel template format: " + format);
        ItemStack template = stored(b) > 0 ? cleanTemplate(template(menu)) : null;
        ItemStack output = menu.getItemInSlot(OUTPUT);
        ItemStack input = menu.getItemInSlot(INPUT);
        ItemStack reference = template != null ? template : input;
        // The broken build also leaked the marker onto output items. Only repair a stack
        // when removing that marker makes it identical to the reserve or pending input.
        ItemStack repaired = repairLegacyOutput(output, reference);
        if (repaired != output) replace(menu, OUTPUT, repaired);
        if (template != null) {
            storeTemplate(menu, template);
            data(b, TEMPLATE_FORMAT, PLAIN_TEMPLATE);
        }
    }
    /** Items stored before a tooltip changed must keep matching new ones. */
    private void refreshTooltips(BlockMenu menu) {
        ItemStack template = template(menu);
        boolean newTemplate = !empty(template) && refreshedTemplates.get(menu) != template;
        if (newTemplate) {
            ItemStack updated = upToDate(template);
            if (!template.equals(updated)) storeTemplate(menu, updated);
            refreshedTemplates.put(menu, template(menu));
        }
        // An idle barrel has nothing to compare, so it skips the metadata lookups.
        if (newTemplate || !empty(menu.getItemInSlot(INPUT))) {
            refreshSlot(menu, INPUT);
            refreshSlot(menu, OUTPUT);
        }
    }
    private static void refreshSlot(BlockMenu menu, int slot) {
        ItemStack item = menu.getItemInSlot(slot);
        if (empty(item)) return;
        ItemStack updated = upToDate(item);
        if (!item.equals(updated)) replace(menu, slot, updated);
    }
    /** A copy with its current text. Modifiers are stored in the server's language, as every player sees them in their own. */
    static ItemStack upToDate(ItemStack item) {
        if (empty(item) || !item.hasItemMeta()) return item;
        ItemStack updated = item.clone();
        ItemTooltips.refresh(updated);
        return ModifierText.inServerLanguage(updated);
    }
    private static void replace(BlockMenu menu, int slot, ItemStack item) {
        menu.replaceExistingItem(slot, item, false);
    }

    /** Runs on the server thread, keeping the reserve separate from the physical output stack. */
    public void update(Block b) {
        BlockMenu menu = StorageCacheUtils.getMenu(b.getLocation());
        if (menu == null || menu.locked()) return;
        migrateOutput(menu);
        int capacity = getCapacity(b);
        if (stored(b) > 0 && empty(template(menu))) throw new IllegalStateException("Missing stored item template at " + b.getLocation());
        migrateTemplate(b, menu);
        refreshTooltips(menu);
        int count = stored(b);
        ItemStack template = template(menu);
        ItemStack input = menu.getItemInSlot(INPUT);
        ItemStack bufferedOutput = menu.getItemInSlot(OUTPUT);
        boolean compatible = count > 0 ? matchesStored(b, input, template)
            : empty(bufferedOutput) || (!empty(input) && input.isSimilar(bufferedOutput));
        if (!empty(input) && compatible) {
            int accepted = Math.min(input.getAmount(), Math.max(0, capacity - count));
            if (accepted > 0) {
                if (count == 0) {
                    template = copyTemplate(input, false);
                    storeTemplate(menu, template);
                    data(b, TEMPLATE_FORMAT, PLAIN_TEMPLATE);
                }
                count += accepted;
                data(b, "storedItems", Integer.toString(count));
                ItemStack remaining = input.clone();
                remaining.setAmount(input.getAmount() - accepted);
                replace(menu, INPUT, empty(remaining) ? null : remaining);
            }
        }
        if (count > 0) {
            ItemStack output = menu.getItemInSlot(OUTPUT);
            // A full output stack needs neither an item clone nor an inventory write.
            if (empty(output) || (output.getAmount() < output.getMaxStackSize() && matchesStored(b, output, template))) {
                ItemStack actual = storedTemplate(b, template);
                int existing = empty(output) ? 0 : output.getAmount();
                int moved = Math.min(count, Math.max(0, actual.getMaxStackSize() - existing));
                if (moved > 0) {
                    actual.setAmount(existing + moved);
                    replace(menu, OUTPUT, actual);
                    count -= moved;
                    data(b, "storedItems", count == 0 ? null : Integer.toString(count));
                }
            }
        }
        refreshStatus(b, menu);
    }

    private void refreshStatus(Block b, BlockMenu menu) {
        migrateOutput(menu);
        int count = visibleCount(b, menu);
        int capacity = getCapacity(b);
        int revision = plugin.host().presentation().revision();
        StatusState previous = statusStates.get(menu);
        StatusState state = new StatusState(count, capacity, revision);
        if (state.equals(previous)) return;
        if (previous == null || previous.revision() != revision) {
            decorate(menu, INPUT_BORDER, plugin.style("menu.input-border", Barrels.named(Material.BLUE_STAINED_GLASS_PANE, " ")));
            decorate(menu, OUTPUT_BORDER, plugin.style("menu.output-border", Barrels.named(Material.RED_STAINED_GLASS_PANE, " ")));
            decorate(menu, CONTROLS, controlPane());
            replace(menu, SYPHON, syphonIcon());
            if (stored(b) > 0) {
                if (empty(template(menu))) throw new IllegalStateException("Missing stored item template at " + b.getLocation());
                migrateTemplate(b, menu);
                storeTemplate(menu, template(menu));
            } else {
                storeTemplate(menu, null);
            }
        }
        int percent = percentage(count, capacity);
        String color = percent < 25 ? "&2" : percent < 50 ? "&a" : percent < 75 ? "&e" : "&c";
        int bars = Math.clamp(percent / 5, 0, 20);
        ItemStack status = Barrels.named(Material.CAULDRON, "&7Capacity &8- &f" + count + "/" + capacity,
            "&8[" + color + ":".repeat(bars) + "&7" + ":".repeat(20 - bars) + "&8] &7- " + percent + "%");
        status = plugin.style("menu.status", status, java.util.Map.of(
            "%sfe_barrel_stored%", count, "%sfe_barrel_capacity%", capacity, "%sfe_barrel_percent%", percent));
        status.editPersistentDataContainer(pdc -> pdc.set(CAPACITY_ICON, PersistentDataType.BYTE, (byte) 1));
        replace(menu, STATUS, status);
        statusStates.put(menu, state);
    }

    private static void migrateOutput(BlockMenu menu) {
        ItemStack oldOutput = menu.getItemInSlot(STATUS);
        if (empty(oldOutput) || oldOutput.getPersistentDataContainer().has(CAPACITY_ICON, PersistentDataType.BYTE)) return;
        if (!empty(menu.getItemInSlot(OUTPUT))) {
            throw new IllegalStateException("Conflicting old and new barrel output slots at " + menu.getLocation());
        }
        replace(menu, OUTPUT, oldOutput);
        replace(menu, STATUS, null);
    }

    private ItemStack syphonIcon() {
        return plugin.style("menu.syphon", Barrels.named(Material.HOPPER, "&9Syphon",
            "&7Right click to deposit matching items", "&7Left click to withdraw into your inventory"));
    }

    private ItemStack controlPane() {
        return plugin.style("menu.background", Barrels.named(Material.BLACK_STAINED_GLASS_PANE, " "));
    }

    private static void decorate(BlockMenu menu, int[] slots, ItemStack item) {
        for (int slot : slots) replace(menu, slot, item.clone());
    }

    static ItemStack template(BlockMenu menu) {
        ItemStack saved = menu.getItemInSlot(TEMPLATE);
        if (empty(saved)) return null;
        ItemStack cached = templates.get(menu);
        if (cached != null) return cached;
        if (!saved.hasItemMeta()) return saved;
        byte[] bytes = saved.getPersistentDataContainer().get(TEMPLATE_DATA, PersistentDataType.BYTE_ARRAY);
        if (bytes == null) return saved;
        if (bytes.length == 0) return null;
        ItemStack sample = ItemStack.deserializeBytes(bytes);
        templates.put(menu, sample);
        return sample;
    }

    private void storeTemplate(BlockMenu menu, ItemStack template) {
        ItemStack pane = controlPane();
        byte[] bytes;
        if (empty(template)) {
            templates.remove(menu);
            bytes = new byte[0];
        } else {
            bytes = template.serializeAsBytes();
            templates.put(menu, template);
        }
        pane.editPersistentDataContainer(pdc -> pdc.set(TEMPLATE_DATA, PersistentDataType.BYTE_ARRAY, bytes));
        replace(menu, TEMPLATE, pane);
    }

    private static boolean canTakeOutput(InventoryClickEvent event) {
        return switch (event.getAction()) {
            case PICKUP_ALL, PICKUP_SOME, PICKUP_HALF, PICKUP_ONE, MOVE_TO_OTHER_INVENTORY,
                DROP_ALL_SLOT, DROP_ONE_SLOT, NOTHING -> true;
            case HOTBAR_SWAP -> event.getWhoClicked() instanceof Player player
                && empty(event.getHotbarButton() < 0 ? player.getInventory().getItemInOffHand()
                    : player.getInventory().getItem(event.getHotbarButton()));
            default -> false;
        };
    }

    void syphon(BlockMenu menu, Player player, boolean deposit) {
        Block block = menu.getBlock();
        update(block);
        refreshSlot(menu, OUTPUT);
        int reserve = stored(block);
        ItemStack output = menu.getItemInSlot(OUTPUT);
        ItemStack sample = reserve > 0 ? template(menu) : output;
        if (reserve > 0 && !empty(output) && !output.isSimilar(sample)) {
            Presentation.chat(player, "storage", "chat.syphon-inconsistent", "&cThe barrel output contains a different item. Take it out first.");
            return;
        }
        if (empty(sample)) {
            Presentation.chat(player, "storage", "chat.syphon-empty", "&7The barrel is empty.");
            return;
        }
        var inventory = player.getInventory();
        ItemStack[] contents = inventory.getStorageContents();
        if (deposit) {
            int space = Math.max(0, getCapacity(block) - visibleCount(block, menu));
            int moved = 0;
            for (int slot = 0; slot < contents.length && moved < space; slot++) {
                ItemStack item = contents[slot];
                if (empty(item) || !upToDate(item).isSimilar(sample)) continue;
                int amount = Math.min(space - moved, item.getAmount());
                contents[slot] = withAmount(item, item.getAmount() - amount);
                moved += amount;
            }
            if (moved == 0) {
                if (space == 0) Presentation.chat(player, "storage", "chat.syphon-full", "&cThe barrel is full.");
                else Presentation.chat(player, "storage", "chat.syphon-no-match", "&7You have no matching items.");
                return;
            }
            if (reserve == 0) {
                storeTemplate(menu, copyTemplate(sample, false));
                data(block, TEMPLATE_FORMAT, PLAIN_TEMPLATE);
            }
            inventory.setStorageContents(contents);
            data(block, "storedItems", Integer.toString(reserve + moved));
            update(block);
            Presentation.chat(player, "storage", "chat.syphon-deposit", "&aDeposited {arg_0} items.", moved);
        } else {
            int outputAmount = empty(output) ? 0 : output.getAmount();
            int stock = Math.addExact(reserve, outputAmount);
            int moved = 0;
            // Fill matching stacks before using empty inventory slots.
            for (int slot = 0; slot < contents.length && moved < stock; slot++) {
                ItemStack item = contents[slot];
                if (empty(item) || !upToDate(item).isSimilar(sample)) continue;
                int amount = Math.min(stock - moved, Math.max(0, item.getMaxStackSize() - item.getAmount()));
                if (amount == 0) continue;
                contents[slot] = withAmount(item, item.getAmount() + amount);
                moved += amount;
            }
            for (int slot = 0; slot < contents.length && moved < stock; slot++) {
                if (!empty(contents[slot])) continue;
                int amount = Math.min(stock - moved, sample.getMaxStackSize());
                contents[slot] = withAmount(sample, amount);
                moved += amount;
            }
            if (moved == 0) {
                Presentation.chat(player, "storage", "chat.syphon-inventory-full", "&cYour inventory has no room for this item.");
                return;
            }
            inventory.setStorageContents(contents);
            int outputTaken = Math.min(moved, outputAmount);
            if (outputTaken > 0) replace(menu, OUTPUT, withAmount(output, outputAmount - outputTaken));
            int remaining = reserve - (moved - outputTaken);
            data(block, "storedItems", remaining == 0 ? null : Integer.toString(remaining));
            if (remaining == 0) storeTemplate(menu, null);
            update(block);
            Presentation.chat(player, "storage", "chat.syphon-withdraw", "&aWithdrew {arg_0} items.", moved);
        }
    }

    private static ItemStack withAmount(ItemStack item, int amount) {
        return amount == 0 ? null : item.asQuantity(amount);
    }

    public static int visibleCount(Block b, BlockMenu menu) {
        int reserve = stored(b);
        ItemStack output = menu.getItemInSlot(OUTPUT);
        return Math.addExact(reserve, empty(output) ? 0 : output.getAmount());
    }
    static boolean acceptsInput(BlockMenu menu, ItemStack item) {
        if (menu.locked() || empty(item)) return false;

        ItemStack pending = menu.getItemInSlot(INPUT);
        Block block = menu.getBlock();
        boolean hasReserve = stored(block) > 0;
        ItemStack reference = hasReserve ? template(menu) : upToDate(menu.getItemInSlot(OUTPUT));
        if (empty(pending) && empty(reference)) return !hasReserve;

        ItemStack candidate = upToDate(transportStack(item));
        pending = upToDate(pending);
        if (!empty(pending) && (!candidate.isSimilar(pending) || pending.getAmount() >= pending.getMaxStackSize())) {
            return false;
        }
        if (hasReserve) return matchesStored(block, candidate, reference);
        if (empty(reference) || candidate.isSimilar(reference)) return true;
        // A drained legacy reserve can leave a marked output behind. Admit the
        // matching input so migrateTemplate can repair the output on the next tick.
        return data(block, TEMPLATE_FORMAT) == null && candidate.isSimilar(cleanTemplate(reference));
    }

    // Cargo's wrapper caches metadata for Slimefun comparisons. Paper's isSimilar
    // compares the backing stack, which on the wrapper only holds the base material.
    private static ItemStack transportStack(ItemStack item) {
        if (!(item instanceof ItemStackWrapper)) return item;
        ItemStack stack = ItemStack.of(item.getType());
        if (item.hasItemMeta()) stack.setItemMeta(item.getItemMeta());
        return stack;
    }

    private void checkDropLimit(Block b, BlockMenu menu) {
        if (menu == null) throw new IllegalStateException("Missing barrel inventory at " + b.getLocation());
        migrateOutput(menu);
        int count = stored(b);
        ItemStack template = template(menu);
        if (count > 0 && empty(template)) throw new IllegalStateException("Missing barrel item template at " + b.getLocation());
        int stackSize = count == 0 ? 64 : template.getMaxStackSize();
        if (stackSize < 1) throw new IllegalStateException("Invalid barrel stack size at " + b.getLocation());
        long stacks = (count + (long) stackSize - 1) / stackSize;
        if (!empty(menu.getItemInSlot(INPUT))) stacks++;
        if (!empty(menu.getItemInSlot(OUTPUT))) stacks++;
        for (String key : new String[] {"STRUCT_1", "STRUCT_2", "STRUCT_3", "protected"}) if (data(b, key) != null) stacks++;
        int limit = plugin.getConfig().getInt("options.max-break-drop-stacks", 4096);
        if (limit < 0) limit = 4096;
        if (limit > 0 && stacks > limit) throw new DropLimitException();
    }

    private void collectDrops(Block b, List<ItemStack> drops) {
        collectDrops(b, drops, false);
    }
    private void collectDrops(Block b, List<ItemStack> drops, boolean direct) {
        BlockMenu menu = StorageCacheUtils.getMenu(b.getLocation());
        if (menu == null) throw new IllegalStateException("Missing barrel inventory at " + b.getLocation());
        checkDropLimit(b, menu);
        int count = stored(b);
        if (count > getCapacity(b)) throw new IllegalStateException("Stored amount exceeds barrel capacity at " + b.getLocation());
        // Slimefun marks a block pending-remove before invoking this handler, which
        // suppresses metadata writes. Clean only local copies; a migration here could
        // strip legitimate lore twice if its format flag could not be persisted.
        ItemStack actual = count > 0 ? storedTemplate(b, template(menu)) : null;
        if (count > 0 && actual == null) throw new IllegalStateException("Cannot recover missing barrel template at " + b.getLocation());
        if (count > 0 && actual.getMaxStackSize() < 1) throw new IllegalStateException("Invalid stored item stack limit at " + b.getLocation());
        // Plan every drop before clearing a single slot. A failed validation must leave the barrel intact.
        List<ItemStack> planned = new ArrayList<>();
        String[] keys = {"STRUCT_1", "STRUCT_2", "STRUCT_3", "protected"};
        String[] ids = {"STRUCT_UPGRADE_1", "STRUCT_UPGRADE_2", "STRUCT_UPGRADE_3", "BIO_PROTECTION"};
        for (int i = 0; i < keys.length; i++) if (data(b, keys[i]) != null) {
            SlimefunItem module = SlimefunItem.getById(ids[i]);
            if (module == null) throw new IllegalStateException("Missing installed barrel module: " + ids[i]);
            planned.add(module.getItem().clone());
        }
        while (count > 0) {
            int amount = Math.min(count, actual.getMaxStackSize());
            ItemStack stack = actual.clone();
            stack.setAmount(amount);
            planned.add(stack);
            count -= amount;
        }
        ItemStack input = menu.getItemInSlot(INPUT);
        ItemStack output = menu.getItemInSlot(OUTPUT);
        if (data(b, TEMPLATE_FORMAT) == null) output = repairLegacyOutput(output, actual == null ? input : actual);
        if (!empty(input)) planned.add(input.clone());
        if (!empty(output)) planned.add(output.clone());
        if (direct) {
            List<org.bukkit.entity.Item> spawned = new ArrayList<>();
            try {
                for (ItemStack item : planned) spawned.add(b.getWorld().dropItemNaturally(b.getLocation(), item));
            } catch (RuntimeException failure) {
                spawned.forEach(org.bukkit.entity.Item::remove);
                throw failure;
            }
        } else drops.addAll(planned);
        plugin.displays().remove(b);
        replace(menu, INPUT, null);
        replace(menu, OUTPUT, null);
        templates.remove(menu);
        replace(menu, TEMPLATE, null);
        data(b, "storedItems", null);
    }
}
