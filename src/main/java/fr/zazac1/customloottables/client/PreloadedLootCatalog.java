package fr.zazac1.customloottables.client;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Publishes only the most recent preload request on the client executor. */
final class PreloadedLootCatalog {
    record Snapshot(long revision, List<String> tableIds, boolean loading) { }
    private volatile Snapshot snapshot = new Snapshot(0, List.of(), false);
    private long generation;

    Snapshot snapshot() { return snapshot; }

    synchronized void cancel() {
        generation++;
        snapshot = new Snapshot(snapshot.revision() + 1, List.of(), false);
    }

    synchronized void refresh(Collection<String> defaults, Supplier<List<String>> discover,
                              Executor background, Executor client, Consumer<List<String>> published,
                              Consumer<Throwable> failed) {
        long request = ++generation;
        List<String> baseline = normalize(defaults);
        snapshot = new Snapshot(snapshot.revision() + 1, baseline, true);
        CompletableFuture.supplyAsync(() -> {
            List<String> combined = new ArrayList<>(baseline);
            combined.addAll(discover.get());
            return normalize(combined);
        }, background).whenComplete((tables, error) -> client.execute(() -> {
            synchronized (this) {
                if (request != generation) return;
                snapshot = new Snapshot(snapshot.revision() + 1, error == null ? tables : baseline, false);
            }
            if (error != null) failed.accept(error);
            published.accept(snapshot.tableIds());
        }));
    }

    private static List<String> normalize(Collection<String> values) {
        return values.stream().filter(Objects::nonNull).filter(value -> !value.isBlank()).distinct().sorted().toList();
    }
}
