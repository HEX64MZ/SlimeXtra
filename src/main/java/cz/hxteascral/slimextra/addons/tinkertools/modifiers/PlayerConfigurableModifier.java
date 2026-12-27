package cz.hxteascral.slimextra.addons.tinkertools.modifiers;

import cz.hxteascral.slimextra.addons.tinkertools.utils.playerconfig.PlayerConfigurationInterface;
import cz.hxteascral.slimextra.addons.tinkertools.utils.playerconfig.PlayerConfigurationOption;
import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;

public abstract class PlayerConfigurableModifier extends Modifier implements PlayerConfigurationInterface {

	protected PlayerConfigurableModifier(Plugin source) {
		super(source);
	}

	@Override
	public List<PlayerConfigurationOption> getPCIOptions() {
		return List.of();
	}

	@Override
	public ChatColor getPCIDisplayColor() {
		return this.getColor();
	}

	@Override
	public String getPCIDisplayName() {
		return this.getName();
	}

	@Override
	public String getPCIKey() {
		return this.getKey();
	}

	@Override
	public ItemStack getPCIDisplayItem() {
		return this.getModItem().clone();
	}
}
