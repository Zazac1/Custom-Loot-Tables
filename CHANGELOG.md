# Changelog

## 1.2.7+26.2

- Fix item-palette clicks intercepted by the search field.
- Adapt automatic GUI scaling to the window so entry controls no longer cover the item grid.
- Reserve item selection and legacy entry deletion for the left mouse button.
- Keep scrollbar drags bound to the left button; ignore unrelated releases and clear stale capture after reopening or resizing.
- Keep table-ID autocomplete open while dragging its own scrollbar.
- Make the datapack export report scrollbar clickable and draggable.
- Include automated GUI-scale regression tests and validation across all eight Fabric ports.

## 1.2.6+26.2

- Preserve custom-item NBT/components, original enchantments and source functions when editing existing pools.

- Keep every condition field accessible through pagination on compact windows; fit bulk actions, map settings and enchantment weights within the screen.
- Avoid an invalid clipping area when table-ID autocomplete has no suggestions.

- Add a main-menu logo shortcut when Mod Menu is absent; stack it 24 pixels above Custom Recipe when both mods are installed.

- Preserve composed sequence functions when exporting to Minecraft 26.3, while still converting sequence loot entries correctly.

- Preserve legacy table roll counts in the runtime pool provider and exported datapack.

- Release the validated Fabric 26.2 reference build alongside Fabric 1.21.1 with the same latest configuration-safety fixes.
- Verified 143 unit tests, both dedicated-server GameTests and the client editor GameTest.

## 1.2.5+26.2

- Ported the Fabric 1.21.1 configuration safeguards to Minecraft 26.2. Saves use a verified temporary file, keep the previous configuration, and maintain a last-known-good recovery copy and a rotating history.
- Restore a missing or unreadable configuration from a valid backup. Preserve files written in a newer configuration format and keep unrelated files in the backup folder.
- Recover missing Global Library and world data from the editor while preserving existing tables and world names.
- Confirm complete imports before staging them. Large local backups remain readable, and malformed or incompatible imports are rejected.
- Fixed empty-entry validation, malformed exploration-map options, and the missing text and buttons in the unsaved-changes dialog.
- Expanded automated coverage for configuration recovery, preserved loot behavior after reload, and the import confirmation in the Minecraft client.

## 1.2.3+26.2

- Complete Fabric port to Minecraft 26.2 with feature parity with the 1.21.1 release.
- Updated registry, server, networking, rendering, texture, item-component, and development-test APIs for 26.2.
- Preserved the full loot-table editor, bulk changes, condition catalogue, autocomplete, library, previews, and restoration behavior.
- Fixed client item-stack creation before registry components are available and updated custom GUI rendering for the 26.2 rendering API.
- Updated the integrated development server helpers and metadata for Minecraft 26.2 and Java 25.

## 1.2.3+1.21.1

- Made bulk exclusions persistent, visible as disabled ghosts, and individually reversible after saving or restarting.
- Fixed reversed inclusion behavior, nested-table edits, Global Library state changes, and delete actions.
- Added biome, dimension, complete-structure-area, tool-enchantment, attacker-enchantment, entity-on-fire, and editable raw JSON conditions.
- Added mod-aware chat-style autocomplete for condition identifiers and tags.
- Added explicit NOT, AND, and OR controls plus an action to ungroup AND/OR conditions.
- Preserved original pool data when editing loaded tables and fixed restoration retaining stale customized content.
- Updated drop quantities immediately while typing and unified condition-selection icons with the rest of the interface.
- Fixed truncated condition JSON, early item-name caching, empty output icons, and disabled tables that could not be re-enabled.

## 1.2.1+1.21.1

- Fixed severe mouse-wheel lag in item, enchantment, loot-table, library, and world-selection lists.
- Cached filtered catalogues so scrolling no longer rebuilds item stacks, translations, and sorted registries every frame or wheel step.
- Prevented scroll actions from recreating complete screens and their widgets.
- Reduced loot-preview and runtime-observation work performed on the client thread.

## 1.2.0+1.21.1

See the complete Modrinth-ready release notes in [`MODRINTH_RELEASE_1.2.0.md`](MODRINTH_RELEASE_1.2.0.md).

### Highlights

- Effective vanilla, mod, and datapack loot-table inspection with separate runtime observations.
- Pool-aware editing with preserved rolls, bonus rolls, conditions, functions, and unsupported source data.
- Weighted vanilla/modded enchantment controls, compatibility filtering, and complete enchantment disabling.
- Pre-indexed bulk removal of items or enchantments with per-table inclusions and exclusions.
- Scrollable condition editor, exploration-map settings, editable empty entries, and All Worlds library synchronization.
- Custom Recipe-style interface rework, clearer tooltips, corrected scrolling, and safer final-result previews.

## 1.0.0+1.21.1

- Première version Fabric pour Minecraft 1.21.1.
- Ajout d’un éditeur graphique accessible depuis Mod Menu, le menu pause en solo et la commande opérateur `/customloottables`.
- Ajout des modes d’injection et de remplacement des loot tables.
- Ajout du catalogue filtrable des loot tables chargées.
- Ajout du catalogue des tables Minecraft par défaut, complété par les tables de mods et de datapacks.
- Ajout d’un aperçu en deux colonnes montrant le loot original et le résultat final, avec les objets pouvant apparaître.
- Ajout des actions Modifier, Importer les objets, Vider et Restaurer l’original directement depuis le catalogue.
- Ajout des configurations globales et des surcharges propres à chaque monde.
- Séparation claire de la bibliothèque globale et des bibliothèques propres aux mondes dans le cheminement des menus.
- Ajout des modes d’ajout, remplacement et table vide.
- Ajout de la configuration des tirages, poids et quantités d’objets.
- Remplacement du formulaire vide par un éditeur visuel avec palette d’objets, recherche, emplacements de drops et réglages par objet.
- Ajout de la duplication, de l’activation/désactivation et de l’import/export JSON.
- Ajout d’un écran de réglages avec mise à l’échelle automatique de l’interface.
- Adaptation automatique des écrans aux petites fenêtres afin d’éviter les textes et boutons superposés.
- Reprise de l’icône des réglages et de l’organisation de l’interface de Custom Recipe.
- Correction de l’ordre de rendu afin que le flou d’arrière-plan n’affecte plus les titres.
- Ajout de la validation, de la sauvegarde avec copie de secours et du rechargement automatique.
- Ajout de la synchronisation sécurisée de la configuration sur serveur dédié.
