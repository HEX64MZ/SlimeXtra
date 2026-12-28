package cz.hxteascral.slimextra.core;

import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;

/** Slimefun's tooltip layout. Slimefun versions without it leave every item as it is. */
public final class ItemTooltips {
    private static final Object SERVICE;
    private static final Method ARRANGE;
    private static final Method REFRESH;

    static {
        Object service = null;
        Method arrange = null;
        Method refresh = null;
        try {
            service = Slimefun.class.getMethod("getTooltipService").invoke(null);
            arrange = service.getClass().getMethod("arrange", String.class, ItemMeta.class);
            refresh = service.getClass().getMethod("refresh", ItemStack.class);
        } catch (ReflectiveOperationException | LinkageError olderSlimefun) {
            service = null;
        }
        SERVICE = service;
        ARRANGE = arrange;
        REFRESH = refresh;
    }

    private ItemTooltips() { }

    /** Marks an item whose text changes. Newer Slimefun builds arrange it once it is shown, older ones right here. */
    public static void arrange(String id, ItemMeta meta) {
        call(ARRANGE, id, meta);
    }

    /** Makes an item from an earlier build stack with new ones, it is changed in place. Returns whether it changed. */
    public static boolean refresh(ItemStack item) {
        return Boolean.TRUE.equals(call(REFRESH, item));
    }

    private static Object call(Method method, Object... arguments) {
        if (SERVICE == null) return null;
        try {
            return method.invoke(SERVICE, arguments);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Slimefun could not update a tooltip", failure);
        }
    }
}
