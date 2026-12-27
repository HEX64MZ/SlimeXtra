package cz.hxteascral.slimextra.addons.admin;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.core.attributes.NotConfigurable;
import java.util.Set;

final class ItemControl {
    /** Caller checks permissions. Reject stale confirmations and preserve native item lifecycle. */
    static boolean change(SlimefunItem item,boolean enable,Set<String> disabledAtStartup){
        if(item instanceof NotConfigurable || item.isDisabled()!=enable)return false;
        Slimefun.getItemCfg().setValue(item.getId()+".enabled",enable);
        Slimefun.getItemCfg().save();
        if(enable){
            item.enable();
            // Native enable() does not put a ticking item back after disable() removed it.
            // Restore only a handler known to have been active during this startup.
            if(!disabledAtStartup.contains(item.getId()) && item.getBlockTicker()!=null)
                Slimefun.getRegistry().getTickerBlocks().add(item.getId());
        }else item.disable();
        return true;
    }
}
