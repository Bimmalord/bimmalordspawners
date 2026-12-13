# BimmalordSpawners 26.4.1

All changes and improvements included in this consolidated release are listed below.

- Fixed OP update-status chat notifications when the installed plugin version is newer than the latest published GitHub Release. The check now completes and reports both versions instead of silently skipping the chat message.
- Updated the no-newer-release message to clearly show the installed version and latest published release version.

- OPs now receive a private chat status showing the installed and latest GitHub release versions, both when an update is available and when the plugin is up to date.

## Player-head spawner display

- The purchased-spawner summary on the player-info head now shows only the gradient `Iron Golem Spawner` name and purchased count.
- Removed the `Unupgraded` tier suffix from that player-head summary; the actual spawner item still retains its tier status.
- Replaced `{type}`/`{TYPE}` placeholders with the configured entity's readable name when rendering the player-head summary.

## Resource-pack hash startup fix

- Fixed `prepareBundledResourcePack()` deleting `BimmalordSpawners-RP.zip` immediately after extracting it.
- The cleanup now removes only obsolete legacy filenames and preserves the current bundled resource pack.
- The plugin can now open the extracted ZIP and calculate its SHA-1 hash, preventing the startup error `Could not calculate the bundled resource-pack hash`.
- Included the resource-pack startup fix in the consolidated release and kept it discoverable through GitHub Releases.

## GitHub release update endpoint

- Preconfigured `update-check.latest-version-url` to `https://api.github.com/repos/Bimmalord/bimmalordspawners/releases/latest`.
- Fresh installations use this endpoint automatically. Existing configurations with a missing or blank URL are populated on startup.
- The updater reads `tag_name` from the latest published GitHub Release; publish each stable version with a matching numeric tag.

## Release and package naming

- Set the Bukkit/Paper plugin metadata to the consolidated release version.
- Set the Gradle project version to match `plugin.yml`, which supplies the installed version to the update checker.
- Set the generated JAR filename to `BimmalordSpawners-26.4.1.jar`.

- Renamed the distributable source archive and project directory to the `BimmalordSpawners` naming convention.
- Configured Gradle to generate the plugin JAR as `BimmalordSpawners-26.4.1.jar`.
- Updated the Gradle project name, Windows build script, README and integration API instructions.
- Aligned the internal plugin version in `plugin.yml` and Gradle with the source archive, project directory and generated JAR filename.

## Java source naming cleanup

- Renamed the main Java class from `BimmalordSpawnerStacker` to `BimmalordSpawners`.
- Moved the Java package from `nl.bimmalord.spawnerstacker` to `nl.bimmalord.spawners` throughout the source, API, integrations and plugin descriptor.
- Updated `plugin.yml` main-class path and Gradle JAR metadata to match the new name.
- Kept the original persistent-data namespace and legacy data-folder name solely for backward compatibility with existing managed spawner items, golem tags and saved server data.

## Console update-check results

- The update check now logs the installed version when it starts.
- When a newer version is found, the console shows both the installed and available versions.
- When the installed version matches the latest version, the console explicitly reports that the plugin is up to date and shows both versions.
- If the version URL is not configured or the check fails, the console clearly reports that the latest version could not be verified instead of claiming the plugin is up to date.

## Added branded prefix to update notifications

- Updated the OP-only update notification message to include the configured Bimmalord Spawners prefix with its blue-to-cyan gradient and dark-gray bold brackets.
- Updated both the bundled config.yml message template and the Java fallback default.

## Update notification message formatting

- Adjusted the configurable update notice so the word `Available:` uses Minecraft gray (`&7`), matching the requested chat formatting.
- Updated both the bundled `config.yml` template and the Java fallback default.

## OP-only plugin update notifications

- Added an asynchronous startup check against a configurable version endpoint.
- OPs are privately notified when a newer version is available; the message includes the installed and available version numbers.
- OPs who join after the check also receive the notice, at most once per player during that server session.
- Supports a plain-text version response and the GitHub latest-release API `tag_name` field.
- The update message is configurable in `config.yml`; the current project build supplies its GitHub Releases endpoint as the default.

## Personal first-join welcome message

- The public welcome message is now sent privately to the player who joins, not broadcast to the server.
- Each player's UUID is stored in `announcement-data.yml`, so that player receives the welcome only once, including after server restarts.
- Players who are already online when the plugin is enabled are welcomed individually if they have not received it yet.
- The OP-only thank-you message remains server-wide one-time and is sent only to online operators.
- The old global `first-public-message-sent` setting is removed; `first-op-message-sent` remains managed automatically in `config.yml`.

## Corrected first-load announcement defaults

