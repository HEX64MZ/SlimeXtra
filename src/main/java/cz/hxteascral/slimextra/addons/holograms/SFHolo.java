package cz.hxteascral.slimextra.addons.holograms;

import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import io.github.thebusybiscuit.slimefun4.core.guide.options.SlimefunGuideOption;
import io.github.thebusybiscuit.slimefun4.core.guide.options.SlimefunGuideSettings;
import org.bukkit.inventory.ItemStack;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.core.attributes.EnergyNetComponent;
import io.github.thebusybiscuit.slimefun4.core.attributes.MachineProcessHolder;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.items.androids.ProgrammableAndroid;
import com.xzavier0722.mc.plugin.slimefun4.storage.controller.ASlimefunDataContainer;
import io.github.thebusybiscuit.slimefun4.implementation.items.electric.EnergyRegulator;
import io.github.thebusybiscuit.slimefun4.implementation.items.electric.EnergyConnector;
import io.github.thebusybiscuit.slimefun4.implementation.items.cargo.CargoNode;
import io.github.thebusybiscuit.slimefun4.implementation.items.cargo.CargoManager;
import io.github.thebusybiscuit.slimefun4.implementation.items.cargo.CargoConnectorNode;
import me.mrCookieSlime.Slimefun.Objects.SlimefunItem.abstractItems.AContainer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.joml.Vector3f;
import java.util.*;

public final class SFHolo extends cz.hxteascral.slimextra.core.AddonModule implements SlimefunAddon, Listener, TabExecutor {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private final HologramPermissions permissions = new HologramPermissions();
    private final Map<UUID, Aim> aims = new HashMap<>();
    private final Map<UUID, View> views = new HashMap<>();
    private final Set<UUID> optedOut = new HashSet<>();
    private final Map<Location, Snapshot> snapshots = new HashMap<>();
    private final Set<String> warned = new HashSet<>();
    private final NetworkConnections connections = new NetworkConnections();
    private NamespacedKey marker, preference;
    private BukkitTask task;
    private boolean active, guideOptionRegistered;
    private long clock;
    private int interval, refresh;
    private double height, distance;
    private float scale;
    private boolean seeThrough, showAddon;
    private Set<String> disabledWorlds, excluded;

