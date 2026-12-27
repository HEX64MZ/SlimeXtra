package cz.hxteascral.slimextra.addons.holograms;

import io.github.thebusybiscuit.slimefun4.api.network.Network;
import io.github.thebusybiscuit.slimefun4.core.networks.cargo.CargoNet;
import io.github.thebusybiscuit.slimefun4.core.networks.energy.EnergyNet;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import org.bukkit.Location;
import java.util.*;
import java.util.function.Supplier;

/** Reads existing membership only. Never discovers networks or visits network blocks. */
final class NetworkConnections {
    private record Group(UUID world, boolean cargo) {}
    private record Target(Location location, boolean cargo) {}
    private record Result(Network network, long tick) {}
    private final Supplier<List<Network>> source;
    private final Map<Group, List<Network>> groups = new HashMap<>();
    private final Set<Network> live = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Target, Result> results = new HashMap<>();
    private long nextSnapshot = Long.MIN_VALUE;

    NetworkConnections() { this(() -> Slimefun.getNetworkManager().getNetworkList()); }
    NetworkConnections(Supplier<List<Network>> source) { this.source = source; }

    boolean connected(Location location, boolean cargo, long tick) {
        if (tick >= nextSnapshot) {
            groups.clear(); live.clear();
            for (Network network : source.get()) {
                boolean isCargo = network instanceof CargoNet;
                if (!isCargo && !(network instanceof EnergyNet)) continue;
                Location regulator = network.getRegulator();
                if (regulator == null || regulator.getWorld() == null) continue;
                groups.computeIfAbsent(new Group(regulator.getWorld().getUID(), isCargo), k -> new ArrayList<>()).add(network);
                live.add(network);
            }
            results.entrySet().removeIf(e -> tick - e.getValue().tick() > 40);
            nextSnapshot = tick + 20;
        }
        Target target = new Target(location, cargo);
        Result cached = results.get(target);
        if (cached != null) {
            if (cached.network() != null && live.contains(cached.network()) && cached.network().connectsTo(location)) {
                results.put(target, new Result(cached.network(), tick));
                return true;
            }
            if (cached.network() == null && tick - cached.tick() < 20) return false;
        }
        for (Network network : groups.getOrDefault(new Group(location.getWorld().getUID(), cargo), List.of())) {
            if (network.connectsTo(location)) {
                results.put(target, new Result(network, tick));
                return true;
            }
        }
        results.put(target, new Result(null, tick));
        return false;
    }
    void clear() { groups.clear(); live.clear(); results.clear(); nextSnapshot = Long.MIN_VALUE; }
}
