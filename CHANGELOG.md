# Changelog

## 1.2.6+1.19.2

- Preserve custom-item NBT/components, original enchantments and source functions when editing existing pools.

- Keep every condition field accessible through pagination on compact windows; fit bulk actions, map settings and enchantment weights within the screen.
- Avoid an invalid clipping area when table-ID autocomplete has no suggestions.
- Apply loot overrides to world datapacks as well as built-in tables, preserving complete pools, nested entries, conditions and functions without a reduced fallback.

- Add a main-menu logo shortcut when Mod Menu is absent; stack it 24 pixels above Custom Recipe when both mods are installed.

- Start the existing item-palette preload before resource previews; modern item components are prepared before a world is connected.
- Resolve loot-function enchantment options in pre-world previews through the same compatibility catalogue as the reference ports.
- Discover arbitrary mod loot tables before a world is opened, including physical JARs, nested archives and exploded/virtual development roots.
- Read indexed tables and item tags for previews and bulk search, using the native data-directory names for this Minecraft version.
- Refresh already-open catalogues after asynchronous discovery; disabling/restarting preload rejects stale completions.
- Add regression coverage for archive/directory discovery, nested resources, cache recovery and asynchronous cancellation/publication.


- Preserve composed sequence functions when exporting to Minecraft 26.3, while still converting sequence loot entries correctly.

- Preserve legacy table roll counts in the runtime pool provider and exported datapack.

- Ported the validated 1.2.6 configuration safeguards: transactional saves, independent recovery mirrors, legacy backups, rotating history and recovery of missing or unreadable primary files.
- Preserve newer-format configurations, current world names, existing table changes and unrelated backup-folder files.
- Confirm complete imports before changing the editor draft; reject malformed or incompatible backups.
- Keep file actions visible in compact windows and restore focus after native file dialogs.
- Accept intentional empty loot entries and preserve safe exploration-map defaults for malformed options.


## 1.0.0+1.19.2

- Première version Forge pour Minecraft 1.19.2.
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
