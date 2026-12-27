package cz.hxteascral.slimextra.addons.audit;

import com.xzavier0722.mc.plugin.slimefun4.storage.controller.ASlimefunDataContainer;
import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunBlockData;
import com.xzavier0722.mc.plugin.slimefun4.storage.controller.SlimefunUniversalData;
import com.xzavier0722.mc.plugin.slimefun4.storage.controller.attributes.UniversalBlock;
import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import cz.hxteascral.slimextra.SlimeXtra;
import cz.hxteascral.slimextra.core.AddonModule;
import io.github.thebusybiscuit.slimefun4.api.events.PlayerRightClickEvent;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.core.handlers.BlockPlaceHandler;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems;
import io.github.thebusybiscuit.slimefun4.implementation.items.cargo.CargoNode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import me.mrCookieSlime.Slimefun.api.inventory.DirtyChestMenu;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.TileState;
import org.bukkit.block.Skull;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

public final class SlimefunAudit extends AddonModule implements Listener {
    private static final Set<String> ACTIONS = Set.of("place", "break", "open", "deposit", "withdraw", "pickup", "drop");
    private static final Set<String> CARGO_NODES = Set.of(SlimefunItems.CARGO_INPUT_NODE.getItemId(),
        SlimefunItems.CARGO_OUTPUT_NODE.getItemId(), SlimefunItems.CARGO_OUTPUT_NODE_2.getItemId());
    private static final int[] CARGO_FILTER_SLOTS = {19, 20, 21, 28, 29, 30, 37, 38, 39};
    private static final List<String> CARGO_SETTINGS = List.of("owner", "frequency", "index", "filter-type",
        "filter-lore", "filter-durability", "round-robin", "smart-fill");
    private static final String AIR = "minecraft:air";
    private final Set<UUID> inspectors = new HashSet<>();
    private final Map<CommandSender, Query> lastQueries = new WeakHashMap<>();
    private final Map<Inventory, Location> menuLocations = new WeakHashMap<>();
    private final Map<Player, InventorySample> samples = new HashMap<>();
    private final Map<BlockBreakEvent, AuditLog.Entry> breaks = new IdentityHashMap<>();
    private final Set<AuditLog.Position> changedDuringRecovery = new HashSet<>();
    private AuditLog log;
    private ExecutorService writer;
    private boolean recovering;

    private record InventorySample(Inventory inventory, AuditLog.Position position, Map<String, Integer> container,
                                   Map<String, Integer> player, UUID actor, String name, boolean includeVanilla) {}
    /** The block flag marks an inspected block, as opposed to a lookup around a player. */
    private record Query(long since, String user, String action, String item, AuditLog.Position center, int radius, int page,
                         boolean block) {
        Query withPage(int number) { return new Query(since, user, action, item, center, radius, number, block); }
    }

    @Override
    public void onEnable() {
        getCommand("sfaudit").setExecutor(this);
        getCommand("sfaudit").setTabCompleter(this);
        try {
            log = AuditLog.open(dataFile("history").toPath(), getLogger());
        } catch (Exception failure) {
            getLogger().log(Level.SEVERE, "Could not open Slimefun audit database", failure);
            return;
        }
        writer = Executors.newSingleThreadExecutor(job -> new Thread(job, "SlimeXtra audit database"));
        getServer().getPluginManager().registerEvents(this, host());
    }

