package fr.zazac1.customloottables;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.context.LootContext;
import net.minecraft.loot.function.ConditionalLootFunction;
import net.minecraft.loot.function.LootFunctionType;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.ArrayList;
import java.util.List;

/**
 * Applies the editor's independent per-enchantment chance and weighted-level rules.
 *
 * <p>The codec is registry-aware through {@link Enchantment#ENTRY_CODEC}, so vanilla and modded
 * enchantments use the same dynamic registry that loaded the loot tables.</p>
 */
public final class WeightedEnchantmentsLootFunction extends ConditionalLootFunction {
    public static final MapCodec<WeightedEnchantmentsLootFunction> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(Option.CODEC.listOf().fieldOf("options").forGetter(function -> function.options))
                    .apply(instance, WeightedEnchantmentsLootFunction::new));

    private final List<Option> options;

    public WeightedEnchantmentsLootFunction(List<Option> options) {
        super(List.<LootCondition>of());
        this.options = List.copyOf(options);
    }

    @Override
    public LootFunctionType<? extends ConditionalLootFunction> getType() {
        return CustomLootTablesMod.WEIGHTED_ENCHANTMENTS_FUNCTION;
    }

    @Override
    protected ItemStack process(ItemStack stack, LootContext context) {
        List<RegistryEntry<Enchantment>> present = new ArrayList<>(
                EnchantmentHelper.getEnchantments(stack).getEnchantments());
        for (Option option : options) {
            if (option.totalWeight() <= 0 || context.getRandom().nextFloat() * 100.0F >= option.chancePercent()) {
                continue;
            }
            boolean compatible = present.stream().allMatch(existing ->
                    existing.equals(option.enchantment())
                            || Enchantment.canBeCombined(existing, option.enchantment()));
            if (!compatible) continue;

            int level = chooseLevel(option.levelWeights(), context.getRandom().nextInt(option.totalWeight()));
            if (level <= 0) continue;
            stack = prepareEnchantableStack(stack);
            EnchantmentHelper.apply(stack, builder -> builder.set(option.enchantment(), level));
            if (!present.contains(option.enchantment())) present.add(option.enchantment());
        }
        return stack;
    }

    /** Mirrors enchant_randomly: enchanting a plain book produces a real enchanted book. */
    static ItemStack prepareEnchantableStack(ItemStack stack) {
        if (stack.isOf(Items.BOOK)) return new ItemStack(Items.ENCHANTED_BOOK, stack.getCount());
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

    public record Option(RegistryEntry<Enchantment> enchantment, float chancePercent,
                         List<Integer> levelWeights) {
        public static final Codec<Option> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Enchantment.ENTRY_CODEC.fieldOf("enchantment").forGetter(Option::enchantment),
                Codec.FLOAT.optionalFieldOf("chance", 100.0F).forGetter(Option::chancePercent),
                Codec.INT.listOf().fieldOf("level_weights").forGetter(Option::levelWeights)
        ).apply(instance, Option::new));

        public Option {
            chancePercent = Math.max(0.0F, Math.min(100.0F, chancePercent));
            levelWeights = List.copyOf(levelWeights);
        }

        int totalWeight() {
            return levelWeights.stream().mapToInt(weight -> Math.max(0, weight == null ? 0 : weight)).sum();
        }
    }
}