- Set `announcements.first-public-message-sent` and `announcements.first-op-message-sent` to `false` in the bundled config and in missing-key defaults, so both announcements can be delivered once on a fresh installation. The plugin changes each flag to `true` after successful delivery. Existing saved values are preserved and must be changed to `false` manually when upgrading if they are currently `true`.

## Updated first-load announcement defaults

- Updated the OP message to: `Thank you for downloading and using Bimmalord Spawners`.
- Updated the public message with the `{player}` placeholder, the spawner-management information and `/bimmalordspawners info` command.
- Changed ordinary message formatting to Minecraft legacy color codes (`&7`, `&#FFA500&l`, and `&e`); retained the blue-to-cyan MiniMessage gradient for the plugin name.
- Set both `first-public-message-sent` and `first-op-message-sent` to `true` in the bundled config and in missing-key defaults. This marks both announcements as already sent; set either value to `false` to trigger that message once.

## Configurable first-load chat announcements

- Moved the first-load announcement prefix, OP-only message and public message into `config.yml` under `announcements`.
- The prefix and both message templates can be edited with MiniMessage tags and legacy `&` color codes without rebuilding the plugin.
- The public message continues to support `{player}`, styled orange and bold by default.
- Existing installations automatically receive the three new default settings without overwriting existing customized values or the persisted one-time delivery flags.

## First-load announcement prefix update

- Replaced the prefix used by both first-load announcements with the exact requested framed prefix: `&8&l[<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>&8&l]`.
- The announcement body text remains gray and is not made bold by the prefix; the public `{player}` placeholder remains orange and bold, and the plugin name remains in the blue-to-cyan gradient.
- Only the two first-load announcements use this special prefix; the plugin's normal message prefix is unchanged.

## First-load chat announcements

- Added a one-time public welcome announcement with the joining player's name and the requested Bimmalord Spawners gradient.
- Added a separate one-time thank-you announcement that is delivered only to online operators; if no operator is online during the first startup, it remains pending until an operator joins.
- Both announcements are tracked independently in `config.yml` and do not repeat after a server restart.

## First-load announcement prefix and final styling

- Added the configured Bimmalord Spawners chat prefix to both first-load announcements.
- Kept the announcement body text gray, the plugin name in its original blue-to-cyan gradient, and the public `{player}` placeholder orange and bold.
- Both messages remain English and independently one-time.

## First-load announcement language and styling

- Changed both first-load chat announcements to English.
- Styled all ordinary announcement text gray while preserving the `#2E3192` → `#1BFFFF` Bimmalord Spawners gradient.
- Styled the `{player}` placeholder in the public announcement orange (`#FFA500`) and bold.
- Kept the OP-only and public announcements independently tracked and one-time.

## Sell success notification and formatting

- Updated the English and Dutch sell-success messages with the branded gradient header, framed sold-item summary, per-tier breakdown and bold total-received footer.
- Updated Sell GUI tier rows and multiline sell-success chat messages.
- The notification omits the global plugin prefix because the branded title is included directly in the message.
- Existing previous bundled default messages migrate to the new layout while customized server translations remain unchanged.

## Upgrade GUI migration marker standardization

- Standardized the one-time upgrade GUI migration marker as `gui/.upgrade-gui-migrated` throughout the plugin.
- Existing migrated GUI layouts are detected from their resulting files before migration runs, so user configurations are not recopied or overwritten and no version-specific marker name is needed.

## BUILTIN Fire Opal GUI icon clarification

- Confirmed the shared GUI icon builder accepts all 11 built-in Fire Opal IDs through `provider: BUILTIN` and `item-id`, across YAML-backed GUI items.
- Added direct examples to the tier-upgrades and interval-upgrades GUI configs so custom Fire Opal icons can be selected without changing the existing managed-drop behavior.
- Clarified that the managed-drop BUILTIN provider still defaults to the Fire Opal Gem; other built-in Fire Opal items can be selected as GUI icons independently.

## Nexo and ItemsAdder integration expansion

- GUI `provider: BUILTIN` now supports every plugin-owned Fire Opal icon (gem, block, tools and armor), with a safe material fallback for unknown IDs.
- The interval-tier GUI now mirrors each tier item from `spawner-drops/irongolem.yml` by default, including Nexo and ItemsAdder items; optional per-tier GUI icons override it.
- Provider documentation now lists `BUILTIN` alongside `VANILLA`, `NEXO` and `ITEMSADDER`.
- GUI icons now support per-item `provider: NEXO` or `provider: ITEMSADDER` with an `item-id`, while keeping configured names, lore, placeholders and click actions. Vanilla material is used as a fallback if a custom item is unavailable.
- Custom Nexo and ItemsAdder inventory items can be priced by exact provider ID in `sell.prices`; items matching configured spawner-drop tiers are included in the corresponding tier breakdown.
- The existing optional integrations remain reflection-based; Nexo and ItemsAdder are not compile-time dependencies.

