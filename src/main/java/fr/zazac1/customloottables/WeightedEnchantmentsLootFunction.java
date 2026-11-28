package fr.zazac1.customloottables;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.Serializer;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Applies independent per-enchantment chances and weighted-level rules on 1.20.1. */
public final class WeightedEnchantmentsLootFunction extends LootItemConditionalFunction {
    private final List<Option> options;

    public WeightedEnchantmentsLootFunction(List<Option> options) {
        super(new LootItemCondition[0]);
        this.options = List.copyOf(options);
    }

    @Override public LootItemFunctionType getType() { return CustomLootTablesMod.WEIGHTED_ENCHANTMENTS_FUNCTION.get(); }

    @Override protected ItemStack run(ItemStack stack, LootContext context) {
        Map<Enchantment, Integer> enchantments = new LinkedHashMap<>(EnchantmentHelper.getEnchantments(stack));
        for (Option option : options) {
            if (option.enchantment == null || option.totalWeight() <= 0
                    || context.getRandom().nextFloat() * 100.0F >= option.chancePercent) continue;
            boolean compatible = enchantments.keySet().stream().allMatch(existing ->
                    existing == option.enchantment || existing.isCompatibleWith(option.enchantment));
            if (!compatible) continue;
            int level = chooseLevel(option.levelWeights, context.getRandom().nextInt(option.totalWeight()));
            if (level <= 0) continue;
            stack = prepareEnchantableStack(stack);
            enchantments.put(option.enchantment, level);
            EnchantmentHelper.setEnchantments(enchantments, stack);
        }
        return stack;
    }

    static ItemStack prepareEnchantableStack(ItemStack stack) {
        return stack.is(Items.BOOK) ? new ItemStack(Items.ENCHANTED_BOOK, stack.getCount()) : stack;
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

    public record Option(Enchantment enchantment, float chancePercent, List<Integer> levelWeights) {
        public Option {
            chancePercent = Math.max(0.0F, Math.min(100.0F, chancePercent));
            levelWeights = List.copyOf(levelWeights);
        }
        int totalWeight() { return levelWeights.stream().mapToInt(value -> Math.max(0, value == null ? 0 : value)).sum(); }
    }

    public static final class JsonSerializer implements net.minecraft.world.level.storage.loot.Serializer<WeightedEnchantmentsLootFunction> {
        @Override public void serialize(JsonObject json, WeightedEnchantmentsLootFunction function,
                                        JsonSerializationContext context) {
            JsonArray options = new JsonArray();
            for (Option option : function.options) {
                ResourceLocation id = BuiltInRegistries.ENCHANTMENT.getKey(option.enchantment);
                if (id == null) continue;
                JsonObject object = new JsonObject();
                object.addProperty("enchantment", id.toString());
                object.addProperty("chance", option.chancePercent);
                JsonArray weights = new JsonArray();
                option.levelWeights.forEach(weights::add);
                object.add("level_weights", weights);
                options.add(object);
            }
            json.add("options", options);
        }

        @Override public WeightedEnchantmentsLootFunction deserialize(JsonObject json,
                                                                       JsonDeserializationContext context) {
            List<Option> options = new ArrayList<>();
            JsonArray array = GsonHelper.getAsJsonArray(json, "options", new JsonArray());
            for (JsonElement element : array) {
                if (!element.isJsonObject()) continue;
                JsonObject object = element.getAsJsonObject();
                ResourceLocation id = ResourceLocation.tryParse(GsonHelper.getAsString(object, "enchantment", ""));
                Enchantment enchantment = id == null ? null : BuiltInRegistries.ENCHANTMENT.get(id);
                if (enchantment == null) continue;
                List<Integer> weights = new ArrayList<>();
                for (JsonElement weight : GsonHelper.getAsJsonArray(object, "level_weights", new JsonArray()))
                    weights.add(weight.getAsInt());
                options.add(new Option(enchantment, GsonHelper.getAsFloat(object, "chance", 100.0F), weights));
            }
            return new WeightedEnchantmentsLootFunction(options);
        }
    }
}

