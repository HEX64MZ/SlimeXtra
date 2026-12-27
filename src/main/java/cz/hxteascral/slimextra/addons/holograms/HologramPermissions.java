package cz.hxteascral.slimextra.addons.holograms;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Main-thread cache: Bukkit permission checks can invoke expensive external context calculators. */
final class HologramPermissions {
    private static final long LIFETIME_TICKS = 20;
    private record Result(boolean allowed, long checkedAt) {}
    private final Map<UUID, Result> results = new HashMap<>();

    boolean allowed(UUID player, long tick, BooleanSupplier check) {
        Result result = results.get(player);
        if (result == null || tick - result.checkedAt() >= LIFETIME_TICKS) {
            result = new Result(check.getAsBoolean(), tick);
            results.put(player, result);
        }
        return result.allowed();
    }

    void invalidate(UUID player) { results.remove(player); }
    void clear() { results.clear(); }
}
