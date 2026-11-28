# Custom Loot Tables — Forge 1.16.5

## Version 1.2.6

- Complete the reference editor workflow: indexed bulk search, indirect source tables, exclusions and restoration of the state before the last bulk change.
- Add the searchable vanilla/modded enchantment catalogue, item compatibility filters, warnings and independent chance/level weights.
- Cache the item palette and load Custom Recipes metadata without eagerly constructing stacks; discover mod tables from archives and development folders before opening a world.
- Keep all condition presets, nested AND/OR/NOT groups, multi-pool editing, number ranges, previews, imports and exports available in the legacy client.
- Apply configured loot after the complete native reload, including user datapacks, while preserving existing runtime pools/functions. Reject invalid overrides without dropping their conditions.
- Backport modern predicate fields, registry selector lists/tags and exploration maps to the real 1.16 APIs; preserve map destinations, decorations, zoom and search settings.
- Keep controls usable in compact windows, including paged condition forms and scrollable enchantment levels.
- Add isolated Java 8 server/client validation and port the reference regression suite. See TESTING.md.


- Ported the validated 1.2.6 configuration safeguards: transactional saves, independent recovery mirrors, legacy backups, rotating history and recovery of missing or unreadable primary files.
- Preserve newer-format configurations, current world names, existing table changes and unrelated backup-folder files.
- Confirm complete imports before changing the editor draft; reject malformed or incompatible backups.
- Keep file actions visible in compact windows and restore focus after native file dialogs.
- Accept intentional empty loot entries and preserve safe exploration-map defaults for malformed options.


Custom Loot Tables adds an in-game editor for managing Minecraft, mod and datapack loot tables.

## First version

- configuration screen available from the Forge mods menu;
- chest button in the single-player pause menu;
- `/customloottables` server command for operators;
- searchable catalogue of the default Minecraft tables and every table loaded by mods or datapacks;
- two-panel catalogue with an original/final-result preview of every possible visible drop;
- filters by source, loot-table type and configuration status;
- an explicit global library shared by every world, plus separate per-world libraries and overrides;
- append, replace and empty modes;
- one-click customization, item import, emptying, and restoration of the original loot table;
- configurable rolls, item weights, and minimum/maximum stack counts;
- visual drop builder with an item palette, in-game icons, search, and editable drop slots;
- duplicate, enable/disable, import and export actions;
- settings screen with automatic GUI scaling and a preferred editor target;
- responsive layouts for both full-screen and small-window play;
- explicit save, unsaved-change confirmation, validation, and automatic `/reload`;
- server-authoritative configuration on multiplayer servers.

World-specific definitions override global definitions with the same loot-table identifier. Disabling a
world override suppresses its inherited global definition for that world. The empty mode deliberately
removes every drop from the selected table.

The configuration is stored in `config/customloottables.json`. The previous file is retained as
`customloottables.json.bak` whenever a new version is saved.

## Build

Compilation requires JDK 17 or newer to launch Gradle (the compiler toolchain is JDK 17). Minecraft 1.16.5 runs on Java 8; the release JAR targets Java 8.

```powershell
./gradlew.bat build
```
