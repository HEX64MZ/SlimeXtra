package me.elie.slimefuntools;

import io.github.thebusybiscuit.slimefun4.api.events.PlayerRightClickEvent;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.core.handlers.ItemUseHandler;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItemStack;
import io.github.thebusybiscuit.slimefun4.api.recipes.RecipeType;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

abstract class SFTool extends SlimefunItem implements Listener {
    private static final long MESSAGE_COOLDOWN_MS = 1500L;
    private static final long HOLD_REPEAT_MS = 300L;
    private static boolean firingCheck;
    protected final SlimefunToolsPlugin plugin;
    private final Function<PluginSettings, ToolSettings> settingsSelector;
    private final boolean unlimited;
    private final NamespacedKey usesKey;
    private final List<NamespacedKey> legacyUsesKeys;
    private final Set<UUID> pending = new HashSet<>();
    private final Map<UUID, Long> lastUse = new HashMap<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private final Map<UUID, Long> lastMessage = new HashMap<>();

    SFTool(SlimefunToolsPlugin module, ItemGroup itemGroup, SlimefunItemStack item,
           Function<PluginSettings, ToolSettings> selector, boolean unlimited, List<NamespacedKey> legacyKeys) {
        super(itemGroup, item, RecipeType.NULL, new ItemStack[9]);
        this.plugin = module;
        this.settingsSelector = selector;
        this.unlimited = unlimited;
        this.usesKey = new NamespacedKey(module, "uses");
        this.legacyUsesKeys = legacyKeys;
        addItemHandler((ItemUseHandler) this::onRightClick);
    }

    // /sf give obtains a fresh stack through getItem(). Keep the registered ID
    // and its tags while applying the latest module configuration.
    @Override
    public ItemStack getItem() {
        ItemStack stack = super.getItem();
        if (plugin != null) {
            if (stack.getType() != settings().material()) {
                stack.setType(settings().material());
            }
            stack.editMeta(this::refreshMeta);
        }
        return stack;
    }

    protected final ToolSettings settings() {
        return this.settingsSelector.apply(this.plugin.settings());
    }

    protected abstract boolean accepts(Block block);

    protected abstract boolean perform(Player player, Block block, BlockFace face, ItemStack held);

    protected boolean repeatWhileHeld() {
        return true;
    }

    protected boolean handleSpecialClick(PlayerRightClickEvent event) {
        return false;
    }

    protected Map<String, String> extraPlaceholders(ItemMeta itemMeta) {
        return Map.of();
    }

    private void onRightClick(PlayerRightClickEvent event) {
        if (firingCheck || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (this.handleSpecialClick(event)) {
            return;
        }
        Optional<Block> optional = event.getClickedBlock();
        if (optional.isEmpty()) {
            return;
        }
        Block block = optional.get();
        BlockFace blockFace = event.getClickedFace();
        if (!this.accepts(block)) {
            return;
        }
        event.cancel();
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        long now = System.currentTimeMillis();
        Long previous = this.lastClick.put(playerId, now);
        if (!this.repeatWhileHeld() && previous != null && now - previous < HOLD_REPEAT_MS) {
            return;
        }
        Long lastSuccess = this.lastUse.get(playerId);
        if (lastSuccess != null && now - lastSuccess < this.settings().cooldownMillis()) {
            return;
        }
        if (!this.pending.add(playerId)) {
            return;
        }
        Bukkit.getScheduler().runTask(this.plugin, () -> {
            this.pending.remove(playerId);
            if (!player.isOnline()) {
                return;
            }
            ItemStack itemStack = player.getInventory().getItemInMainHand();
            if (SlimefunItem.getByItem(itemStack) != this) {
                return;
            }
            if (this.perform(player, block, blockFace, itemStack)) {
                this.lastUse.put(playerId, System.currentTimeMillis());
                this.consumeUse(player);
            }
        });
    }

    private void consumeUse(Player player) {
        if (this.unlimited) {
            return;
        }
        ItemStack itemStack = player.getInventory().getItemInMainHand();
        if (SlimefunItem.getByItem(itemStack) != this) {
            return;
        }
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) {
            return;
        }
        int remaining = this.getRemainingUses(itemMeta) - 1;
        if (remaining <= 0) {
            player.getInventory().setItemInMainHand(null);
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
            player.sendMessage(this.plugin.settings().msgToolBroke);
            return;
        }
        PersistentDataContainer persistentDataContainer = itemMeta.getPersistentDataContainer();
        persistentDataContainer.set(this.usesKey, PersistentDataType.INTEGER, remaining);
        for (NamespacedKey namespacedKey : this.legacyUsesKeys) {
            persistentDataContainer.remove(namespacedKey);
        }
        this.writeMeta(itemMeta, remaining);
        itemStack.setItemMeta(itemMeta);
        player.getInventory().setItemInMainHand(itemStack);
    }

    protected void refreshMeta(ItemMeta itemMeta) {
        this.writeMeta(itemMeta, this.getRemainingUses(itemMeta));
    }

    private void writeMeta(ItemMeta itemMeta, int remaining) {
        HashMap<String, String> tokens = new HashMap<>(this.extraPlaceholders(itemMeta));
        tokens.put("uses", this.unlimited ? this.plugin.settings().unlimitedText : String.valueOf(remaining));
        this.settings().applyMeta(itemMeta, tokens);
        cz.hxteascral.slimextra.core.ItemTooltips.arrange(getId(), itemMeta);
    }

    private int getRemainingUses(ItemMeta itemMeta) {
        PersistentDataContainer persistentDataContainer = itemMeta.getPersistentDataContainer();
        Integer remaining = persistentDataContainer.get(this.usesKey, PersistentDataType.INTEGER);
        for (int i = 0; remaining == null && i < this.legacyUsesKeys.size(); ++i) {
            remaining = persistentDataContainer.get(this.legacyUsesKeys.get(i), PersistentDataType.INTEGER);
        }
        if (remaining == null) {
            return this.settings().maxUses();
        }
        return Math.min(remaining, this.settings().maxUses());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        this.pending.remove(playerId);
        this.lastUse.remove(playerId);
        this.lastClick.remove(playerId);
        this.lastMessage.remove(playerId);
    }

    protected static boolean isShopAvailable() {
        return Bukkit.getPluginManager().isPluginEnabled("EconomyShopGUI") || Bukkit.getPluginManager().isPluginEnabled("EconomyShopGUI-Premium");
    }

    protected static boolean isFiringCheck() {
        return firingCheck;
    }

    protected static boolean canInteract(Player player, Block block, ItemStack itemStack) {
        PlayerInteractEvent playerInteractEvent = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, itemStack, block, BlockFace.UP, EquipmentSlot.HAND);
        firingCheck = true;
        try {
            Bukkit.getPluginManager().callEvent(playerInteractEvent);
        } finally {
            firingCheck = false;
        }
        return playerInteractEvent.useInteractedBlock() != Event.Result.DENY;
    }

    protected void sendThrottled(Player player, String message) {
        long now = System.currentTimeMillis();
        Long previous = this.lastMessage.get(player.getUniqueId());
        if (previous == null || now - previous >= MESSAGE_COOLDOWN_MS) {
            this.lastMessage.put(player.getUniqueId(), now);
            player.sendMessage(message);
        }
    }
}

