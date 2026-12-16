# Custom Loot Tables — Fabric 26.4

## Version 1.2.7

Minecraft 26.4 port, built with Fabric Loader 0.20.1, Fabric API 0.169.4+26.4 and Java 25.
Mod Menu is optional; the 26.4 integration is validated with 22.0.0-rc.1.

- Adapt every editor screen and its render-only decorations to the 26.4 render extraction API.
- Register static and world-icon textures through native texture providers and release image resources after upload.
- Keep server command permissions serializable in the new command system.
- Preserve origin-dependent biome/structure conditions and weighted enchantments through the new loot validation interfaces.
- Export 26.4 datapacks with data format 129.0 while retaining older export targets.
- Include all 1.2.7 mouse fixes and correct the world-picker scrollbar and row selection to use the left mouse button.

- Ported the validated 1.2.6 configuration safeguards: transactional saves, independent recovery mirrors, legacy backups, rotating history and recovery of missing or unreadable primary files.
- Preserve newer-format configurations, current world names, existing table changes and unrelated backup-folder files.
- Confirm complete imports before changing the editor draft; reject malformed or incompatible backups.
- Keep file actions visible in compact windows and restore focus after native file dialogs.
- Accept intentional empty loot entries and preserve safe exploration-map defaults for malformed options.


Custom Loot Tables adds an in-game editor for managing Minecraft, mod and datapack loot tables.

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

Requires Java 25.

```powershell
./gradlew.bat build
```
