package fr.zazac1.customloottables;

import com.google.gson.*;
import java.util.*;
import net.minecraft.advancements.criterion.*;
import net.minecraft.enchantment.*;
import net.minecraft.entity.*;
import net.minecraft.inventory.EquipmentSlotType;
import net.minecraft.item.*;
import net.minecraft.loot.*;
import net.minecraft.loot.conditions.ILootCondition;
import net.minecraft.tags.*;
import net.minecraft.util.*;
import net.minecraft.util.registry.Registry;
import net.minecraftforge.registries.ForgeRegistries;

/** Backports the editor's modern predicates instead of letting 1.16 silently ignore their fields. */
public final class LegacyPortableLootCondition implements ILootCondition {
    private final JsonObject value;
    private static final Gson GSON = LootSerializers.createLootTableSerializer().create();
    private final Map<String, ILootCondition> nativeConditions = new java.util.concurrent.ConcurrentHashMap<>();
    LegacyPortableLootCondition(JsonObject value) { this.value = Java8.jsonCopy(value); }
    @Override public LootConditionType getType() { return CustomLootTablesMod.PORTABLE_CONDITION; }
    @Override public boolean test(LootContext context) { return evaluate(value, context); }
    private static String id(JsonObject json) { String id = json.get("condition").getAsString(); return id.contains(":") ? id : "minecraft:" + id; }
    private boolean evaluate(JsonObject value, LootContext context) {
        switch (id(value)) {
            case "minecraft:all_of":
                for (JsonElement term : value.getAsJsonArray("terms")) if (!evaluate(term.getAsJsonObject(), context)) return false;
                return true;
            case "minecraft:any_of": case "minecraft:alternative":
                for (JsonElement term : value.getAsJsonArray("terms")) if (evaluate(term.getAsJsonObject(), context)) return true;
                return false;
            case "minecraft:inverted": return !evaluate(value.getAsJsonObject("term"), context);
            case "minecraft:match_tool": return itemMatches(context.getParamOrNull(LootParameters.TOOL), value.getAsJsonObject("predicate"));
            case "minecraft:entity_properties": return entityMatches(entity(context, value.get("entity").getAsString()), value.getAsJsonObject("predicate"), context);
            case "minecraft:damage_source_properties": {
                DamageSource source = context.getParamOrNull(LootParameters.DAMAGE_SOURCE);
                if (source == null) return false;
                JsonObject predicate = Java8.jsonCopy(value.getAsJsonObject("predicate"));
                if (predicate.has("tags")) {
                    for (JsonElement element : predicate.getAsJsonArray("tags")) {
                        JsonObject tag = element.getAsJsonObject();
                        boolean expected = !tag.has("expected") || tag.get("expected").getAsBoolean();
                        if (damageTag(source, tag.get("id").getAsString()) != expected) return false;
                    }
                    predicate.remove("tags");
                }
                if (predicate.has("source_entity")) {
                    if (!entityMatches(source.getEntity(), predicate.getAsJsonObject("source_entity"), context)) return false;
                    predicate.remove("source_entity");
                }
                if (predicate.has("direct_entity")) {
                    if (!entityMatches(source.getDirectEntity(), predicate.getAsJsonObject("direct_entity"), context)) return false;
                    predicate.remove("direct_entity");
                }
                JsonObject nativeCondition = Java8.jsonCopy(value); nativeCondition.add("predicate", predicate);
                return nativeCondition(nativeCondition).test(context);
            }
            case "minecraft:random_chance_with_enchanted_bonus": {
                Entity attacker = context.getParamOrNull(LootParameters.KILLER_ENTITY);
                Enchantment enchantment = Registry.ENCHANTMENT.get(new ResourceLocation(value.get("enchantment").getAsString()));
                int level = attacker instanceof LivingEntity && enchantment != null ? EnchantmentHelper.getEnchantmentLevel(enchantment, (LivingEntity)attacker) : 0;
                double chance = value.get("unenchanted_chance").getAsDouble();
                if (level > 0) {
                    JsonObject linear = value.getAsJsonObject("enchanted_chance");
                    chance = linear.get("base").getAsDouble() + linear.get("per_level_above_first").getAsDouble() * (level - 1);
                }
                return context.getRandom().nextFloat() < chance;
            }
            default: return nativeCondition(value).test(context);
        }
    }
    private ILootCondition nativeCondition(JsonObject json) { return nativeConditions.computeIfAbsent(json.toString(), ignored -> GSON.fromJson(json, ILootCondition.class)); }
    private static Entity entity(LootContext context, String role) {
        switch (role) {
            case "this": return context.getParamOrNull(LootParameters.THIS_ENTITY);
            case "attacker": case "killer": return context.getParamOrNull(LootParameters.KILLER_ENTITY);
            case "direct_attacker": case "direct_killer": return context.getParamOrNull(LootParameters.DIRECT_KILLER_ENTITY);
            case "attacking_player": case "killer_player": return context.getParamOrNull(LootParameters.LAST_DAMAGE_PLAYER);
            default: throw new JsonSyntaxException("Unknown entity role: " + role);
        }
    }
    private static boolean entityMatches(Entity entity, JsonObject predicate, LootContext context) {
        if (entity == null) return false;
        JsonObject nativePredicate = Java8.jsonCopy(predicate);
        if (predicate.has("equipment")) {
            JsonObject equipment = predicate.getAsJsonObject("equipment");
            if (!(entity instanceof LivingEntity)) return false;
            for (Map.Entry<String, JsonElement> entry : equipment.entrySet()) {
                EquipmentSlotType slot = EquipmentSlotType.byName(entry.getKey());
                if (!itemMatches(((LivingEntity)entity).getItemBySlot(slot), entry.getValue().getAsJsonObject())) return false;
            }
            nativePredicate.remove("equipment");
        }
        return net.minecraft.advancements.criterion.EntityPredicate.fromJson(nativePredicate).matches(context.getLevel(), context.getParamOrNull(LootParameters.ORIGIN), entity);
    }
    static boolean itemMatches(ItemStack stack, JsonObject predicate) {
        if (stack == null) return false;
        JsonObject nativePredicate = Java8.jsonCopy(predicate);
        if (predicate.has("items")) {
            boolean matched = false;
            for (String selector : LegacyWorldgenSelectors.values(predicate.get("items"))) {
                if (selector.startsWith("#")) {
                    ITag<Item> tag = ItemTags.getAllTags().getTag(new ResourceLocation(selector.substring(1)));
                    matched |= tag != null && tag.contains(stack.getItem());
                } else matched |= Registry.ITEM.getKey(stack.getItem()).equals(ResourceLocation.tryParse(selector));
            }
            if (!matched) return false;
            nativePredicate.remove("items");
        }
        if (predicate.has("predicates")) {
            for (Map.Entry<String, JsonElement> component : predicate.getAsJsonObject("predicates").entrySet()) {
                boolean stored = "minecraft:stored_enchantments".equals(component.getKey());
                if (!stored && !"minecraft:enchantments".equals(component.getKey())) throw new JsonSyntaxException("Unsupported 1.16 item predicate: " + component.getKey());
                Map<Enchantment, Integer> enchantments = EnchantmentHelper.getEnchantments(stack);
                if (stored != (stack.getItem() == Items.ENCHANTED_BOOK)) enchantments = Collections.emptyMap();
                for (JsonElement element : component.getValue().getAsJsonArray()) {
                    JsonObject requirement = element.getAsJsonObject(); boolean matched = false;
                    for (Map.Entry<Enchantment, Integer> enchantment : enchantments.entrySet()) {
                        for (String selector : LegacyWorldgenSelectors.values(requirement.get("enchantments"))) {
                            if (enchantmentMatches(enchantment.getKey(), selector) && levelMatches(enchantment.getValue(), requirement.get("levels"))) matched = true;
                        }
                    }
                    if (!matched) return false;
                }
            }
            nativePredicate.remove("predicates");
        }
        return ItemPredicate.fromJson(nativePredicate).matches(stack);
    }
    static boolean enchantmentMatches(Enchantment enchantment, String selector) {
        if (!selector.startsWith("#")) return Registry.ENCHANTMENT.getKey(enchantment).equals(ResourceLocation.tryParse(selector));
        return LegacyWorldgenSelectors.enchantmentTagContains(enchantment, selector);
    }
    private static boolean levelMatches(int level, JsonElement json) {
        if (json == null) return true;
        if (json.isJsonPrimitive()) return level == json.getAsInt();
        JsonObject bounds = json.getAsJsonObject();
        return (!bounds.has("min") || level >= bounds.get("min").getAsInt()) && (!bounds.has("max") || level <= bounds.get("max").getAsInt());
    }
    static boolean damageTag(DamageSource source, String tag) {
        ResourceLocation tagId = ResourceLocation.tryParse(tag);
        if (tagId != null && LegacyWorldgenSelectors.tagOverride("damage_type", tagId)) return LegacyWorldgenSelectors.damageTagContains(source, tag);
        switch (tag) {
            case "minecraft:is_fire": return source.isFire();
            case "minecraft:is_projectile": return source.isProjectile();
            case "minecraft:is_explosion": return source.isExplosion();
            case "minecraft:bypasses_armor": return source.isBypassArmor();
            case "minecraft:bypasses_invulnerability": return source.isBypassInvul();
            case "minecraft:bypasses_magic": case "minecraft:bypasses_enchantments": return source.isBypassMagic();
            case "minecraft:is_fall": return source == DamageSource.FALL || source == DamageSource.FLY_INTO_WALL;
            case "minecraft:is_lightning": return source == DamageSource.LIGHTNING_BOLT;
            case "minecraft:is_drowning": return source == DamageSource.DROWN;
            case "minecraft:is_freezing": return false; // Freezing damage was introduced after 1.16.
            default: return LegacyWorldgenSelectors.damageTagContains(source, tag);
        }
    }
    static void adapt(JsonElement json) {
        if (json.isJsonArray()) for (JsonElement child : json.getAsJsonArray()) adapt(child);
        else if (json.isJsonObject()) {
            JsonObject object = json.getAsJsonObject();
            if (object.has("condition")) {
                String id = id(object);
                if (Arrays.asList("minecraft:all_of", "minecraft:any_of", "minecraft:inverted", "minecraft:alternative", "minecraft:match_tool", "minecraft:entity_properties", "minecraft:damage_source_properties", "minecraft:random_chance_with_enchanted_bonus").contains(id)) {
                    JsonObject value = Java8.jsonCopy(object);
                    for (String key : new ArrayList<>(Java8.keys(object))) object.remove(key);
                    object.addProperty("condition", "customloottables:portable_condition"); object.add("value", value); return;
                }
            }
            for (String key : new ArrayList<>(Java8.keys(object))) {
                JsonElement child = object.get(key);
                if (Arrays.asList("rolls", "bonus_rolls", "count").contains(key) && child.isJsonObject()) {
                    JsonObject provider = child.getAsJsonObject();
                    if (provider.has("type") && provider.get("type").getAsString().endsWith(":constant")) object.add(key, provider.get("value"));
                    else if (provider.has("type") && provider.get("type").getAsString().endsWith(":uniform")) provider.remove("type");
                }
                adapt(object.get(key));
            }
        }
    }
    public static final class Serializer implements ILootSerializer<LegacyPortableLootCondition> {
        @Override public void serialize(JsonObject json, LegacyPortableLootCondition value, JsonSerializationContext context) {
            // The effective preview remains in the same portable schema as all other versions.
            for (Map.Entry<String, JsonElement> entry : value.value.entrySet()) json.add(entry.getKey(), Java8.jsonCopy(entry.getValue()));
        }
        @Override public LegacyPortableLootCondition deserialize(JsonObject json, JsonDeserializationContext context) {
            return new LegacyPortableLootCondition(json.getAsJsonObject("value"));
        }
    }
}