## Hologram {spawner} gradient correction

- Placed-spawner holograms now use the exact configured spawner-name component from the active tier display, including the complete Iron Golem Spawner gradient as one continuous component.
- Inventory spawner names and the `{spawner}` message placeholder use that same configured component; the tier suffix remains separate and keeps its configured color.
- Earlier Paper Adventure rendering, TextDisplay hologram, Fire Opal tier and spawned-golem fixes are retained.

## Paper gradient consistency correction

- Spawner item display names now use Paper's native Adventure component setter when available, matching the placed-spawner TextDisplay component path.
- Reflection uses the public Bukkit API interfaces for both item and TextDisplay component setters, avoiding reliance on concrete CraftBukkit implementation classes.
- Spigot retains the legacy RGB serialization fallback; tier colors, stack counts, and Fire Opal behavior are unchanged.

## Fire Opal spawned-golem name correction

- Spawned Iron Golems now use Paper's Adventure component custom-name API when it is available, avoiding truncation caused by expanding two RGB gradients into a long legacy string.
- On Spigot, the complete Fire Opal tier gradient is retained; only the mob-name gradient is simplified when the legacy custom name would exceed the entity-name length limit.
- Golem stack counts and spawner stack data are unchanged.

## Fire Opal mob-name correction

- Spawned Iron Golems now build their tier suffix from the same component used by the inventory item and placed-spawner hologram, preserving the Fire Opal gradient.
- Existing English and Dutch language files are supplemented with missing `tiers`, `tier-display` and `labels` defaults (including Fire Opal tier 6) without overwriting server customizations.

## Hologram correction

- Replaced ArmorStand nameplate holograms with TextDisplay so the complete formatted name and tier suffix are not truncated by long RGB-gradient legacy strings.
- Kept the stack-count prefix and reused the same spawner-name and tier components as inventory items.
- Automatically removes old marked ArmorStand holograms when refreshing them.

## GUI title and presentation refinements

- Updated the default titles in `shop.yml`, `sell.yml`, `upgrades.yml`, `interval-upgrades.yml`, `settings.yml`, `spawner-details.yml` and `spawner-types.yml` to the requested text and gradients.
- Centered the `spawner-types.yml` title to match the main shop menu.
- Refined the three title gradients in `interval-upgrades.yml` for the interval overview, spawner-stack tier page and interval-upgrade tier page.

## Resource-pack and GUI provider configuration

- Documented that `resource-pack.url` should point to a direct HTTP(S) download of the resource-pack ZIP; a port is included only when the hosting URL requires one.
- Added the global `gui-item-provider` setting with `VANILLA`, `BUILTIN`, `NEXO` and `ITEMSADDER` choices. The global default remains `VANILLA`; individual GUI items and spawner-drop tiers can still select their own provider.

## Placed-spawner hologram display fix

- Fixed the placed-spawner hologram display: it now uses one shorter line (`1x Iron Golem (Unupgraded)`) so the tier suffix remains visible instead of being clipped after “Spawner”.
- The hologram reuses the same colored tier suffix component as the inventory item name for Unupgraded and all upgraded tiers.
- Inventory formatting and stack-size lore are unchanged.

- Unified inventory, lore, purchase and hologram tier suffixes; tier colors now come from the language configuration.
- Changed the placed-spawner hologram to three short lines to prevent the spawner name from being clipped.
- Kept tier `-1` as an internal value only; players see `Unupgraded`.

- Reworked placed-spawner holograms into two centered lines. The second line reuses the exact same tier component as the inventory item name/lore, so the base spawner shows only the colored `Unupgraded` label (never the internal `-1`) and upgraded spawners show their matching tier label.

- Fixed Spigot compilation for managed Iron Golem spawning by using the Bukkit `World.spawn` overload with an explicit `randomizeData` argument and the `CUSTOM` spawn reason.
- Replaced the Paper-specific `getPluginMeta()` call in the PlaceholderAPI expansion with Bukkit's cross-platform `getDescription().getVersion()` method.
- These fixes keep the source compatible with the shared Bukkit/Spigot API used by Spigot, Paper and Purpur.

