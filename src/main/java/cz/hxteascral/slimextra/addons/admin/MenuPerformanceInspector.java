package cz.hxteascral.slimextra.addons.admin;

import io.github.thebusybiscuit.slimefun4.core.services.profiler.*;
import org.bukkit.entity.Player;
import java.util.function.*;

/** The native report starts with a blank line after its measurement is complete. */
final class MenuPerformanceInspector implements PerformanceInspector {
    private final Player player;
    private final SummaryOrderType order;
    private final Runnable completed;
    private final Consumer<String> failed;
    private boolean handled;
    MenuPerformanceInspector(Player player,SummaryOrderType order,Runnable completed,Consumer<String> failed){
        this.player=player;this.order=order;this.completed=completed;this.failed=failed;
    }
    @Override public boolean isValid(){return player.isOnline();}
    @Override public boolean isVerbose(){return false;}
    @Override public SummaryOrderType getOrderType(){return order;}
    @Override public void sendMessage(String message){
        if(handled)return;
        handled=true;
        if(message.isBlank())completed.run();else failed.accept(message);
    }
}
