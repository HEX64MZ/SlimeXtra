package cz.hxteascral.slimextra.addons.storage;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class BarrelDisplays implements Listener {
    private record Position(UUID world, int x, int y, int z) {
        static Position of(Block b) { return new Position(b.getWorld().getUID(), b.getX(), b.getY(), b.getZ()); }
        ChunkPosition chunk() { return new ChunkPosition(world, x >> 4, z >> 4); }
    }
    private record ChunkPosition(UUID world, int x, int z) {
        static ChunkPosition of(Location location) { return new ChunkPosition(location.getWorld().getUID(), location.getBlockX() >> 4, location.getBlockZ() >> 4); }
    }
    private record Viewer(Player player, Location location) { }
    private static final class FaceDisplay {
        final ItemDisplay icon;
        final TextDisplay label, title;
        final BlockFace facing;
        final ChunkPosition panelChunk;
        ItemStack sample;
        String storedName, countFormat, titleFormat;
        int count = -1, capacity = -1;
        FaceDisplay(ItemDisplay icon, TextDisplay label, TextDisplay title, BlockFace facing, ChunkPosition panelChunk) {
            this.icon = icon; this.label = label; this.title = title; this.facing = facing; this.panelChunk = panelChunk;
        }
        boolean valid() { return icon.isValid() && label.isValid() && title.isValid(); }
        void remove() { icon.remove(); label.remove(); title.remove(); }
    }

    private final Barrels plugin;
    private final NamespacedKey marker;
    private final Map<Position, FaceDisplay> items = new HashMap<>();
    private final Map<ChunkPosition, Set<Position>> chunks = new HashMap<>();
    private final Set<UUID> trackedEntities = new HashSet<>();
    private final Map<UUID, List<Viewer>> viewers = new HashMap<>();
    private int viewersTick = Integer.MIN_VALUE;
    private ItemStack emptyIcon;
    private int emptyIconRevision = -1;

    BarrelDisplays(Barrels plugin) {
        this.plugin = plugin;
        marker = new NamespacedKey(plugin, "display");
        plugin.getServer().getWorlds().forEach(world -> {
            for (var chunk : world.getLoadedChunks()) cleanup(java.util.List.of(chunk.getEntities()));
        });
    }

    static boolean horizontal(BlockFace face) {
        return face == BlockFace.NORTH || face == BlockFace.EAST || face == BlockFace.SOUTH || face == BlockFace.WEST;
    }
    private static BlockFace savedFacing(Block b) {
        String saved = Barrel.data(b, "display-facing");
        if (saved != null) {
            try { BlockFace face = BlockFace.valueOf(saved); if (horizontal(face)) return face; }
            catch (IllegalArgumentException ignored) { }
        }
        return null;
    }
    public static BlockFace facing(Block b) {
        BlockFace saved = savedFacing(b);
        if (saved != null) return saved;
        for (BlockFace face : new BlockFace[] {BlockFace.SOUTH, BlockFace.NORTH, BlockFace.EAST, BlockFace.WEST}) {
            // Reading an adjacent block must not load a neighboring chunk solely for a display.
            if (b.getWorld().isChunkLoaded((b.getX() + face.getModX()) >> 4, (b.getZ() + face.getModZ()) >> 4)
                    && b.getRelative(face).getType().isAir()) return face;
        }
        return BlockFace.SOUTH;
    }
    public static void setFacing(Block b, BlockFace face) {
        if (horizontal(face)) Barrel.data(b, "display-facing", face.name());
    }
    static float yaw(BlockFace face) {
        return switch (face) { case NORTH -> 180; case EAST -> 270; case WEST -> 90; default -> 0; };
    }
    static Location faceLocation(Block b, BlockFace face, double height) {
        Location location = b.getLocation().add(.5 + face.getModX() * .506, height, .5 + face.getModZ() * .506);
        location.setYaw(yaw(face)); location.setPitch(0);
        return location;
    }
    /** Player locations are read once per tick and shared by every barrel in the world. */
    private List<Viewer> viewers(World world) {
        int tick = Bukkit.getCurrentTick();
        if (viewersTick != tick) {
            viewers.clear();
            viewersTick = tick;
        }
        return viewers.computeIfAbsent(world.getUID(),
            ignored -> world.getPlayers().stream().map(player -> new Viewer(player, player.getLocation())).toList());
    }
    /** A distance of 0 means unlimited. */
    private static boolean inRange(Location location, Block block, int distance) {
        if (distance <= 0) return true;
        double x = location.getX() - (block.getX() + .5);
        double y = location.getY() - (block.getY() + .5);
        double z = location.getZ() - (block.getZ() + .5);
        return x * x + y * y + z * z <= distance * distance;
    }
    private boolean hasNearbyPlayer(Block block, int distance) {
        for (Viewer viewer : viewers(block.getWorld())) if (inRange(viewer.location(), block, distance)) return true;
        return false;
    }
    /**
     * Displays are hidden by default and shown only to players within the display distance themselves.
     * The server's own visibility state is compared, so rejoining players need no separate tracking.
     */
    private void updateVisibility(FaceDisplay display, Block block, int distance) {
        for (Viewer viewer : viewers(block.getWorld())) {
            Player player = viewer.player();
            boolean visible = inRange(viewer.location(), block, distance);
            if (visible == player.canSee(display.icon)) continue;
            for (Display part : List.of(display.icon, display.label, display.title)) {
                if (visible) player.showEntity(plugin.host(), part); else player.hideEntity(plugin.host(), part);
            }
        }
    }
    /** Never render shorter than the spawn distance; one range unit is 64 blocks. */
    private float renderRange(int distance) {
        double range = plugin.getConfig().getDouble("options.display-view-range", .5);
        float configured = Double.isFinite(range) ? (float) Math.clamp(range, .1, 4) : .5f;
        return Math.max(configured, distance / 64f);
    }
    private void configure(Display display, float scale) {
        display.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
        display.setPersistent(false);
        display.setVisibleByDefault(false);
        display.setInvulnerable(true);
        display.setBillboard(Display.Billboard.FIXED);
        display.setBrightness(new Display.Brightness(15, 15));
        display.setShadowRadius(0);
        display.setTransformation(transform(scale, scale, scale));
    }
    private static Transformation transform(float x, float y, float z) {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(x, y, z), new Quaternionf());
    }

    public void update(Block b, int capacity) {
        Position position = Position.of(b);
        if (!plugin.getConfig().getBoolean("options.displayItem", true)) { remove(position); return; }
        int distance = plugin.displayDistance();
        if (distance > 0 && !hasNearbyPlayer(b, distance)) { remove(position); return; }
        BlockMenu menu = StorageCacheUtils.getMenu(b.getLocation());
        if (menu == null) { remove(position); return; }
        int reserve = Barrel.stored(b);
        ItemStack output = menu.getItemInSlot(Barrel.OUTPUT);
        int count = Math.addExact(reserve, Barrel.empty(output) ? 0 : output.getAmount());
        ItemStack source = reserve > 0 ? Barrel.template(menu) : output;
        if (reserve > 0 && Barrel.empty(source)) { remove(position); return; }
        if (Barrel.empty(source)) {
            int revision = plugin.host().presentation().revision();
            if (emptyIcon == null || revision != emptyIconRevision) {
                emptyIcon = plugin.style("display.empty", Barrels.named(Material.BARRIER, "&cEmpty"));
                emptyIconRevision = revision;
            }
            source = emptyIcon;
        }
        FaceDisplay display = items.get(position);
        BlockFace face = savedFacing(b);
        if (face == null) face = display == null ? facing(b) : display.facing;
        Location iconLocation = faceLocation(b, face, .52);
        ChunkPosition panelChunk = ChunkPosition.of(iconLocation);
        if (!b.getWorld().isChunkLoaded(panelChunk.x(), panelChunk.z())) { remove(position); return; }
        if (display == null || !display.valid() || display.facing != face) {
            remove(position);
            display = spawn(b, face, panelChunk, iconLocation);
            items.put(position, display);
            index(position.chunk(), position);
            index(panelChunk, position);
            trackedEntities.add(display.icon.getUniqueId());
            trackedEntities.add(display.label.getUniqueId());
            trackedEntities.add(display.title.getUniqueId());
        }
        float viewRange = renderRange(distance);
        if (display.icon.getViewRange() != viewRange) {
            display.icon.setViewRange(viewRange);
            display.label.setViewRange(viewRange);
            display.title.setViewRange(viewRange);
        }
        boolean changed = display.sample == null || !source.isSimilar(display.sample);
        if (changed) {
            display.sample = source.clone(); display.sample.setAmount(1);
            display.icon.setItemStack(display.sample);
            display.storedName = count == 0 ? "Empty" : source.hasItemMeta() && source.getItemMeta().hasDisplayName()
                ? source.getItemMeta().getDisplayName() : prettyName(source.getType());
        }
        String countFormat = plugin.getConfig().getString("options.item-format", "&9<storedAmount>x &8(&e<storedPercentage>%&8)");
        String titleFormat = plugin.getConfig().getString("options.front-name-format", "&f<storedItem>");
        if (changed || count != display.count || capacity != display.capacity || !countFormat.equals(display.countFormat)) {
            String text = count == 0 ? "&f0" : countFormat.replace("<storedAmount>", Integer.toString(count))
                .replace("<storedPercentage>", Integer.toString(Barrel.percentage(count, capacity)))
                .replace("<storedItem>", display.storedName);
            display.label.setText(Barrels.color(text));
        }
        if (changed || !titleFormat.equals(display.titleFormat)) {
            String text = Barrels.color(titleFormat.replace("<storedItem>", display.storedName));
            display.title.setText(text);
            float scale = Math.min(.4f, 5.2f / Math.max(1, org.bukkit.ChatColor.stripColor(text).length()));
            display.title.setTransformation(transform(scale, scale, scale));
        }
        updateVisibility(display, b, distance);
        display.count = count; display.capacity = capacity; display.countFormat = countFormat; display.titleFormat = titleFormat;
    }

    private FaceDisplay spawn(Block b, BlockFace face, ChunkPosition panelChunk, Location iconLocation) {
        ItemDisplay icon = b.getWorld().spawn(iconLocation, ItemDisplay.class, entity -> {
            configure(entity, 1);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            entity.setTransformation(transform(.72f, .72f, .001f));
        });
        TextDisplay label = null;
        try {
            label = spawnText(b, face, .12, .55f);
            TextDisplay title = spawnText(b, face, .85, .4f);
            return new FaceDisplay(icon, label, title, face, panelChunk);
        } catch (RuntimeException | Error failure) {
            icon.remove(); if (label != null) label.remove(); throw failure;
        }
    }
    private TextDisplay spawnText(Block b, BlockFace face, double height, float scale) {
        return b.getWorld().spawn(faceLocation(b, face, height), TextDisplay.class, entity -> {
            configure(entity, scale);
            entity.setAlignment(TextDisplay.TextAlignment.CENTER);
            entity.setLineWidth(1000);
            entity.setDefaultBackground(false);
            entity.setBackgroundColor(Color.fromARGB(0));
            entity.setShadowed(true);
            entity.setSeeThrough(false);
        });
    }
    private static String prettyName(Material material) {
        String[] words = material.name().toLowerCase(java.util.Locale.ROOT).split("_");
        for (int i = 0; i < words.length; i++) words[i] = Character.toUpperCase(words[i].charAt(0)) + words[i].substring(1);
        return String.join(" ", words);
    }

    private void index(ChunkPosition chunk, Position position) { chunks.computeIfAbsent(chunk, ignored -> new HashSet<>()).add(position); }
    private void unindex(ChunkPosition chunk, Position position) {
        Set<Position> positions = chunks.get(chunk);
        if (positions != null && positions.remove(position) && positions.isEmpty()) chunks.remove(chunk);
    }
    public void remove(Block b) { remove(Position.of(b)); }
    private void remove(Position position) {
        FaceDisplay display = items.remove(position);
        if (display == null) return;
        trackedEntities.remove(display.icon.getUniqueId()); trackedEntities.remove(display.label.getUniqueId()); trackedEntities.remove(display.title.getUniqueId());
        unindex(position.chunk(), position); unindex(display.panelChunk, position);
        display.remove();
    }
    private void removeChunk(ChunkPosition chunk) {
        Set<Position> positions = chunks.get(chunk);
        if (positions != null) for (Position position : new ArrayList<>(positions)) remove(position);
    }
    public void close() { items.values().forEach(FaceDisplay::remove); items.clear(); chunks.clear(); trackedEntities.clear(); }
    private boolean isDisplay(Entity entity) {
        if (entity.getPersistentDataContainer().has(marker, PersistentDataType.BYTE)) return true;
        if (!(entity instanceof Item item)) return false;
        ItemStack stack = item.getItemStack();
        return stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()
            && stack.getItemMeta().getDisplayName().startsWith("§6§lB4R3L - §eITEM");
    }
    private void cleanup(Iterable<Entity> entities) {
        for (Entity entity : entities) if (!trackedEntities.contains(entity.getUniqueId()) && isDisplay(entity)) entity.remove();
    }
    @EventHandler public void load(EntitiesLoadEvent event) { cleanup(event.getEntities()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void unload(ChunkUnloadEvent event) {
        removeChunk(new ChunkPosition(event.getWorld().getUID(), event.getChunk().getX(), event.getChunk().getZ()));
    }
    @EventHandler public void unloadEntities(EntitiesUnloadEvent event) {
        removeChunk(new ChunkPosition(event.getWorld().getUID(), event.getChunk().getX(), event.getChunk().getZ()));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void unloadWorld(WorldUnloadEvent event) {
        for (Position position : new ArrayList<>(items.keySet())) if (position.world().equals(event.getWorld().getUID())) remove(position);
    }
    @EventHandler public void burn(BlockBurnEvent event) {
        if (StorageCacheUtils.getSlimefunItem(event.getBlock().getLocation()) instanceof Barrel) event.setCancelled(true);
    }
}
