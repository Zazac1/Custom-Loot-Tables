package fr.zazac1.customloottables;

import java.util.ArrayList;
import java.util.List;

/** Editable pool model. Raw JSON keeps unsupported vanilla/mod properties lossless. */
public final class LootPoolDefinition {
    public String name = "";
    public int rolls = 1;
    public double bonus_rolls = 0.0D;
    /** Exact providers from a loaded table; kept when the simplified fields were not edited. */
    public String rolls_json = "1";
    public String bonus_rolls_json = "0";
    public boolean rolls_modified;
    public boolean bonus_rolls_modified;
    /** New range-aware editor flags; legacy modified flags still represent constant values. */
    public boolean rolls_provider_modified;
    public boolean bonus_rolls_provider_modified;
    public String raw_json = "";
    public String conditions_json = "[]";
    /** True when the user changed the preserved conditions in the editor. */
    public boolean conditions_modified;
    public String functions_json = "[]";
    public List<LootEntryDefinition> entries = new ArrayList<>();

    public LootPoolDefinition copy() {
        LootPoolDefinition copy = new LootPoolDefinition();
        copy.name = name;
        copy.rolls = rolls;
        copy.bonus_rolls = bonus_rolls;
        copy.rolls_json = rolls_json;
        copy.bonus_rolls_json = bonus_rolls_json;
        copy.rolls_modified = rolls_modified;
        copy.bonus_rolls_modified = bonus_rolls_modified;
        copy.rolls_provider_modified = rolls_provider_modified;
        copy.bonus_rolls_provider_modified = bonus_rolls_provider_modified;
        copy.raw_json = raw_json;
        copy.conditions_json = conditions_json;
        copy.conditions_modified = conditions_modified;
        copy.functions_json = functions_json;
        for (LootEntryDefinition entry : entries) copy.entries.add(entry.copy());
        return copy;
    }
}



