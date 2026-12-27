package cz.hxteascral.slimextra.addons.tinkertools.modifiers.types;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.data.ToolType;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ConfigurationManager;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.Collections;
import java.util.List;

public class Sweeping extends Modifier {

	//TODO: Make active right-click ability to push entities away
	//has cooldown
	private static Sweeping instance;

	private Sweeping() {
		super(MineTinker.getPlugin());
		customModelData = 10_039;
	}

	public static Sweeping instance() {
		synchronized (Sweeping.class) {
			if (instance == null)
				instance = new Sweeping();
		}

		return instance;
	}

	@Override
	public String getKey() {
		return "Sweeping";
	}

	@Override
	public List<ToolType> getAllowedTools() {
		return Collections.singletonList(ToolType.SWORD);
	}

	@Override
	public @NotNull List<Enchantment> getAppliedEnchantments() {
		return Collections.singletonList(Enchantment.SWEEPING_EDGE);
	}

	@Override
	public void reload() {
		FileConfiguration config = getConfig();
		config.options().copyDefaults(true);

		config.addDefault("Allowed", true);
		config.addDefault("Color", "%RED%");
		setScalableEnchantmentLevelDefault(config, 3);
		config.addDefault("SlotCost", 1);
		config.addDefault("ModifierItemMaterial", Material.IRON_INGOT.name());

		config.addDefault("EnchantCost", 10);
		config.addDefault("Enchantable", true);
		config.addDefault("MinimumToolLevelRequirement", 1);

		config.addDefault("Recipe.Enabled", false);

		ConfigurationManager.saveConfig(config);
		ConfigurationManager.loadConfig("Modifiers" + File.separator, getFileName());

		init();
	}

	@Override
	public boolean applyMod(Player player, ItemStack tool, boolean isCommand) {
		ItemMeta meta = tool.getItemMeta();

		if (meta != null) {
			applyEnchantment(meta, Enchantment.SWEEPING_EDGE, modManager.getModLevel(tool, this));
			tool.setItemMeta(meta);
		}

		return true;
	}
}
