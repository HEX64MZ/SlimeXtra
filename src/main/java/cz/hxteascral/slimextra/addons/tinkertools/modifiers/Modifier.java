package cz.hxteascral.slimextra.addons.tinkertools.modifiers;

import com.google.common.base.Splitter;
import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.api.events.ModifierApplyEvent;
import cz.hxteascral.slimextra.addons.tinkertools.api.events.ModifierFailEvent;
import cz.hxteascral.slimextra.addons.tinkertools.data.ModifierFailCause;
import cz.hxteascral.slimextra.addons.tinkertools.data.ToolType;
import cz.hxteascral.slimextra.addons.tinkertools.data.ItemLevelLimits;
import cz.hxteascral.slimextra.addons.tinkertools.data.TranslatedText;
import cz.hxteascral.slimextra.addons.tinkertools.modifiers.types.ExtraModifier;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ConfigurationManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.PlayerInfo;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.*;

public abstract class Modifier {
	protected static final ModManager modManager = ModManager.instance();
	protected static final PluginManager pluginManager = Bukkit.getPluginManager();
	private final Plugin source;
	private final String fileName;
	protected String description;
    private final List<String> descriptionSuffixes = new ArrayList<>();
	private String name;
	private ChatColor color;
	private int maxLvl;
	private ItemStack modItem = new ItemStack(Material.BEDROCK);
	protected int slotCost;

	protected int customModelData = -1;

	private int minimumLevelRequirement = 1;

	private NamespacedKey namespaceKey;

	/**
	 * Class constructor
	 *
	 * @param source The Plugin that registered the Modifier
	 */
	protected Modifier(Plugin source) {
		this.fileName = getKey().replace("'", "") + ".yml";
		ConfigurationManager.loadConfig("Modifiers" + File.separator, this.fileName);
		this.source = source;
		this.name = getKey(); // default name is the key
	}

	final boolean checkAndAdd(final Player player, final ItemStack tool, final boolean isCommand,
	                          final boolean fromRandom, final boolean silent, final boolean modifySlotCount,
	                          final boolean earlyLevelReward, final boolean reportFailure) {
		if (modifySlotCount) {
			// Check for free Slots
			if ((modManager.getFreeSlots(tool) < this.getSlotCost() && !this.equals(ExtraModifier.instance())) && !isCommand) {
				if (reportFailure)
					pluginManager.callEvent(new ModifierFailEvent(player, tool, this, ModifierFailCause.NO_FREE_SLOTS, false));
				return false;
			}
		}

		// Check for Permission
		if (player != null && !earlyLevelReward) {
			if (!player.hasPermission(getApplyPermission())) {
				if (reportFailure)
					pluginManager.callEvent(new ModifierFailEvent(player, tool, this, ModifierFailCause.NO_PERMISSION, isCommand));
				return false;
			}
		}

		// Check for ToolType
		FileConfiguration modifiersconfig = ConfigurationManager.getConfig("Modifiers.yml");
		if (!this.isMaterialCompatible(tool.getType(), isCommand && !fromRandom && modifiersconfig.getBoolean("CommandIgnoresToolTypes"))) {
			if (reportFailure)
				pluginManager.callEvent(new ModifierFailEvent(player, tool, this, ModifierFailCause.INVALID_TOOLTYPE, isCommand));
			return false;
		}

		// Check for Tool Level
		if (!earlyLevelReward && modManager.getLevel(tool) < this.minimumLevelRequirement) {
			if (reportFailure)
				pluginManager.callEvent(new ModifierFailEvent(player, tool, this, ModifierFailCause.TOOL_LEVEL_TO_LOW, isCommand));
			return false;
		}

		// Check for Max Level
		if (modManager.getModLevel(tool, this) >= ItemLevelLimits.MODIFIER
				|| (!(modifiersconfig.getBoolean("CommandIgnoresMaxLevel") && isCommand && !fromRandom)
				&& modManager.getModLevel(tool, this) >= this.getMaxLvl())) {
			if (reportFailure)
				pluginManager.callEvent(new ModifierFailEvent(player, tool, this, ModifierFailCause.MOD_MAXLEVEL, isCommand));
			return false;
		}

		// Check for Incompatibilities
		if (!(modManager.hasMod(tool, this) && modifiersconfig.getBoolean("IgnoreIncompatibilityIfModifierAlreadyApplied"))) {
			if (fromRandom || !(modifiersconfig.getBoolean("CommandIgnoresIncompatibilities") && isCommand)) {
				final Set<Modifier> incompatibility = modManager.getIncompatibilities(this);

				for (final Modifier m : incompatibility) {
					if (modManager.hasMod(tool, m)) {
						if (reportFailure)
							pluginManager.callEvent(new ModifierFailEvent(player, tool, this, ModifierFailCause.INCOMPATIBLE_MODIFIERS, isCommand));
						return false;
					}

					if (!modifiersconfig.getBoolean("IncompatibilitiesConsiderEnchants")) continue;
					final ItemMeta meta = tool.getItemMeta();
					if (meta == null) continue;
					for (final Enchantment e : m.getAppliedEnchantments()) {
						if (!meta.hasEnchant(e)) continue;
						if (reportFailure)
							pluginManager.callEvent(new ModifierFailEvent(player, tool, this, ModifierFailCause.INCOMPATIBLE_MODIFIERS, isCommand));
						return false;
					}
				}
			}
		}

		modManager.addMod(tool, this);

		if (modifySlotCount) {
			// Reduce Slotamount
			modManager.setFreeSlots(tool, modManager.getFreeSlots(tool) - this.getSlotCost());
		}

		if (!silent) {
			ModifierApplyEvent event = new ModifierApplyEvent(player, tool, this, modManager.getFreeSlots(tool), true);
			Bukkit.getPluginManager().callEvent(event);
		}

		return true;
	}

