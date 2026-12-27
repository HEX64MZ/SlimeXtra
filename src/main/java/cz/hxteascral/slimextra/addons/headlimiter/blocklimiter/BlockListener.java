package cz.hxteascral.slimextra.addons.headlimiter.blocklimiter;

import cz.hxteascral.slimextra.addons.headlimiter.HeadLimiter;
import cz.hxteascral.slimextra.addons.headlimiter.TextFormatting;
import io.github.thebusybiscuit.slimefun4.api.events.SlimefunBlockPlaceEvent;
import org.bukkit.event.*;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

public final class BlockListener implements Listener {
    private static final Set<String> CARGO = Set.of("CARGO_NODE_INPUT", "CARGO_NODE_OUTPUT", "CARGO_NODE_OUTPUT_ADVANCED", "CARGO_NODE", "CARGO_MANAGER");
    private final HeadLimiter plugin;
    public BlockListener(HeadLimiter plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(SlimefunBlockPlaceEvent event) {
        String id = event.getSlimefunItem().getId();
        var player = event.getPlayer();
        var limiter = plugin.getBlockLimiter();
        try {
            if (CARGO.contains(id) && !player.hasPermission("slimextra.headlimiter.wilderness.bypass")
                && plugin.isWildernessRestricted(event.getBlockPlaced())) {
                event.setCancelled(true);
                cz.hxteascral.slimextra.presentation.Presentation.chat(player,"headlimiter","chat.blocklistener-25","{arg_0}",TextFormatting.format(plugin.message("wilderness")));
                return;
            }
            if (!limiter.isLimited(id) || limiter.canBypass(player)) return;
            Map<String, Integer> counts = limiter.count(event.getBlockPlaced().getChunk(), event.getBlockPlaced().getLocation());
            Group exceeded = limiter.exceeded(id, player, counts);
            if (exceeded != null) {
                event.setCancelled(true);
                cz.hxteascral.slimextra.presentation.Presentation.chat(player,"headlimiter","chat.blocklistener-33","{arg_0}",TextFormatting.format(plugin.message("limit-reached")
                    .replace("{group}", exceeded.getDisplayName())
                    .replace("{count}", String.valueOf(exceeded.count(counts)))
                    .replace("{limit}", String.valueOf(exceeded.getPermissibleAmount(player)))));
            }
        } catch (RuntimeException e) {
            // Never silently permit unlimited placement when storage/protection is unavailable.
            event.setCancelled(true);
            cz.hxteascral.slimextra.presentation.Presentation.chat(player,"headlimiter","chat.blocklistener-41","{arg_0}",TextFormatting.format(plugin.message("storage-error")));
            plugin.getLogger().log(Level.SEVERE, "Cannot check block placement", e);
        }
    }
}
