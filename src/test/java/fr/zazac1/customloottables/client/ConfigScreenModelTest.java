package fr.zazac1.customloottables.client;
import fr.zazac1.customloottables.Java8;

import fr.zazac1.customloottables.LootTableDefinition;
import fr.zazac1.customloottables.ModConfig;
import net.minecraft.util.registry.Bootstrap;
import fr.zazac1.customloottables.MinecraftTestBootstrap;
import net.minecraft.util.MinecraftVersion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigScreenModelTest {
    @BeforeAll
    static void initializeMinecraftRegistries() {
        MinecraftTestBootstrap.initialize();
    }

    @Test
    void disabledWorldTableCanBeEnabledAndInvalidatesListCaches() {
        ModConfig config = new ModConfig();
        LootTableDefinition disabled = new LootTableDefinition();
        disabled.id = "minecraft:chests/simple_dungeon";
        disabled.enabled = false;
        config.getOrCreateWorldConfig("world-test", "Test World").loot_tables.add(disabled);
        ConfigScreen screen = new ConfigScreen(null, config, Java8.list(), true,
                "world-test", "Test World");

        LootTableDefinition editable = screen.findTargetTable(disabled.id);
        long before = screen.modelRevision();
        assertFalse(editable.enabled);

        screen.toggleTableEnabled(editable);

        assertTrue(editable.enabled);
        assertTrue(screen.modelRevision() > before);
    }

    @Test
    void replacingATablePublishesANewModelRevisionAndCurrentObject() {
        ModConfig config = new ModConfig();
        LootTableDefinition original = new LootTableDefinition();
        original.id = "minecraft:chests/simple_dungeon";
        config.getOrCreateWorldConfig("world-test", "Test World").loot_tables.add(original);
        ConfigScreen screen = new ConfigScreen(null, config, Java8.list(), true,
                "world-test", "Test World");
        LootTableDefinition current = screen.findTargetTable(original.id);
        LootTableDefinition replacement = current.copy();
        long before = screen.modelRevision();

        screen.replaceTable(current, replacement);

        assertSame(replacement, screen.findTargetTable(original.id));
        assertTrue(screen.modelRevision() > before);
    }

    @Test
    void preBulkSaveRestoresOnlyTablesTouchedByTheSelectedItem() {
        ModConfig config = new ModConfig();
        LootTableDefinition original = new LootTableDefinition();
        original.id = "minecraft:chests/simple_dungeon";
        original.mode = "append";
        LootTableDefinition untouched = new LootTableDefinition();
        untouched.id = "minecraft:chests/desert_pyramid";
        var world = config.getOrCreateWorldConfig("world-test", "Test World");
        world.loot_tables.add(original);
        world.loot_tables.add(untouched);
        ConfigScreen screen = new ConfigScreen(null, config, Java8.list(), true,
                "world-test", "Test World");

        screen.capturePreBulkSave(Java8.list(original.id));
        LootTableDefinition changed = screen.findTargetTable(original.id);
        changed.mode = "empty";
        changed.enabled = false;
        screen.findTargetTable(untouched.id).enabled = false;

        assertTrue(screen.hasPreBulkSave());
        assertTrue(screen.restorePreBulkSave());
        LootTableDefinition restored = screen.findTargetTable(original.id);
        assertEquals("append", restored.mode);
        assertTrue(restored.enabled);
        assertNotSame(changed, restored);
        assertFalse(screen.findTargetTable(untouched.id).enabled,
                "A table not touched by the bulk must keep its current state");
        assertFalse(screen.hasPreBulkSave());
    }

    @Test
    void restoringBulkRemovesOverridesThatDidNotExistBeforeTheBulk() {
        ModConfig config = new ModConfig();
        ConfigScreen screen = new ConfigScreen(null, config, Java8.list(), true,
                "world-test", "Test World");
        String tableId = "minecraft:chests/simple_dungeon";

        screen.capturePreBulkSave(Java8.list(tableId));
        LootTableDefinition generatedOverride = new LootTableDefinition();
        generatedOverride.id = tableId;
        generatedOverride.mode = "empty";
        screen.addTable(generatedOverride);

        assertTrue(screen.restorePreBulkSave());
        assertTrue(screen.findTargetTable(tableId) == null);
    }
}