	public abstract String getKey();

	public abstract List<ToolType> getAllowedTools();

	public final String getDescription() {
		return description;
	}

	public final String getDescription(@Nullable Player player) {
		if (!source.equals(MineTinker.getPlugin())) return getDescription();
		String path = "Modifier." + getKey() + ".Description";
        return TranslatedText.render(LanguageManager.getString(path), description, LanguageManager.getString(path, player),
            descriptionSuffixes.stream().map(LanguageManager::getString).toList(),
            descriptionSuffixes.stream().map(key -> LanguageManager.getString(key, player)).toList());
	}

    /** Track conditional sentences so the player's translation includes the same active conditions. */
    protected final void appendDescription(String translationKey) {
        descriptionSuffixes.add(translationKey);
        description += " " + LanguageManager.getString(translationKey);
    }

	public final ChatColor getColor() {
		return color;
	}

	public final int getMaxLvl() {
		return ItemLevelLimits.modifier(maxLvl);
	}

	protected final void setScalableEnchantmentLevelDefault(FileConfiguration config, int previousDefault) {
		config.addDefault("MaxLevel", ItemLevelLimits.MODIFIER);
		// Previously generated configs wrote the old default as an explicit value.
		if (config.getBoolean("MaxLevelDefaultMigrated")) return;
		if (config.getInt("MaxLevel") == previousDefault) {
			config.set("MaxLevel", ItemLevelLimits.MODIFIER);
		}
		config.set("MaxLevelDefaultMigrated", true);
	}

	/** Modifier upgrades must not downgrade stronger enchantments transferred from Slimefun. */
	protected final void applyEnchantment(ItemMeta meta, Enchantment enchantment, int level) {
		meta.addEnchant(enchantment, ItemLevelLimits.upgradedEnchantment(meta.getEnchantLevel(enchantment), level), true);
	}

	public final int getSlotCost() {
		return slotCost;
	}

	public final ItemStack getModItem() {
        // Build current lore after each modifier has substituted its configured values.
        ItemStack base = modItem;
        String nexoId = getConfig().getString("NexoItem", "");
        if (!nexoId.isBlank()) {
            try { base = cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport.item(nexoId); }
            catch (IllegalArgumentException unavailable) { base = modItem.clone(); }
            var meta = base.getItemMeta();
            meta.getPersistentDataContainer().set(MineTinker.key("modifier_item"), org.bukkit.persistence.PersistentDataType.STRING, getKey());
            base.setItemMeta(meta);
        }
        return cz.hxteascral.slimextra.addons.tinkertools.slimefun.ModifierText.render(base, this, null);
	}

	public final int getMinimumLevelRequirement() {
		return minimumLevelRequirement;
	}

