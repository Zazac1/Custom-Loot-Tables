package fr.zazac1.customloottables;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Applies the editor's independent per-enchantment chance and weighted-level rules.
 *
 * <p>The codec is registry-aware through {@link Enchantment#CODEC}, so vanilla and modded
 * enchantments use the same dynamic registry that loaded the loot tables.</p>
 */
public final class WeightedEnchantmentsLootFunction extends LootItemConditionalFunction.ContextUser {
    public static final MapCodec<WeightedEnchantmentsLootFunction> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(Option.CODEC.listOf().fieldOf("options").forGetter(function -> function.options))
                    .apply(instance, WeightedEnchantmentsLootFunction::new));

    private final List<Option> options;

    public WeightedEnchantmentsLootFunction(List<Option> options) {
        super(Optional.empty());
        this.options = List.copyOf(options);
    }

    @Override
    public MapCodec<WeightedEnchantmentsLootFunction> codec() {
        return CODEC;
    }

    @Override
    public java.util.Set<net.minecraft.util.context.ContextKey<?>> getRequiredParams() {
        // Randomness and registry access are available on every loot context.
        return java.util.Set.of();
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        List<Holder<Enchantment>> present = new ArrayList<>(stack.getEnchantments().keySet());
        for (Option option : options) {
            if (option.totalWeight() <= 0 || context.getRandom().nextFloat() * 100.0F >= option.chancePercent()) {
                continue;
            }
            boolean compatible = present.stream().allMatch(existing ->
                    existing.equals(option.enchantment())
                            || Enchantment.areCompatible(existing, option.enchantment()));
            if (!compatible) continue;

            int level = chooseLevel(option.levelWeights(), context.getRandom().nextInt(option.totalWeight()));
            if (level <= 0) continue;
            stack = prepareEnchantableStack(stack, context);
            EnchantmentHelper.updateEnchantments(stack, builder -> builder.set(option.enchantment(), level));
            if (!present.contains(option.enchantment())) present.add(option.enchantment());
        }
        return stack;
    }

    /** Mirrors enchant_randomly: enchanting a plain book produces a real enchanted book. */
    static ItemStack prepareEnchantableStack(ItemStack stack) {
        if (stack.getItem() == Items.BOOK) return new ItemStack(Items.ENCHANTED_BOOK, stack.getCount());
        return stack;
    }

    private static ItemStack prepareEnchantableStack(ItemStack stack, LootContext context) {
        if (stack.getItem() != Items.BOOK) return stack;
        var itemId = BuiltInRegistries.ITEM.getKey(Items.ENCHANTED_BOOK);
        var holder = context.getLevel().registryAccess().lookupOrThrow(Registries.ITEM)
                .getOrThrow(ResourceKey.create(Registries.ITEM, itemId));
        return new ItemStack(holder, stack.getCount());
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

    public record Option(Holder<Enchantment> enchantment, float chancePercent,
                         List<Integer> levelWeights) {
        public static final Codec<Option> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Enchantment.CODEC.fieldOf("enchantment").forGetter(Option::enchantment),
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

