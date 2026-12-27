package cz.hxteascral.slimextra.addons.tinkertools.data;

/** Visible branding only. Persistent IDs, permission nodes and API packages stay compatible. */
public final class Branding {
    private Branding() {}
    public static String text(String text) {
        if (text == null) return null;
        return text.replace("MineTinker Tools", "TinkerTools")
            .replace("MineTinkeru", "TinkerTools").replace("MineTinkerem", "TinkerTools")
            .replace("MineTinker", "TinkerTools").replace("TrenSlimefun-Tinker", "TinkerTools")
            .replace("/minetinker", "/tt").replaceAll("/mt\\b", "/tt");
    }
}