    @Override
    public void onDisable() {
        org.bukkit.event.HandlerList.unregisterAll((Listener) this);
        if (writer == null) return;
        for (var entry : List.copyOf(samples.entrySet())) flushSample(entry.getKey(), entry.getValue());
        writer.execute(() -> {
            try {
                log.close();
            } catch (Exception failure) {
                getLogger().log(Level.SEVERE, "Could not close Slimefun audit database", failure);
            }
        });
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                getLogger().warning("Slimefun audit is still flushing its database.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        var block = event.getBlockPlaced();
        var data = StorageCacheUtils.getDataContainer(block.getLocation());
        var item = SlimefunItem.getByItem(event.getItemInHand());
        if (!event.canBuild() || data == null || item == null || !item.getId().equals(data.getSfId())) return;
        String previous = event.getBlockReplacedState() instanceof TileState
            ? null : event.getBlockReplacedState().getBlockData().getAsString();
        append(entry(event.getPlayer(), block.getLocation(), "place", data.getSfId(), 1,
            block.getBlockData().getAsString(), previous, settings(data)));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void beforeBreak(BlockBreakEvent event) {
        var block = event.getBlock();
        var location = block.getLocation();
        var data = StorageCacheUtils.getDataContainer(location);
        if (data == null || Slimefun.getIntegrations().isEventFaked(event)) return;
        breaks.put(event, entry(event.getPlayer(), location, "break", data.getSfId(), 1,
            block.getBlockData().getAsString(), AIR, settings(data)));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void afterBreak(BlockBreakEvent event) {
        var entry = breaks.remove(event);
        if (entry != null && !event.isCancelled()) append(entry);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) {
            var stack = event.getItem().getItemStack();
            logStack(player, event.getItem().getLocation(), "pickup", stack, stack.getAmount());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        var item = event.getItemDrop();
        logStack(event.getPlayer(), item.getLocation(), "drop", item.getItemStack(), item.getItemStack().getAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void rememberUniversalMenu(PlayerRightClickEvent event) {
        var block = event.getInteractEvent().getClickedBlock();
        if (block == null) return;
        var location = block.getLocation();
        if (StorageCacheUtils.getDataContainer(location) instanceof SlimefunUniversalData data
            && data.isDataLoaded() && data.getMenu() != null) {
            menuLocations.put(data.getMenu().toInventory(), location);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        var location = inventoryLocation(event.getInventory());
        if (location == null) return;
        var data = StorageCacheUtils.getDataContainer(location);
        if (data != null) append(entry(player, location, "open", data.getSfId(), 1, null, null, null));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) sample(player, event.getView());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) sample(player, event.getView());
    }

    private void sample(Player player, InventoryView view) {
        var inventory = view.getTopInventory();
        var location = inventoryLocation(inventory);
        if (location == null || location.getWorld() == null) return;
        var previous = samples.get(player);
        if (previous != null && previous.inventory().equals(inventory)) return;
        if (previous != null) flushSample(player, previous);
        boolean includeVanilla = StorageCacheUtils.getDataContainer(location) != null;
        var sample = new InventorySample(inventory, position(location), counts(inventory.getContents(), includeVanilla),
            playerItems(player, includeVanilla), player.getUniqueId(), player.getName(), includeVanilla);
        samples.put(player, sample);
        getServer().getScheduler().runTask(host(), () -> flushSample(player, sample));
    }

    private void flushSample(Player player, InventorySample sample) {
        if (!samples.remove(player, sample)) return;
        var container = counts(sample.inventory().getContents(), sample.includeVanilla());
        var playerItems = playerItems(player, sample.includeVanilla());
        var ids = new HashSet<>(sample.container().keySet());
        ids.addAll(container.keySet());
        for (String id : ids) {
            int moved = container.getOrDefault(id, 0) - sample.container().getOrDefault(id, 0);
            int playerDelta = playerItems.getOrDefault(id, 0) - sample.player().getOrDefault(id, 0);
            if (moved != 0 && playerDelta != 0 && Integer.signum(moved) != Integer.signum(playerDelta)) {
                int amount = Math.min(Math.abs(moved), Math.abs(playerDelta));
                append(new AuditLog.Entry(0, System.currentTimeMillis(), sample.actor(), sample.name(), sample.position(),
                    moved > 0 ? "deposit" : "withdraw", id, amount, null, null, null, false));
            }
        }
    }

    private Location inventoryLocation(Inventory inventory) {
        var holder = inventory.getHolder(false);
        if (holder instanceof BlockMenu menu) return menu.getLocation();
        if (holder instanceof DirtyChestMenu) return menuLocations.get(inventory);
        return inventory.getLocation();
    }

    private static Map<String, Integer> playerItems(Player player, boolean includeVanilla) {
        var items = counts(player.getInventory().getContents(), includeVanilla);
        add(items, player.getItemOnCursor(), includeVanilla);
        return items;
    }

    private static Map<String, Integer> counts(ItemStack[] stacks, boolean includeVanilla) {
        Map<String, Integer> counts = new HashMap<>();
        for (var stack : stacks) add(counts, stack, includeVanilla);
        return counts;
    }

    private static void add(Map<String, Integer> counts, ItemStack stack, boolean includeVanilla) {
        if (stack == null || stack.getType().isAir()) return;
        var item = stack.hasItemMeta() ? SlimefunItem.getByItem(stack) : null;
        if (item != null) counts.merge(item.getId(), stack.getAmount(), Integer::sum);
        else if (includeVanilla) counts.merge(stack.getType().getKey().toString().toUpperCase(Locale.ROOT),
            stack.getAmount(), Integer::sum);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        var player = event.getPlayer();
        inspectors.remove(player.getUniqueId());
        lastQueries.remove(player);
        var sample = samples.get(player);
        if (sample != null) flushSample(player, sample);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void inspect(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !inspectors.contains(event.getPlayer().getUniqueId())) return;
        var player = event.getPlayer();
        if (!SlimeXtra.allowed(player, "slimextra.audit.lookup")) {
            inspectors.remove(player.getUniqueId());
            return;
        }
        if (event.getClickedBlock() == null ||
            (event.getAction() != Action.LEFT_CLICK_BLOCK && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        event.setCancelled(true);
        lookup(player, new Query(0, null, null, null, position(event.getClickedBlock().getLocation()), 0, 1, true));
    }

    private void logStack(Player player, Location location, String action, ItemStack stack, int amount) {
        if (amount <= 0 || !stack.hasItemMeta()) return;
        var item = SlimefunItem.getByItem(stack);
        if (item != null) append(entry(player, location, action, item.getId(), amount, null, null, null));
    }

    private void append(AuditLog.Entry entry) {
        if (recovering && entry.isBlock()) changedDuringRecovery.add(entry.position());
        database(null, () -> log.append(entry));
    }

    private static AuditLog.Entry entry(Player player, Location location, String action, String item, int amount,
                                        String block, String previous, String settings) {
        return new AuditLog.Entry(0, System.currentTimeMillis(), player.getUniqueId(), player.getName(),
            position(location), action, item, amount, block, previous, settings, false);
    }

    private static AuditLog.Position position(Location location) {
        var world = location.getWorld();
        return new AuditLog.Position(world.getUID(), world.getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!SlimeXtra.allowed(sender, "slimextra.audit.lookup")) return true;
        if (writer == null) {
            AuditView.error(sender, "The audit database is unavailable. Check the server log.");
            return true;
        }
        try {
            switch (args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT)) {
                case "inspect" -> {
                    if (!(sender instanceof Player player)) throw new IllegalArgumentException("Use inspect in game.");
                    boolean enabled = inspectors.add(player.getUniqueId());
                    if (!enabled) inspectors.remove(player.getUniqueId());
                    AuditView.send(sender, enabled ? "inspect-on" : "inspect-off");
                }
                case "lookup" -> lookup(sender, parseQuery(sender, args));
                case "page" -> {
                    var last = lastQueries.get(sender);
                    if (last == null) throw new IllegalArgumentException("Inspect a block or run a lookup first.");
                    if (args.length != 2) throw new IllegalArgumentException("Use /sfe audit page <number>.");
                    lookup(sender, last.withPage(pageNumber(args[1])));
                }
                case "rollback", "restore" -> {
                    if (!SlimeXtra.allowed(sender, "slimextra.audit.rollback")) {
                        throw new IllegalArgumentException("You do not have permission to change Slimefun blocks.");
                    }
                    boolean preview = args.length > 1 && args[args.length - 1].equalsIgnoreCase("#preview");
                    var options = preview ? java.util.Arrays.copyOf(args, args.length - 1) : args;
                    boolean rollback = args[0].equalsIgnoreCase("rollback");
                    if (options.length == 2 && options[1].matches("[0-9]+")) {
                        recover(sender, Long.parseLong(options[1]), null, rollback, preview);
                    } else {
                        var query = parseQuery(sender, options);
                        if (query.since() == 0 || query.center() == null) {
                            throw new IllegalArgumentException("Supply an entry ID or both a time and an in-game radius.");
                        }
                        recover(sender, 0, query, rollback, preview);
                    }
                }
                default -> AuditView.help(sender);
            }
        } catch (IllegalArgumentException invalid) {
            AuditView.error(sender, invalid instanceof NumberFormatException ? "Invalid number." : invalid.getMessage());
        }
        return true;
    }

    private static int pageNumber(String value) {
        int page = Integer.parseInt(value);
        if (page < 1 || page > 100000) throw new IllegalArgumentException("Page must be between 1 and 100000.");
        return page;
    }

    private static Query parseQuery(CommandSender sender, String[] args) {
        long since = 0;
        String user = null, action = null, item = null;
        AuditLog.Position center = null;
        int radius = 0, page = 1;
        for (int i = 1; i < args.length; i++) {
            var option = args[i].split(":", 2);
            if (option.length != 2 || option[1].isBlank()) throw new IllegalArgumentException("Invalid filter " + args[i]);
            String value = option[1];
            switch (option[0].toLowerCase(Locale.ROOT)) {
                case "u" -> user = value;
                case "i" -> item = value.toUpperCase(Locale.ROOT);
                case "a" -> {
                    action = value.toLowerCase(Locale.ROOT);
                    if (!ACTIONS.contains(action)) throw new IllegalArgumentException("Actions are " + String.join(", ", ACTIONS));
                }
                case "t" -> {
                    if (!value.matches("[1-9][0-9]{0,6}[smhd]")) throw new IllegalArgumentException("Use a time such as t:10m or t:1d.");
                    long amount = Long.parseLong(value.substring(0, value.length() - 1));
                    Duration duration = switch (value.charAt(value.length() - 1)) {
                        case 's' -> Duration.ofSeconds(amount);
                        case 'm' -> Duration.ofMinutes(amount);
                        case 'h' -> Duration.ofHours(amount);
                        default -> Duration.ofDays(amount);
                    };
                    since = Instant.now().minus(duration).toEpochMilli();
                }
                case "r" -> {
                    if (!(sender instanceof Player player)) throw new IllegalArgumentException("A radius needs an in-game position.");
                    radius = Integer.parseInt(value);
                    if (radius < 0 || radius > 512) throw new IllegalArgumentException("Radius must be between 0 and 512.");
                    center = position(player.getLocation());
                }
                case "page" -> page = pageNumber(value);
                default -> throw new IllegalArgumentException("Unknown filter " + option[0]);
            }
        }
        return new Query(since, user, action, item, center, radius, page, false);
    }

    private void lookup(CommandSender sender, Query query) {
        lastQueries.put(sender, query);
        database(sender, () -> {
            var result = log.lookup(query.since(), query.user(), query.action(), query.item(),
                query.center(), query.radius(), query.page());
            sync(() -> AuditView.page(sender, result.stream().limit(10).toList(), query.block() ? query.center() : null,
                query.page(), result.size() > 10));
        });
    }

    private void recover(CommandSender sender, long id, Query query, boolean rollback, boolean preview) {
        if (recovering) throw new IllegalArgumentException("A Slimefun recovery is already running.");
        recovering = true;
        database(sender, () -> {
            List<AuditLog.Entry> entries;
            try {
                if (query == null) {
                    var entry = log.latestBlockChange(id);
                    entries = entry == null ? List.of() : List.of(entry);
                } else {
                    entries = log.recoveryCandidates(query.since(), query.user(), query.action(), query.item(),
                        query.center(), query.radius(), rollback);
                }
            } catch (Exception failure) {
                sync(this::finishRecovery);
                throw failure;
            }
            sync(() -> recoverEntries(sender, entries, rollback, preview));
        });
    }

    private void recoverEntries(CommandSender sender, List<AuditLog.Entry> entries, boolean rollback, boolean preview) {
        try {
            if (!SlimeXtra.allowed(sender, "slimextra.audit.rollback")) return;
            if (entries.isEmpty()) {
                AuditView.error(sender, "No matching block changes to recover.");
                return;
            }
            if (entries.size() > 50) {
                AuditView.error(sender, "Narrow the filters to at most 50 block changes per operation.");
                return;
            }
            if (preview) AuditView.send(sender, "header-preview");
            int changed = 0;
            for (var entry : entries) {
                try {
                    if (changedDuringRecovery.contains(entry.position())) {
                        throw new IllegalArgumentException("A newer change was recorded at this location.");
                    }
                    if (entry.rolledBack() == rollback) throw new IllegalArgumentException(
                        rollback ? "This entry is already rolled back." : "This entry has not been rolled back.");
                    apply(entry, rollback, preview);
                    changed++;
                    if (!preview) database(sender, () -> log.mark(entry.id(), rollback));
                    if (preview) AuditView.entry(sender, entry, true, true);
                } catch (IllegalArgumentException conflict) {
                    AuditView.error(sender, "#" + entry.id() + ": " + conflict.getMessage());
                } catch (RuntimeException failure) {
                    AuditView.error(sender, "#" + entry.id() + ": The block change failed. Check the server log.");
                    getLogger().log(Level.SEVERE, "Slimefun recovery failed at entry " + entry.id(), failure);
                }
            }
            AuditView.info(sender, (preview ? "Would change " : rollback ? "Rolled back " : "Restored ")
                + changed + " of " + entries.size() + " blocks.");
        } finally {
            finishRecovery();
        }
    }

    private void finishRecovery() {
        recovering = false;
        changedDuringRecovery.clear();
    }

    private static void apply(AuditLog.Entry entry, boolean rollback, boolean preview) {
        var p = entry.position();
        var world = Bukkit.getWorld(p.world());
        if (world == null || !world.isChunkLoaded(p.x() >> 4, p.z() >> 4)
            || p.y() < world.getMinHeight() || p.y() >= world.getMaxHeight()) {
            throw new IllegalArgumentException("The recorded block must be in a loaded chunk.");
        }
        var item = SlimefunItem.getById(entry.item());
        boolean cargo = CARGO_NODES.contains(entry.item()) && entry.settings() != null;
        if (item == null || item.isDisabledIn(world) || item instanceof UniversalBlock
            || (!cargo && item.getHandlers().stream().anyMatch(BlockPlaceHandler.class::isInstance))
            || entry.previous() == null) {
            throw new IllegalArgumentException("This Slimefun block requires manual recovery.");
        }
        boolean remove = entry.action().equals("place") == rollback;
        if (!remove && cargo && entry.settings().startsWith("occupied\n")) {
            throw new IllegalArgumentException("This cargo node had filter items and requires manual recovery.");
        }
        var block = world.getBlockAt(p.x(), p.y(), p.z());
        var location = block.getLocation();
        var controller = Slimefun.getDatabaseManager().getBlockDataController();
        var current = StorageCacheUtils.getDataContainer(location);
        var expected = Bukkit.createBlockData(remove ? entry.block() : entry.previous());
        var target = Bukkit.createBlockData(remove ? entry.previous() : entry.block());
        var currentState = block.getState(false);
        if (!block.getBlockData().matches(expected)
            || (!remove && (current != null || currentState instanceof TileState))
            || (remove && (current == null || !entry.item().equals(current.getSfId())))) {
            throw new IllegalArgumentException("The current block differs from the recorded state.");
        }
        if (remove) {
            var data = StorageCacheUtils.getBlock(location);
            if (data == null || !data.isDataLoaded() || data.isPendingRemove()) {
                throw new IllegalArgumentException("The Slimefun block data is still loading.");
            }
            if (hasStoredItems(data) || (currentState instanceof org.bukkit.inventory.InventoryHolder holder
                && hasItems(holder.getInventory().getContents()))) {
                throw new IllegalArgumentException("Empty the machine before removing it.");
            }
        }
        if (preview) return;
        if (remove) {
            controller.removeBlock(location);
            block.setBlockData(target, false);
        } else {
            block.setBlockData(target, false);
            try {
                if (block.getState() instanceof Skull skull && item.getItem().getItemMeta() instanceof SkullMeta meta
                    && meta.getPlayerProfile() != null) {
                    skull.setPlayerProfile(meta.getPlayerProfile());
                    if (!skull.update()) throw new IllegalStateException("Could not restore the Slimefun head profile.");
                }
                if (Slimefun.getBlockDataService().isTileEntity(block.getType())) {
                    Slimefun.getBlockDataService().setBlockData(block, entry.item());
                }
                var data = controller.createBlock(location, entry.item());
                if (cargo) restoreSettings(data, entry.settings());
            } catch (RuntimeException failure) {
                if (StorageCacheUtils.getBlock(location) != null) controller.removeBlock(location);
                block.setBlockData(expected, false);
                throw failure;
            }
        }
        Slimefun.getNetworkManager().updateAllNetworks(location);
    }

    private static String settings(ASlimefunDataContainer data) {
        if (!(data instanceof SlimefunBlockData block) || !data.isDataLoaded()
            || !CARGO_NODES.contains(data.getSfId()) || data.getData("owner") == null) return null;
        var settings = new StringBuilder();
        if (hasStoredItems(block)) settings.append("occupied\n");
        for (String key : CARGO_SETTINGS) {
            String value = data.getData(key);
            if (value != null) {
                settings.append(key).append(':').append(Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8))).append('\n');
            }
        }
        return settings.toString();
    }

    private static void restoreSettings(SlimefunBlockData data, String settings) {
        for (String line : settings.split("\n")) {
            var pair = line.split(":", 2);
            if (pair.length == 2 && CARGO_SETTINGS.contains(pair[0])) {
                data.setData(pair[0], new String(Base64.getDecoder().decode(pair[1]), StandardCharsets.UTF_8));
            }
        }
    }

    private static boolean hasStoredItems(SlimefunBlockData data) {
        if (CARGO_NODES.contains(data.getSfId()) && SlimefunItem.getById(data.getSfId()) instanceof CargoNode cargo) {
            if (!cargo.hasItemFilter() || data.getBlockMenu() == null) return false;
            for (int slot : CARGO_FILTER_SLOTS) {
                var item = data.getBlockMenu().getItemInSlot(slot);
                if (item != null && !item.getType().isAir() && item.getAmount() > 0) return true;
            }
            return false;
        }
        var items = data.getMenuContents();
        return items != null && hasItems(items);
    }

    private static boolean hasItems(ItemStack[] stacks) {
        for (var stack : stacks) if (stack != null && !stack.getType().isAir() && stack.getAmount() > 0) return true;
        return false;
    }

    @FunctionalInterface
    private interface DatabaseWork {
        void run() throws Exception;
    }

    private void database(CommandSender sender, DatabaseWork work) {
        writer.execute(() -> {
            try {
                work.run();
            } catch (Exception failure) {
                getLogger().log(Level.SEVERE, "Slimefun audit database operation failed", failure);
                if (sender != null) sync(() -> AuditView.error(sender, "The database operation failed. Check the server log."));
            }
        });
    }

    private void sync(Runnable task) {
        if (host().isEnabled()) getServer().getScheduler().runTask(host(), task);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        var choices = new ArrayList<String>();
        if (args.length == 1) {
            choices.addAll(List.of("inspect", "lookup", "page"));
            if (SlimeXtra.allowed(sender, "slimextra.audit.rollback")) choices.addAll(List.of("rollback", "restore"));
        } else if (args.length > 1 && (args[0].equalsIgnoreCase("lookup") || args[0].equalsIgnoreCase("rollback")
            || args[0].equalsIgnoreCase("restore"))) {
            choices.addAll(List.of("u:", "t:", "i:", "r:", "a:", "page:"));
            ACTIONS.forEach(action -> choices.add("a:" + action));
            if (!args[0].equalsIgnoreCase("lookup")) choices.add("#preview");
        }
        if (args.length == 0) return List.of();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return choices.stream().filter(choice -> choice.startsWith(prefix)).toList();
    }
}
