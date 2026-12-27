package cz.hxteascral.slimextra.addons.tinkertools.modifiers.types;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.data.ToolType;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ConfigurationManager;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.Arrays;
import java.util.List;

public class Knockback extends Modifier implements Listener {

	private static Knockback instance;

	private Knockback() {
		super(MineTinker.getPlugin());
		customModelData = 10_017;
	}

	public static Knockback instance() {
		synchronized (Knockback.class) {
			if (instance == null)
				instance = new Knockback();
		}

		return instance;
	}

	@Override
	public String getKey() {
		return "Knockback";
	}

	@Override
	public List<ToolType> getAllowedTools() {
		return Arrays.asList(ToolType.AXE, ToolType.BOW, ToolType.SWORD, ToolType.TRIDENT, ToolType.MACE);
	}

	@Override
	public @NotNull List<Enchantment> getAppliedEnchantments() {
		return Arrays.asList(Enchantment.KNOCKBACK, Enchantment.PUNCH);
	}

	@Override
	public void reload() {
		FileConfiguration config = getConfig();
		config.options().copyDefaults(true);

		config.addDefault("Allowed", true);
		config.addDefault("Color", "%GRAY%");
		setScalableEnchantmentLevelDefault(config, 2);
		config.addDefault("SlotCost", 1);
		config.addDefault("ModifierItemMaterial", Material.TNT.name());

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
			if (ToolType.BOW.contains(tool.getType()))
				applyEnchantment(meta, Enchantment.PUNCH, modManager.getModLevel(tool, this));
			else
				applyEnchantment(meta, Enchantment.KNOCKBACK, modManager.getModLevel(tool, this));

			tool.setItemMeta(meta);
		}

		return true;
	}

}
