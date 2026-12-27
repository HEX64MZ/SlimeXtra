package cz.hxteascral.slimextra.addons.tinkertools.utils.playerconfig;

import cz.hxteascral.slimextra.addons.tinkertools.utils.LanguageManager;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class GeneralPCOptions implements PlayerConfigurationInterface {

	public static final GeneralPCOptions INSTANCE = new GeneralPCOptions();

	public final PlayerConfigurationOption ACTIONBAR_MESSAGES =
			new PlayerConfigurationOption(this, "actionbar-messages", PlayerConfigurationOption.Type.BOOLEAN,
					LanguageManager.getString("PCO_ActionBar_Messages"), true);
	public final PlayerConfigurationOption ACTIONBAR_ON_EXP_GAIN =
			new PlayerConfigurationOption(this, "actionbar-on-exp-gain", PlayerConfigurationOption.Type.BOOLEAN,
					LanguageManager.getString("PCO_ActionBar_ExpGain"), false);

	@Override
	public String getPCIKey() {
		return "General";
	}

	@Override
	public String getPCIDisplayName() {
		return "TinkerTools";
	}

	@Override
	public List<PlayerConfigurationOption> getPCIOptions() {
		final ArrayList<PlayerConfigurationOption> playerConfigurationOptions = new ArrayList<>(List.of(ACTIONBAR_MESSAGES, ACTIONBAR_ON_EXP_GAIN));
		playerConfigurationOptions.sort(Comparator.comparing(PlayerConfigurationOption::displayName));
		return playerConfigurationOptions;
	}

	@Override
	public ItemStack getPCIDisplayItem() {
		return new ItemStack(Material.DIAMOND_PICKAXE);
	}
}