    private static final class View {
        Location block;
        final TextDisplay display;
        Component last;
        View(Location block, TextDisplay display) { this.block = block; this.display = display; }
    }
    private record Aim(Location eye, double reach, Block hit, long tick) {}
    private record Snapshot(SlimefunItem item, Component text, long tick) {}
    @Override public String getBugTrackerURL() { return null; }
    @Override public void onEnable() {
        marker = new NamespacedKey(this, "hologram");
        preference = new NamespacedKey(this, "disabled");
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("sfholo")).setExecutor(this);
        Objects.requireNonNull(getCommand("sfholo")).setTabCompleter(this);
        for (Player p : Bukkit.getOnlinePlayers()) loadPreference(p);
        clearAll();
        migrateConfig();
        configure();
        active = true;
        if (!guideOptionRegistered) {
            SlimefunGuideSettings.addOption(new HologramOption());
            guideOptionRegistered = true;
        }
    }
    private void migrateConfig() {
        if (getConfig().isSet("config-version") && getConfig().getInt("config-version") >= 2) return;
        try {
            java.nio.file.Files.copy(new java.io.File(getDataFolder(), "config.yml").toPath(),
                    new java.io.File(getDataFolder(), "config-v1-backup.yml").toPath());
        } catch (java.nio.file.FileAlreadyExistsException ignored) {
        } catch (java.io.IOException error) {
            getLogger().warning("Cannot back up config; leaving existing settings unchanged: " + error.getMessage());
            return;
        }
        if (getConfig().getInt("check-interval-ticks", 4) == 4) getConfig().set("check-interval-ticks", 1);
        if (Math.abs(getConfig().getDouble("height", .55) - .55) < .000001) getConfig().set("height", .15);
        getConfig().set("config-version", 2);
        saveConfig();
    }
    private void configure() {
        interval = Math.clamp(getConfig().getInt("check-interval-ticks", 1), 1, 100);
        refresh = Math.clamp(getConfig().getInt("refresh-interval-ticks", 10), interval, 1200);
        height = finite(getConfig().getDouble("height", .15), .15, -2, 16);
        distance = finite(getConfig().getDouble("max-distance", 6), 6, .1, 32);
        scale = (float) finite(getConfig().getDouble("text-scale", 1), 1, .1, 4);
        seeThrough = getConfig().getBoolean("see-through");
        showAddon = getConfig().getBoolean("show-addon");
        disabledWorlds = new HashSet<>(getConfig().getStringList("disabled-worlds"));
        excluded = new HashSet<>(getConfig().getStringList("excluded-items"));
        if (task != null) task.cancel();
        task = Bukkit.getScheduler().runTaskTimer(this, this::tick, 1, interval);
    }
    static double finite(double value, double fallback, double min, double max) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }
    private void tick() {
        clock += interval;
        // Eviction bounds memory to currently inspected blocks; never retain unloaded chunks.
        snapshots.entrySet().removeIf(e -> clock - e.getValue().tick() >= refresh);
        for (Player p : Bukkit.getOnlinePlayers()) {
            try { update(p); }
            catch (RuntimeException | LinkageError e) {
                remove(p.getUniqueId());
                if (warned.add(e.getClass().getName() + e.getMessage()))
                    getLogger().warning("Cannot inspect target: " + e + ". Further identical errors suppressed.");
            }
        }
    }
    private void update(Player p) {
        if (optedOut.contains(p.getUniqueId()) || p.isDead()
                || p.getGameMode() == GameMode.SPECTATOR || disabledWorlds.contains(p.getWorld().getName())
                || !permissions.allowed(p.getUniqueId(), clock, () -> p.hasPermission("slimextra.holograms.use"))) {
            remove(p.getUniqueId()); return;
        }
        var range = p.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double reach = Math.min(distance, range == null ? 4.5 : Math.max(0, range.getValue()));
        if (reach <= 0) { remove(p.getUniqueId()); return; }
        Location eye = p.getEyeLocation();
        reach = loadedReach(eye, reach);
        if (reach <= 0) { remove(p.getUniqueId()); return; }
        Aim aim = aims.get(p.getUniqueId());
        Block block;
        if (aim != null && aim.eye().equals(eye) && aim.reach() == reach && clock - aim.tick() < 5) {
            block = aim.hit();
        } else {
            RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach, FluidCollisionMode.NEVER, false);
            block = hit == null ? null : hit.getHitBlock();
            aims.put(p.getUniqueId(), new Aim(eye, reach, block, clock));
        }
        if (block == null || !block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
            remove(p.getUniqueId()); return;
        }
        Location loc = block.getLocation();
        Snapshot snapshot = snapshots.get(loc);
        if (snapshot == null) {
            // United cache API: no SQL, async requests, chunk loads or world storage scans.
            var entry = CachedBlocks.read(block, Slimefun.getDatabaseManager().getBlockDataController(),
                    Slimefun.getBlockDataService());
            var data = entry == null ? null : entry.data();
            SlimefunItem item = entry == null ? null : SlimefunItem.getById(entry.id());
            if (item != null && (item.isDisabled() || excluded.contains(item.getId()))) item = null;
            snapshot = new Snapshot(item, item == null ? Component.empty() : describe(item, loc, data), clock);
            snapshots.put(loc, snapshot);
        }
        if (snapshot.item() == null) { remove(p.getUniqueId()); return; }
        render(p, block, snapshot);
    }
    private void render(Player p, Block block, Snapshot snapshot) {
        Location loc = block.getLocation();
        View view = views.get(p.getUniqueId());
        if (view == null || !view.display.isValid() || view.display.getWorld() != block.getWorld()) {
            remove(p.getUniqueId());
            Location anchor = anchor(block, snapshot.item());
            Component initialText = snapshot.text();
            TextDisplay display = block.getWorld().spawn(anchor, TextDisplay.class, d -> {
                d.setVisibleByDefault(false);
                d.setPersistent(false);
                d.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
                d.setBillboard(Display.Billboard.CENTER);
                d.setGravity(false);
                d.setInvulnerable(true);
                d.setSeeThrough(seeThrough);
                d.setShadowed(true);
                d.setAlignment(TextDisplay.TextAlignment.CENTER);
                d.setLineWidth(350);
                d.setTeleportDuration(0);
                d.setInterpolationDuration(0);
                var transform = d.getTransformation();
                transform.getScale().set(new Vector3f(scale));
                d.setTransformation(transform);
                d.text(initialText);
            });
            view = new View(loc, display);
            view.last = snapshot.text();
            views.put(p.getUniqueId(), view);
            p.showEntity(this, display);
        } else if (!view.block.equals(loc)) {
            view.display.teleport(anchor(block, snapshot.item()));
            view.block = loc;
        }
        if (!snapshot.text().equals(view.last)) {
            view.display.text(snapshot.text());
            view.last = snapshot.text();
        }
    }
    private Location anchor(Block block, SlimefunItem item) {
        double offset = finite(getConfig().getDouble("item-heights." + item.getId(), height), height, -2, 16);
        return block.getLocation().add(.5, blockTop(block) + offset, .5);
    }
    static double blockTop(Block block) {
        // Bukkit bounding boxes use world coordinates. Heads and daylight sensors are shorter than a cube.
        return finite(block.getBoundingBox().getMaxY() - block.getY(), 1, 0, 1.5);
    }

    // Clip the ray at the first unloaded chunk boundary before Bukkit ray tracing.
    static double loadedReach(Location eye, double reach) {
        var direction = eye.getDirection();
        int x = eye.getBlockX() >> 4, z = eye.getBlockZ() >> 4;
        if (!eye.getWorld().isChunkLoaded(x, z)) return 0;
        double dx = direction.getX(), dz = direction.getZ();
        int sx = dx >= 0 ? 1 : -1, sz = dz >= 0 ? 1 : -1;
        double tx = dx == 0 ? Double.POSITIVE_INFINITY : (((dx > 0 ? x + 1 : x) * 16.0) - eye.getX()) / dx;
        double tz = dz == 0 ? Double.POSITIVE_INFINITY : (((dz > 0 ? z + 1 : z) * 16.0) - eye.getZ()) / dz;
        while (Math.min(tx, tz) <= reach) {
            double boundary = Math.min(tx, tz);
            boolean crossX = tx <= tz, crossZ = tz <= tx;
            if (crossX) { x += sx; tx += 16 / Math.abs(dx); }
            if (crossZ) { z += sz; tz += 16 / Math.abs(dz); }
            if (!eye.getWorld().isChunkLoaded(x, z)) return Math.max(0, boundary - .0001);
        }
        return reach;
    }
    private Component describe(SlimefunItem item, Location loc,
            ASlimefunDataContainer data) {
        List<String> lines = new ArrayList<>();
        lines.add(item.getItemName().replace('§', '&'));
        String category = getConfig().getString("text.category", "&8[ &b%sfe_category_name% &8]");
        if (!category.isEmpty()) lines.add(category.replace("%sfe_category_name%", item.getItemGroup().getUnlocalizedName()));
        // Keep the existing network status for Cargo and energy nodes.
        if (item instanceof CargoNode || item instanceof CargoManager || item instanceof CargoConnectorNode) {
            lines.add(text(connections.connected(loc, true, clock) ? "connected" : "disconnected"));
            return LEGACY.deserialize(String.join("\n", lines));
        }
        if (item instanceof EnergyRegulator || item instanceof EnergyConnector) {
            lines.add(text(connections.connected(loc, false, clock) ? "connected" : "disconnected"));
            return LEGACY.deserialize(String.join("\n", lines));
        }
        if (item instanceof EnergyNetComponent)
            lines.add(text(connections.connected(loc, false, clock) ? "connected" : "disconnected"));
        long charge = -1;
        if (item instanceof EnergyNetComponent energy && energy.isChargeable() && data != null) {
            charge = energy.getChargeLong(loc, data);
            lines.add(text("energy").replace("{charge}", Long.toString(charge))
                    .replace("{capacity}", Long.toString(energy.getCapacityLong())));
        }
        if (item instanceof ProgrammableAndroid) {
            if (data == null) lines.add(text("unknown"));
            else if (!"false".equals(data.getData("paused"))) lines.add(text("paused"));
            else {
                String fuel = data.getData("fuel");
                try {
                    lines.add(text(fuel == null || Double.parseDouble(fuel) < .001 ? "no-fuel" : "running"));
                } catch (NumberFormatException ignored) { lines.add(text("unknown")); }
            }
        } else if (item instanceof MachineProcessHolder<?> holder) {
            var processor = holder.getMachineProcessor();
            if (processor == null) {
                lines.add(text("unknown"));
                return LEGACY.deserialize(String.join("\n", lines));
            }
            var operation = processor.getOperation(loc);
            boolean insufficient = item instanceof AContainer container && charge >= 0 && charge < container.getEnergyConsumption();
            if (insufficient) lines.add(text("no-power"));
            else if (operation == null || operation.isFinished()) lines.add(text("idle"));
            else {
                int total = operation.getTotalTicks();
                long percent = total <= 0 ? 0 : Math.clamp(100L * operation.getProgress() / total, 0, 100);
                lines.add(text("working").replace("{progress}", Long.toString(percent)));
            }
        }
        if (showAddon && item.getAddon() != null) lines.add(text("addon").replace("{addon}", item.getAddon().getName()));
        return LEGACY.deserialize(String.join("\n", lines));
    }
    private String text(String key) { return getConfig().getString("text." + key, key); }
    private void remove(UUID player) {
        View v = views.remove(player);
        if (v != null) v.display.remove();
    }
    private int clearAll() {
        int count = views.size();
        for (View v : views.values()) v.display.remove();
        views.clear(); aims.clear(); snapshots.clear(); connections.clear(); permissions.clear();
        for (World world : Bukkit.getWorlds()) for (TextDisplay d : world.getEntitiesByClass(TextDisplay.class)) {
            if (d.getPersistentDataContainer().has(marker, PersistentDataType.BYTE)) { d.remove(); count++; }
        }
        return count;
    }
    boolean hologramsEnabled(Player p) {
        return !optedOut.contains(p.getUniqueId());
    }
    void setHologramsEnabled(Player p, boolean enabled) {
        var saved=new org.bukkit.configuration.file.YamlConfiguration();saved.set("uuid",p.getUniqueId().toString());saved.set("name",p.getName());saved.set("enabled",enabled);
        host().store().put("holograms/preferences/"+p.getUniqueId(),saved.saveToString());
        if (enabled) {
            optedOut.remove(p.getUniqueId());
            p.getPersistentDataContainer().remove(preference);
        } else {
            optedOut.add(p.getUniqueId());
            p.getPersistentDataContainer().set(preference, PersistentDataType.BYTE, (byte) 1);
            remove(p.getUniqueId());
        }
    }
    final class HologramOption implements SlimefunGuideOption<Boolean> {
        @Override public SlimefunAddon getAddon() { return SFHolo.this; }
        @Override public NamespacedKey getKey() { return new NamespacedKey(SFHolo.this, "holograms"); }
        private boolean available(Player p) { return active && p.hasPermission("slimextra.holograms.use"); }
        @Override public Optional<ItemStack> getDisplayItem(Player p, ItemStack guide) {
            if (!available(p)) return Optional.empty();
            boolean enabled = hologramsEnabled(p);
            boolean cs = Slimefun.getLocalization().getLanguage(p).getId().startsWith("cs");
            return Optional.of(GuideAppearance.build(getConfig(), enabled, cs, GuideAppearance::nexo,
                    message -> { if (warned.add(message)) getLogger().warning(message); }));
        }
        @Override public void onClick(Player p, ItemStack guide) {
            if (!available(p)) return;
            setSelectedOption(p, guide, !hologramsEnabled(p));
            SlimefunGuideSettings.openSettings(p, guide);
        }
        @Override public Optional<Boolean> getSelectedOption(Player p, ItemStack guide) {
            return Optional.of(hologramsEnabled(p));
        }
        @Override public void setSelectedOption(Player p, ItemStack guide, Boolean enabled) {
            if (available(p) && enabled != null) setHologramsEnabled(p, enabled);
        }
    }
    private void loadPreference(Player p) {
        String saved=host().store().get("holograms/preferences/"+p.getUniqueId());
        if(saved!=null){var yaml=new org.bukkit.configuration.file.YamlConfiguration();try{yaml.loadFromString(saved);}catch(Exception invalid){throw new IllegalStateException("Cannot read hologram preference",invalid);}if(!yaml.getBoolean("enabled",true))optedOut.add(p.getUniqueId());else optedOut.remove(p.getUniqueId());}
        else setHologramsEnabled(p,!p.getPersistentDataContainer().has(preference,PersistentDataType.BYTE));
    }
    @EventHandler public void join(PlayerJoinEvent e) { loadPreference(e.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent e) { permissions.invalidate(e.getPlayer().getUniqueId()); remove(e.getPlayer().getUniqueId()); aims.remove(e.getPlayer().getUniqueId()); optedOut.remove(e.getPlayer().getUniqueId()); }
    @EventHandler public void teleport(PlayerTeleportEvent e) { permissions.invalidate(e.getPlayer().getUniqueId()); remove(e.getPlayer().getUniqueId()); aims.remove(e.getPlayer().getUniqueId()); }
    @EventHandler public void worldChange(PlayerChangedWorldEvent e) { permissions.invalidate(e.getPlayer().getUniqueId()); }
    @EventHandler public void respawn(PlayerRespawnEvent e) { permissions.invalidate(e.getPlayer().getUniqueId()); }
    @EventHandler public void chunkUnload(ChunkUnloadEvent e) {
        for (UUID id : new ArrayList<>(views.keySet())) {
            Location l = views.get(id).block;
            if (l.getWorld().equals(e.getWorld()) && (l.getBlockX() >> 4) == e.getChunk().getX()
                    && (l.getBlockZ() >> 4) == e.getChunk().getZ()) remove(id);
        }
        aims.entrySet().removeIf(entry -> {
            Block hit = entry.getValue().hit();
            return hit != null && hit.getWorld().equals(e.getWorld())
                    && (hit.getX() >> 4) == e.getChunk().getX() && (hit.getZ() >> 4) == e.getChunk().getZ();
        });
        snapshots.keySet().removeIf(l -> l.getWorld().equals(e.getWorld())
                && (l.getBlockX() >> 4) == e.getChunk().getX() && (l.getBlockZ() >> 4) == e.getChunk().getZ());
    }
    @Override public void onDisable() {
        active = false;
        if (task != null) task.cancel();
        if (marker != null) clearAll();
        optedOut.clear(); warned.clear();
        HandlerList.unregisterAll((org.bukkit.plugin.Plugin) this);
        Bukkit.getScheduler().cancelTasks(this);
    }
    private static void help(CommandSender sender, boolean admin) {
        cz.hxteascral.slimextra.presentation.Presentation.header(sender,"Holograms","commands");
        cz.hxteascral.slimextra.presentation.Presentation.command(sender,"/sfe holograms toggle",cz.hxteascral.slimextra.presentation.Presentation.resolve("holograms","chat.sfholo-370","Turn holograms on or off"));
        if (!admin) return;
        cz.hxteascral.slimextra.presentation.Presentation.command(sender,"/sfe holograms status",cz.hxteascral.slimextra.presentation.Presentation.resolve("holograms","chat.help-status","Displays and timing"));
        cz.hxteascral.slimextra.presentation.Presentation.command(sender,"/sfe holograms height <blocks>",cz.hxteascral.slimextra.presentation.Presentation.resolve("holograms","chat.help-height","Height above the block"));
        cz.hxteascral.slimextra.presentation.Presentation.command(sender,"/sfe holograms clear",cz.hxteascral.slimextra.presentation.Presentation.resolve("holograms","chat.help-clear","Remove all displays for now"));
        cz.hxteascral.slimextra.presentation.Presentation.command(sender,"/sfe holograms reload",cz.hxteascral.slimextra.presentation.Presentation.resolve("holograms","chat.help-reload","Reload hologram settings"));
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        if (action.equals("toggle")) {
            if (!(sender instanceof Player p)) { cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"holograms","chat.sfholo-364","Only players can toggle holograms."); return true; }
            if (!p.hasPermission("slimextra.holograms.use")) { cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"holograms","chat.sfholo-365","Missing permission: slimextra.holograms.use"); return true; }
            setHologramsEnabled(p, !hologramsEnabled(p));
            cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"holograms","chat.sfholo-367","Holograms {arg_0}",cz.hxteascral.slimextra.presentation.Presentation.resolve("holograms",optedOut.contains(p.getUniqueId()) ? "chat.state-off" : "chat.state-on",""));
            return true;
        }
        if (!cz.hxteascral.slimextra.SlimeXtra.allowed(sender,"slimextra.holograms.admin")) { help(sender,false); return true; }
        switch (action) {
            case "clear" -> cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"holograms","chat.sfholo-372","Removed {arg_0} SFHolo displays. Targeted blocks will show again at the next check.",clearAll());
            case "reload" -> { clearAll(); reloadConfig(); configure(); cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"holograms","chat.sfholo-373","SFHolo reloaded."); }
            case "height" -> {
                try {
                    if (args.length != 2) throw new IllegalArgumentException();
                    double value = Double.parseDouble(args[1]);
                    if (!Double.isFinite(value) || value < -2 || value > 16) throw new IllegalArgumentException();
                    getConfig().set("height", value); saveConfig(); clearAll(); configure();
                    cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"holograms","chat.sfholo-380","Height set to {arg_0} blocks above the block’s visible top.",value);
                } catch (IllegalArgumentException e) { cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"holograms","chat.sfholo-381","Usage: /sfe holograms height <-2 to 16>"); }
            }
            case "status" -> { cz.hxteascral.slimextra.presentation.Presentation.header(sender,"Holograms","status"); cz.hxteascral.slimextra.presentation.Presentation.chat(sender,"holograms","chat.sfholo-383","SFHolo: {arg_0} displays, {arg_1} cached targets; check {arg_2} ticks, refresh {arg_3} ticks.",views.size(),snapshots.size(),interval,refresh); }
            default -> help(sender,true);
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command c, String alias, String[] args) {
        if (args.length != 1) return List.of();
        return (cz.hxteascral.slimextra.SlimeXtra.allowed(sender,"slimextra.holograms.admin") ? List.of("toggle", "clear", "reload", "height", "status")
                : cz.hxteascral.slimextra.SlimeXtra.allowed(sender,"slimextra.holograms.use") ? List.of("toggle") : List.<String>of())
                .stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
