package fr.zazac1.customloottables;

import java.util.ArrayList;
import java.util.List;

public final class LootEntryDefinition {
    public String item_id = "minecraft:diamond";
    public String stack_data = "";
    public String custom_item_name = "";
    public String source_reference = "";
    /** Preserved representation for tags, nested tables, groups and modded entry types. */
    public String raw_json = "";
    public String entry_type = "item";
    public String conditions_json = "[]";
    /** True when the user changed the preserved conditions in the editor. */
    public boolean conditions_modified;
    public String functions_json = "[]";
    public String origin = "customloottables";
    public boolean enabled = true;
    /** Removes enchant_randomly/enchant_with_levels/set_enchantments from an imported entry. */
    public boolean disable_vanilla_enchantments;
    /** Exploration-map conversion attached to minecraft:map entries. */
    public MapGenerationDefinition map_generation;
    public int weight = 1;
    public int min_count = 1;
    public int max_count = 1;
    public List<EnchantmentDefinition> enchantments = new ArrayList<>();
    /** Display-only rules detected in the original vanilla/modded loot function. */
    public transient List<String> detected_enchantment_functions = new ArrayList<>();

    public LootEntryDefinition copy() {
        LootEntryDefinition copy = new LootEntryDefinition();
        copy.item_id = item_id;
        copy.stack_data = stack_data;
        copy.custom_item_name = custom_item_name;
        copy.source_reference = source_reference;
        copy.raw_json = raw_json;
        copy.entry_type = entry_type;
        copy.conditions_json = conditions_json;
        copy.conditions_modified = conditions_modified;
        copy.functions_json = functions_json;
        copy.origin = origin;
        copy.enabled = enabled;
        copy.disable_vanilla_enchantments = disable_vanilla_enchantments;
        copy.map_generation = map_generation == null ? null : map_generation.copy();
        copy.weight = weight;
        copy.min_count = min_count;
        copy.max_count = max_count;
        for (EnchantmentDefinition enchantment : enchantments) copy.enchantments.add(enchantment.copy());
        copy.detected_enchantment_functions.addAll(detected_enchantment_functions);
        return copy;
    }
}



