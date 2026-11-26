# Custom Loot Tables 1.1.0 — recherche sur la génération du loot

Cette note fixe la stratégie de la version Fabric 1.21.1. Elle concerne précisément Minecraft 1.21.1,
Yarn `1.21.1+build.3` et Fabric API `0.104.0+1.21.1` (module loot API v3 `1.0.2`).

## Mécanismes observés

### Ressources et datapacks

Une table JSON est décodée pendant le rechargement des données serveur. Depuis Minecraft 1.21, son chemin
est `data/<namespace>/loot_table/<path>.json` (au singulier). Une ressource de priorité supérieure peut
remplacer entièrement celle qui porte le même identifiant. Les entrées `minecraft:loot_table` peuvent
référencer une autre table et les entrées `minecraft:tag` sont résolues à partir du registre des objets.

Lire uniquement le JSON du gestionnaire de ressources ne suffit pas : ce JSON précède les modifications
Java effectuées par Fabric et ne représente donc pas toujours la table réellement utilisée.

### Fabric API 0.104.0 pour Minecraft 1.21.1

Le code source exact de `LootTableEvents` expose :

- `REPLACE`, appelé au chargement ; le premier listener qui renvoie une table non nulle arrête la chaîne
  de remplacement pour cette table ;
- `MODIFY`, appelé ensuite sur un builder copié depuis la table originale ou remplacée ; tous les listeners
  peuvent ajouter/modifier des pools ;
- `ALL_LOADED`, appelé après `REPLACE` et `MODIFY`, avec le registre complet des tables finales ;
- **pas de `MODIFY_DROPS` dans cette version**. La demande de backport vers 1.21/1.21.1 est toujours suivie
  dans Fabric API. Cet événement existe dans des versions plus récentes, mais ne doit pas être utilisé ici.

`FabricLootTableBuilder.modifyPools` reconstruit les pools existants et permet aux mods de leur ajouter des
entrées, conditions ou fonctions. L'API ne fournit toutefois pas une provenance par entrée : `LootTableSource`
indique seulement si la table de départ vient de vanilla, d'un mod, d'un datapack ou d'un remplacement.

### Modifications à l'exécution et Mixins

Un mod peut aussi :

- modifier la liste générée par `LootTable.generateLoot` ;
- injecter dans `LootTable.supplyInventory` et changer directement l'inventaire d'un coffre ;
- intervenir dans un block entity, un véhicule à inventaire, la pêche ou un autre appelant ;
- utiliser un callback ou un Mixin propre sans toucher aux pools chargés.

Ces résultats ne sont pas des entrées statiques. Ils ne possèdent pas nécessairement de pool, de poids ou
de conditions sérialisables. Une observation en jeu peut prouver qu'un objet a été ajouté à l'exécution,
mais l'absence après quelques tirages ne prouve jamais qu'il est absent de la table.

### Better Enchanting (branche publique 1.21)

Le cas signalé est confirmé par son code public :

- `LootTableMixin` s'injecte dans `LootTable.supplyInventory`, remplace les livres enchantés au moment où
  les stacks sont placées, mémorise les essences produites puis les ajoute dans les cases libres en fin de
  remplissage ;
- une seconde injection agit sur `generateLoot(LootContext)` pour la pêche ;
- son `ModLootTableModifiers` utilise néanmoins `LootTableEvents.MODIFY` pour le troc Piglin.

Conséquences : les essences de coffres ne peuvent pas apparaître dans l'inspection statique des pools, car
elles n'y existent pas. Les ajouts réalisés par son callback Fabric, eux, sont présents dans la table chargée.
CLT ne doit donc pas inventer un pool pour les essences de coffre. Une couche d'observation à l'exécution
peut les présenter séparément comme « résultats dynamiques observés », sans poids statique éditable.

### Forge et NeoForge

Les Global Loot Modifiers sont appliqués après le tirage de la table. Ils reçoivent la liste de drops et le
contexte, puis leur résultat est transmis au modifier suivant. Ils sont ordonnés, cumulables et pilotés par
des codecs/JSON. Ils sont comparables à un post-traitement de drops, pas à des pools supplémentaires.
Cette comparaison confirme qu'un navigateur de tables doit séparer la structure chargée du résultat
post-traité.

## Fonctions d'enchantement vanilla 1.21.1

- `minecraft:enchant_randomly` choisit un enchantement parmi `options`, avec `only_compatible` ; il ne
  permet pas une probabilité indépendante par enchantement ni un poids par niveau.
- `minecraft:enchant_with_levels` reproduit le calcul de table d'enchantement à partir d'un coût et d'un
  ensemble `options` ; il ne fournit pas les poids de niveaux demandés par CLT.
