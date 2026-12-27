package cz.hxteascral.slimextra.addons.knowledge;

import cz.hxteascral.slimextra.SlimeXtra;
import cz.hxteascral.slimextra.presentation.Presentation;
import io.github.thebusybiscuit.slimefun4.api.events.MultiBlockCraftEvent;
import io.github.thebusybiscuit.slimefun4.api.events.MultiBlockInteractEvent;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import io.github.thebusybiscuit.slimefun4.core.services.sounds.SoundEffect;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.SlimefunItems;
import io.github.thebusybiscuit.slimefun4.implementation.items.blocks.OutputChest;
import io.github.thebusybiscuit.slimefun4.implementation.items.multiblocks.EnhancedCraftingTable;
import io.github.thebusybiscuit.slimefun4.libraries.dough.protection.Interaction;
import io.github.thebusybiscuit.slimefun4.utils.SlimefunUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Dispenser;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ExpBottleEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class CompressedKnowledgeFlask extends SlimefunItem implements Listener {
    private static final int FLASKS_PER_CRAFT = 8;
    private static final int TITANIC_FLASK_COUNT = FLASKS_PER_CRAFT * FLASKS_PER_CRAFT;
    private static final int CENTER_SLOT = 4;

    private final SlimefunItem previousGuideItem;
    private final int flaskCount;

    public static void install(SlimeXtra plugin) {
        SlimefunItem original = SlimefunItem.getById(SlimefunItems.FLASK_OF_KNOWLEDGE.getItemId());
        if (original == null) {
            plugin.getLogger().warning("The Flask of Knowledge is unavailable. Skipping its upgrades.");
            return;
        }

        migrateAppearance(plugin);
        original.getItemGroup().setCrossAddonItemGroup(true);
        // Keep the issued item IDs tied to their original XP values.
        var grand = new CompressedKnowledgeFlask(original,
            createItem(plugin, "grand", "SLIMEXTRA_TITANIC_FLASK_OF_KNOWLEDGE",
                "<aqua>Grand Flask of Knowledge</aqua>", FLASKS_PER_CRAFT),
            RecipeType.ENHANCED_CRAFTING_TABLE, SlimefunItems.FILLED_FLASK_OF_KNOWLEDGE.item(),
            new ItemStack(Material.LAPIS_LAZULI), FLASKS_PER_CRAFT);
        var titanic = new CompressedKnowledgeFlask(grand,
            createItem(plugin, "titanic", "SLIMEXTRA_COLOSSAL_FLASK_OF_KNOWLEDGE",
                "<light_purple>Titanic Flask of Knowledge</light_purple>", TITANIC_FLASK_COUNT),
            RecipeType.ENHANCED_CRAFTING_TABLE, grand.getItem(), new ItemStack(Material.LAPIS_BLOCK), TITANIC_FLASK_COUNT);

        // The native table consumes one item per slot. Register a guide recipe and handle this craft ourselves.
        var stackedRecipeType = new RecipeType(new NamespacedKey(plugin, "colossal_flask_crafting"),
            SlimefunItems.ENHANCED_CRAFTING_TABLE.item(), (input, output) -> {}, (input, output) -> {},
            "", "&a&oCraft it in an Enhanced Crafting Table");
        int colossalFlaskCount = TITANIC_FLASK_COUNT * FLASKS_PER_CRAFT;
        var colossal = new CompressedKnowledgeFlask(titanic,
            createItem(plugin, "colossal", "SLIMEXTRA_COLOSSAL_FLASK_512",
                "<gold>Colossal Flask of Knowledge</gold>", colossalFlaskCount),
            stackedRecipeType, titanic.getItem(), new ItemStack(Material.LAPIS_BLOCK, 2), colossalFlaskCount);

        for (var flask : List.of(grand, titanic, colossal)) {
            flask.register(plugin);
            if (!flask.isDisabled()) {
                plugin.getServer().getPluginManager().registerEvents(flask, plugin);
            }
        }
        if (!colossal.isDisabled()) {
            plugin.getServer().getPluginManager().registerEvents(new ColossalCrafting(colossal), plugin);
        }
    }

    private CompressedKnowledgeFlask(SlimefunItem previousGuideItem, SlimefunItemStack item,
                                    RecipeType recipeType, ItemStack ingredient, ItemStack center, int flaskCount) {
        super(previousGuideItem.getItemGroup(), item, recipeType, recipe(ingredient, center));
        this.previousGuideItem = previousGuideItem;
        this.flaskCount = flaskCount;
        setUseableInWorkbench(false);
    }

    private static void migrateAppearance(SlimeXtra plugin) {
        var config = plugin.getConfig();
        String root = "knowledge-flasks.";
        if (config.contains(root + "grand", true)
            || !(config.contains(root + "titanic", true) || config.contains(root + "colossal", true))) {
            return;
        }

        var oldTitanic = config.getConfigurationSection(root + "titanic");
        var oldColossal = config.getConfigurationSection(root + "colossal");
        var grandSettings = oldTitanic == null ? Map.<String, Object>of() : oldTitanic.getValues(false);
        var titanicSettings = oldColossal == null ? Map.<String, Object>of() : oldColossal.getValues(false);
        config.set(root + "colossal", null);
        var grand = config.createSection(root + "grand", grandSettings);
        var titanic = config.createSection(root + "titanic", titanicSettings);
        if ("<aqua>Titanic Flask of Knowledge</aqua>".equals(grand.getString("name"))) {
            grand.set("name", "<aqua>Grand Flask of Knowledge</aqua>");
        }
        if ("<light_purple>Colossal Flask of Knowledge</light_purple>".equals(titanic.getString("name"))) {
            titanic.set("name", "<light_purple>Titanic Flask of Knowledge</light_purple>");
        }
        var defaults = config.getDefaults();
        var colossalDefaults = defaults == null ? null : defaults.getConfigurationSection(root + "colossal");
        if (colossalDefaults != null) {
            config.createSection(root + "colossal", colossalDefaults.getValues(false));
        }
        plugin.saveConfig();
    }

    private static SlimefunItemStack createItem(SlimeXtra plugin, String tier, String id, String name, int flaskCount) {
        String path = "knowledge-flasks." + tier;
        var config = plugin.getConfig();
        var item = new ItemStack(Material.EXPERIENCE_BOTTLE);
        var meta = item.getItemMeta();
        meta.displayName(Presentation.component(config.getString(path + ".name", name)));
        meta.lore(config.getStringList(path + ".tooltip").stream()
            .map(line -> Presentation.component(line.replace("%sfe_flask_count%", Integer.toString(flaskCount))))
            .toList());
        item.setItemMeta(meta);
        return new SlimefunItemStack(id, item);
    }

    private static ItemStack[] recipe(ItemStack flask, ItemStack center) {
        var recipe = new ItemStack[9];
        Arrays.fill(recipe, flask);
        recipe[CENTER_SLOT] = center;
        return recipe;
    }

    @Override
    public void load() {
        super.load();
        List<SlimefunItem> items = getItemGroup().getItems();
        if (items.contains(previousGuideItem) && items.remove(this)) {
            items.add(items.indexOf(previousGuideItem) + 1, this);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBottleBreak(ExpBottleEvent event) {
        if (!isItem(event.getEntity().getItem())) {
            return;
        }

        // Vanilla supplies the first roll. Roll each remaining flask independently.
        int experience = event.getExperience();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 1; i < flaskCount; i++) {
            experience += 3 + random.nextInt(5) + random.nextInt(5);
        }
        event.setExperience(experience);
    }

    private record ColossalCrafting(CompressedKnowledgeFlask flask) implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onCraft(MultiBlockInteractEvent event) {
            if (!(event.getMultiBlock().getSlimefunItem() instanceof EnhancedCraftingTable table)
                || !(event.getClickedBlock().getRelative(BlockFace.DOWN).getState() instanceof Dispenser dispenser)) {
                return;
            }

            var inventory = dispenser.getInventory();
            var contents = inventory.getContents();
            var recipe = flask.getRecipe();
            for (int slot = 0; slot < recipe.length; slot++) {
                if (!SlimefunUtils.isItemSimilar(contents[slot], recipe[slot], true, true, false, false)) {
                    return;
                }
            }

            event.setCancelled(true);
            var player = event.getPlayer();
            if (!table.canUse(player, true)
                || !Slimefun.getProtectionManager().hasPermission(player, event.getClickedBlock().getLocation(),
                    Interaction.INTERACT_BLOCK)
                || !flask.canUse(player, true)) {
                return;
            }

            // Stage the transaction so cancelled crafts and full dispensers do not consume ingredients.
            var before = Arrays.stream(contents).map(ItemStack::clone).toArray(ItemStack[]::new);
            var inputs = Arrays.stream(recipe).map(ItemStack::clone).toArray(ItemStack[]::new);
            var craft = new MultiBlockCraftEvent(player, table, inputs, flask.getRecipeOutput());
            Bukkit.getPluginManager().callEvent(craft);
            ItemStack output = craft.getOutput();
            if (craft.isCancelled() || output == null || output.isEmpty()
                || !Arrays.equals(before, inventory.getContents())) {
                return;
            }

            var planned = Bukkit.createInventory(null, InventoryType.DISPENSER);
            for (int slot = 0; slot < before.length; slot++) {
                var remaining = before[slot];
                remaining.setAmount(remaining.getAmount() - recipe[slot].getAmount());
                if (!remaining.isEmpty()) {
                    planned.setItem(slot, remaining);
                }
            }
            var outputChest = OutputChest.findOutputChestFor(dispenser.getBlock(), output);
            var target = outputChest.orElse(planned);
            if (!target.addItem(output.clone()).isEmpty()) {
                Slimefun.getLocalization().sendMessage(player, "machines.full-inventory", true);
                return;
            }
            inventory.setContents(planned.getContents());
            SoundEffect.ENHANCED_CRAFTING_TABLE_CRAFT_SOUND.playAt(event.getClickedBlock());
        }
    }
}
