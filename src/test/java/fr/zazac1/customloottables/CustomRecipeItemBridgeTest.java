package fr.zazac1.customloottables;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CustomRecipeItemBridgeTest {
    @Test
    void missingDirectoryAndNonObjectDocumentsAreSafe(@TempDir Path directory) throws Exception {
        assertEquals(List.of(), CustomRecipeItemBridge.load(directory.resolve("missing.json")));
        assertEquals(List.of(), CustomRecipeItemBridge.load(directory));

        Path array = directory.resolve("array.json");
        Files.writeString(array, "[]");
        assertEquals(List.of(), CustomRecipeItemBridge.load(array));

        Path malformed = directory.resolve("malformed.json");
        Files.writeString(malformed, "{broken");
        assertEquals(List.of(), CustomRecipeItemBridge.load(malformed));
    }

    @Test
    void absentOrWrongCustomItemCollectionsAreIgnored(@TempDir Path directory) throws Exception {
        Path absent = directory.resolve("absent.json");
        Files.writeString(absent, "{\"recipes\":[]}");
        assertEquals(List.of(), CustomRecipeItemBridge.load(absent));

        Path wrongType = directory.resolve("wrong-type.json");
        Files.writeString(wrongType, "{\"custom_items\":{}}");
        assertEquals(List.of(), CustomRecipeItemBridge.load(wrongType));
    }

    @Test
    void invalidEntriesAreSkippedAndTextIsTrimmed(@TempDir Path directory) throws Exception {
        Path config = directory.resolve("customrecipe.json");
        Files.writeString(config, """
                {"custom_items":[
                  null,
                  12,
                  {"id":"   ","item_id":"minecraft:stone","stack_data":"{}"},
                  {"id":"missing_item","stack_data":"{}"},
                  {"id":"missing_data","item_id":"minecraft:stone"},
                  {"id":"  trimmed  ","name":"  Display name  ",
                   "item_id":"  minecraft:diamond  ","stack_data":"  {data:1b}  "}
                ]}
                """);

        var items = CustomRecipeItemBridge.load(config);

        assertEquals(1, items.size());
        assertEquals("customrecipe:custom_item/trimmed", items.getFirst().sourceReference());
        assertEquals("Display name", items.getFirst().name());
        assertEquals("minecraft:diamond", items.getFirst().itemId());
        assertEquals("{data:1b}", items.getFirst().stackData());
    }

    @Test
    void blankDisplayNameFallsBackToTheCustomItemIdentifier(@TempDir Path directory) throws Exception {
        Path config = directory.resolve("customrecipe.json");
        Files.writeString(config, """
                {"custom_items":[{"id":"special_axe","name":" ",
                  "item_id":"minecraft:diamond_axe","stack_data":"{}"}]}
                """);

        assertEquals("special_axe", CustomRecipeItemBridge.load(config).getFirst().name());
    }

    @Test
    void savedItemCopiesEveryCustomFieldToALootEntry() {
        CustomRecipeItemBridge.SavedItem item = new CustomRecipeItemBridge.SavedItem(
                "customrecipe:custom_item/hammer", "Hammer", "minecraft:mace", "{components:{}}"
        );
        LootEntryDefinition entry = new LootEntryDefinition();

        item.copyTo(entry);

        assertEquals("minecraft:mace", entry.item_id);
        assertEquals("{components:{}}", entry.stack_data);
        assertEquals("Hammer", entry.custom_item_name);
        assertEquals("customrecipe:custom_item/hammer", entry.source_reference);
    }

    @Test
    void oversizedCustomRecipeConfigurationIsRejectedBeforeReading(@TempDir Path directory) throws Exception {
        Path oversized = directory.resolve("customrecipe.json");
        try (FileChannel channel = FileChannel.open(oversized, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE)) {
            channel.position(8L * 1024L * 1024L);
            channel.write(ByteBuffer.wrap(new byte[]{1}));
        }

        assertTrue(Files.size(oversized) > 8L * 1024L * 1024L);
        assertEquals(List.of(), CustomRecipeItemBridge.load(oversized));
    }
}
