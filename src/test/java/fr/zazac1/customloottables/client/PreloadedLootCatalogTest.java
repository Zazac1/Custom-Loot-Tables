package fr.zazac1.customloottables.client;

import java.util.*;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PreloadedLootCatalogTest {
    private static final class Queue implements Executor {
        final List<Runnable> tasks = new ArrayList<>();
        public void execute(Runnable task) { tasks.add(task); }
        void run(int index) { tasks.remove(index).run(); }
    }
    @Test void publishesMergedImmutableIdentifiersOnTheClientExecutorOnly() {
        PreloadedLootCatalog catalog = new PreloadedLootCatalog(); Queue background = new Queue(), client = new Queue();
        List<List<String>> published = new ArrayList<>();
        catalog.refresh(List.of("minecraft:b"), () -> List.of("mod:z", "minecraft:b", "mod:a"), background, client, published::add, error -> fail(error));
        assertTrue(catalog.snapshot().loading()); assertEquals(List.of("minecraft:b"), catalog.snapshot().tableIds());
        background.run(0); assertTrue(published.isEmpty()); client.run(0);
        assertEquals(List.of("minecraft:b", "mod:a", "mod:z"), catalog.snapshot().tableIds());
        assertFalse(catalog.snapshot().loading()); assertEquals(1, published.size());
        assertThrows(UnsupportedOperationException.class, () -> catalog.snapshot().tableIds().add("mod:other"));
    }
    @Test void disablingPreloadingRejectsAnAlreadyQueuedCompletion() {
        PreloadedLootCatalog catalog = new PreloadedLootCatalog(); Queue background = new Queue(), client = new Queue();
        catalog.refresh(List.of(), () -> List.of("mod:stale"), background, client, tables -> fail("Stale publication"), error -> fail(error));
        background.run(0); catalog.cancel(); long revision = catalog.snapshot().revision(); client.run(0);
        assertTrue(catalog.snapshot().tableIds().isEmpty()); assertFalse(catalog.snapshot().loading());
        assertEquals(revision, catalog.snapshot().revision());
    }
    @Test void aNewerRequestWinsEvenWhenTheOlderScanCompletesLast() {
        PreloadedLootCatalog catalog = new PreloadedLootCatalog(); Queue background = new Queue(), client = new Queue();
        List<List<String>> published = new ArrayList<>();
        catalog.refresh(List.of(), () -> List.of("mod:old"), background, client, published::add, error -> fail(error));
        catalog.refresh(List.of(), () -> List.of("mod:new"), background, client, published::add, error -> fail(error));
        background.run(1); client.run(0); background.run(0); client.run(0);
        assertEquals(List.of(List.of("mod:new")), published); assertEquals(List.of("mod:new"), catalog.snapshot().tableIds());
    }
    @Test void failedDiscoveryKeepsDefaultsAndReportsTheFailure() {
        PreloadedLootCatalog catalog = new PreloadedLootCatalog(); List<Throwable> failures = new ArrayList<>();
        catalog.refresh(List.of("minecraft:base"), () -> { throw new IllegalStateException("broken origin"); }, Runnable::run, Runnable::run,
                tables -> assertEquals(List.of("minecraft:base"), tables), failures::add);
        assertEquals(1, failures.size()); assertFalse(catalog.snapshot().loading());
    }
}
