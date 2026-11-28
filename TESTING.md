# Custom Loot Tables test plan

## Automatic acceptance

Run from this NeoForge 26.3 directory:

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '.gradle-user'
.\gradlew.bat clean assemble --no-daemon
```

The shared regression suite covers the loader-independent rules; the loader build verifies compilation, resources and the production JAR. It protects:

- configuration JSON round trips, normalization and legacy migration;
- separation of the Global Library and world libraries, All Worlds synchronization and safe imports;
- deep-copy isolation between editable drafts and saved configuration;
- rejection of duplicate, empty, invalid and oversized configurations;
- default-table previews, including items, tags, nested tables, conditions and count ranges;
- the single-drop guard for doors, beds and other two-block structures;
- stable, isolated world identifiers;
- compilation, resources and production JAR creation.

For a local client/server review, run `run-local-test.ps1`. It builds first, launches a dedicated
development server on port `25566` with `online-mode=false`, then launches the client. Development
accounts whose names match `Player` followed by digits are automatically promoted to operator by a
test-only source set. This helper is not present in the release JAR.

The workspace-level `test-all.ps1` runner adds metadata, translation, Mixin, security-contract,
website/issues-link and artifact checks for every port directory.

## Manual gameplay and interface review

Automatic tests cannot judge layout, readability or real player interaction. Before accepting a port,
perform every item below in both full-screen and a small bordered window.

### Menus and navigation

- Open from Mod Menu, the pause-menu logo and `/customloottables_solo`.
- Confirm the current-world editor cannot switch to another target when opened in a world.
- Check the target badge, world picker, Global Library, world library and default-table catalogue.
- From a world library, open Add from Global Library, add one table, then use Add all missing tables.
- In the Global Library, toggle a table between Library and All Worlds and verify the state label.
- Check every scrollbar, search field, clear button, tooltip and Back button.
- Verify blurred backgrounds are behind panels and text on every screen.
- Change GUI scale, open the editor, close it and confirm the exact previous scale is restored.
- Create an unsaved change and verify Save, Discard and Cancel behaviour.
- With Custom Recipe installed, confirm both pause-menu logos remain visible and clickable.
- Open Website and Issues from Mod Menu and verify the GitHub destinations.

### Loot gameplay

- Append a guaranteed diamond to a vanilla chest and confirm original loot is still present.
- Replace a chest table and confirm only configured drops can appear.
- Empty a table and confirm it produces no drops.
- Test rolls, weights and minimum/maximum quantities over several generated chests.
- Break a configured normal block and confirm its custom pool runs once.
- Break every half of a configured door, bed and tall plant; each structure must drop the custom loot once.
- Add a Global Library table in Library mode and confirm it affects no world by itself.
- Import it into one world and confirm no other world changes and no same-ID local table is overwritten.
- Mark another library table All Worlds and confirm every known local world receives a managed copy.
- Disable All Worlds and confirm managed copies disappear while manually imported copies remain.
- Save, leave the world, restart Minecraft and confirm the configuration persists.
- Import and export a configuration, then compare the restored tables and target assignments.

### Dedicated server

- Join with a non-operator and confirm `/customloottables_server` is unavailable.
- Join as an operator and confirm the server editor opens for the current server world only.
- Save a valid change and confirm it applies after the automatic reload.
- Cause a rejected save and confirm the editor stays open with the unsaved draft intact.
- Restart the server and confirm the saved loot behaviour remains active.

A port is accepted only when the automatic suite passes and this manual review is completed.

## Configuration safety acceptance (1.2.6)

The build runs disk-safety regressions for strict imports, missing/corrupt primary files, newer-format protection, transactional writes, recovery mirrors, retention limits and merges preserving current world data.

During manual review, check Import, Export and Recover backup at smaller GUI heights. Confirm and cancel full imports, then check staging until Save. Select and cancel native dialogs and confirm Minecraft regains focus.

## Opt-in 26.3 runtime regression

`gradlew runServer -PbasicValidation` runs the development-only `RuntimeLootValidation` subscriber. Use the isolated `build/runtime-validation` directory with EULA accepted, `server-port=0`, a flat plains world and the `clt-runtime` fixture datapack. Its loot tables are the version-adapted fixtures from Fabric 26.3 under `src/gametest/resources/data/customloottables_test/loot_table`. Pack format is 121. The run must print `CLT_RUNTIME_VALIDATION_PASS: 11 configured tables and restoration`, then stop. A successful Gradle exit alone does not prove the scenario passed.

The test seeds an isolated configuration, reloads eleven overrides, checks runtime drops including nested tables and preserved modifiers, clears the overrides, reloads again and checks every original table is restored. All validation classes are excluded from distributable JARs.

## Post-port behavioural audit (1.2.6)

The same regression now verifies that a legacy table with five rolls retains five rolls in its effective pool and exported datapack. Bulk-state, bulk-editing, map parsing and configuration-share/export tests use the reference behaviour contracts. The disk-safety tests remain part of every build.

`ModernExportParityTest` checks that changing the count of a modern entry preserves its unrelated smelting modifier in the exported datapack.

The workspace audit is recorded in `validation/results/functional-parity-audit.md` at the multi-version workspace root. Multiplayer permission interactions, native chooser cancellation/focus and every screen/GUI scale still require in-game review.

The export regressions also distinguish a sequence function from a sequence loot entry when converting to the 26.3 modifier schema.


## Pre-world mod-resource discovery (1.2.6)

The JUnit suite verifies arbitrary/deep loot-table IDs, native data-folder names, packaged archives, nested archives, virtual/exploded development roots, item tags, duplicate origins and recovery after a failed index. Separate tests verify that publication occurs on the client executor, cancellation rejects queued completions, the newest request wins and failures preserve the default catalogue.

The native client validation additionally verifies the real loader origins on the title screen, nested/tag/enchantment previews, bulk indexing and refresh of an already-created editor after disabling/re-enabling startup preload. `gradlew runClient -PresourceDiscoveryValidation` must print `CLT_DISCOVERY_CLIENT_PASS:` and exit successfully. It uses isolated settings/configuration in `build/discovery-validation`, asserts that no world/server is opened and opens the real editor. Run the final `gradlew build` without this flag; validation fixtures/classes are excluded from release JARs.

## Main-menu shortcut

Without Mod Menu, check the 20x20 logo button at `(width - 28, height - 40)`. With Custom Recipe also installed, Custom Loot Tables moves to `height - 64`, leaving a four-pixel gap above the recipe button. Clicking opens the local global editor with target selection unlocked; closing returns to the title screen. Resize the window and confirm both buttons remain clickable. With Mod Menu installed, this shortcut is absent and its existing configuration entry still opens the editor. Pause-menu placement remains `height - 28` alone or `height - 52` with Custom Recipe.