	public final boolean hasRecipe() {
		return getConfig().getBoolean("Recipe.Enabled", false);
	}

	public final Plugin getSource() {
		return source;
	} //for other Plugins/Addons that register Modifiers

	public final String getName() {
		return this.name;
	}

	public final String getName(@Nullable Player player) {
		if (!source.equals(MineTinker.getPlugin())) return getName();
		return LanguageManager.getString("Modifier." + getKey() + ".Name", player);
	}

    final String getNameForLanguage(String language) {
        if (!source.equals(MineTinker.getPlugin())) return getName();
        return LanguageManager.getStringForLanguage("Modifier." + getKey() + ".Name", language);
    }

	public final int getEnchantCost() {
		return getConfig().getInt("EnchantCost", 10);
	}

	public final boolean isEnchantable() {
		return getConfig().getBoolean("Enchantable", false);
	}

	public final NamespacedKey getNamespaceKey() {
		return namespaceKey;
	}

	/**
	 * changes the core settings of the Modifier (like a secondary constructor)
	 */
	protected final void init() {
        descriptionSuffixes.clear();
		final FileConfiguration config = getConfig();

		try {
			this.color = ChatWriter.getColor(config.getString("Color", "%WHITE%"));
		} catch (IllegalArgumentException | ArrayIndexOutOfBoundsException ignored) {
			this.color = ChatColor.WHITE;
			ChatWriter.logError("Illegal Color detected for Modifier " + this.name);
		}

		this.maxLvl = config.getInt("MaxLevel");
		this.slotCost = config.getInt("SlotCost", 1);
		this.minimumLevelRequirement = config.getInt("MinimumToolLevelRequirement", 1);

		Material m = Material.getMaterial(config.getString("ModifierItemMaterial", "BEDROCK"));
		if (m == null) {
			ChatWriter.logError("Illegal Material detected for Modifier " + this.name);
			m = Material.BEDROCK;
		}

		if (source.equals(MineTinker.getPlugin())) { //normal Languagesystem-Integration
			final String langStart = "Modifier." + getKey();

			this.name = LanguageManager.getString(langStart + ".Name");
			this.description = LanguageManager.getString(langStart + ".Description");

			this.modItem = modManager.createModifierItem(m, this.color + LanguageManager.getStringForLanguage(langStart + ".ModifierItemName", "en_US"),
					ChatColor.WHITE + LanguageManager.getString(langStart + ".DescriptionModifierItem"), this);
		} else { //use the config values instead
			this.name = config.getString("Name", "");
			this.description = ChatWriter.addColors(Objects.requireNonNull(config.getString("Description", ""),
					"Config has no Description-Value!"));

			this.modItem = modManager.createModifierItem(m, this.color + config.getString("ModifierItemName", ""),
					ChatWriter.addColors(Objects.requireNonNull(config.getString("DescriptionModifierItem", ""),
							"Config has no DescriptionModifierItem-Value!")), this);
		}

		final ItemMeta itemMeta = this.modItem.getItemMeta();
		if (itemMeta != null) itemMeta.setCustomModelData(this.customModelData);
		this.modItem.setItemMeta(itemMeta);
	}

	/**
	 * applies the Modifier to the tool
	 *
	 * @param player the Player
	 * @param tool   the Tool to modify
	 * @return true if successful
	 * false if failure
	 */
	public boolean applyMod(final Player player, final ItemStack tool, final boolean isCommand) {
		return true;
	}

	/**
	 * what should be done to the Tool if the Modifier gets removed
	 *
	 * @param tool the Tool
	 */
	public void removeMod(final ItemStack tool) {
		final ItemMeta meta = tool.getItemMeta();

		if (meta != null) {
			getAppliedEnchantments().forEach(meta::removeEnchant);
			//getAppliedAttributes().forEach(meta::removeAttributeModifier);
			// Attributes are handled by the respective mods

			tool.setItemMeta(meta);
		}
	}

	/**
	 * reloads the settings of the Modifier
	 */
	public abstract void reload();

	/**
	 * @return is the modifier allowed
	 */
	public final boolean isAllowed() {
		return getConfig().getBoolean("Allowed", true);
	}

	public final String getFileName() {
		return fileName;
	}

