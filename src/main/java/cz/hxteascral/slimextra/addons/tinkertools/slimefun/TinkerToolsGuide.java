package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import io.github.thebusybiscuit.slimefun4.api.items.ItemGroup;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.api.items.groups.FlexItemGroup;
import io.github.thebusybiscuit.slimefun4.api.player.PlayerProfile;
import io.github.thebusybiscuit.slimefun4.core.guide.SlimefunGuide;
import io.github.thebusybiscuit.slimefun4.core.guide.SlimefunGuideMode;
import io.github.thebusybiscuit.slimefun4.core.services.sounds.SoundEffect;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.guide.SurvivalSlimefunGuide;
import io.github.thebusybiscuit.slimefun4.libraries.dough.items.CustomItemStack;
import io.github.thebusybiscuit.slimefun4.utils.ChestMenuUtils;
import me.mrCookieSlime.CSCoreLibPlugin.general.Inventory.ChestMenu;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.WeakHashMap;

final class TinkerToolsGuide extends FlexItemGroup {
    private static final int PAGE_SIZE = 36;
    private static final int BACK = 1;
    private static final int MODIFIERS = 4;
    private static final int PREVIOUS_PAGE = 46;
    private static final int NEXT_PAGE = 52;

    private final ItemGroup tools;
    private final ItemGroup modifiers;
    private final Map<PlayerProfile, Integer> pages = new WeakHashMap<>();

    TinkerToolsGuide(ItemGroup tools, ItemGroup modifiers) {
        super(MineTinker.key("tinker_tools"),
            new CustomItemStack(Material.DIAMOND_PICKAXE, "&6" + ModifierText.text("Groups.Tools", null)));
        this.tools = tools;
        this.modifiers = modifiers;
    }

    @Override
    public boolean isVisible(Player player, PlayerProfile profile, SlimefunGuideMode mode) {
        return mode == SlimefunGuideMode.CHEAT_MODE || tools.isAccessible(player);
    }

    @Override
    public void open(Player player, PlayerProfile profile, SlimefunGuideMode mode) {
        int page = mode == SlimefunGuideMode.SURVIVAL_MODE && profile.getGuideHistory().size() > 0
            ? pages.getOrDefault(profile, 1) : 1;
        openPage(player, profile, mode, page);
    }

    void openModifiers(Player player, PlayerProfile profile, SlimefunGuideMode mode) {
        SlimefunGuide.openItemGroup(profile, modifiers, mode, 1);
    }

    void prepareShortcut(PlayerProfile profile) {
        pages.remove(profile);
        profile.getGuideHistory().add(this, 1);
    }

    void bindModifiersBack(ChestMenu menu, PlayerProfile profile, SlimefunGuideMode mode) {
        menu.addMenuClickHandler(BACK, (viewer, slot, item, action) -> {
            if (mode == SlimefunGuideMode.SURVIVAL_MODE && profile.getGuideHistory().size() > 1) {
                profile.getGuideHistory().goBack(Slimefun.getRegistry().getSlimefunGuide(mode));
            } else {
                openPage(viewer, profile, mode, pages.getOrDefault(profile, 1));
            }
            return false;
        });
    }

    private void openPage(Player player, PlayerProfile profile, SlimefunGuideMode mode, int requestedPage) {
        var guide = (SurvivalSlimefunGuide) Slimefun.getRegistry().getSlimefunGuide(mode);
        var visibleTools = tools.getItems().stream()
            .filter(tool -> !tool.isHidden() && !tool.isDisabledIn(player.getWorld()))
            .toList();
        int totalPages = Math.max(1, (visibleTools.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.clamp(requestedPage, 1, totalPages);
        pages.put(profile, page);
        var history = profile.getGuideHistory();
        if (mode == SlimefunGuideMode.SURVIVAL_MODE) history.add(this, page);

        var menu = new ChestMenu(ModifierText.text("Groups.Tools", player));
        menu.setEmptySlotsClickable(false);
        menu.setPlayerInventoryClickable(false);
        menu.addMenuOpeningHandler(SoundEffect.GUIDE_BUTTON_CLICK_SOUND::playFor);
        guide.createHeader(player, profile, menu);
        menu.addItem(BACK, ChestMenuUtils.getBackButton(player, "",
            "&7" + Slimefun.getLocalization().getMessage(player, "guide.back.guide")), (viewer, slot, item, action) -> {
                SlimefunGuide.openMainMenu(profile, mode, history.getMainMenuPage());
                return false;
            });
        menu.addItem(MODIFIERS, modifiers.getItem(player), (viewer, slot, item, action) -> {
            openModifiers(viewer, profile, mode);
            return false;
        });
        if (page > 1) {
            menu.addItem(PREVIOUS_PAGE, ChestMenuUtils.getPreviousButton(player, page, totalPages),
                (viewer, slot, item, action) -> {
                    openPage(viewer, profile, mode, page - 1);
                    return false;
                });
        }
        if (page < totalPages) {
            menu.addItem(NEXT_PAGE, ChestMenuUtils.getNextButton(player, page, totalPages),
                (viewer, slot, item, action) -> {
                    openPage(viewer, profile, mode, page + 1);
                    return false;
                });
        }
        int start = (page - 1) * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, visibleTools.size());
        for (int i = start; i < end; i++) addTool(menu, 9 + i - start, visibleTools.get(i), player, profile, guide, page);
        menu.open(player);
    }

    private void addTool(ChestMenu menu, int slot, SlimefunItem tool, Player player, PlayerProfile profile,
                         SurvivalSlimefunGuide guide, int page) {
        boolean cheat = guide.getMode() == SlimefunGuideMode.CHEAT_MODE;
        var permissions = Slimefun.getPermissionsService();
        if (!cheat && !permissions.hasPermission(player, tool)) {
            menu.addItem(slot, new CustomItemStack(ChestMenuUtils.getNoPermissionItem(), tool.getItemName(),
                permissions.getLore(tool).toArray(String[]::new)), ChestMenuUtils.getEmptyClickHandler());
            return;
        }
        var research = tool.getResearch();
        if (!cheat && research != null && !profile.hasUnlocked(research)) {
            menu.addItem(slot, new CustomItemStack(ChestMenuUtils.getNoPermissionItem(), tool.getItemName(),
                Slimefun.getLocalization().getMessage(player, "guide.locked-item.click-to-unlock")),
                (viewer, index, item, action) -> {
                    research.unlockFromGuide(guide, viewer, profile, tool, this, page);
                    return false;
                });
            return;
        }
        menu.addItem(slot, tool.getItem(), (viewer, index, item, action) -> {
            if (cheat) {
                if (viewer.hasPermission("slimefun.cheat.items")) {
                    var copy = tool.getItem().clone();
                    if (action.isShiftClicked()) copy.setAmount(copy.getMaxStackSize());
                    viewer.getInventory().addItem(copy);
                }
            } else {
                guide.displayItem(profile, tool, true);
            }
            return false;
        });
    }
}
