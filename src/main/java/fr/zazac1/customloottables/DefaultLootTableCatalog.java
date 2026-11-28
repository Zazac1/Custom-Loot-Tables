package fr.zazac1.customloottables;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** Vanilla, registry-derived mod tables, and datapack tables merged into one catalogue. */
public final class DefaultLootTableCatalog {
    public static List<String> collect(Collection<String> loadedIds) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        BuiltInLootTables.all().forEach(key -> ids.add(key.identifier().toString()));
        BuiltInRegistries.BLOCK.stream().forEach(block ->
                block.getLootTable().ifPresent(key -> ids.add(key.identifier().toString())));
        BuiltInRegistries.ENTITY_TYPE.stream().forEach(type ->
                type.getDefaultLootTable().ifPresent(key -> ids.add(key.identifier().toString())));
        if (loadedIds != null) ids.addAll(loadedIds);
        return ids.stream().sorted().toList();
    }

    public static String category(String id) {
        if (id.contains(":chests/")) return "chest";
        if (id.contains(":blocks/")) return "block";
        if (id.contains(":entities/")) return "entity";
        if (id.contains(":gameplay/fishing")) return "fishing";
        if (id.contains(":gameplay/")) return "gameplay";
        if (id.contains(":archaeology/")) return "archaeology";
        if (id.contains(":equipment/")) return "equipment";
        return "other";
    }

    public static String source(String id) {
        return id.startsWith("minecraft:") ? "vanilla" : "modded";
    }

    private DefaultLootTableCatalog() {}
}

