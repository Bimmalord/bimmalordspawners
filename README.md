# BimmalordSpawners-26.4.2

Bimmalord Spawners is a Bukkit plugin built against the Spigot API and designed for Spigot, Paper and Purpur servers for managing spawners, spawner stacks and upgrades. It includes configurable menus, economy integrations, language settings and a bundled resource pack.

## Features

- Placed-spawner holograms show the configured colored tier name. Newly purchased and placed base spawners display `Unupgraded` (in red); the internal tier value `-1` is never shown to players.
- Management of plugin-registered spawners and spawner stacks, including owner protection.
- Tier upgrades, spawn-interval upgrades and configurable stack-capacity upgrades.
- Configurable shop, spawner, upgrade, selling and settings menus.
- Selling features with configured sale prices and the selected economy provider.
- English/Dutch language settings, currency display, notifications and compact GUI lore. The currency setting changes the display only; it does not convert balances.
- Optional Nexo and ItemsAdder support for GUI icons and exact custom-item sale recognition.
- Support for several economy providers, including Vault, VaultUnlocked, PlayerPoints, ExcellentEconomy, CoinsEngine, VotingPlugin, EcoBits, zEssentials, GemsEconomy, UltraEconomy, EconomyShopGUI, EXP, levels and physical item currency.
- Public Java API and plugin events for integrations with other Bukkit-based plugins, including Spigot, Paper and Purpur plugins; optional PlaceholderAPI integration.
- A dedicated resource pack that is bundled into the plugin JAR during the build.

## First-load chat announcements

The prefix and both first-load message templates are configurable under `announcements` in `config.yml`. Message text accepts Minecraft legacy color codes (`&7`, `&e`, `&l`, and hex codes such as `&#FFA500`); the Bimmalord Spawners name keeps its MiniMessage gradient. The public welcome supports `{player}` and is sent privately to each player once, tracked by UUID in `announcement-data.yml`. The OP-only thank-you is sent once per server to online operators; its `first-op-message-sent` flag is managed in `config.yml`. The obsolete global `first-public-message-sent` option is removed.

## Commands and permissions

The default root command is `/bimmalordspawners`; `/spawners` is an alias. Available commands include `info`, `help`, `sell`, `adminhelp`, `give`, `take`, `takeplaced` and `reload`. Exact command names and aliases can be configured in `config.yml`.

- `bimmalordspawners.spawners` — enabled for players by default; grants access to player menus and player features.
- `bimmalordspawners.admin` — OP by default; grants access to administration features.

## Supported server platforms

- **Spigot:** built against the Spigot API.
- **Paper:** supported through its Bukkit/Spigot API compatibility.
- **Purpur:** supported through its Bukkit/Spigot API compatibility. No Purpur-specific API is required; test the exact Purpur build before production deployment.
- **Other Paper forks:** likely to work through API compatibility, but are not individually verified.
- **Folia and mod loaders (Fabric, Forge and NeoForge):** not supported by this build.

## Source code and building

This is a source-code archive. It does **not** contain a prebuilt plugin JAR.

1. Use JDK 27 and Gradle 9.9.3.
2. Open the `plugin-source` directory.
3. Run `build-windows.bat`, or run `gradle clean build` from `plugin-source`.
4. The plugin JAR is generated in `plugin-source/build/libs/` as `BimmalordSpawners-26.4.2.jar`.

The project compiles with Java release 25 and uses the Java 27 toolchain. Test the JAR on separate Spigot, Paper and Purpur test servers before deploying it. Purpur support is based on the Bukkit/Spigot API compatibility layer; a runtime test on the exact target build is still recommended.

## OP update notifications

At startup, the plugin can check a version endpoint without blocking the server thread. When a newer version is found, each OP receives a private chat message showing the installed and available version. OPs who join later also receive the message once during that server session.

The plugin uses the GitHub Releases API for this repository by default: `https://api.github.com/repos/Bimmalord/bimmalordspawners/releases/latest`. It reads the `tag_name` from the latest published release. Publish each stable plugin version as a GitHub Release and use the exact plugin version as its tag (for example `26.4.2`; a leading `v` is also accepted). Fresh installations receive this URL automatically, and existing installations with a missing or blank URL are filled in on startup. A GitHub Release must be published before the endpoint can return a latest version; a repository tag without a published Release is not enough. When an update is found, the installed and available versions are reported in the console and privately to OPs. The message template is editable at `update-check.message`; it supports `{current-version}` and `{latest-version}`.

## Resource pack

The resource-pack metadata declares support from Minecraft Java 1.21.0 (resource-pack format 34) through the largest positive 32-bit integer (2,147,483,647). This broad range suppresses version-compatibility warnings for later pack formats, but it cannot guarantee that future Minecraft releases will preserve every asset format or feature. If Mojang introduces breaking resource-pack changes, affected assets may still need updating.


Keep the `resource-pack/` directory in this source archive. The Gradle build reads **all files** in that directory, creates `BimmalordSpawners-RP.zip` and bundles that ZIP into the plugin JAR. The standalone ZIP for your web host is generated at `plugin-source/build/generated/resource-pack/BimmalordSpawners-RP.zip`. On startup, the plugin also extracts a copy from the JAR to `plugins/BimmalordSpawners/BimmalordSpawners-RP.zip`.

You do not need to copy the `resource-pack/` directory to the server manually. To enable automatic resource-pack delivery, upload the generated `BimmalordSpawners-RP.zip` to a web host, set its URL under `resource-pack.url` in `config.yml`, and set `resource-pack.enabled: true`.

## Directories

- `plugin-source/` — Java source code, plugin configuration, language files and build files.
- `resource-pack/` — textures, models, JSON files and metadata included in the bundled resource pack.

## Documentation

- `plugin-source/README.md` — technical documentation for commands, settings, GUIs and integrations.
- `plugin-source/INTEGRATION_API.md` — documentation for other plugins using the public API.
- `CHANGELOG.md` — release notes and historical change log.
- `plugin-source/CHANGELOG.md` — the same English release history alongside the source project.

## GUI layouts

Decorative GUI images and legacy layout models are not required for the current functional menus. GUI configurations and click actions remain available. Menus can use Vanilla materials, BimmalordSpawners BUILTIN Fire Opal items, Nexo items or ItemsAdder items as icons; their layout, provider, item IDs, names and lore can be configured through the YAML files in `plugin-source/src/main/resources/gui/`. The interval-tier GUI automatically mirrors the configured tier drops unless an explicit GUI icon override is set.

The Spawner Types title, Iron Golem Spawner item name and Spawners overview title already use the exact MiniMessage values requested for this release. The Upgrades overview title is set to the requested black/red/green gradient and **Iron Golem Upgrades** text. Existing servers migrate from the previous default Upgrades title while custom titles are preserved.

## Sell Drops menu

- The menu uses the normal text title **Sell Drops**.
- Sellable item stacks, quantities and the total price are dynamically displayed in the display area.
- Confirm and Cancel are separate buttons with configurable inventory slots.
- Sale prices and the selected economy provider are managed through the plugin configuration.
