package cz.hxteascral.slimextra.addons.holograms;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HologramPermissionsTest {
    @Test void eighteenPlayersRequireOnlyOneCheckPerSecondEach() {
        var cache = new HologramPermissions();
        var players = new UUID[18];
        for (int i = 0; i < players.length; i++) players[i] = UUID.randomUUID();
        var calls = new AtomicInteger();
        for (long tick = 0; tick < 200; tick++) {
            for (UUID player : players) assertTrue(cache.allowed(player, tick, () -> {
                calls.incrementAndGet();
                return true;
            }));
        }
        assertEquals(180, calls.get()); // Previously 3,600 calls over these ten seconds.
    }

    @Test void denialIsCachedAndPermissionChangesAreRecheckedAtExpiry() {
        var cache = new HologramPermissions();
        UUID player = UUID.randomUUID();
        assertFalse(cache.allowed(player, 0, () -> false));
        assertFalse(cache.allowed(player, 19, () -> fail("Denial should be cached")));
        assertTrue(cache.allowed(player, 20, () -> true));
        assertFalse(cache.allowed(player, 40, () -> false));
    }

    @Test void contextChangesAndCleanupDiscardResults() {
        var cache = new HologramPermissions();
        UUID player = UUID.randomUUID();
        assertTrue(cache.allowed(player, 0, () -> true));
        cache.invalidate(player);
        assertFalse(cache.allowed(player, 1, () -> false));
        cache.clear();
        assertTrue(cache.allowed(player, 2, () -> true));
    }
}
