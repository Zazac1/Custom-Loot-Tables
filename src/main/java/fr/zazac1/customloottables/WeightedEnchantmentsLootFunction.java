package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootContext;
import net.minecraft.loot.LootFunction;
import net.minecraft.loot.LootFunctionType;
import net.minecraft.loot.conditions.ILootCondition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Java 8/1.16 implementation of independently weighted enchantment choices. */
public final class WeightedEnchantmentsLootFunction extends LootFunction {
    private final List<Option> options;

    WeightedEnchantmentsLootFunction(ILootCondition[] conditions, List<Option> options) {
        super(conditions);
        this.options = Java8.listCopy(options);
    }

    @Override public LootFunctionType getType() { return CustomLootTablesMod.WEIGHTED_ENCHANTMENTS_FUNCTION; }

    @Override protected ItemStack run(ItemStack stack, LootContext context) {
        Map<Enchantment, Integer> enchantments = new LinkedHashMap<>(EnchantmentHelper.getEnchantments(stack));
        for (Option option : options) {
            if (option.enchantment == null || option.totalWeight() <= 0
                    || context.getRandom().nextFloat() * 100.0F >= option.chancePercent) continue;
            boolean compatible = true;
            for (Enchantment existing : enchantments.keySet()) {
                if (existing != option.enchantment && !existing.isCompatibleWith(option.enchantment)) {
                    compatible = false;
                    break;
                }
            }
            if (!compatible) continue;
            int level = chooseLevel(option.levelWeights, context.getRandom().nextInt(option.totalWeight()));
            if (level <= 0) continue;
            if (stack.getItem() == Items.BOOK) stack = new ItemStack(Items.ENCHANTED_BOOK, stack.getCount());
            enchantments.put(option.enchantment, level);
            EnchantmentHelper.setEnchantments(enchantments, stack);
        }
        return stack;
    }

    static int chooseLevel(List<Integer> weights, int roll) {
        int cursor = Math.max(0, roll);
        for (int index = 0; index < weights.size(); index++) {
            int weight = Math.max(0, weights.get(index) == null ? 0 : weights.get(index));
            if (cursor < weight) return index + 1;
            cursor -= weight;
        }
        return 0;
    }

    static final class Option {
        final Enchantment enchantment;
        final float chancePercent;
        final List<Integer> levelWeights;
        Option(Enchantment enchantment, float chancePercent, List<Integer> levelWeights) {
            this.enchantment = enchantment;
            this.chancePercent = Math.max(0.0F, Math.min(100.0F, chancePercent));
            this.levelWeights = Java8.listCopy(levelWeights);
        }
        int totalWeight() {
            int total = 0;
            for (Integer value : levelWeights) total += Math.max(0, value == null ? 0 : value);
            return total;
        }
    }

    public static final class Serializer extends LootFunction.Serializer<WeightedEnchantmentsLootFunction> {
        @Override public void serialize(JsonObject json, WeightedEnchantmentsLootFunction function,
                                        JsonSerializationContext context) {
            super.serialize(json, function, context);
            JsonArray options = new JsonArray();
            for (Option option : function.options) {
                ResourceLocation id = Registry.ENCHANTMENT.getKey(option.enchantment);
                if (id == null) continue;
                JsonObject object = new JsonObject();
                object.addProperty("enchantment", id.toString());
                object.addProperty("chance", option.chancePercent);
                JsonArray weights = new JsonArray();
                for (Integer weight : option.levelWeights) weights.add(weight);
                object.add("level_weights", weights);
                options.add(object);
            }
            json.add("options", options);
        }

        @Override public WeightedEnchantmentsLootFunction deserialize(JsonObject json,
                JsonDeserializationContext context, ILootCondition[] conditions) {
            List<Option> options = new ArrayList<>();
            JsonElement source = json.get("options");
            if (source != null && source.isJsonArray()) for (JsonElement element : source.getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject object = element.getAsJsonObject();
                ResourceLocation id = object.has("enchantment")
                        ? ResourceLocation.tryParse(object.get("enchantment").getAsString()) : null;
                Enchantment enchantment = id == null ? null : Registry.ENCHANTMENT.get(id);
                if (enchantment == null) continue;
                List<Integer> weights = new ArrayList<>();
                if (object.has("level_weights") && object.get("level_weights").isJsonArray()) {
                    for (JsonElement weight : object.getAsJsonArray("level_weights")) weights.add(weight.getAsInt());
                }
                options.add(new Option(enchantment,
                        object.has("chance") ? object.get("chance").getAsFloat() : 100.0F, weights));
            }
            return new WeightedEnchantmentsLootFunction(conditions, options);
        }
    }
}
