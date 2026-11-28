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
        assertEquals(Java8.list(), CustomRecipeItemBridge.load(directory.resolve("missing.json")));
        assertEquals(Java8.list(), CustomRecipeItemBridge.load(directory));

        Path array = directory.resolve("array.json");
        Java8.writeString(array, "[]");
        assertEquals(Java8.list(), CustomRecipeItemBridge.load(array));

        Path malformed = directory.resolve("malformed.json");
        Java8.writeString(malformed, "{broken");
        assertEquals(Java8.list(), CustomRecipeItemBridge.load(malformed));
    }

    @Test
    void absentOrWrongCustomItemCollectionsAreIgnored(@TempDir Path directory) throws Exception {
        Path absent = directory.resolve("absent.json");
        Java8.writeString(absent, "{\"recipes\":[]}");
        assertEquals(Java8.list(), CustomRecipeItemBridge.load(absent));

        Path wrongType = directory.resolve("wrong-type.json");
        Java8.writeString(wrongType, "{\"custom_items\":{}}");
        assertEquals(Java8.list(), CustomRecipeItemBridge.load(wrongType));
    }

    @Test
    void invalidEntriesAreSkippedAndTextIsTrimmed(@TempDir Path directory) throws Exception {
        Path config = directory.resolve("customrecipe.json");
        Java8.writeString(config, """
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
        assertEquals("customrecipe:custom_item/trimmed", items.get(0).sourceReference());
        assertEquals("Display name", items.get(0).name());
        assertEquals("minecraft:diamond", items.get(0).itemId());
        assertEquals("{data:1b}", items.get(0).stackData());
    }

    @Test
    void blankDisplayNameFallsBackToTheCustomItemIdentifier(@TempDir Path directory) throws Exception {
        Path config = directory.resolve("customrecipe.json");
        Java8.writeString(config, """
                {"custom_items":[{"id":"special_axe","name":" ",
                  "item_id":"minecraft:diamond_axe","stack_data":"{}"}]}
                """);

        assertEquals("special_axe", CustomRecipeItemBridge.load(config).get(0).name());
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
        assertEquals(Java8.list(), CustomRecipeItemBridge.load(oversized));
    }
    @Test
    void unicodeWhitespaceUsesTheSameTrimmingAndBlankNamePolicy(@TempDir Path directory) throws Exception {
        Path config = directory.resolve("customrecipe.json");
        Java8.writeString(config, "{\"custom_items\":[{\"id\":\"\u2003hammer\u2003\",\"name\":\"\u2003\",\"item_id\":\"minecraft:diamond\",\"stack_data\":\"{}\"}]}");
        CustomRecipeItemBridge.SavedItem item = CustomRecipeItemBridge.load(config).get(0);
        assertEquals("hammer", item.name());
        assertEquals("customrecipe:custom_item/hammer", item.sourceReference());
    }
}
