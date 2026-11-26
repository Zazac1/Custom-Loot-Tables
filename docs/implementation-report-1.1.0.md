# Custom Loot Tables 1.1.0 — rapport d’implémentation

## Cible validée

- Minecraft `1.21.1`
- Fabric Loader `0.17.3`
- Fabric API `0.104.0+1.21.1`
- Yarn `1.21.1+build.3`
- Java 21
- version du mod `1.1.0+1.21.1`
- format de configuration `5`

## Recherche et mécanismes d’injection

La recherche détaillée est dans `loot-injection-research-1.1.0.md`. Les mécanismes vérifiés sont les
ressources/datapacks, les événements Fabric `REPLACE`, `MODIFY` et `ALL_LOADED`, les modifications par
Mixin/callback pendant l’exécution, les écritures directes dans les inventaires, les références de tables et
les tags. Fabric API 0.104.0 pour 1.21.1 ne contient pas `MODIFY_DROPS`.

Le code public de Better Enchanting 1.21 confirme que ses essences de coffre sont ajoutées dans
`LootTable.supplyInventory`, après la génération statique. Son troc Piglin utilise en revanche `MODIFY`.
Les Global Loot Modifiers Forge/NeoForge ont été étudiés comme exemple de post-traitement des drops.

Sources principales : documentation et source Fabric API, Yarn 1.21.1, Better Enchanting, Mythic Upgrades,
documentation Forge et NeoForge. Les liens exacts sont regroupés à la fin de la note de recherche.

## Modifications réalisées

### Tables effectives et compatibilité

- Le snapshot du navigateur est produit depuis le registre final des loot tables, après les callbacks Fabric
  compatibles, avec `LootTable.CODEC` et le gestionnaire complet des registres serveur.
- CLT applique ensuite ses propres changements comme un overlay final. Son snapshot original ne contient
  donc pas ses propres ajouts et un `/reload` ne les duplique pas.
- Les tables non modifiées par l’utilisateur restent intactes.
- La source de la ressource et l’origine `resource`/`callback` sont affichées quand elles sont déductibles.
- Les ajouts finaux dans un inventaire sont observés après `supplyInventory` et affichés dans une section
  runtime distincte. Ils ne reçoivent aucun faux pool, poids ou taux.

### Pools

- La configuration v5 stocke une liste de pools ; l’ancien couple `rolls`/`entries` reste migrable.
- Chaque pool conserve rolls, bonus rolls, conditions, fonctions, entrées et JSON brut.
- Les pools vides sont visibles et conservés.
- Les tags, tables imbriquées, groupes et types moddés restent des entrées structurelles uniques ; leurs
  objets développés servent seulement à l’aperçu et ne sont pas dupliqués à la sauvegarde.
- L’éditeur permet de parcourir, ajouter et supprimer des pools indépendamment.

### Enchantements

- Le nouvel écran recherche le registre dynamique complet : enchantements vanilla, moddés et datapacks.
- Un enchantement ne peut être ajouté qu’une fois.
- Chaque enchantement possède une chance globale de 0 à 100 % et un poids de 0 à 10 000 pour chacun de
  ses niveaux ; un poids nul désactive le niveau.
- La fonction `customloottables:weighted_enchantments` choisit le niveau par poids et utilise
  `Enchantment.canBeCombined` pour préserver les incompatibilités.
- L’ajout à un objet que Minecraft ne considère pas normalement enchantable reste possible avec un
  avertissement visuel.
- Les enchantements configurés et leurs niveaux possibles sont affichés au survol des objets.

### Interface et stabilité

- Le navigateur sépare visuellement les pools et indique rolls, bonus, conditions/fonctions, type et origine.
- Les entrées runtime observées ont leur propre encart orange.
- L’aperçu de coffre et les listes existantes comprennent désormais les configurations multi-pools.
- Les propriétés inconnues sont conservées au lieu d’être supprimées lors de l’import d’une table chargée.
- Les configurations 1.0.x sont normalisées automatiquement sans supprimer leurs fonctionnalités existantes.

## Fichiers principaux

- `LootTableInjector.java` : capture effective et overlay final.
- `LootTablePreviewService.java`, `LootTablePreviewParser.java`, `LootTablePreview.java` : snapshot,
  structure des pools, origine et observations runtime.
- `LootPoolDefinition.java`, `LootEntryDefinition.java`, `EnchantmentDefinition.java`,
  `LootTableDefinition.java`, `ConfigLoader.java` : schéma v5 et migration.
- `WeightedEnchantmentsLootFunction.java` : chance et niveaux pondérés.
- `RuntimeLootObservationService.java`, `LootTableObservationMixin.java`, `LootTableAccessor.java` :
  observation finale et application des overlays.
- `LoadedLootTablesScreen.java`, `LootTableEditorScreen.java`, `EnchantmentEditorScreen.java`,
  `LootPreviewScreen.java`, `LootTablesScreen.java` : interface.
- `en_us.json`, `fr_fr.json` : textes anglais et français.

## Validation exécutée

- 38 tests JUnit Fabric, tous réussis : migration, copie profonde, validation, tables imbriquées, tags, pools vides,
  préservation des propriétés, configuration d’enchantements et bornes de sélection pondérée.
- Compilation serveur et client via Gradle.
- Démarrage d’un serveur de développement 1.21.1, chargement de 1 178 loot tables, second rechargement
  autoritatif sans erreur de codec, puis arrêt propre du serveur.
- `gradlew clean build --no-daemon` : succès, tests et remappage du JAR inclus.

## Limites et tests en jeu restants

- Fabric 1.21.1 ne fournit pas l’identité du mod propriétaire d’une entrée ajoutée par listener.
- Une mutation runtime n’est pas éditable comme un pool si le mod n’expose aucune structure correspondante.
- Les observations prouvent seulement ce qui a été vu ; elles ne prouvent jamais l’absence d’un objet.
- L’observation couvre `LootTable.supplyInventory`. Une logique séparée de pêche, de drop de bloc/entité ou
  une écriture différée plusieurs ticks plus tard doit être prise en charge par son propre hook et reste
  signalée comme limitation.
- Tests manuels recommandés : Better Enchanting réel, coffres de structures vanilla, coffre de minecart,
  coffre d’un autre mod, table multi-pools avec conditions, enchantements moddés, `/reload` répété, puis
  comparaison entre l’aperçu et le contenu généré.

Aucune release n’a été publiée et aucun fichier n’a été envoyé sur Modrinth.
