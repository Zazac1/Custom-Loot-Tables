package fr.zazac1.customloottables.client;

import fr.zazac1.customloottables.MinecraftTestBootstrap;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class ConditionSuggestionCatalogTest {
    @BeforeAll static void bootstrap() { MinecraftTestBootstrap.initialize(); }
    @Test void offersModAwareRegistryValues() {
        assertTrue(ConditionSuggestionCatalog.values(ConditionSuggestionCatalog.Kind.ITEM).contains("minecraft:diamond"));
        assertTrue(ConditionSuggestionCatalog.values(ConditionSuggestionCatalog.Kind.ENTITY).contains("minecraft:zombie"));
        assertTrue(ConditionSuggestionCatalog.values(ConditionSuggestionCatalog.Kind.DIMENSION).contains("minecraft:the_nether"));
    }
    @Test void pathPrefixMatchesLikeMinecraftChat() {
        List<String> matches = ConditionSuggestionCatalog.matches(List.of("minecraft:village", "minecraft:pillager_outpost"), "vill", 5);
        assertEquals(List.of("minecraft:village"), matches);
    }
}
