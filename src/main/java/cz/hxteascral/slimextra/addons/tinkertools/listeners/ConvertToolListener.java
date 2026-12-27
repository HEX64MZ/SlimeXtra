package cz.hxteascral.slimextra.addons.tinkertools.listeners;

import cz.hxteascral.slimextra.addons.tinkertools.data.Lists;
import cz.hxteascral.slimextra.addons.tinkertools.data.ToolType;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.ModManager;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

public class ConvertToolListener implements Listener {

	private static final ModManager modManager = ModManager.instance();

	@EventHandler
	public void onCraft(@NotNull final PrepareItemCraftEvent event) {
		final CraftingInventory inv = event.getInventory();

		boolean canConvert = false;
		World world = null;

		HumanEntity humanEntity = null;

		for (final HumanEntity human : inv.getViewers()) {
			if (human.hasPermission("slimextra.tinkertools.use")) {
				canConvert = true;
				world = human.getWorld();
				humanEntity = human;
				break;
			}
		}

		if (!canConvert) return;
		if (Lists.WORLDS.contains(world.getName())) return;

		int recipeItems = 0;
		ItemStack lastItem = null;

		for (final ItemStack item : inv.getMatrix()) {
			if (item != null && item.getType() != Material.AIR) {
				recipeItems += 1;
				lastItem = item;
			}
		}

		if (recipeItems != 1) return;
		if (modManager.isArmorViable(lastItem) || modManager.isToolViable(lastItem)) {
			inv.setResult(new ItemStack(Material.AIR, 1));
			return;
		}

		if (ToolType.isMaterialCompatible(lastItem.getType())) {
			inv.setResult(lastItem);
			modManager.convertItemStack(event.getInventory().getResult(), humanEntity);

			// Tools should always be a stack of one if not some other plugin does something,
			// and we do not want to interfere
			//inv.getResult().setAmount(1);
		}
	}
}