	/**
	 * @return a list of enchantments that may be applied when the modifier is applied
	 */
	public @NotNull List<Enchantment> getAppliedEnchantments() {
		return Collections.emptyList();
	}

	/**
	 * @return a list of attributes that may be applied when the modifier is applied
	 */
	public @NotNull List<Attribute> getAppliedAttributes() {
		return Collections.emptyList();
	}

	final boolean isMaterialCompatible(final Material material, final boolean ignoreToolType) {
		return isMaterialCompatible(material) || ignoreToolType && canIgnoreToolType(material);
	}

	/** Whether CommandIgnoresToolTypes may put this modifier on an otherwise unsupported material. */
	protected boolean canIgnoreToolType(final Material material) {
		return true;
	}

	protected final boolean isMaterialCompatible(@NotNull final Material material) {
		return getAllowedTools().stream().anyMatch(toolType -> toolType.contains(material));
	}

	protected final FileConfiguration getConfig() {
		return ConfigurationManager.getConfig(this);
	}

	protected final void registerCraftingRecipe() {
        // Recipes belong to the Slimefun workstation; coalesce reload and API registrations.
        cz.hxteascral.slimextra.addons.tinkertools.slimefun.SlimefunIntegration.refreshIfReady();
    }

	@Override
	@Contract(value = "null -> false", pure = true)
	public final boolean equals(@Nullable Object o) {
		if (o instanceof Modifier mod)
			return mod.getKey().equals(this.getKey());
		return false;
	}

	@Override
	public final int hashCode() {
		return Objects.hash(getKey());
	}

	// ---------------------- Enchantable Stuff ----------------------

	/**
	 * @param player The player that enchants
	 * @param item   The item that will be enchanted
	 */
	public final void enchantItem(@NotNull Player player, @NotNull ItemStack item) {
        if (cz.hxteascral.slimextra.addons.tinkertools.slimefun.SlimefunIntegration.MACHINES_ONLY) return;
		if (!isEnchantable()) return;
		if (!player.hasPermission(getCraftPermission())) return;

		final Location location = player.getLocation();
		final World world = location.getWorld();
		final PlayerInventory inventory = player.getInventory();

		if (world == null) return;

		if (player.getGameMode() == GameMode.CREATIVE) {
			if (!inventory.addItem(getModItem()).isEmpty()) { //adds items to (full) inventory
				world.dropItem(location, getModItem());
			} // no else as it gets added in if

			if (MineTinker.getPlugin().getConfig().getBoolean("Sound.OnEnchanting"))
				player.playSound(location, Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0F, 0.5F);

			ChatWriter.log(false, player.getDisplayName() + " created a " + getName() + "-Modifiers in Creative!");
			return;
		}

		final boolean needsLevels = ConfigurationManager.getConfig("Modifiers.yml").getBoolean("EnchantableRequiresLevels", true);

		final int exp = needsLevels ? player.getLevel() : PlayerInfo.getPlayerExp(player);
		if (exp < getEnchantCost()) {
			ChatWriter.sendActionBar(player, ChatColor.RED
					+ LanguageManager.getString("Modifier.Enchantable.LevelsRequired", player)
					.replace("%amount", String.valueOf(getEnchantCost())));
			ChatWriter.log(false, player.getDisplayName() + " tried to create a "
					+ getName() + "-Modifiers but had not enough levels!");
			return;
		}

		final int amount = item.getAmount();

		if (needsLevels) player.setLevel(exp - getEnchantCost());
		else player.giveExp(- getEnchantCost());
		item.setAmount(amount - 1);

		if (!inventory.addItem(getModItem()).isEmpty()) { //adds items to (full) inventory
			world.dropItem(location, getModItem());
		} // no else as it gets added in if

		if (MineTinker.getPlugin().getConfig().getBoolean("Sound.OnEnchanting"))
			player.playSound(location, Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0F, 0.5F);

		ChatWriter.log(false, player.getDisplayName() + " created a " + getName() + "-Modifiers!");
	}

	public final String getCraftPermission() {
		return "slimextra.tinkertools.use";
	}

	public final String getUsePermission() {
		return "slimextra.tinkertools.use";
	}

	public final String getApplyPermission() {
		return "slimextra.tinkertools.use";
	}

	public List<String> getStatistics(ItemStack item) {
		return null;
	}
}