- Added Spigot compatibility by compiling against the official Spigot API 26.3 snapshot instead of the Paper API.
- Removed Paper-only Component overloads from Bukkit boundaries. Rich MiniMessage text is serialized to legacy Bukkit strings for chat, inventory titles, item names/lore and entity custom names, preserving RGB formatting where supported.
- Bundled the MiniMessage and legacy serializer runtime dependencies in the plugin JAR so Spigot servers can load the text formatting code without Paper-provided Adventure APIs.
- Added Purpur as a supported target platform through its Bukkit/Spigot API compatibility. No Purpur-specific API or separate Purpur build is required. Purpur runtime testing on the exact target server build is still recommended; this release has not been runtime-tested on Purpur. Folia and mod-loader support are not claimed.

- Updated GUI icons and slot positions across the shop, spawner, upgrade, settings, details, interval and tier-upgrade menus.
- The interval-upgrade GUI is loaded from `gui/interval-upgrades.yml`; the separate `interval-upgrades.yml` in the plugin data folder continues to contain gameplay upgrade values.
- The interval Back button uses slot 53 with `ARROW`; the next interval level uses `LIME_DYE`.
- Sell Drops uses an emerald summary item, Confirm in slot 29 with `LIME_STAINED_GLASS_PANE`, and Cancel in slot 33 with `RED_STAINED_GLASS_PANE`.
- The sale preview checks the player's inventory for configured sellable drops. The inventory is checked again when the sale is confirmed.
- Settings uses `IRON_DOOR` for Back and `NETHER_STAR` for Save. The requested materials for Spawner Details, Spawner Types, Spawners and Tier Upgrades are included.
- The Upgrades overview title is now `<gradient:#000000:#ba1145:#64a554><bold>Iron Golem Upgrades</bold></gradient>`. Existing installations migrate from the previous bundled default title; custom titles are preserved.
- The Spawner Types title, Iron Golem Spawner item name and Spawners overview title already matched the exact values requested and therefore did not need changes.
- Notifications and Compact GUI were checked in the existing code: the settings can be toggled, saved and applied.
- Existing GUI configurations are migrated where applicable, so new default icons and slot positions are applied to existing installations without unnecessarily overwriting customized settings.
- GUI configuration and Java source code were updated. A full Gradle build and runtime tests on Spigot, Paper and Purpur still need to be run.
- Aligned the internal Gradle and `plugin.yml` plugin version to `26.4.1`, matching the generated JAR and ZIP filenames.
- Updated the root and source-project README files and synchronized the English changelog into `plugin-source/CHANGELOG.md`.
- Updated `resource-pack/pack.mcmeta` to declare compatibility from resource-pack format 34 (Minecraft Java 1.21.0) through the maximum positive 32-bit integer. Legacy metadata fields are included for 1.21.0–1.21.8, while `min_format`/`max_format` cover 1.21.9 and newer. This is a metadata range only; future breaking asset-format changes can still require pack updates.

- The latest approved Sell Drops image is displayed as a single bitmap-font glyph measuring 176 × 126 pixels.
- The glyph covers the full upper chest GUI, including the title bar and all six inventory rows, using negative horizontal spacing of 8 pixels.
- The image retains its original colors; the central information panel is dark and opaque so slot lines do not show through.
- Sellable item stacks, quantities and the total price continue to be placed dynamically by the plugin.
- Confirm and Cancel are connected to the inventory slots beneath the drawn buttons.
- Sale calculations and command registration were not changed.
- JSON, YAML and ZIP contents were statically validated; the Gradle build and Paper 26.3 runtime test still need to be performed.

- Sell Drops uses a bitmap-font image in the inventory title, built from eight narrow glyph strips.
- The panel fills the entire upper 9×6 inventory area; the previous method using one large item model is not used.
- The transparent display area dynamically shows sellable item stacks from the player's inventory.
- The summary card displays the current number of sellable drops and the calculated total price.
- The drawn Confirm and Cancel buttons are connected to multiple inventory slots beneath the button images.
- Outdated Iron Golem text in the confirmation lore was replaced with generic text about configured drops.
- Plugin and resource-pack filenames were updated to the BimmalordSpawners and BimmalordSpawners-RP naming conventions.
- The layout was statically checked; a Paper 26.3 runtime test and Gradle build still need to be run on the server/test machine.

- Removed old GUI images from the Bimmalord and Minecraft resource-pack assets.
- Removed old `gui_*` item models, GUI font files and related textures.
- Removed references to old GUI image models and decorative layouts from Java code and GUI YAML files.
- Existing server GUI configurations are cleaned up when loaded; menu actions, slots, names and lore are retained.
- All GUIs temporarily return to normal Minecraft items and standard inventory backgrounds, ready for the new layouts.

