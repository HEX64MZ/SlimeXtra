package cz.hxteascral.slimextra.addons.tinkertools.listeners;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.api.events.MTEntityDamageByEntityEvent;
import cz.hxteascral.slimextra.addons.tinkertools.api.events.MTEntityDamageEvent;
import cz.hxteascral.slimextra.addons.tinkertools.data.Lists;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.projectiles.ProjectileSource;
import org.jetbrains.annotations.NotNull;

import java.util.Random;

public class ArmorListener implements Listener {

	private static final ModManager modManager = ModManager.instance();

	@EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
	public void onPlayerDamage(@NotNull final EntityDamageEvent event) {
		if (event.getDamage() <= 0) return;
		if (Lists.WORLDS.contains(event.getEntity().getWorld().getName())) return;
		if (!(event.getEntity() instanceof final Player player)) return;

		Entity entity = null;
		EntityDamageByEntityEvent byEntityEvent = null;

		if (event instanceof EntityDamageByEntityEvent) {
			byEntityEvent = (EntityDamageByEntityEvent) event;
			entity = byEntityEvent.getDamager();

			if (entity instanceof final Arrow arrow) {
				final ProjectileSource source = arrow.getShooter();
				if (!(source instanceof Entity)) return;

				entity = (Entity) source;
			}
		}

		final ItemStack[] armor = player.getInventory().getArmorContents();

		final boolean isBlocking = player.isBlocking() && event.getFinalDamage() == 0.0d;
		for (final ItemStack piece : armor) {
			if (!modManager.isArmorViable(piece)) continue;

			if (byEntityEvent != null)
				Bukkit.getPluginManager().callEvent(new MTEntityDamageByEntityEvent(player, piece, entity, byEntityEvent, isBlocking));
			else
				Bukkit.getPluginManager().callEvent(new MTEntityDamageEvent(player, piece, event, isBlocking));
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onElytraDamage(@NotNull final PlayerItemDamageEvent event) {
		if (!event.getPlayer().isGliding()) return;
		if (event.getItem().getType() != Material.ELYTRA) return;
		if (!modManager.isArmorViable(event.getItem())) return;

		final FileConfiguration config = MineTinker.getPlugin().getConfig();

		final int chance = new Random().nextInt(100);
		if (chance >= config.getInt("ExpChanceWhileFlying", 30)) return;

		modManager.addExp(event.getPlayer(), event.getItem(), config.getInt("ExpPerElytraDamage", config.getInt("ExpPerEntityHit", 1)), true);
	}
}
