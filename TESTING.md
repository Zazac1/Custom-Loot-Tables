# Custom Loot Tables test plan

## Automatic acceptance

Run from this version directory:

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '.gradle-user'
.\gradlew.bat clean build --no-daemon
```

Every build runs the Fabric Loader JUnit regression suite. It protects:

- configuration JSON round trips, normalization and legacy migration;
- transactional saves, recovery when the primary file is missing or corrupt, protection of newer
  configurations, unrelated files in backup history, and non-destructive backup merges;
- separation of the Global Library and world libraries, All Worlds synchronization and safe imports;
- deep-copy isolation between editable drafts and saved configuration;
- rejection of duplicate, empty, invalid and oversized configurations;
- default-table previews, including items, tags, nested tables, conditions and count ranges;
- the single-drop guard for doors, beds and other two-block structures;
- stable, isolated world identifiers;
- compilation, resources and production JAR creation.

The build also runs `runGameTest` on a real Minecraft server. It exercises eleven loot tables,
including conditions, quantities, disabled and empty entries, preserved functions, enchantments
and nested tables, then checks restoration after a reset and reload.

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
- At smaller GUI heights, confirm the Import, Export and Recover backup controls stay visible.
- Select and cancel native import/export dialogs; confirm focus returns to Minecraft and the editor remains usable.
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

## Post-port behavioural audit (1.2.6)

The same regression now verifies that a legacy table with five rolls retains five rolls in its effective pool and exported datapack. Bulk-state, bulk-editing, map parsing and configuration-share/export tests use the reference behaviour contracts. The disk-safety tests remain part of every build.

The workspace audit is recorded in `validation/results/functional-parity-audit.md` at the multi-version workspace root. Multiplayer permission interactions, native chooser cancellation/focus and every screen/GUI scale still require in-game review.

The export regressions also distinguish a sequence function from a sequence loot entry when converting to the 26.3 modifier schema.

## Main-menu shortcut

Without Mod Menu, check the 20x20 logo button at `(width - 28, height - 40)`. With Custom Recipe also installed, Custom Loot Tables moves to `height - 64`, leaving a four-pixel gap above the recipe button. Clicking opens the local global editor with target selection unlocked; closing returns to the title screen. Resize the window and confirm both buttons remain clickable. With Mod Menu installed, this shortcut is absent and its existing configuration entry still opens the editor. Pause-menu placement remains `height - 28` alone or `height - 52` with Custom Recipe.