- Main menu: restored the original blue/cyan gradient title `Bimmalord Spawners` (`#2E3192` → `#1BFFFF`) without the old `| Hoofdmenu` addition.
- Existing installations migrate only known default titles from previous versions; custom menu titles are retained.
- Spawner Info: changed the Back button text from white to red (`&c&lBack`).
- Spawner Shop: the inner area now uses a dedicated dark metal/slate panel with subtle edge details, matching the gold outer border.
- Added a new resource-pack texture and item models for the Spawner Shop panel.
- Existing Spawner Shop configurations receive the new panel only when they do not already have a custom inner background.
- Existing spawner items, price display, slot positions and buy/Back click functionality remain unchanged.

Validation: YAML/JSON structure, asset references and ZIP integrity checked. The full Gradle/Paper build and in-game test were not performed.

Based on the original the original source baseline source files provided by the user.

GUI
- All default GUI titles, button names, button descriptions and status texts are processed through the same translation function.
- Manually constructed interval-tier buttons and tier-upgrade buttons are now translated as well.
- Tier material names use the active language.
- The existing gold-gradient style of GUI titles is retained, including in Java fallbacks.
- The six actions in the main menu are arranged in two centered rows with even spacing.
- Existing, unmodified main-menu slot positions are migrated on load; manually customized positions are retained.

BUILD
- The Windows build batch uses CALL so the script continues after Gradle finishes.
- Gradle uses the available Java 27 toolchain.
- The plugin is still compiled with Java 25 release compatibility for Paper 26.3.

Note: this archive contains source code and a resource pack, not a precompiled JAR.

TRANSLATIONS
- The Dutch button name "Spawner hologrammen" now contains a visible space.
- The Dutch button name "Server instellingen" now contains a visible space.
- The English sell-success text now includes the additional color code `&7` before "for".
- The Dutch sell-success text was aligned with this using `&7` before "verkocht voor".

OTHER
- Plugin version updated to the earlier development version.
- Resource pack and textures are unchanged and remain unchanged in this archive.

- Sell GUI: Confirm Sale moved one inventory slot up to slot 29.
- Sell GUI: Cancel moved one inventory slot up to slot 33.
- Main menu: Close moved to the bottom center (slot 49).
- Existing default positions are updated automatically; customized positions are retained.
- The resource pack and other GUI components are unchanged.

- Updated the SPAWNINTERVAL TIERS GUI title with the requested teal/green gradient.
- Changed the main-menu title to Spawner Shop with the requested gradient.
- Changed the spawner overview title to the purple/orange gradient.
- Changed the Upgrades title to Iron Golem Upgrades with the requested gradient.
- Rotated main-menu buttons: Shop 15→11, Manage Spawners 11→13, Upgrades 13→15.
- Existing default positions in saved `shop.yml` files are updated automatically; customized positions are retained.
- Sell Summary: item-count text changed to purple and payout text to green.
- Sell buttons, other GUI settings and resource-pack files were unchanged.

## Original plugin and resource-pack baseline

The original BimmalordSpawners development baseline

- Added the initial plugin version label for the Paper API target.
- The existing Bimmalord resource pack is bundled into the plugin JAR during the build.
- The plugin can automatically offer the bundled resource pack when a player joins, including a calculated SHA-1 hash.
- Resource-pack sending remains disabled by default until a public HTTP(S) download URL is set in `config.yml`.
- The six GUI images provided were added as reference assets for the next GUI development step.
- Existing spawner, economy, upgrade and API files were retained.

Note: this build establishes plugin-owned resource-pack distribution and the new version baseline. The six full GUI images have not yet been implemented as pixel-identical inventory GUIs; this requires a separate GUI-rendering step.

- Gradle: replaced outdated Kotlin DSL delegated task registration with explicit `tasks.register<Zip>(...)`.
- The resource pack continues to be bundled into the plugin JAR by Bimmalord through `resourcePackZip`.
- GUI reference images and existing GUI configurations were retained as the basis for further one-to-one GUI work.

Note: this source update has not yet been compiled into a plugin JAR or tested on a Paper server.

GUI work:
- Arranged the main menu according to the reference: Manage Spawners, Upgrades, Shop, Sell, Settings and Close.
- Added a new upgrade-category page with working routes to Tier Upgrades and Spawn Interval Upgrades.
- Stack Upgrade is shown as unavailable; the underlying stack-capacity upgrade did not yet exist in this plugin baseline.
- Spawner-list items are now clickable and open a Spawner Info page.
- Spawner Info displays the tier, current spawn-interval range, stack count and configured base price.
- The Upgrade button in Spawner Info opens the existing tier-upgrade page for that specific spawner.
- Back buttons and settings/sell buttons were moved to the new positions.
- Existing GUI configurations are migrated where possible without overwriting customized slot choices.

