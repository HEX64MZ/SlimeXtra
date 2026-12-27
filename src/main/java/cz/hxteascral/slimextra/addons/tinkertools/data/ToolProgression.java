package cz.hxteascral.slimextra.addons.tinkertools.data;

import java.util.function.IntSupplier;

/** Per-level XP, reset after each promotion, with a hard level cap. */
public final class ToolProgression {
    public static final int MAX_LEVEL = 80;
    public static final long MAX_XP = 16_000;

    private static final long[] EARLY_LEVEL_XP = {20, 60, 140, 280, 500, 800, 1_160, 1_560, 2_000};

    private ToolProgression() {}

    /** Ease into level 10, then charge target level * 200 XP per promotion. */
    public static long nextLevelXp(int level) {
        if (level <= EARLY_LEVEL_XP.length)
            return EARLY_LEVEL_XP[Math.max(1, level) - 1];
        return Math.min((long) level + 1, MAX_LEVEL) * 200;
    }

    /** Replay promotions through the caller's normal reward path, rather than assigning a level. */
    public static void advanceToLevel(int target, IntSupplier currentLevel, Runnable promote) {
        if (target < 1 || target > MAX_LEVEL) throw new IllegalArgumentException("Level must be 1-" + MAX_LEVEL);
        while (currentLevel.getAsInt() < target) {
            int previous = currentLevel.getAsInt();
            promote.run();
            if (currentLevel.getAsInt() <= previous)
                throw new IllegalStateException("Level-up did not advance the item");
        }
    }

    public record Progress(int level, long xp) {}

    public static Progress gain(int level, long xp, long amount) {
        if (level >= MAX_LEVEL) return new Progress(MAX_LEVEL, 0);
        long required = nextLevelXp(level);
        // Limit before adding, including when old saves contain much larger XP values.
        xp = Math.clamp(xp, 0, required);
        if (amount > 0) xp += Math.min(amount, required - xp);
        else xp = Math.max(0, xp + amount);
        if (xp >= required) return new Progress(level + 1, 0);
        return new Progress(level, xp);
    }
}