- `minecraft:set_enchantments` applique des niveaux fournis, mais ne modélise pas seul une sélection
  pondérée indépendante.
- en 1.21, les enchantements sont dans un registre dynamique. Leur `supported_items`, `max_level`, poids et
  ensembles d'exclusion peuvent venir de vanilla, d'un mod ou d'un datapack.
- `Enchantment.canBeCombined` est l'autorité vanilla pour préserver les incompatibilités entre
  enchantements.

Le cahier des charges de CLT nécessite donc une petite fonction de loot propre au mod : pour chaque
enchantement configuré, elle teste le pourcentage global, choisit un niveau parmi les poids strictement
positifs et refuse toute combinaison incompatible. L'interface peut autoriser un objet non reconnu comme
supporté après avertissement, conformément à la demande, sans ignorer les incompatibilités entre
enchantements.

## Stratégie d'implémentation

1. Capturer la source pendant le chargement Fabric, puis utiliser le gestionnaire de registres complet du
   serveur lors du rechargement autoritatif déclenché après `SERVER_STARTED`.
2. Dans `ALL_LOADED`, sérialiser chaque `LootTable` finale avec `LootTable.CODEC` et `RegistryOps`. Ce
   snapshot inclut les injections `REPLACE`/`MODIFY` de tous les mods, quelle que soit leur représentation
   JSON d'origine.
3. Construire l'aperçu à partir de ce snapshot effectif, en conservant chaque pool, ses rolls, bonus rolls,
   conditions, fonctions, entrées imbriquées et JSON brut nécessaire à une sauvegarde sans perte.
4. Appliquer les surcharges CLT après la capture, sur les tables chargées, afin que le snapshot « original »
   ne contienne pas les propres ajouts de CLT. Une table non configurée reste strictement intacte.
5. Conserver le format 1.0.1 et le migrer vers une liste de pools. Les propriétés non prises en charge par
   l'interface restent préservées dans leur représentation brute.
6. Afficher les résultats ajoutés après génération dans une section dynamique séparée lorsqu'ils peuvent
   être observés de façon fiable. Ils ne seront jamais présentés avec un faux pool ou un faux poids.
7. Ajouter l'éditeur d'enchantements pondérés, alimenté par le registre dynamique serveur, et afficher sa
   configuration dans le tooltip des objets.

## Limites assumées

- Fabric 1.21.1 ne donne pas l'identité du mod responsable d'un listener. La provenance exacte d'une entrée
  injectée par callback ne peut pas être garantie ; CLT peut afficher la source de la table et l'espace de
  noms d'un objet, mais pas les présenter comme une preuve d'auteur.
- Un Mixin qui modifie directement un inventaire n'ajoute aucune structure statique éditable. CLT peut
  observer son résultat, mais ne peut pas reconstruire fidèlement son algorithme, ses probabilités ou ses
  conditions.
- Les observations runtime sont positives uniquement : elles montrent ce qui a été vu, jamais tout ce qui
  pourrait théoriquement apparaître.
- Des tests en jeu avec Better Enchanting restent requis pour valider le cas réel. L’observation de
  `supplyInventory` couvre les coffres et inventaires de véhicules qui utilisent cette méthode, mais pas son
  injection séparée dans la pêche.

## Sources principales

- Fabric docs, Loot Table Modifications: https://docs.fabricmc.net/develop/events/loot-tables
- Fabric API source, loot-api-v3 (version locale exacte `1.0.2+3f89f5a519`):
  `LootTableEvents`, `FabricLootTableBuilder`, `ReloadableRegistriesMixin`.
- Yarn 1.21.1 build 3: https://maven.fabricmc.net/docs/yarn-1.21.1%2Bbuild.3/
- Better Enchanting, branche 1.21:
  https://github.com/Akinesis/better-enchanting/blob/1.21/src/main/java/cutefox/betterenchanting/mixin/LootTableMixin.java
- Better Enchanting, modifiers Fabric:
  https://github.com/Akinesis/better-enchanting/blob/1.21/src/main/java/cutefox/betterenchanting/registry/ModLootTableModifiers.java
- Exemple open source d'ajout de pool avec Fabric, Mythic Upgrades:
  https://github.com/TriQue06/mythic-upgrades-multiloader/blob/main/fabric/src/main/java/net/trique/mythicupgrades/MythicUpgrades.java
- Forge Global Loot Modifiers: https://docs.minecraftforge.net/en/1.21.x/resources/server/glm/
- NeoForge Global Loot Modifiers:
  https://docs.neoforged.net/docs/1.21.1/resources/server/loottables/glm/