Gradle/resource pack:
- Explicit `tasks.register<Zip>(...)` registration remains in use; the delegated `by registering(...)` syntax mentioned in the report is no longer present.
- The resource pack continues to be bundled into the Bimmalord Spawners JAR.
- The project build configuration was updated as part of the development history.

Known limitations:
- The full images are design references; Paper inventory GUIs cannot reproduce the same free-form screen composition as the mockups exactly.
- The current selling feature sells configured items from the player's inventory, not placed spawners.
- The shop configuration contains only the currently configured spawner option by default; the ten different shop options shown in the mockup are not all defined in the plugin logic.
- Stack-capacity upgrades and currency, notification and compact-GUI settings were not yet functional features.
- This source code was not compiled locally or tested on Paper: the available environment had Java 21 and no Gradle installation, while the project requires Java 27 and Paper 26.3.

Changes:
- Settings now uses temporary values for each open GUI.
- The green check button saves changes and only then applies holograms.
- The red cross/Back button closes Settings without saving changes.
- The player head with the player's name and Vault balance was restored to the main menu (slot configurable through `gui/shop.yml`).
- The player head uses the same data-building logic as the existing spawner overview and upgrade GUIs, including purchased spawner statistics where the helper provides them.

Test status:
- Source code and configuration were reviewed.
- YAML files are validated separately below.
- No Gradle/Paper build was run in that environment; therefore no JAR was produced and no runtime test is claimed.

New in 26.3.5:
- Stack Upgrade is now functional and can be purchased per player.
- Each purchase increases the maximum capacity of the player's spawner stacks by the configured amount.
- Stack Upgrade levels are saved in `stack-upgrades.yml` and persist after a restart.
- The price increases per level using the configured multiplier.
- The upgrade page displays the current capacity, next capacity and purchase price.
- Existing `gui/upgrade-categories.yml` files containing the old message that Stack Upgrade was unavailable are updated automatically.
- Spawner items, placed spawner stacks, the give/take flow and the public API use the capacity of the relevant owner where that context is available.

New `config.yml` settings:
- `stack-upgrades.enabled: true`
- `stack-upgrades.increase-per-level: 16`
- `stack-upgrades.maximum-stack: 256`
- `stack-upgrades.base-price: 125000.0`
- `stack-upgrades.price-multiplier: 2.5`

Storage:
- `stack-upgrades.yml` is created automatically in the plugin data folder.
- Data is stored under `players.<uuid>.level`.

Test status:
- YAML/JSON structure and source code are statically checked.
- No Paper runtime test or JAR build was performed in that environment; the required Java/Gradle toolchain was unavailable.

- Built the Settings GUI around the four settings shown in the supplied image: Language, Currency, Notifications and Compact GUI.
- Settings remain temporary until Save/check is clicked.
- Back/cross leaves Settings without saving the temporary changes.
- Language selection switches plugin translations between Dutch and English.
- Currency selection changes only the displayed currency symbol and number format; no conversion is performed.
- Notifications toggles purchase, sale, merge and upgrade confirmations. Error messages remain visible.
- Compact GUI shortens static explanatory lore while keeping dynamic price and status information complete.
- Added new settings icons and left/right arrows from the Settings reference to the bundled resource pack.
- Added migration for existing `gui/settings.yml` files to the new four-row layout.
- Added migration for existing `gui/shop.yml` files: missing player-head settings are added and old 27-slot main menus are expanded to 54 slots.
- Existing custom player-head slot/name/lore settings are retained when already present.

Validation:
- YAML files parsed.
- JSON models and item definitions parsed.
- Resource-pack texture references checked.
- ZIP integrity checked.
- No Paper runtime test or full Java/Gradle build was performed.

Sell page based on the supplied Sell reference:
- The Sell button in the main menu now opens a spawner-sale page instead of inventory item selling.
- The page counts all owned, plugin-managed spawner units in placed stacks and in the player's inventory.
- The preview displays the number of spawners and the total payout.
- Confirm removes only spawners belonging to the player; Cancel returns to the main menu.
- If an economy payout fails, removed inventory items and placed spawners are restored.
- The sale price per individual spawner is configurable through `sell.spawner-price` (default `125000.0`).
- The existing `/bimmalordspawners sell` command remains the separate sale of resources defined in `sell.prices`.
- The new sale page follows the selected English/Dutch language.
- Missing new messages are appended to existing EN/NL language files without overwriting custom translations.
- Old default Sell GUI and main-menu text is migrated; customized text and button positions are retained.

