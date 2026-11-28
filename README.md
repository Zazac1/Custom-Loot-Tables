# Custom Loot Tables — Fabric 1.21.1

Custom Loot Tables adds an in-game editor for managing Minecraft, mod and datapack loot tables.

## Version 1.2.6

- protects the active configuration with transactional writes, a validated temporary file and atomic replacement;
- preserves both the previous valid configuration and a one-time pre-migration backup;
- keeps an independent last-known-good mirror that a smaller or empty save cannot erase;
- keeps 20 timestamped recovery snapshots and quarantines unreadable primary files;
- blocks background saves after an unrecoverable load instead of replacing user data with defaults;
- recovers missing tables and bulk state from every saved world, not only the Global Library;
- confirms complete imports and keeps them staged until Save;
- refuses malformed, oversized, invalid and newer-format configurations;
- restores a missing primary configuration from valid backups while preserving newer-format files on disk;
- preserves current world names and existing table exclusions during backup recovery;
- leaves unrelated files in the backup directory untouched;
- keeps import, export and recovery controls visible at smaller GUI heights and safely restores focus after native file dialogs;
- records the mod and Minecraft versions that last wrote the active configuration;
- persists reversible bulk exclusions and keeps disabled items visible in their original pools;
- fixes the Global Library state and delete controls;
- adds dimension, structure, and manual JSON condition editing;
- refreshes cached item names after language resources load and renders intentional empty outputs;
- preloads loot-table previews on a background worker so startup analysis no longer blocks rendering;
- caches large catalogues, item searches, and visible rows for smooth mouse-wheel scrolling and typing;
- keeps enable/disable controls bound to the current table after scrolling or editing;
- resolves nested modded drops to the referenced loot table during bulk removal;
- keeps the selected bulk item open, updates only affected result rows, and restores only that item or enchantment in tables touched by the latest bulk;
- avoids redundant save transformations and unnecessary startup reloads;
- browses the effective server loot tables after compatible Fabric callbacks;
- keeps every loot pool separate, including empty pools, nested-table references, conditions and functions;
- preserves unsupported/modded properties as raw data when a loaded table is edited;
- configures vanilla and modded enchantments with an independent chance and a weight for every level;
- shows configured/random enchantment functions in item tooltips;
- reports final container contents observed at runtime in a separate section, without inventing static pools;
- migrates existing 1.0.x configurations automatically.

Runtime observations are positive evidence only. A mod that changes an inventory after the loot table ran
does not expose an editable pool, weight or condition, so CLT labels those results separately.

## First version

- configuration screen available from Mod Menu;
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

Requires Java 21.

```powershell
./gradlew.bat build
```
