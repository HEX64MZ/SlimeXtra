package cz.hxteascral.slimextra.addons.tinkertools.data;

/** Hard limits shared by gameplay, commands, conversion and transferred items. */
public final class ItemLevelLimits {
    public static final int ENCHANTMENT = 12;
    public static final int MODIFIER = 10;
    private ItemLevelLimits() {}
    public static int modifier(int level) { return Math.clamp(level, 0, MODIFIER); }
    public static int enchantment(int level) { return Math.clamp(level, 0, ENCHANTMENT); }
    public static int upgradedEnchantment(int existing, int upgrade) {
        return enchantment(Math.max(existing, upgrade));
    }

    public static int mergedEnchantment(int existing, int incoming) {
        if (existing > 0 && existing == incoming && existing < ENCHANTMENT) {
            return existing + 1;
        }
        return upgradedEnchantment(existing, incoming);
    }
}
