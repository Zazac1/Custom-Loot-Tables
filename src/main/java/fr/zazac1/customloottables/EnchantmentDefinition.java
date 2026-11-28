package fr.zazac1.customloottables;

import java.util.ArrayList;
import java.util.List;

/** One independently rolled enchantment and its per-level weights. */
public final class EnchantmentDefinition {
    public String enchantment_id = "";
    public double chance = 100.0D;
    public List<Integer> level_weights = new ArrayList<>();

    public EnchantmentDefinition copy() {
        EnchantmentDefinition copy = new EnchantmentDefinition();
        copy.enchantment_id = enchantment_id;
        copy.chance = chance;
        copy.level_weights = new ArrayList<>(level_weights);
        return copy;
    }

    public int enabledLevelCount() {
        int count = 0;
        for (Integer weight : level_weights) if (weight != null && weight > 0) count++;
        return count;
    }
}



