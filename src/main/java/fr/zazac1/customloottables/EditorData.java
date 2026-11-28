package fr.zazac1.customloottables;

import java.util.List;

@com.github.bsideup.jabel.Desugar

public record EditorData(ModConfig config, List<String> loadedTableIds,
                         String activeWorldId, String activeWorldName) {}
