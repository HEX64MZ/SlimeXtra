package cz.hxteascral.slimextra.addons.tinkertools.commands.subs;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import cz.hxteascral.slimextra.addons.tinkertools.MineTinker;
import cz.hxteascral.slimextra.addons.tinkertools.api.SubCommand;
import cz.hxteascral.slimextra.addons.tinkertools.api.gui.ButtonAction;
import cz.hxteascral.slimextra.addons.tinkertools.api.gui.GUI;
import cz.hxteascral.slimextra.addons.tinkertools.data.GUIs;
import cz.hxteascral.slimextra.addons.tinkertools.data.contributor.Contributor;
import cz.hxteascral.slimextra.addons.tinkertools.data.contributor.ContributorProfiles;
import cz.hxteascral.slimextra.addons.tinkertools.utils.ChatWriter;
import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import cz.hxteascral.slimextra.addons.tinkertools.utils.Updater;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class InfoCommand implements SubCommand {

	private GUI infoGUI;
    private GUI contributorGUI;
    private boolean building;
    private long refreshAfter;

    private record Prepared(List<String> lore, List<Contributor> contributors, JsonObject owner) {}

    private Prepared prepareInfo() {
			ArrayList<String> lore = new ArrayList<>();
			Updater.checkOnline();
			lore.add(ChatColor.GOLD + "Current Version: " + ChatColor.WHITE + MineTinker.getPlugin().getDescription().getVersion());
			lore.add(ChatColor.GOLD + "Latest Version: "
					+ (Updater.hasUpdate() ? ChatColor.RED : ChatColor.WHITE) + Updater.getOnlineVersion());
			//Obtain Information over GitHub API
			try {
				String cons = new Scanner(new URI("https://api.github.com/repos/Flo56958/MineTinker").toURL().openStream(),
						StandardCharsets.UTF_8).useDelimiter("\\A").next();
				JsonObject json = JsonParser.parseString(cons).getAsJsonObject();
				lore.add(ChatColor.GOLD + "Repository Owner: " + ChatColor.WHITE + json.get("owner").getAsJsonObject().get("login").getAsString());
				lore.add(ChatColor.GOLD + "Forks: " + ChatColor.WHITE + json.get("forks_count").getAsInt());
				lore.add(ChatColor.GOLD + "Stars: " + ChatColor.WHITE + json.get("stargazers_count").getAsInt());
				lore.add(ChatColor.GOLD + "Watchers: " + ChatColor.WHITE + json.get("subscribers_count").getAsInt());
				lore.add(ChatColor.GOLD + "Open Issues: " + ChatColor.WHITE + json.get("open_issues_count").getAsInt());
				lore.add(ChatColor.GOLD + "License: " + ChatColor.WHITE + json.get("license").getAsJsonObject().get("name").getAsString());
			} catch (IOException | URISyntaxException e) {
				lore.add(ChatColor.RED + LanguageManager.getString("Commands.Info.Failure"));
			}
        List<Contributor> contributors = new ArrayList<>(Contributor.getContributors());
        for (Contributor contributor : contributors) contributor.refreshHead();
        JsonObject owner = ContributorProfiles.get(UUID.fromString("5b2c7922-ea02-4cfd-8003-e28778f8c225"));
        return new Prepared(lore, contributors, owner);
    }

    private GUI buildInfoGUI(Prepared prepared) {
        GUI infoGUI = new GUI(MineTinker.getPlugin());
        GUI.Window window = infoGUI.addWindow("infocommand-1", 1, LanguageManager.getString("Commands.Info.Title"));
        ItemStack stack = new ItemStack(Material.DIAMOND_PICKAXE);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(MineTinker.getPlugin().getDescription().getFullName());

			meta.setLore(prepared.lore());
			stack.setItemMeta(meta);
			window.addButton(3, stack);
			if (!prepared.contributors().isEmpty()) {
				stack = new ItemStack(Material.PLAYER_HEAD);
				meta = stack.getItemMeta();
				if (meta instanceof SkullMeta) {
                    UUID owner = UUID.fromString("5b2c7922-ea02-4cfd-8003-e28778f8c225");
                    JsonObject profile = prepared.owner();
                    if (profile != null) ContributorProfiles.apply((SkullMeta) meta, owner, profile);
					meta.setDisplayName(LanguageManager.getString("Commands.Info.Contributors"));
					meta.setLore(Collections.singletonList(ChatColor.WHITE + LanguageManager.getString("Commands.Info.ContributorsAction")));
				}
				stack.setItemMeta(meta);

				contributorGUI = new GUI(MineTinker.getPlugin());
				{
					int pageNo = 1;
					List<Contributor> conlist = prepared.contributors();
					GUI.Window contributors = contributorGUI.addWindow("infocommand-2", Math.min(6, conlist.size() / 9 + 1),
							LanguageManager.getString("Commands.Info.Contributors") + " #" + pageNo);
					int i = 0;
					conlist.sort(Comparator.comparing(Contributor::getCommits));
					Collections.reverse(conlist);
					for (Contributor c : conlist) {
						contributors.addButton(i++, c.getPlayerHead());
						if (i == 45) {
							i = 0;
							pageNo++;
							GUIs.addNavigationButtons(contributors);
							contributors = contributorGUI.addWindow("infocommand-3", 6,
									LanguageManager.getString("Commands.Info.Contributors") + " #" + pageNo);
							GUIs.addNavigationButtons(contributors);
						}
					}
				}

				GUI.Window.Button button = window.addButton(5, stack);
				button.addAction(ClickType.LEFT, new ButtonAction.PAGE_GOTO(button, contributorGUI.getWindow(0)));
			}
        return infoGUI;
	}

	@Override
	public boolean onCommand(@NotNull CommandSender sender, @NotNull String[] args) {
		if (sender instanceof Player player) {
            if (building) return true;
            if (System.currentTimeMillis() < refreshAfter) {
                infoGUI.show(player);
                return true;
            }
            building = true;
            Bukkit.getScheduler().runTaskAsynchronously(MineTinker.getPlugin(), () -> {
                try {
                    Prepared prepared = prepareInfo();
                    Bukkit.getScheduler().runTask(MineTinker.getPlugin(), () -> {
                        try {
                            if (infoGUI != null && !infoGUI.isClosed()) infoGUI.close();
                            if (contributorGUI != null && !contributorGUI.isClosed()) contributorGUI.close();
                            infoGUI = buildInfoGUI(prepared);
                            refreshAfter = System.currentTimeMillis() + 300_000;
                            if (player.isOnline()) infoGUI.show(player);
                        } finally {
                            building = false;
                        }
                    });
                } catch (RuntimeException e) {
                    Bukkit.getScheduler().runTask(MineTinker.getPlugin(), () -> building = false);
                    MineTinker.getPlugin().getLogger().log(java.util.logging.Level.WARNING, "Cannot build credits menu", e);
                }
            });
		} else {
			ChatWriter.sendMessage(sender, ChatColor.WHITE, LanguageManager.getString("Commands.Info.Line1", null)
					.replaceFirst("%ver", MineTinker.getPlugin().getDescription().getVersion()));
			ChatWriter.sendMessage(sender, ChatColor.WHITE, LanguageManager.getString("Commands.Info.Line2", null));
		}
		return true;
	}

	@Override
	public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
		return null;
	}

	@Override
	public @NotNull String getName() {
		return "info";
	}

	@Override
	public @NotNull List<String> getAliases(boolean withName) {
		ArrayList<String> aliases = new ArrayList<>();
		if (withName) aliases.add(getName());
		aliases.add("i");
		return aliases;
	}

	@Override
	public @NotNull String getPermission() {
		return "slimextra.tinkertools.use";
	}

	@Override
	public @NotNull String syntax() {
		return "/tt info";
	}
}