Configuration:
- `sell.spawners-enabled` enables/disables spawner sales through the GUI.
- `sell.spawner-price` sets the amount paid per individual spawner.
- `sell.enabled` remains the general selling switch.

Validation:
- YAML files parsed.
- JSON files and texture references checked.
- New source code checked for Java syntax; full compilation was not available in that environment.
- ZIP integrity checked.
- No Paper runtime test was performed.

This is a source-code archive without a built plugin JAR. A full build requires the JDK 27 and Gradle 9.9.3 versions configured by the project.

Changes:
- The bundled resource pack is now named `BimmalordSpawnersRP`.
- The ZIP inside the plugin JAR is named `BimmalordSpawnersRP.zip`.
- On startup, this name is also used for the extracted copy in the plugin folder.
- The `pack.mcmeta` description was changed to `BimmalordSpawnersRP`.
- Documentation and configuration comments were updated.

Note: the resource-pack download must also be available as `BimmalordSpawnersRP.zip` at the configured URL. The Java/Paper build was not run in that environment.

- Restored the Sell page to selling configured drops/items from the inventory.
- Disabled spawner selling through the Sell GUI; the existing `/sell` item-sale flow remains the supported method.
- Cleaned up Compact GUI lore display so descriptive lore is shortened.
- Moved main-menu buttons: Shop to slot 11, Manage Spawners to slot 13, Upgrades to slot 15.
- Moved Close Menu to slot 49 (bottom center).
- Added migration for existing `gui/shop.yml` and `gui/sell.yml` files on servers.

Validation: source files and YAML/JSON structure checked; no Java/Paper build was run.

- `gui/upgrades.yml` is now the configuration file for the visible Upgrades overview.
- The separate tier-selection screen now uses `gui/tier-upgrades.yml`.
- Added migration for existing servers: the old `gui/upgrades.yml` is preserved as `gui/tier-upgrades.yml`.
- Existing settings from `gui/upgrade-categories.yml` are transferred to `gui/upgrades.yml` and the old file is kept as a `.legacy` backup.
- New installations automatically receive both GUI files from the plugin resources.

Validation: YAML and JSON files checked and ZIP integrity checked. No Java/Paper build was run.

GUI changes
- Settings: moved Save three slots left (slot 48) and Back three slots right (slot 50).
- Sell Drops: moved Confirm one slot right (slot 30) and Cancel one slot left (slot 32).
- Upgrades: the three categories are now neatly placed beside each other in one centered row (slots 20, 22 and 24).
- Upgrades: the Back button now uses the same `gui_cancel` model and style as the other Back buttons.
- Interval upgrades: the tier page now uses the same gold title style; all three interval pages use the same Paper/`gui_cancel` Back button style.
- Spawner Shop: Back to Main Shop now uses the same `gui_exit_door` texture as the main-menu exit.

Migration
- Existing `gui/settings.yml`, `gui/sell.yml`, `gui/upgrades.yml`, `gui/interval-upgrades.yml` and `gui/spawner-types.yml` files are changed only where the old default values are recognized. Customized positions and models are preserved as much as possible.

Validation
- YAML and JSON configurations checked; ZIP integrity is checked when the archive is created.
- Java/Paper build and in-game tests were not performed.

GUI changes
- Spawn Interval Tiers now uses the same frame structure as the other GUI pages: corners, top/bottom borders and side borders. This also applies to the stack and interval-level pages.
- The Back button on Spawn Interval Tiers now returns to the Upgrades overview instead of the main menu.
- The Back button on the Upgrades overview now uses the same `gui_exit_door` texture as `gui/spawners.yml`.
- The Back/cross button in Settings uses the same `gui_exit_door` texture; the configured button text and lore are retained.
- The main-menu title once again uses the blue/cyan gradient also used in the Bimmalord Spawners prefix.

Resource pack
- The bundled resource pack is now named `BimmalordSpawners-RP.zip`.
- The `pack.mcmeta` description was updated accordingly.
- On startup, the new pack name is used for extraction and an old automatically generated `BimmalordSpawnersRP.zip` is cleaned up from the plugin folder.
- Update the external download URL in `config.yml` to the new filename if necessary.

Migration
- Known default `gui_cancel` models for the Back buttons in Upgrades and Settings are migrated to `gui_exit_door`. Other configured text is retained.
- The known gold default title of the main menu is migrated to the blue/cyan gradient. Manually customized titles are retained.
- The default text of the Spawn Interval Tiers Back button is updated to match its new destination.

Validation
- YAML/JSON structure and ZIP integrity checked.
- Java/Paper build and in-game tests were not performed.

