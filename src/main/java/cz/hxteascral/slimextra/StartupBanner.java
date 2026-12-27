package cz.hxteascral.slimextra;

import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Startup summary in the HxProgression/HXAC style. HxSlime is a display name only. */
final class StartupBanner {
    private static final String ACCENT="<#4fc3f7>",LINE="<#4d6679>",LABEL="<#9be7ff>",VALUE="<#e7e5df>";
    private static final String[] LOGO={
        "<#c4f7ff>██╗  ██╗██╗  ██╗███████╗██╗     ██╗███╗   ███╗███████╗",
        "<#93eaff>██║  ██║╚██╗██╔╝██╔════╝██║     ██║████╗ ████║██╔════╝",
        "<#62d4fb>███████║ ╚███╔╝ ███████╗██║     ██║██╔████╔██║█████╗",
        "<#4fb4f0>██╔══██║ ██╔██╗ ╚════██║██║     ██║██║╚██╔╝██║██╔══╝",
        "<#4a8fdc>██║  ██║██╔╝ ██╗███████║███████╗██║██║ ╚═╝ ██║███████╗",
        "<#4568b0>╚═╝  ╚═╝╚═╝  ╚═╝╚══════╝╚══════╝╚═╝╚═╝     ╚═╝╚══════╝"
    };
    private StartupBanner(){}

    static void print(SlimeXtra plugin,Collection<String> addons,long started){
        long items=Slimefun.getRegistry().getEnabledSlimefunItems().stream().filter(item->item.getAddon().getJavaPlugin()==plugin).count();
        long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started);
        int records=plugin.store().size();
        boolean saving=plugin.store().failure()==null;
        String status=saving?"ACTIVE":"ACTIVE, RETRYING FAILED WRITES",storage=storageName(plugin.getConfig().getString("storage.type","local"));
        if(!plugin.getConfig().getBoolean("console.startup-banner",true)){
            plugin.getLogger().info(status+" | "+String.join(", ",addons)+" | "+items+" items | "+storage+", "+records+" records | "+elapsed+" ms");
            return;
        }
        var rows=new ArrayList<String>();
        if(plugin.getConfig().getBoolean("console.startup-logo",true))for(String row:LOGO)rows.add("   "+row);
        rows.add(ACCENT+"╭─ ◆  <bold><gradient:#4a8fdc:#b8f4ff>HxSlime</gradient></bold>  <gray>v"+plugin.getPluginMeta().getVersion()+LINE+"  ──  "+LABEL+"SLIMEXTRA");
        rows.add(row("Server",Bukkit.getName()+" "+Bukkit.getMinecraftVersion()+"  •  Java "+Runtime.version().feature()));
        rows.add(row("Addons",addons.size()+" of "+SlimeXtra.ADDONS.size()+" enabled  •  "+String.join(", ",addons)));
        rows.add(row("Items",items+" Slimefun items"));
        rows.add(row("Storage",storage+"  •  "+records+" records"));
        rows.add(ACCENT+"╰─ "+(saving?"<#82e6aa>":"<yellow>")+"● <bold>"+status+"</bold>  <gray>"+elapsed+" ms");
        for(String row:rows)Bukkit.getConsoleSender().sendMessage(MiniMessage.miniMessage().deserialize(row));
    }
    private static String row(String label,String value){return LINE+"│  "+LABEL+String.format("%-12s",label)+VALUE+value;}
    private static String storageName(String type){
        return switch(type.toLowerCase(Locale.ROOT)){case "local"->"Local files";case "h2"->"H2";case "mysql"->"MySQL";case "mariadb"->"MariaDB";default->type;};
    }
}
