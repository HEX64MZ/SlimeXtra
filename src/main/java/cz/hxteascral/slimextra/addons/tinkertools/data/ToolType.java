package cz.hxteascral.slimextra.addons.tinkertools.data;

import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public enum ToolType {

	ALL,
	ARMOR,
	TOOLS,
	AXE,
	BOOTS,
	BOW,
	CHESTPLATE,
	ELYTRA,
	FISHINGROD,
	HELMET,
	HOE,
	INVALID,
	MACE,
	LEGGINGS,
	OTHER,
	PICKAXE,
	SHEARS,
	SHOVEL,
	SWORD,
	TRIDENT;

	private static final EnumMap<ToolType, Set<Material>> tools = new EnumMap<>(ToolType.class);

	private static final EnumMap<Material, ToolType> materialMap = new EnumMap<>(Material.class);

	static {
		// Only these equipment materials are supported by this addon.
		for (ToolType type : values()) tools.put(type, new HashSet<>());
		tools.get(AXE).addAll(Set.of(Material.DIAMOND_AXE, Material.NETHERITE_AXE));
		tools.get(PICKAXE).addAll(Set.of(Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE));
		tools.get(SHOVEL).addAll(Set.of(Material.DIAMOND_SHOVEL, Material.NETHERITE_SHOVEL));
		tools.get(SWORD).addAll(Set.of(Material.DIAMOND_SWORD, Material.NETHERITE_SWORD));
		tools.get(BOW).add(Material.BOW);
		tools.get(TRIDENT).add(Material.TRIDENT);
		tools.get(MACE).add(Material.MACE);

		tools.put(ToolType.INVALID, new HashSet<>());

		final HashSet<Material> all = new HashSet<>();
		ToolType.tools.values().forEach(all::addAll);
		ToolType.tools.forEach((type, materials) -> materials.forEach(material -> ToolType.materialMap.put(material, type)));

		tools.put(ToolType.ARMOR, new HashSet<>(ToolType.HELMET.getToolMaterials())); //as other lists are unmodifiable
		tools.get(ToolType.ARMOR).addAll(ToolType.ELYTRA.getToolMaterials());
		tools.get(ToolType.ARMOR).addAll(ToolType.LEGGINGS.getToolMaterials());
		tools.get(ToolType.ARMOR).addAll(ToolType.BOOTS.getToolMaterials());
		tools.get(ToolType.ARMOR).addAll(ToolType.CHESTPLATE.getToolMaterials());

		tools.put(ToolType.TOOLS, new HashSet<>(ToolType.SWORD.getToolMaterials()));
		tools.get(ToolType.TOOLS).addAll(ToolType.SHEARS.getToolMaterials());
		tools.get(ToolType.TOOLS).addAll(ToolType.SHOVEL.getToolMaterials());
		tools.get(ToolType.TOOLS).addAll(ToolType.TRIDENT.getToolMaterials());
		tools.get(ToolType.TOOLS).addAll(ToolType.FISHINGROD.getToolMaterials());
		tools.get(ToolType.TOOLS).addAll(ToolType.BOW.getToolMaterials());
		tools.get(ToolType.TOOLS).addAll(ToolType.OTHER.getToolMaterials());
		tools.get(ToolType.TOOLS).addAll(ToolType.AXE.getToolMaterials());
		tools.get(ToolType.TOOLS).addAll(ToolType.PICKAXE.getToolMaterials());
		tools.get(ToolType.TOOLS).addAll(ToolType.MACE.getToolMaterials());

		tools.put(ToolType.ALL, all);
	}

	private static @NotNull EnumMap<ToolType, Set<Material>> getTools() {
		return tools;
	}

	public static boolean isMaterialCompatible(final Material material) {
		return ToolType.ALL.contains(material);
	}

	/**
	 * get the tooltype from a string
	 *
	 * @param name the tooltype name
	 * @return tooltype instance, null if invalid name
	 */
	public static ToolType get(String name) {
		return valueOf(name);
	}

	/**
	 * get the tooltype for a given material
	 *
	 * @param material the material to check
	 * @return material's tooltype
	 */
	public static @NotNull ToolType get(@Nullable Material material) {
		if (material == null) return ToolType.INVALID;
		return materialMap.getOrDefault(material, INVALID);
	}

	public Set<Material> getToolMaterials() {
		return getTools().get(this);
	}

	public boolean contains(Material material) {
		return getToolMaterials().contains(material);
	}
}