Changes:
- The Back/Close button in `gui/tier-upgrades.yml` now opens the Upgrades overview (`gui/upgrades.yml`).
- Cleaned up the Close button text by removing the invisible/private-use prefix.
- Slot 49 in the tier-upgrade screen now uses the `information_book` model from the resource pack.
- Slot 4 now uses the `interval_clock` model from the resource pack.
- The main-menu title no longer displays `&8| &6Hoofdmenu`. Existing default titles are migrated automatically; custom titles are retained.
- The Back button in `gui/upgrades.yml` uses the same name and lore as the Back button in `gui/spawners.yml`.
- The bundled resource pack is now named `Bimmalord-ResourcePack-Plugins.zip`. Old generated resource-pack files are cleaned up after the new pack is extracted.

Validation:
- YAML and JSON configurations checked.
- Resource-pack model files and ZIP integrity checked.
- Java/Paper build and in-game tests were not performed.

Changes:
- The title in `gui/shop.yml` was changed to the requested teal/green gradient title "Spawner Shop". The title is center-aligned.
- The default player head in the main menu now processes Vault Chat prefixes and suffixes through both the world-aware and OfflinePlayer Vault Chat APIs.
- If Vault Chat does not provide a prefix or suffix, the plugin tries PlaceholderAPI with the Vault and LuckPerms prefix/suffix placeholders.
- Legacy section-sign colors (`§`) in prefixes and suffixes are now processed correctly as well.
- The red Settings Back button is now named "Back to Main Shop"; its existing red color is retained and the Dutch translation is applied.
- Currency display now uses the requested format: `&2&l$ &8&l(&e&lUSD&8&l)`. The display-currency text uses a comma instead of a semicolon.
- The Notifications status uses green for On and dark red for Off; the status line displays colored on/off text.
- The Compact GUI status uses green for On and dark red for Off; its status line is colored as well.
- The Language value paper now uses color code `&3`.
- Changes were also applied to Dutch GUI translations and existing default settings are migrated automatically. Customized server text is retained.

Validation:
- YAML/JSON configurations and ZIP integrity checked.
- Resource-pack file remains `Bimmalord-ResourcePack-Plugins.zip`.
- Java/Paper build and in-game tests were not performed.

- Spawner Info: the Back button now uses the cancel texture from the resource pack.
- Spawner Info: Iron Golem Spawner now has the requested purple/white gradient; stack and price colors were updated.
- Interval Upgrades: Spawn Interval Level uses green for the current level and yellow for the maximum.
- Sell Drops: text updated to Iron Golem drops, Sellable drops and Total Price.
- Sell success: the sale amount is green in both English and Dutch.
- Upgrades: stack capacity and upgrade price use the requested colors.
- Resource-pack ZIP name: `BimmalordSpawners-RP.zip`.
- Spawner-sale functionality and related messages were retained.

- Settings: Notifications status now uses bold On/Off text (`&2&lOn` / `&4&lOff`).
- Settings: Compact GUI uses the same bold On/Off text.
- Settings: the gear item in slot 4 now displays `&f&lSettings`.
- Dutch: Settings becomes Instellingen, On becomes Aan and Off becomes Uit; color and bold formatting are retained.
- Migration: existing default settings with an empty or old default header name are updated; custom names are retained.

- Cleaned up the source-code archive: removed separate version README files and review notes.
- Consolidated historical change logs into this single file.
- No gameplay or configuration behavior changed in this cleanup release.

- The four central PAPER value slots in `gui/settings.yml` are now display-only items.
- Settings can still be changed using the left and right arrows.
- Clicking the PAPER value slots no longer changes a setting.

- Changed the default price of the first Stack Upgrade to `125000.0`.
- Changed the price multiplier for subsequent Stack Upgrades to `2.5`.
- `increase-per-level: 16`, `maximum-stack: 256` and `max-iron-golem-stack: 250` remain unchanged.

- Main menu: refreshed the title to "Bimmalord Spawners"; Bimmalord uses a gold gradient and Spawners uses white so the title fits centered within the inventory.
- Main menu: empty inner slots now use a subtle dark slate background that matches the existing gold border.
- Added a new resource-pack texture and item model for the main-menu background.
- The six main-menu actions now have their own metal button tiles with a subtle gold outline; existing icons are integrated into the tiles.
- Existing button positions, click handling, icons and the other GUIs are retained.
- Existing installations automatically receive the new background; a custom menu title or custom content item is not overwritten.

Validation: YAML/JSON structure and ZIP integrity checked. The full Gradle/Paper build and in-game display were not tested.
