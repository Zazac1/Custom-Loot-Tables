# Custom Loot Tables 1.2.5 automated test matrix

This matrix records the checks run by `gradlew build` for Fabric 1.21.1. Fast tests use Fabric Loader's
Minecraft-aware JUnit runner. Runtime checks start a real dedicated Minecraft GameTest server, load the mod,
reload datapacks, generate loot and reload again after restoring the configuration.

## Configuration and disk safety

- Current and legacy configuration migration, normalization and deep copies.
- Validation of identifiers, duplicate tables, missing entries, unknown items and enchantment rules.
- Configurations larger than the former one-million-character limit.
- Rejection of malformed, oversized and future-version configurations.
- Temporary write, verification read, atomic replacement and cleanup of rejected drafts.
- `.previous`, `.bak`, `.legacy-backup`, `.last-known-good` and rotating 20-file history.
- Protection of richer last-known-good data from a later empty save.
- Recovery candidate selection by recoverable content, then recency.
- Skipping malformed recovery candidates and quarantining invalid primary files.
- Non-destructive recovery of missing Global Library tables, per-world tables and bulk state.
- Portable export/import, filename extension, writer metadata and raw legacy import compatibility.
- Rejection of malformed, incomplete, oversized and future portable share files.

## Library, worlds and bulk changes

- Global Library remains a template library and does not affect gameplay by itself.
- All Worlds copies are synchronized and reversible without removing independent imports.
- One-table and all-table imports never overwrite an existing local table.
- World identifiers are stable for one save path and isolated between different saves.
- Bulk item and enchantment exclusions, inclusion overrides, restore and multi-table changes.
- Disabled bulk ghosts and reversible state survive serialization.

## Loot editing and preserved vanilla/mod data

- Legacy single-pool and current multi-pool models.
- Rolls, bonus rolls, uniform providers, pool conditions/functions and unsupported raw properties.
- Item, empty, tag, group and nested loot-table entries.
- Entry conditions, weights, fixed/ranged counts and disabled entries.
- Custom stack components and saved Custom Recipe item references.
- Custom Recipe bridge: malformed/missing/oversized files, invalid entries, trimming and fallback names.
- Weighted enchantment chances, level weights, compatibility, enchanted-book conversion and disabling original
  vanilla enchantment functions.
- Exploration-map defaults, edited values, disabling, unknown-property preservation and invalid property types.

## Conditions, suggestions and previews

- Biome and whole-structure-area legacy upgrades.
- Condition descriptions for supported vanilla, modded and logical conditions.
- Chat-style suggestions, prefixes, tags, ordering and catalogue filtering.
- Original/final preview parsing for direct items, tags, nested tables, conditions, dynamic entries and
  enchantment functions.
- Client stack decoding and safe fallbacks for invalid serialized stacks.
- Runtime container observations: registration, 32-sample limit, slot aggregation, occurrence counts,
  maximum counts, empty inventories and reset.

## Dedicated-server GameTest

The server scenario uses eleven independent target tables and verifies:

- append keeps original loot and adds custom pools;
- replace removes original pools;
- empty mode produces no loot;
- disabled table overrides do nothing;
- positive biome and negative chance/dimension/structure entry conditions;
- random item counts always remain inside the configured range;
- disabled entries are ignored while enabled siblings remain active;
- a real empty entry produces no fake item;
- a false pool condition rejects the pool;
- preserved pool functions still change generated stack counts;
- a 100% weighted enchantment applies the selected Sharpness level;
- a preserved nested loot-table entry executes the referenced table;
- clearing the configuration and reloading restores every original table without stale custom pools.

## Deliberately manual checks

Rendering order, mouse/keyboard interaction, native file dialogs and visual scaling still need a short in-game
smoke test because they depend on the actual window and graphics stack. Positive detection inside a generated
structure and compatibility with every third-party mod/datapack also remain integration checks; the condition
serialization and negative runtime paths are automated.
