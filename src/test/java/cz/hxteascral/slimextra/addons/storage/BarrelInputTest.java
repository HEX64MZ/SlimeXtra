package cz.hxteascral.slimextra.addons.storage;

import com.xzavier0722.mc.plugin.slimefun4.storage.util.StorageCacheUtils;
import io.github.thebusybiscuit.slimefun4.utils.itemstack.ItemStackWrapper;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BarrelInputTest {
    @Test
    void cargoComparesSlimefunMetadataAgainstStoredAndPendingStacks() {
        var menu = mock(BlockMenu.class);
        var block = mock(Block.class);
        var location = mock(Location.class);
        var wrapper = mock(ItemStackWrapper.class);
        var metadata = mock(ItemMeta.class);
        var candidate = item(Material.IRON_INGOT);
        var template = item(Material.IRON_INGOT);
        var pending = item(Material.IRON_INGOT);
        when(menu.getBlock()).thenReturn(block);
        when(block.getLocation()).thenReturn(location);
        when(menu.getItemInSlot(Barrel.TEMPLATE)).thenReturn(template);
        when(wrapper.getType()).thenReturn(Material.IRON_INGOT);
        when(wrapper.getAmount()).thenReturn(1);
        when(wrapper.hasItemMeta()).thenReturn(true);
        when(wrapper.getItemMeta()).thenReturn(metadata);
        when(candidate.isSimilar(template)).thenReturn(true);
        when(pending.getMaxStackSize()).thenReturn(64);

        try (var storage = mockStatic(StorageCacheUtils.class); var stacks = mockStatic(ItemStack.class)) {
            storage.when(() -> StorageCacheUtils.getData(location, "storedItems")).thenReturn("42");
            storage.when(() -> StorageCacheUtils.getData(location, "template-format")).thenReturn("plain-v1");
            stacks.when(() -> ItemStack.of(Material.IRON_INGOT)).thenReturn(candidate);

            assertTrue(Barrel.acceptsInput(menu, wrapper));
            verify(candidate).setItemMeta(metadata);

            when(candidate.isSimilar(template)).thenReturn(false);
            assertFalse(Barrel.acceptsInput(menu, wrapper));

            when(candidate.isSimilar(template)).thenReturn(true);
            when(menu.getItemInSlot(Barrel.INPUT)).thenReturn(pending);
            assertFalse(Barrel.acceptsInput(menu, wrapper));
            when(candidate.isSimilar(pending)).thenReturn(true);
            assertTrue(Barrel.acceptsInput(menu, wrapper));
        }
    }

    @Test
    void cargoAdmitsMatchingStacksAfterTheFirstStackBecomesLegacyOutput() {
        var menu = mock(BlockMenu.class);
        var block = mock(Block.class);
        var location = mock(Location.class);
        var source = item(Material.IRON_INGOT);
        var legacyOutput = item(Material.IRON_INGOT);
        var cleanedOutput = item(Material.IRON_INGOT);
        when(menu.getBlock()).thenReturn(block);
        when(block.getLocation()).thenReturn(location);
        when(legacyOutput.clone()).thenReturn(cleanedOutput);
        when(source.isSimilar(cleanedOutput)).thenReturn(true);

        try (var storage = mockStatic(StorageCacheUtils.class)) {
            assertTrue(Barrel.acceptsInput(menu, source));
            when(menu.getItemInSlot(Barrel.OUTPUT)).thenReturn(legacyOutput);
            assertTrue(Barrel.acceptsInput(menu, source));
            when(source.isSimilar(cleanedOutput)).thenReturn(false);
            assertFalse(Barrel.acceptsInput(menu, source));
        }
    }

    @Test
    void cargoAcceptsPlainAndDyedShulkerBoxesAndChecksStoredContents() {
        var menu = mock(BlockMenu.class);
        var block = mock(Block.class);
        var location = mock(Location.class);
        var shulker = item(Material.SHULKER_BOX);
        var dyedShulker = item(Material.LIGHT_BLUE_SHULKER_BOX);
        when(menu.getBlock()).thenReturn(block);
        when(block.getLocation()).thenReturn(location);
        try (var storage = mockStatic(StorageCacheUtils.class)) {
            storage.when(() -> StorageCacheUtils.getData(location, "template-format")).thenReturn("plain-v1");
            assertTrue(Barrel.acceptsInput(menu, shulker));
            assertTrue(Barrel.acceptsInput(menu, dyedShulker));
            when(menu.getItemInSlot(Barrel.OUTPUT)).thenReturn(shulker);
            when(shulker.isSimilar(shulker)).thenReturn(true);
            assertTrue(Barrel.acceptsInput(menu, shulker));
            assertFalse(Barrel.acceptsInput(menu, dyedShulker));
        }
    }

    private ItemStack item(Material material) {
        var item = mock(ItemStack.class);
        when(item.getType()).thenReturn(material);
        when(item.getAmount()).thenReturn(1);
        return item;
    }
}
