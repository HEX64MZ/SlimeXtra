package cz.hxteascral.slimextra.addons.tinkertools.slimefun;

import cz.hxteascral.slimextra.addons.tinkertools.modifiers.Modifier;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import java.util.*;

/** Recipe alternatives retain their identities; Slimefun items cannot substitute for vanilla ingredients. */
record ModifierRecipe(Modifier modifier, List<List<ItemStack>> choices) {
    static ModifierRecipe read(Modifier modifier, ConfigurationSection config) {
        List<String> shape = config.getStringList("Shape");
        if (shape.size() != 3 || shape.stream().anyMatch(row -> row.length() != 3))
            throw new IllegalArgumentException("Shape must contain three rows of three characters");
        List<List<ItemStack>> slots = new ArrayList<>();
        for (String row : shape) for (char symbol : row.toCharArray()) {
            if (symbol == ' ') { slots.add(List.of()); continue; }
            String value = config.getString("Materials." + symbol);
            if (value == null) throw new IllegalArgumentException("Missing ingredient " + symbol);
            List<ItemStack> alternatives = new ArrayList<>();
            for (String token : value.split(",")) {
                token = token.trim();
                if (token.startsWith("NEXO:")) {
                    alternatives.add(cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport.item(token.substring(5)));
                } else if (token.startsWith("SLIMEFUN:")) {
                    SlimefunItem item = SlimefunItem.getById(token.substring(9));
                    if (item == null) throw new IllegalArgumentException("Unknown item " + token);
                    alternatives.add(item.getItem().clone());
                } else {
                    Material material = Material.matchMaterial(token);
                    if (material == null || isAir(material)) throw new IllegalArgumentException("Unknown material " + token);
                    alternatives.add(new ItemStack(material));
                }
            }
            slots.add(List.copyOf(alternatives));
        }
        if (slots.stream().allMatch(List::isEmpty)) throw new IllegalArgumentException("Empty recipe");
        return new ModifierRecipe(modifier, List.copyOf(slots));
    }

    /** True if at least one grid could satisfy both recipes, including alternatives. */
    boolean overlaps(ModifierRecipe other) {
        for (int i = 0; i < 9; i++) {
            var left = choices.get(i);
            var right = other.choices.get(i);
            if (left.isEmpty() != right.isEmpty()) return false;
            if (!left.isEmpty() && left.stream().noneMatch(a -> right.stream().anyMatch(a::isSimilar))) return false;
        }
        return true;
    }

    ItemStack[] display() {
        return choices.stream().map(slot -> slot.isEmpty() ? null : slot.getFirst().clone()).toArray(ItemStack[]::new);
    }

    private static boolean isAir(Material material) {
        return material == Material.AIR || material == Material.CAVE_AIR || material == Material.VOID_AIR;
    }

    boolean matches(ItemStack[] inputs) {
        return matches(inputs, stack -> {
            SlimefunItem item = SlimefunItem.getByItem(stack);
            if (item != null) return "SLIMEFUN:" + item.getId();
            String nexo = cz.hxteascral.slimextra.addons.tinkertools.compat.NexoSupport.id(stack);
            return nexo == null ? null : "NEXO:" + nexo;
        });
    }

    boolean matches(ItemStack[] inputs, java.util.function.Function<ItemStack, String> identity) {
        if (inputs.length != 9) return false;
        for (int i = 0; i < 9; i++) {
            ItemStack input = inputs[i];
            List<ItemStack> slot = choices.get(i);
            if (slot.isEmpty()) { if (input != null && !isAir(input.getType())) return false; continue; }
            if (input == null || isAir(input.getType())) return false;
            String actual = identity.apply(input);
            boolean match = false;
            for (ItemStack choice : slot) {
                String expected = identity.apply(choice);
                if (expected != null ? expected.equals(actual) : actual == null && !input.hasItemMeta() && input.getType() == choice.getType()) {
                    match = true; break;
                }
            }
            if (!match) return false;
        }
        return true;
    }
}
