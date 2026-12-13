package nl.bimmalord.spawners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import nl.bimmalord.spawners.api.BimmalordSpawnersAPI;
import nl.bimmalord.spawners.api.impl.BimmalordSpawnersAPIImpl;
import nl.bimmalord.spawners.api.SpawnerData;
import nl.bimmalord.spawners.api.event.SpawnerBreakEvent;
import nl.bimmalord.spawners.api.event.SpawnerIntervalUpgradeEvent;
import nl.bimmalord.spawners.api.event.SpawnerMergeEvent;
import nl.bimmalord.spawners.api.event.SpawnerPlaceEvent;
import nl.bimmalord.spawners.api.event.SpawnerSpawnEvent;
import nl.bimmalord.spawners.api.event.SpawnerUpgradeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.TileState;
import org.bukkit.Note;
import org.bukkit.Instrument;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.CommandMap;
import org.bukkit.command.TabCompleter;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.NotePlayEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.recipe.CraftingBookCategory;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.lang.reflect.Method;

public final class BimmalordSpawners extends JavaPlugin implements Listener, TabCompleter {
    // Custom human-readable data directory; Bukkit's getDataFolder() is final.
    private java.io.File dataDirectory;
    private String bundledResourcePackHash = "";
    private YamlConfiguration pluginConfig;
    // Public first-join welcomes are tracked per UUID in announcement-data.yml.
    private YamlConfiguration announcementData;
    private java.io.File announcementDataFile;
    private final java.util.Set<UUID> playersWithPublicWelcome = new java.util.HashSet<>();
    // Filled asynchronously by the release check; chat notifications are sent on the server thread.
    private volatile String latestAvailablePluginVersion;
    private volatile String latestCheckedPluginVersion;
    private volatile boolean updateCheckCompleted;
    private volatile boolean updateAvailable;
    private final java.util.Set<UUID> operatorsNotifiedOfUpdate = ConcurrentHashMap.newKeySet();
    private BimmalordSpawnersAPI api;
    // Keep the optional PlaceholderAPI class isolated so servers without PlaceholderAPI never load it.
    private Object placeholderExpansion;
    // Immutable snapshots for safe asynchronous API/PlaceholderAPI reads.
    private final Map<UUID, List<SpawnerData>> apiSpawnerCache = new ConcurrentHashMap<>();
    private final java.util.Set<String> integrationWarningKeys = ConcurrentHashMap.newKeySet();

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY_SERIALIZER = LegacyComponentSerializer.builder()
            .character('§').hexColors().useUnusualXRepeatedCharacterHexFormat().build();
    private NamespacedKey itemTypeKey, itemCountKey, itemTierKey, itemOwnerKey, fireOpalGemKey, fireOpalItemKey, fireOpalBlockKey, fireOpalRecipesUnlockedKey;
    private final List<NamespacedKey> fireOpalRecipeKeys = new ArrayList<>();
    private NamespacedKey blockCountKey, blockTierKey, blockOwnerKey, blockIntervalLevelKey, itemIntervalLevelKey;
    private NamespacedKey holoKey, holoXKey, holoYKey, holoZKey, golemStackCountKey, golemDropKey;
    private NamespacedKey managedSpawnKey, managedSpawnTierKey, managedSpawnCountKey;
    private List<String> tierMessages = List.of();
    private EconomyBridge economy;
    private String fireOpalCommandName = "bimmalordspawners";
    private String spawnersCommandName = "bimmalordspawners";
    private Command fireOpalRootCommand;
    private Command spawnersRootCommand;
    private YamlConfiguration purchaseStats;
    private java.io.File purchaseStatsFile;
    private YamlConfiguration stackUpgradeData;
    private java.io.File stackUpgradeDataFile;
    private YamlConfiguration languageFile, upgradeGui, upgradeCategoriesGui, shopGui, spawnersGui, detailsGui, spawnerTypesGui, ironGolemDrops, spawnIntervalUpgrades, intervalGui, sellGui, settingsGui;
    // Player-owned spawner files are loaded once during startup and kept in memory.
    private final Map<UUID, YamlConfiguration> playerSpawnerData = new HashMap<>();
    private final Map<String, Long> nextManagedSpawnAt = new HashMap<>();
    // Keep the persistent-data and recipe namespace stable across the plugin display-name change.
    // Existing items and placed spawners use this namespace; do not replace it with getName().
    private static final String PERSISTENT_DATA_NAMESPACE = "bimmalord-spawner-upgrade-stacker";
    private static final UUID RESOURCE_PACK_ID = UUID.fromString("8d08aef1-83f8-4fd7-8c82-b9fa773a2631");
    private static final String GOLEM_TAG = "bimmalord_spawner_golem";
    private static final String TIER_TAG_PREFIX = "bimmalord_spawner_tier_";
    // Defaults for the chat announcements. Server owners can customize all three
    // values in config.yml under announcements.prefix, announcements.op-message and
    // announcements.public-message without rebuilding the plugin.
    private static final String DEFAULT_FIRST_LOAD_ANNOUNCEMENT_PREFIX =
            "&8&l[<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>&8&l]";
    private static final String DEFAULT_FIRST_LOAD_OP_MESSAGE =
            "&7Thank you for downloading and using <gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>";
    private static final String DEFAULT_FIRST_LOAD_PUBLIC_MESSAGE =
            "&7Hello &#FFA500&l{player}&7, this server uses <gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient> &7plugin. Now you can manage your own spawners. Find out how it works with: &e/bimmalordspawners info";
    private static final String DEFAULT_UPDATE_CHECK_URL =
            "https://api.github.com/repos/Bimmalord/bimmalordspawners/releases/latest";
    private static final String DEFAULT_UPDATE_CHECK_MESSAGE =
            "&8&l[<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>&8&l] &7A new version is available! &8(Current: &c{current-version}&8 | &7Available: &a{latest-version}&8)";
    private static final String DEFAULT_UPDATE_UP_TO_DATE_MESSAGE =
            "&8&l[<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>&8&l] &aNo newer version is available! &8(Current: &c{current-version}&8 | &7Latest: &a{latest-version}&8)";

    @Override
    public void onEnable() {
        dataDirectory = new java.io.File(super.getDataFolder().getParentFile(), "BimmalordSpawners");
        migrateLegacyDataFolder();
        loadPluginConfig();
        loadAnnouncementData();
        prepareBundledResourcePack();
        registerConfiguredRootCommands();
        setupIntegrationConfigDefaults();
        setupUpgradePriceDefaults();
        loadExternalFiles();
        loadPurchaseStats();
        loadStackUpgradeData();
        itemTypeKey = persistentKey("spawner_type");
        itemCountKey = persistentKey("spawner_count");
        itemTierKey = persistentKey("golem_tier");
        itemOwnerKey = persistentKey("owner_uuid");
        itemIntervalLevelKey = persistentKey("spawn_interval_level");
        fireOpalGemKey = persistentKey("fireopal_gem");
        fireOpalItemKey = persistentKey("fireopal_item");
        fireOpalBlockKey = persistentKey("fireopal_block");
        fireOpalRecipesUnlockedKey = persistentKey("fireopal_recipes_unlocked");
        blockCountKey = persistentKey("stack_count");
        blockTierKey = persistentKey("golem_tier");
        blockOwnerKey = persistentKey("owner_uuid");
        blockIntervalLevelKey = persistentKey("spawn_interval_level");
        holoKey = persistentKey("spawner_hologram");
        holoXKey = persistentKey("spawner_x");
        holoYKey = persistentKey("spawner_y");
        holoZKey = persistentKey("spawner_z");
        golemStackCountKey = persistentKey("golem_stack_count");
        golemDropKey = persistentKey("managed_golem_drop");
        managedSpawnKey = persistentKey("managed_golem_spawn");
        managedSpawnTierKey = persistentKey("managed_golem_spawn_tier");
        managedSpawnCountKey = persistentKey("managed_golem_spawn_count");
        api = new BimmalordSpawnersAPIImpl(this);
        // Register the public facade as a Bukkit service so integrations do not need
        // to depend on or cast the main plugin implementation class.
        getServer().getServicesManager().register(BimmalordSpawnersAPI.class, api, this, ServicePriority.Normal);
        loadAllPlayerSpawnerFiles();
        migrateLegacySpawnerIndex();
        // Let Vault-compatible economy plugins finish registering their provider first.
        getServer().getScheduler().runTask(this, () -> {
            if (!setupEconomy()) {
                getLogger().severe("The configured economy provider is unavailable. Bimmalord Spawners will remain enabled, but purchases and upgrades are disabled until economy-provider is corrected.");
            }
            getServer().getPluginManager().registerEvents(this, this);
            registerPlaceholderApiExpansion();
            registerFireOpalRecipes();
            // The Fire Opal recipes are always known to players. The recipe-book
            // craftable-only filter then decides which ones can currently be made.
            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                scheduleFireOpalRecipeDiscovery(onlinePlayer);
            }
            // The public welcome is triggered only by each player's actual join event.
            // The separate OP-only first-install notice can still be delivered to an
            // operator who is already online when the plugin is enabled.
            sendFirstOpAnnouncement();
            startPluginUpdateCheck();
            // Managed spawners use our own spawn cycle, independent of vanilla clearance/water checks.
            getServer().getScheduler().runTaskTimer(this, this::tickManagedSpawners, 20L, 20L);
            // Recreate configured gradient holograms for spawners in already-loaded chunks.
            getServer().getScheduler().runTask(this, this::refreshAllHolograms);
            getLogger().info("Bimmalord Spawners enabled.");
        });
    }

    @Override
    public void onDisable() {
        if (api != null) {
            getServer().getServicesManager().unregister(BimmalordSpawnersAPI.class, api);
        }
        apiSpawnerCache.clear();
        unregisterPlaceholderApiExpansion();
    }

    /** Load config.yml from the custom human-readable data directory. */
    private void loadPluginConfig() {
        if (!dataDirectory.exists() && !dataDirectory.mkdirs()) {
            throw new IllegalStateException("Could not create plugin data folder: " + dataDirectory);
        }
        java.io.File configFile = new java.io.File(dataDirectory, "config.yml");
        if (!configFile.exists()) {
            copyBundledResource("config.yml", configFile);
        }
        pluginConfig = YamlConfiguration.loadConfiguration(configFile);
        // Keep both features on the same public command by default. Migrate the old
        // shipped Fire Opal default, but preserve any intentionally customized command name.
        pluginConfig.addDefault("commands.fireopal", "bimmalordspawners");
        pluginConfig.addDefault("commands.spawners", "bimmalordspawners");
        pluginConfig.addDefault("commands.spawners-aliases", List.of("spawners"));
        pluginConfig.addDefault("commands.player", List.of("info", "help", "sell"));
        pluginConfig.addDefault("commands.admin", List.of("adminhelp", "ahelp", "give", "take", "takeplaced", "reload"));
        if ("bimmalord".equalsIgnoreCase(pluginConfig.getString("commands.fireopal", ""))) {
            pluginConfig.set("commands.fireopal", "bimmalordspawners");
        }
        // Add new economy/sell defaults to existing installations without overwriting user settings.
        pluginConfig.addDefault("economy-provider", "VAULT");
        pluginConfig.addDefault("resource-pack.enabled", false);
        pluginConfig.addDefault("resource-pack.url", "");
        pluginConfig.addDefault("resource-pack.force", false);
        pluginConfig.addDefault("resource-pack.delay-ticks", 40);
        pluginConfig.addDefault("resource-pack.prompt", "Bimmalord Spawners uses a custom resource pack for its menus and items.");
        pluginConfig.addDefault("sell.enabled", true);
        pluginConfig.addDefault("sell.spawners-enabled", false);
        pluginConfig.addDefault("sell.spawner-price", pluginConfig.getDouble("shop.spawner-price", 125000.0));
        pluginConfig.addDefault("sell.prices.IRON_INGOT", 10.0);
        pluginConfig.addDefault("sell.prices.GOLD_INGOT", 15.0);
        pluginConfig.addDefault("sell.prices.DIAMOND", 50.0);
        pluginConfig.addDefault("sell.prices.COAL", 10.0);
        pluginConfig.addDefault("sell.prices.COPPER_INGOT", 15.0);
        pluginConfig.addDefault("sell.prices.FIRE_OPAL_GEM", 250.0);
        pluginConfig.addDefault("sell.prices.FIRE_OPAL_BLOCK", 2250.0);
        // Announcement text remains editable in config.yml. Public welcomes are tracked
        // per player UUID in announcement-data.yml; the OP-only notice is server-wide.
        pluginConfig.addDefault("announcements.prefix", DEFAULT_FIRST_LOAD_ANNOUNCEMENT_PREFIX);
        pluginConfig.addDefault("announcements.op-message", DEFAULT_FIRST_LOAD_OP_MESSAGE);
        pluginConfig.addDefault("announcements.public-message", DEFAULT_FIRST_LOAD_PUBLIC_MESSAGE);
        pluginConfig.addDefault("announcements.first-op-message-sent", false);
        // Version checks use a configurable plain-text version URL or GitHub latest-release API URL.
        pluginConfig.addDefault("update-check.enabled", true);
        pluginConfig.addDefault("update-check.latest-version-url", DEFAULT_UPDATE_CHECK_URL);
        pluginConfig.addDefault("update-check.message", DEFAULT_UPDATE_CHECK_MESSAGE);
        pluginConfig.addDefault("update-check.up-to-date-message", DEFAULT_UPDATE_UP_TO_DATE_MESSAGE);
        // Remove the old global public-message flag; it is superseded by per-player UUID tracking.
        pluginConfig.set("announcements.first-public-message-sent", null);
        pluginConfig.options().copyDefaults(true);
        savePluginConfig();
    }

    private void savePluginConfig() {
        if (pluginConfig == null) return;
        try {
            if (!dataDirectory.exists()) dataDirectory.mkdirs();
            pluginConfig.save(new java.io.File(dataDirectory, "config.yml"));
        } catch (IOException ex) {
            getLogger().severe("Could not save config.yml: " + ex.getMessage());
        }
    }

    /** Copy a bundled JAR resource into the custom data directory if it is missing. */
    private void copyBundledResource(String resourcePath, java.io.File destination) {
        if (destination.exists()) return;
        java.io.File parent = destination.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (java.io.InputStream input = getResource(resourcePath)) {
            if (input == null) {
                getLogger().warning("Bundled resource not found: " + resourcePath);
                return;
            }
            java.nio.file.Files.copy(input, destination.toPath());
        } catch (IOException ex) {
            getLogger().severe("Could not copy resource '" + resourcePath + "': " + ex.getMessage());
        }
    }


    /** Extract the current build's bundled resource pack and cache its SHA-1. */
    private void prepareBundledResourcePack() {
        java.io.File packFile = new java.io.File(dataDirectory, "BimmalordSpawners-RP.zip");
        java.io.File parent = packFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            getLogger().severe("Could not create the plugin data folder for BimmalordSpawners-RP.zip.");
            return;
        }
        try (java.io.InputStream bundled = getResource("BimmalordSpawners-RP.zip")) {
            if (bundled == null) {
                getLogger().warning("The bundled BimmalordSpawners-RP.zip is missing. Rebuild the plugin with the resource-pack folder present.");
                return;
            }
            // Always replace the previous generated copy so an updated plugin build
            // cannot continue advertising an older resource-pack hash.
            java.nio.file.Files.copy(bundled, packFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            // Remove only obsolete filenames. Do not include the current
            // BimmalordSpawners-RP.zip here: it was just extracted above and is
            // required below to calculate the SHA-1 hash.
            for (String legacyName : List.of("Bimmalord-ResourcePack-Plugins.zip", "BimmalordSpawnersRP.zip")) {
                java.io.File legacyPackFile = new java.io.File(dataDirectory, legacyName);
                if (legacyPackFile.isFile()) {
                    try { java.nio.file.Files.deleteIfExists(legacyPackFile.toPath()); }
                    catch (IOException cleanupError) {
                        getLogger().warning("Could not remove the old resource-pack file " + legacyName + ": " + cleanupError.getMessage());
                    }
                }
            }
        } catch (IOException ex) {
            getLogger().severe("Could not extract the bundled resource pack: " + ex.getMessage());
            return;
        }
        try (java.io.InputStream input = java.nio.file.Files.newInputStream(packFile.toPath())) {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
            bundledResourcePackHash = java.util.HexFormat.of().formatHex(digest.digest());
        } catch (Exception ex) {
            getLogger().severe("Could not calculate the bundled resource-pack hash: " + ex.getMessage());
        }
    }

    /** Sends the bundled pack when the public download URL has been configured. */
    private void scheduleResourcePackRequest(Player player) {
        if (pluginConfig == null || !pluginConfig.getBoolean("resource-pack.enabled", false)) return;
        String url = pluginConfig.getString("resource-pack.url", "").trim();
        if (url.isEmpty()) return;
        if (bundledResourcePackHash.isEmpty()) {
            getLogger().warning("Resource-pack delivery is enabled, but the bundled pack hash is unavailable.");
            return;
        }
        long delay = Math.max(1L, pluginConfig.getLong("resource-pack.delay-ticks", 40L));
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) return;
            String prompt = pluginConfig.getString("resource-pack.prompt",
                    "Bimmalord Spawners uses a custom resource pack.");
            try {
                // addResourcePack stacks this pack with any other pack already sent
                // by the server, instead of replacing the player's current server pack.
                player.addResourcePack(RESOURCE_PACK_ID, url,
                        java.util.HexFormat.of().parseHex(bundledResourcePackHash), prompt,
                        pluginConfig.getBoolean("resource-pack.force", false));
            } catch (IllegalArgumentException ex) {
                getLogger().warning("Could not send the Bimmalord resource pack to " + player.getName() + ": " + ex.getMessage());
            }
        }, delay);
    }

    /**
     * Move/merge data from the legacy technical-name folder without overwriting newer files.
     * After plugin.yml is renamed to BimmalordSpawners, Bukkit's getDataFolder() already
     * points at the target folder, so the former technical-name directory must be checked
     * explicitly to keep existing installations and player data intact.
     */
    private void migrateLegacyDataFolder() {
        java.io.File legacyFolder = new java.io.File(dataDirectory.getParentFile(), "Bimmalord-Spawner-Upgrade-Stacker");
        migrateDataFolder(legacyFolder);

        // Retain compatibility with any other Bukkit-generated data directory if one exists.
        java.io.File bukkitFolder = super.getDataFolder();
        if (!bukkitFolder.equals(dataDirectory) && !bukkitFolder.equals(legacyFolder)) {
            migrateDataFolder(bukkitFolder);
        }
    }

    private void migrateDataFolder(java.io.File oldFolder) {
        java.io.File newFolder = dataDirectory;
        if (oldFolder == null || !oldFolder.exists() || oldFolder.equals(newFolder)) return;

        try {
            if (!newFolder.exists()) {
                java.nio.file.Files.move(oldFolder.toPath(), newFolder.toPath());
                getLogger().info("Migrated legacy plugin data to 'BimmalordSpawners'.");
                return;
            }
            copyMissingFiles(oldFolder, newFolder);
            getLogger().info("Merged legacy plugin data into 'BimmalordSpawners'. A backup of the legacy folder was retained.");
        } catch (java.io.IOException ex) {
            getLogger().severe("Could not migrate the legacy plugin data folder: " + ex.getMessage());
            getLogger().severe("Please back up both plugin folders before moving files manually.");
        }
    }

    /** Create a key in the original persistent-data namespace for backward compatibility. */
    private NamespacedKey persistentKey(String key) {
        return NamespacedKey.fromString(PERSISTENT_DATA_NAMESPACE + ":" + key);
    }

    private void copyMissingFiles(java.io.File source, java.io.File destination) throws java.io.IOException {
        if (source.isDirectory()) {
            if (!destination.exists() && !destination.mkdirs()) {
                throw new java.io.IOException("Could not create " + destination);
            }
            java.io.File[] children = source.listFiles();
            if (children == null) return;
            for (java.io.File child : children) {
                copyMissingFiles(child, new java.io.File(destination, child.getName()));
            }
        } else if (!destination.exists()) {
            java.nio.file.Files.copy(source.toPath(), destination.toPath(), java.nio.file.StandardCopyOption.COPY_ATTRIBUTES);
        }
    }

    private void registerConfiguredRootCommands() {
        String configuredFireOpal = pluginConfig.getString("commands.fireopal", "bimmalordspawners");
        String configuredSpawners = pluginConfig.getString("commands.spawners", "bimmalordspawners");
        fireOpalCommandName = normalizeCommandName(configuredFireOpal, "bimmalordspawners");
        spawnersCommandName = normalizeCommandName(configuredSpawners, "bimmalordspawners");
        List<String> spawnerAliases = pluginConfig.getStringList("commands.spawners-aliases");
        if (spawnerAliases.isEmpty()) spawnerAliases = List.of("spawners");

        try {
            CommandMap commandMap = resolveCommandMap();
            Command oldFireOpalCommand = fireOpalRootCommand;
            Command oldSpawnersCommand = spawnersRootCommand;
            if (oldFireOpalCommand != null) oldFireOpalCommand.unregister(commandMap);
            if (oldSpawnersCommand != null && oldSpawnersCommand != oldFireOpalCommand) {
                oldSpawnersCommand.unregister(commandMap);
            }

            if (fireOpalCommandName.equals(spawnersCommandName)) {
                // Both features share one root command. Fire Opal give requests are
                // routed by their item ID; all other subcommands use the spawner handler.
                spawnersRootCommand = createRootCommand(spawnersCommandName, spawnerAliases,
                        "Opens the spawner menu and provides plugin subcommands.");
                fireOpalRootCommand = spawnersRootCommand;
                commandMap.register(getName().toLowerCase(Locale.ROOT), spawnersRootCommand);
            } else {
                fireOpalRootCommand = createRootCommand(fireOpalCommandName, List.of(),
                        "Gives Fire Opal items to players (OP only).");
                spawnersRootCommand = createRootCommand(spawnersCommandName, spawnerAliases,
                        "Opens the spawner menu and provides plugin subcommands.");
                commandMap.register(getName().toLowerCase(Locale.ROOT), fireOpalRootCommand);
                commandMap.register(getName().toLowerCase(Locale.ROOT), spawnersRootCommand);
            }
            String commandSummary = fireOpalCommandName.equals(spawnersCommandName)
                    ? "/" + spawnersCommandName + " (shared Fire Opal and spawner command)"
                    : "/" + fireOpalCommandName + " and /" + spawnersCommandName;
            getLogger().info("Registered commands: " + commandSummary +
                    (spawnerAliases.isEmpty() ? "" : " (spawner aliases: " + String.join(", ", spawnerAliases) + ")"));
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Could not register configurable root commands", ex);
        }
    }

    private boolean isConfiguredSubcommand(String group, String input) {
        if (input == null || pluginConfig == null) return false;
        return pluginConfig.getStringList("commands." + group).stream()
                .anyMatch(value -> value.equalsIgnoreCase(input));
    }

    private List<String> configuredSubcommands(String group) {
        return pluginConfig == null ? List.of() : pluginConfig.getStringList("commands." + group);
    }

    private String normalizeCommandName(String value, String fallback) {
        if (value == null || !value.matches("[a-zA-Z0-9_-]{1,32}")) {
            getLogger().warning("Invalid root command name '" + value + "'; using " + fallback + ".");
            return fallback;
        }
        return value.toLowerCase(Locale.ROOT);
    }

    private Command createRootCommand(String name, List<String> aliases, String description) {
        return new Command(name, description, "/" + name, aliases) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                return BimmalordSpawners.this.onCommand(sender, this, label, args);
            }

            @Override
            public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
                return BimmalordSpawners.this.onTabComplete(sender, this, alias, args);
            }
        };
    }

    private CommandMap resolveCommandMap() throws ReflectiveOperationException {
        try {
            Method method = getServer().getClass().getMethod("getCommandMap");
            return (CommandMap) method.invoke(getServer());
        } catch (NoSuchMethodException ignored) {
            Object manager = getServer().getPluginManager();
            Class<?> type = manager.getClass();
            while (type != null) {
                try {
                    java.lang.reflect.Field field = type.getDeclaredField("commandMap");
                    field.setAccessible(true);
                    return (CommandMap) field.get(manager);
                } catch (NoSuchFieldException ex) {
                    type = type.getSuperclass();
                }
            }
            throw new NoSuchFieldException("commandMap");
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        boolean sharedRootCommand = fireOpalRootCommand != null && fireOpalRootCommand == spawnersRootCommand;
        boolean fireOpalRequest = args.length >= 3
                && args[0].equalsIgnoreCase("give")
                && args[2].toLowerCase(Locale.ROOT).startsWith("fireopal_");
        if (command == fireOpalRootCommand && (!sharedRootCommand || fireOpalRequest)) {
            return handleFireOpalGiveCommand(sender, args);
        }
        if (args.length > 0 && isConfiguredSubcommand("player", args[0]) && args[0].equalsIgnoreCase("info")) {
            if (!sender.hasPermission("bimmalordspawners.spawners")
                    && !sender.hasPermission("bimmalordspawners.admin")) {
                sendMessage(sender, "messages.no-permission");
                return true;
            }
            showPluginInfo(sender);
            return true;
        }
        if (args.length > 0 && isConfiguredSubcommand("player", args[0]) && args[0].equalsIgnoreCase("help")) {
            if (!sender.hasPermission("bimmalordspawners.spawners") && !sender.hasPermission("bimmalordspawners.admin")) { sendMessage(sender, "messages.no-permission"); return true; }
            showPlayerHelp(sender);
            return true;
        }
        if (args.length > 0 && isConfiguredSubcommand("admin", args[0]) && (args[0].equalsIgnoreCase("adminhelp") || args[0].equalsIgnoreCase("ahelp"))) {
            if (!sender.hasPermission("bimmalordspawners.admin")) { sendMessage(sender, "messages.no-permission"); return true; }
            showAdminHelp(sender);
            return true;
        }
        if (args.length > 0 && isConfiguredSubcommand("admin", args[0]) && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("bimmalordspawners.admin")) { sendMessage(sender, "messages.no-permission"); return true; }
            reloadConfig(); loadPluginConfig(); registerConfiguredRootCommands(); setupIntegrationConfigDefaults(); setupUpgradePriceDefaults(); loadExternalFiles(); loadStackUpgradeData();
            setupEconomy(); registerPlaceholderApiExpansion(); refreshAllHolograms(); sendMessage(sender, "messages.reload-success"); return true;
        }
        if (args.length > 0 && isConfiguredSubcommand("player", args[0]) && args[0].equalsIgnoreCase("sell")) {
            if (!(sender instanceof Player player)) { sendMessage(sender, "messages.players-only"); return true; }
            if (!player.hasPermission("bimmalordspawners.spawners")) { sendMessage(player, "messages.no-permission"); return true; }
            sellInventory(player);
            return true;
        }
        if (args.length > 0 && configuredSubcommands("admin").stream().anyMatch(value -> value.equalsIgnoreCase(args[0])) && List.of("give", "take", "takeplaced").stream().anyMatch(value -> value.equalsIgnoreCase(args[0]))) {
            if (!sender.hasPermission("bimmalordspawners.admin")) { sendMessage(sender, "messages.no-permission"); return true; }
            String action = args[0].toLowerCase(Locale.ROOT);
            if (args.length < 3) { sendMessage(sender, "messages." + action + "-usage"); return true; }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) { sendMessage(sender, "messages.player-not-found"); return true; }
            EntityType type = parseEntityType(args[2]);
            // This plugin currently implements managed spawners for Iron Golems only.
            if (type != EntityType.IRON_GOLEM) {
                sender.sendMessage(message("messages.invalid-entity", Map.of("type", args[2])));
                return true;
            }
            int amount = 1;
            if (args.length >= 4) {
                try { amount = Integer.parseInt(args[3]); }
                catch (NumberFormatException ex) { sendMessage(sender, "messages.invalid-amount"); return true; }
            }
            if (amount < 1 || amount > getMaxStack(target.getUniqueId()) * 1024) {
                sender.sendMessage(message("messages.amount-range", Map.of("max", String.valueOf(getMaxStack(target.getUniqueId()) * 1024)))); return true;
            }
            int tier = -1;
            if (args.length >= 5) {
                tier = parseTier(args[4]);
                if (tier < 0 || tier > 6) { sendMessage(sender, "messages.invalid-tier"); return true; }
            }
            if (action.equals("give")) {
                int remaining = amount;
                while (remaining > 0) {
                    int units = Math.min(getMaxStack(target.getUniqueId()), remaining);
                    Map<Integer, ItemStack> overflow = target.getInventory().addItem(createSpawnerItem(type, units, tier, target.getUniqueId()));
                    overflow.values().forEach(item -> target.getWorld().dropItemNaturally(target.getLocation(), item));
                    remaining -= units;
                }
                Component typeDisplay = parseText(createSpawnerItem(type, 1, tier, target.getUniqueId()).getItemMeta().getDisplayName());
                sender.sendMessage(messageWithComponent("messages.give-success", "type", typeDisplay,
                        Map.of("player", target.getName(), "count", String.valueOf(amount))));
            } else if (action.equals("take")) {
                int removed = takeSpawnerItems(target, type, amount, args.length >= 5 ? tier : Integer.MIN_VALUE);
                sender.sendMessage(message("messages.take-success", Map.of("player", target.getName(), "count", String.valueOf(removed))));
                if (removed < amount) sender.sendMessage(message("messages.take-partial", Map.of("count", String.valueOf(removed))));
            } else {
                int removed = takePlacedSpawners(target, type, amount, args.length >= 5 ? tier : Integer.MIN_VALUE);
                Component removedTier = tier >= 0 ? tierNameComponent(tier) : parseText("<gray>spawner</gray>");
                sender.sendMessage(messageWithComponent("messages.takeplaced-success", "tier", removedTier,
                        Map.of("player", target.getName(), "count", String.valueOf(removed))));
                if (removed < amount) sender.sendMessage(message("messages.take-partial", Map.of("count", String.valueOf(removed))));
            }
            return true;
        }
        if (args.length > 0) { sendMessage(sender, "messages.admin-usage"); return true; }
        if (!(sender instanceof Player player)) { sendMessage(sender, "messages.players-only"); return true; }
        if (!player.hasPermission("bimmalordspawners.spawners")) { sendMessage(player, "messages.no-permission"); return true; }
        openMainMenu(player);
        return true;
    }

    private void showPlayerHelp(CommandSender sender) {
        String configuredHeader = languageFile == null ? null : languageFile.getString("messages.help-header");
        if (configuredHeader == null || configuredHeader.isBlank()) {
            boolean dutch = pluginConfig.getString("language", "en").equalsIgnoreCase("nl");
            sender.sendMessage(legacy(parseText(dutch ? "&6&lSpelerhulp" : "&6&lPlayer Help")));
        } else {
            sender.sendMessage(legacy(parseText(configuredHeader)));
        }

        List<String> lines = languageFile == null ? List.of() : languageFile.getStringList("messages.help-lines");
        if (lines.isEmpty()) {
            boolean dutch = pluginConfig.getString("language", "en").equalsIgnoreCase("nl");
            lines = dutch ? List.of(
                    "&e/{command} &7- Open het hoofdmenu en de spawnerwinkel.",
                    "&e/{alias} &7- Snelkoppeling naar het spawner-menu.",
                    "&e/{command} sell &7- Verkoop alle ingestelde verkoopitems uit je inventory.",
                    "&eRechtsklik op je eigen geplaatste spawner &7om tiers en upgrades te bekijken.",
                    "&eSpawn Interval Upgrades &7- Pas via het hoofdmenu de spawnvertraging van je spawnerstacks aan.",
                    "&eShift + rechtsklik met een eigen spawner-item &7op je spawner om het aan de stack toe te voegen.",
                    "&e/{command} info &7- Toon uitleg over het gebruik van Bimmalord Spawners.",
                    "&e/{command} help &7- Toon dit help-overzicht."
            ) : List.of(
                    "&e/{command} &7- Open the main menu and spawner shop.",
                    "&e/{alias} &7- Shortcut to the spawner menu.",
                    "&e/{command} sell &7- Sell all configured sale items from your inventory.",
                    "&eRight-click your own placed spawner &7to view tiers and upgrades.",
                    "&eSpawn Interval Upgrades &7- Use the main menu to adjust the spawn delay of your spawner stacks.",
                    "&eShift + right-click with your own spawner item &7on a placed spawner to add it to the stack.",
                    "&e/{command} info &7- Show information about using Bimmalord Spawners.",
                    "&e/{command} help &7- Show this help overview."
            );
        }

        List<String> aliases = pluginConfig.getStringList("commands.spawners-aliases");
        String alias = aliases.isEmpty() ? spawnersCommandName : aliases.get(0);
        for (String line : lines) {
            String formatted = line
                    .replace("{command}", spawnersCommandName)
                    .replace("{alias}", alias);
            sender.sendMessage(legacy(parseText(formatted)));
        }
    }

    private void showPluginInfo(CommandSender sender) {
        boolean dutch = pluginConfig.getString("language", "en").equalsIgnoreCase("nl");
        sendConfiguredInfoSection(sender, "messages.info-player-header", "messages.info-player-lines",
                dutch ? "&8=====[ &c&lSpelerinformatie &8]=====" : "&8=====[ &c&lPlayer &e&lInformation &8]=====",
                dutch ? List.of(
                        "&e/{command} &7- Open het hoofdmenu en de spawnerwinkel.",
                        "&eEigen spawners &7- Plaats een Bimmalord-spawner en rechtsklik op je eigen geplaatste spawner om het upgrade-menu te openen.",
                        "&eTier-upgrades &7- Ontgrendel upgrades stap voor stap; je kunt niet zomaar een tier overslaan.",
                        "&eSpawninterval &7- Open via het spawner-menu de interval-upgrades om de spawnvertraging van je stack aan te passen.",
                        "&eStack samenvoegen &7- Houd Shift ingedrukt en rechtsklik met je eigen Bimmalord-spawner-item op je eigen spawner. Type, tier en intervalniveau moeten overeenkomen.",
                        "&eSpawner verwijderen &7- Gebruik standaard Silk Touch. Shift + breken verwijdert de volledige stack; normaal breken verwijdert één spawner uit de stack.",
                        "&e/{command} sell &7- Verkoop ingestelde verkoopitems uit je inventory voor de ingestelde prijs.",
                        "&7Spawner-items zijn aan hun eigenaar gebonden. Andere spelers kunnen jouw spawner niet normaal beheren.",
                        "&e/{command} help &7- Bekijk het korte spelercommando-overzicht."
                ) : List.of(
                        "&e/{command} &7- Open the main menu and spawner shop.",
                        "&eYour spawners &7- Place a Bimmalord spawner, then right-click your own placed spawner to open its upgrade menu.",
                        "&eTier upgrades &7- Unlock upgrades one step at a time; you cannot skip a tier.",
                        "&eSpawn interval &7- Open the interval upgrades through the spawner menu to adjust your stack's spawn delay.",
                        "&eMerge stacks &7- Hold Shift and right-click your own spawner with your own Bimmalord spawner item. Type, tier and interval level must match.",
                        "&eRemoving a spawner &7- Silk Touch is required by default. Sneak-break removes the whole stack; a normal break removes one spawner from the stack.",
                        "&e/{command} sell &7- Sell configured sale items from your inventory for their configured prices.",
                        "&7Spawner items are bound to their owner. Other players cannot normally manage your spawner.",
                        "&e/{command} help &7- View the short player command overview."
                ));

        if (sender.hasPermission("bimmalordspawners.admin")) {
            sendConfiguredInfoSection(sender, "messages.info-admin-header", "messages.info-admin-lines",
                    dutch ? "&8=====[ &c&lExtra OP- / Admininformatie &8]=====" : "&8=====[ &c&lAdditional OP / Admin Information &8]=====",
                    dutch ? List.of(
                            "&ePermissie &7- bimmalordspawners.admin (standaard voor OP-spelers). Hiermee krijg je toegang tot beheercommando's.",
                            "&e/{command} give <speler> IRON_GOLEM [aantal] [tier] &7- Geef beheerde Iron Golem-spawners; tiers zijn 0 t/m 6.",
                            "&e/{command} take <speler> IRON_GOLEM [aantal] [tier] &7- Verwijder Bimmalord-spawneritems uit de inventory van een speler.",
                            "&e/{command} takeplaced <speler> IRON_GOLEM [aantal] [tier] &7- Verwijder geplaatste BimmalordSpawners van een speler.",
                            "&e/{command} reload &7- Herlaad configuratie, taalbestanden, GUI's en economie-instellingen.",
                            "&e/{command} adminhelp &7- Toon het volledige overzicht met beheercommando's.",
                            "&eFire Opal geven &7- /{command} give <speler> fireopal_gem [aantal] is alleen voor OP-spelers.",
                            "&eConfiguratie &7- Pas prijzen, verkoopitems, economieprovider en spawn-eggs.enabled aan in config.yml.",
                            "&eSpawn eggs &7- Staan standaard uit. Als je ze aanzet, werken ze alleen op Bimmalord-beheerde spawners; dispensers blijven geblokkeerd.",
                            "&eVerkoop &7- sell.enabled schakelt verkopen in/uit; sell.prices bepaalt welke items en bedragen worden gebruikt.",
                            "&eBeheerde spawners &7- De huidige beheercommando's ondersteunen Iron Golem-spawners. OP-spelers kunnen ook BimmalordSpawners van andere eigenaars verwijderen en omzeilen de Silk Touch-eis."
                    ) : List.of(
                            "&ePermission &7- bimmalordspawners.admin (granted to OP players by default). It grants access to administration commands.",
                            "&e/{command} give <player> IRON_GOLEM [amount] [tier] &7- Give managed Iron Golem spawners; tiers are 0 through 6.",
                            "&e/{command} take <player> IRON_GOLEM [amount] [tier] &7- Remove Bimmalord spawner items from a player's inventory.",
                            "&e/{command} takeplaced <player> IRON_GOLEM [amount] [tier] &7- Remove a player's placed Bimmalord spawners.",
                            "&e/{command} reload &7- Reload configuration, language files, GUIs and economy settings.",
                            "&e/{command} adminhelp &7- Show the full administration command overview.",
                            "&eGive Fire Opal &7- /{command} give <player> fireopal_gem [amount] is OP-only.",
                            "&eConfiguration &7- Configure prices, sale items, economy provider and spawn-eggs.enabled in config.yml.",
                            "&eSpawn eggs &7- Disabled by default. When enabled, they only work on Bimmalord-managed spawners; dispensers remain blocked.",
                            "&eSelling &7- sell.enabled toggles selling; sell.prices defines the accepted items and amounts.",
                            "&eManaged spawners &7- Current administration commands support Iron Golem spawners. OP players can also break Bimmalord spawners owned by others and bypass the Silk Touch requirement."
                    ));
        }
    }

    private void sendConfiguredInfoSection(CommandSender sender, String headerPath, String linesPath,
                                           String fallbackHeader, List<String> fallbackLines) {
        String header = languageFile == null ? null : languageFile.getString(headerPath);
        if (header == null || header.isBlank()) {
            sender.sendMessage(legacy(parseText(fallbackHeader)));
        } else {
            sender.sendMessage(legacy(parseText(header)));
        }

        List<String> lines = languageFile == null ? List.of() : languageFile.getStringList(linesPath);
        if (lines.isEmpty()) lines = fallbackLines;
        List<String> aliases = pluginConfig.getStringList("commands.spawners-aliases");
        String alias = aliases.isEmpty() ? spawnersCommandName : aliases.get(0);
        for (String line : lines) {
            sender.sendMessage(legacy(parseText(line
                    .replace("{command}", spawnersCommandName)
                    .replace("{alias}", alias))));
        }
    }

    private void showAdminHelp(CommandSender sender) {
        String header = languageFile == null ? null : languageFile.getString("messages.admin-help-header");
        if (header == null || header.isBlank()) {
            boolean dutch = pluginConfig.getString("language", "en").equalsIgnoreCase("nl");
            sender.sendMessage(legacy(parseText(dutch ? "&c&lAdminhulp" : "&c&lAdmin Help")));
        } else {
            sender.sendMessage(legacy(parseText(header)));
        }

        List<String> lines = languageFile == null ? List.of() : languageFile.getStringList("messages.admin-help-lines");
        if (lines.isEmpty()) {
            boolean dutch = pluginConfig.getString("language", "en").equalsIgnoreCase("nl");
            lines = dutch ? List.of(
                    "&e/{command} give <speler> IRON_GOLEM [aantal] [tier] &7- Geef beheerde spawners.",
                    "&e/{command} give <speler> fireopal_gem [aantal] &7- Geef Fire Opal-items.",
                    "&e/{command} take <speler> IRON_GOLEM [aantal] [tier] &7- Neem spawner-items af.",
                    "&e/{command} takeplaced <speler> IRON_GOLEM [aantal] [tier] &7- Verwijder geplaatste spawners van een speler.",
                    "&e/{command} reload &7- Herlaad config, taalbestanden en GUI-instellingen.",
                    "&e/{command} info &7- Toon spelersinformatie en extra beheerinformatie voor OP/Admin.",
                    "&e/{command} adminhelp &7- Toon dit beheerdersoverzicht.",
                    "&7Tiernummers: 0 t/m 6. Geef geen tier op om alle tiers te matchen bij take/takeplaced."
            ) : List.of(
                    "&e/{command} give <player> IRON_GOLEM [amount] [tier] &7- Give managed spawners.",
                    "&e/{command} give <player> fireopal_gem [amount] &7- Give Fire Opal items.",
                    "&e/{command} take <player> IRON_GOLEM [amount] [tier] &7- Remove spawner items from a player.",
                    "&e/{command} takeplaced <player> IRON_GOLEM [amount] [tier] &7- Remove a player's placed spawners.",
                    "&e/{command} reload &7- Reload config, language files and GUI settings.",
                    "&e/{command} info &7- Show player information and extra admin information for OP/Admin.",
                    "&e/{command} adminhelp &7- Show this admin overview.",
                    "&7Tier numbers: 0 through 6. Omit the tier to match any tier when using take/takeplaced."
            );
        }
        for (String line : lines) {
            sender.sendMessage(legacy(parseText(line.replace("{command}", spawnersCommandName))));
        }
    }

    private boolean handleFireOpalGiveCommand(CommandSender sender, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(legacy(parseText("<red>Alleen OP-spelers mogen dit commando gebruiken.")));
            return true;
        }
        if (args.length < 3 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage(legacy(parseText("<yellow>Gebruik: /" + fireOpalCommandName + " give <speler> <fireopal_gem> [aantal]")));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(legacy(parseText("<red>Speler niet gevonden.")));
            return true;
        }
        int amount = 1;
        if (args.length >= 4) {
            try { amount = Integer.parseInt(args[3]); }
            catch (NumberFormatException ex) { amount = 0; }
        }
        if (amount < 1 || amount > 2304) {
            sender.sendMessage(legacy(parseText("<red>Ongeldig aantal (1-2304).")));
            return true;
        }
        ItemStack give = createFireOpalItem(args[2].toLowerCase(Locale.ROOT));
        if (give == null) {
            sender.sendMessage(legacy(parseText("<red>Onbekend Fire Opal-item.")));
            return true;
        }
        int left = amount;
        while (left > 0) {
            ItemStack stack = give.clone();
            int chunk = Math.min(left, stack.getMaxStackSize());
            stack.setAmount(chunk);
            Map<Integer, ItemStack> overflow = target.getInventory().addItem(stack);
            overflow.values().forEach(extra -> target.getWorld().dropItemNaturally(target.getLocation(), extra));
            left -= chunk;
        }
        scheduleFireOpalRecipeDiscovery(target);
        sender.sendMessage(legacy(parseText("<green>Fire Opal-item gegeven aan " + target.getName() + ".")));
        return true;
    }

    /** Sells only item types explicitly configured in sell.prices. */
    private void sellInventory(Player player) {
        if (!pluginConfig.getBoolean("sell.enabled", true)) {
            sendMessage(player, "messages.sell-disabled");
            return;
        }
        org.bukkit.configuration.ConfigurationSection prices = pluginConfig.getConfigurationSection("sell.prices");
        if (prices == null) {
            sendMessage(player, "messages.sell-empty");
            return;
        }

        ItemStack[] contents = player.getInventory().getContents();
        Map<Integer, Integer> removeBySlot = new HashMap<>();
        int soldItems = 0;
        double totalValue = 0.0;
        java.util.Set<Integer> soldTiers = new java.util.TreeSet<>();
        Map<Integer, Integer> soldTierAmounts = new java.util.TreeMap<>();
        Map<Integer, Double> soldTierTotals = new java.util.TreeMap<>();
        Map<String, Integer> soldOtherAmounts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, Double> soldOtherTotals = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || item.getType().isAir()) continue;
            String priceKey = salePriceKey(item);
            String configuredKey = prices.getKeys(false).stream()
                    .filter(key -> key.equalsIgnoreCase(priceKey)).findFirst().orElse(null);
            if (configuredKey == null) continue;
            double unitPrice = prices.getDouble(configuredKey, -1.0);
            if (!Double.isFinite(unitPrice) || unitPrice <= 0.0) continue;
            removeBySlot.put(slot, item.getAmount());
            int saleTier = saleTier(priceKey);
            int amount = item.getAmount();
            double subtotal = unitPrice * amount;
            if (saleTier >= 0) {
                soldTiers.add(saleTier);
                soldTierAmounts.merge(saleTier, amount, Integer::sum);
                soldTierTotals.merge(saleTier, subtotal, Double::sum);
            } else {
                soldOtherAmounts.merge(priceKey, amount, Integer::sum);
                soldOtherTotals.merge(priceKey, subtotal, Double::sum);
            }
            soldItems += amount;
            totalValue += subtotal;
        }

        if (soldItems <= 0 || !Double.isFinite(totalValue) || totalValue <= 0.0) {
            sendMessage(player, "messages.sell-empty");
            return;
        }
        if (economy == null) {
            sendMessage(player, "messages.economy-unavailable");
            return;
        }

        // Remove the sale items first so an ITEM currency deposit cannot be removed again
        // when it inserts currency items into the player's inventory.
        List<ItemStack> removedStacks = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : removeBySlot.entrySet()) {
            ItemStack item = player.getInventory().getItem(entry.getKey());
            if (item == null) continue;
            int take = Math.min(item.getAmount(), entry.getValue());
            ItemStack removed = item.clone();
            removed.setAmount(take);
            removedStacks.add(removed);
            int remaining = item.getAmount() - take;
            if (remaining <= 0) player.getInventory().setItem(entry.getKey(), null);
            else item.setAmount(remaining);
        }
        if (!economy.deposit(player, totalValue, "Bimmalord Spawners item sale")) {
            for (ItemStack removed : removedStacks) {
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(removed);
                overflow.values().forEach(extra -> player.getWorld().dropItemNaturally(player.getLocation(), extra));
            }
            player.sendMessage(message("messages.sell-failed", Map.of("price", formatEconomy(totalValue))));
            return;
        }
        String configuredSellSuccess = languageFile == null ? ""
                : languageFile.getString("messages.sell-success", "");
        if (configuredSellSuccess.contains("{breakdown}")) {
            List<String> breakdownLines = new ArrayList<>();
            for (Map.Entry<Integer, Integer> entry : soldTierAmounts.entrySet()) {
                int tier = entry.getKey();
                breakdownLines.add(sellBreakdownLine(entry.getValue(), tierMaterialNameText(tier),
                        soldTierTotals.getOrDefault(tier, 0.0)));
            }
            for (Map.Entry<String, Integer> entry : soldOtherAmounts.entrySet()) {
                breakdownLines.add(sellBreakdownLine(entry.getValue(), salePriceDisplayName(entry.getKey()),
                        soldOtherTotals.getOrDefault(entry.getKey(), 0.0)));
            }
            sendNotification(player, messageWithoutPrefix("messages.sell-success", Map.of(
                    "items", String.valueOf(soldItems),
                    "breakdown", String.join("\n", breakdownLines),
                    "price", formatEconomy(totalValue))));
        } else {
            // Preserve placeholders for a server owner's custom legacy sell-success message.
            Component tierNames = Component.empty();
            boolean firstTier = true;
            for (int tier : soldTiers) {
                if (!firstTier) tierNames = tierNames.append(Component.text(", "));
                tierNames = tierNames.append(tierMaterialName(tier));
                firstTier = false;
            }
            if (firstTier) tierNames = Component.text("items");
            sendNotification(player, messageWithComponentWithoutPrefix("messages.sell-success", "tier", tierNames, Map.of(
                    "items", String.valueOf(soldItems),
                    "symbol", currencySymbol(),
                    "price", formatEconomyNumber(totalValue))));
        }
    }

    private String sellBreakdownLine(int amount, String tierName, double subtotal) {
        String format = sellGui == null ? "&7• &e{items}x &7- {tier} &7- &a{price}"
                : sellGui.getString("summary.tier-line-format", "&7• &e{items}x &7- {tier} &7- &a{price}");
        return format.replace("{items}", String.valueOf(amount))
                .replace("{tier}", tierName)
                .replace("{price}", formatEconomy(subtotal));
    }

    private String salePriceDisplayName(String priceKey) {
        if (priceKey == null || priceKey.isBlank()) return "Other Items";
        String name = priceKey.trim();
        if (name.regionMatches(true, 0, "NEXO:", 0, 5)) name = name.substring(5);
        else if (name.regionMatches(true, 0, "ITEMSADDER:", 0, 11)) name = name.substring(11);
        int namespaceSeparator = name.lastIndexOf(':');
        if (namespaceSeparator >= 0 && namespaceSeparator < name.length() - 1) name = name.substring(namespaceSeparator + 1);
        name = name.replace('_', ' ').replace('-', ' ').trim().toLowerCase(Locale.ROOT);
        StringBuilder formatted = new StringBuilder();
        for (String word : name.split("\\s+")) {
            if (word.isBlank()) continue;
            if (!formatted.isEmpty()) formatted.append(' ');
            formatted.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) formatted.append(word.substring(1));
        }
        return formatted.isEmpty() ? "Other Items" : formatted.toString();
    }

    private String salePriceKey(ItemStack item) {
        if (item == null || item.getType().isAir()) return "";
        if (isFireOpalBlock(item)) return "FIRE_OPAL_BLOCK";
        if (isFireOpalGem(item)) return "FIRE_OPAL_GEM";
        if (item.hasItemMeta()) {
            String builtInId = item.getItemMeta().getPersistentDataContainer()
                    .get(fireOpalItemKey, PersistentDataType.STRING);
            String builtInPriceKey = builtInFireOpalPriceKey(builtInId);
            if (!builtInPriceKey.isBlank()) return builtInPriceKey;
        }

        String nexoId = getNexoItemId(item);
        if (nexoId != null) return "NEXO:" + nexoId;

        String itemsAdderId = getItemsAdderItemId(item);
        if (itemsAdderId != null) return "ITEMSADDER:" + itemsAdderId;

        return item.getType().name();
    }

    private boolean isFireOpalGem(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(fireOpalGemKey, PersistentDataType.BYTE);
    }

    /** Matches only the plugin-owned Fire Opal Block, not ordinary note blocks. */
    private boolean isFireOpalBlock(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(fireOpalBlockKey, PersistentDataType.BYTE);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command == fireOpalRootCommand && command != spawnersRootCommand) {
            if (!sender.isOp()) return List.of();
            if (args.length == 1) return List.of("give");
            if (args.length == 2) return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
            if (args.length == 3) return List.of("fireopal_gem", "fireopal_block", "fireopal_sword", "fireopal_pickaxe", "fireopal_axe", "fireopal_shovel", "fireopal_hoe", "fireopal_helmet", "fireopal_chestplate", "fireopal_leggings", "fireopal_boots");
            if (args.length == 4) return List.of("1", "16", "64");
            return List.of();
        }
        boolean isAdmin = sender.hasPermission("bimmalordspawners.admin");
        List<String> suggestions = new ArrayList<>();
        if (args.length == 1) {
            if (sender.hasPermission("bimmalordspawners.spawners")) suggestions.addAll(configuredSubcommands("player"));
            if (isAdmin) suggestions.addAll(configuredSubcommands("admin"));
        } else if (!isAdmin) {
            return List.of();
        } else if (args.length == 2 && configuredSubcommands("admin").stream().anyMatch(value -> value.equalsIgnoreCase(args[0])) && List.of("give", "take", "takeplaced").stream().anyMatch(value -> value.equalsIgnoreCase(args[0]))) {
            for (Player online : Bukkit.getOnlinePlayers()) suggestions.add(online.getName());
        } else if (args.length == 3 && configuredSubcommands("admin").stream().anyMatch(value -> value.equalsIgnoreCase(args[0])) && List.of("give", "take", "takeplaced").stream().anyMatch(value -> value.equalsIgnoreCase(args[0]))) {
            // The shared root accepts either a managed spawner type or a Fire Opal item ID for give.
            suggestions.add("IRON_GOLEM");
            if (args[0].equalsIgnoreCase("give") && fireOpalRootCommand == spawnersRootCommand) {
                suggestions.addAll(List.of("fireopal_gem", "fireopal_block", "fireopal_sword", "fireopal_pickaxe",
                        "fireopal_axe", "fireopal_shovel", "fireopal_hoe", "fireopal_helmet",
                        "fireopal_chestplate", "fireopal_leggings", "fireopal_boots"));
            }
        } else if (args.length == 4 && configuredSubcommands("admin").stream().anyMatch(value -> value.equalsIgnoreCase(args[0])) && List.of("give", "take", "takeplaced").stream().anyMatch(value -> value.equalsIgnoreCase(args[0]))) {
            suggestions.addAll(fireOpalRootCommand == spawnersRootCommand && args[0].equalsIgnoreCase("give")
                    ? List.of("1", "16", "64") : List.of("1"));
        } else if (args.length == 5 && configuredSubcommands("admin").stream().anyMatch(value -> value.equalsIgnoreCase(args[0])) && List.of("give", "take", "takeplaced").stream().anyMatch(value -> value.equalsIgnoreCase(args[0]))) {
            suggestions.addAll(List.of("0", "1", "2", "3", "4", "5", "6"));
        }

        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return suggestions.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private int parseTier(String input) {
        String value = input.toLowerCase(Locale.ROOT).replace("tier-", "");
        try { return Integer.parseInt(value); } catch (NumberFormatException ex) { return -1; }
    }

    private Component coloredType(EntityType type, int tier) {
        String color = switch (tier) {
            case 0 -> "<dark_gray>"; case 1 -> "<gold>"; case 2 -> "<white>";
            case 3 -> "<yellow>"; case 4 -> "<aqua>"; case 5 -> "<green>";
            case 6 -> "<gradient:#ff423d:#fffd62>"; default -> "<gray>";
        };
        return parseText(color + pretty(type) + "</" + (tier == 6 ? "gradient" : color.substring(1, color.length()-1)) + ">");
    }

    private int takeSpawnerItems(Player player, EntityType type, int requested, int tierFilter) {
        int remaining = requested;
        for (int slot = 0; slot < player.getInventory().getSize() && remaining > 0; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) continue;
            PersistentDataContainer data = item.getItemMeta().getPersistentDataContainer();
            String storedType = data.get(itemTypeKey, PersistentDataType.STRING);
            if (storedType == null || parseEntityType(storedType) != type) continue;
            Integer storedTier = data.get(itemTierKey, PersistentDataType.INTEGER);
            int itemTier = storedTier == null ? -1 : storedTier;
            if (tierFilter != Integer.MIN_VALUE && itemTier != tierFilter) continue;
            int units = Math.max(1, data.getOrDefault(itemCountKey, PersistentDataType.INTEGER, 1));
            int storedInterval = Math.max(0, Math.min(7, data.getOrDefault(itemIntervalLevelKey, PersistentDataType.INTEGER, 0)));
            int physical = item.getAmount();
            int available = units * physical;
            int remove = Math.min(remaining, available);
            int keep = available - remove;
            player.getInventory().setItem(slot, null);
            int unitsLeft = keep;
            boolean first = true;
            while (unitsLeft > 0) {
                UUID itemOwner = parseUuid(data.get(itemOwnerKey, PersistentDataType.STRING), player.getUniqueId());
                int chunk = Math.min(getMaxStack(itemOwner), unitsLeft);
                ItemStack replacement = createSpawnerItem(type, chunk, itemTier, itemOwner, storedInterval);
                if (first) {
                    player.getInventory().setItem(slot, replacement);
                    first = false;
                } else {
                    Map<Integer, ItemStack> overflow = player.getInventory().addItem(replacement);
                    overflow.values().forEach(extra -> player.getWorld().dropItemNaturally(player.getLocation(), extra));
                }
                unitsLeft -= chunk;
            }
            remaining -= remove;
        }
        return requested - remaining;
    }

    private UUID parseUuid(String value, UUID fallback) {
        try { return value == null ? fallback : UUID.fromString(value); } catch (IllegalArgumentException ex) { return fallback; }
    }

    private int takePlacedSpawners(Player player, EntityType type, int requested, int tierFilter) {
        int remaining = requested;
        for (World world : Bukkit.getWorlds()) for (Chunk chunk : world.getLoadedChunks()) {
            for (BlockState blockState : chunk.getTileEntities()) {
                if (remaining <= 0) return requested - remaining;
                if (!(blockState instanceof CreatureSpawner spawner) || spawner.getSpawnedType() != type) continue;
                int currentTier = getBlockTier(spawner, -1);
                if (!player.getUniqueId().equals(getBlockOwner(spawner))) continue;
                if (tierFilter != Integer.MIN_VALUE && currentTier != tierFilter) continue;
                int count = getBlockCount(spawner);
                int remove = Math.min(count, remaining);
                Block block = spawner.getBlock();
                if (remove == count) {
                    removeHologram(block); untrackSpawner(block); block.setType(Material.AIR, false);
                } else setSpawnerState(block, type, count - remove, currentTier, getBlockOwner(spawner));
                remaining -= remove;
            }
        }
        return requested - remaining;
    }

    private void showPlayerSpawners(Player player) { openSpawnerListMenu(player); }

    private void openMainMenu(Player player) {
        MainMenuHolder holder = new MainMenuHolder();
        Inventory inv = Bukkit.createInventory(holder, shopGui.getInt("size", 27),legacy(
                parseText(centerInventoryTitle(guiText(shopGui.getString("title", "<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>"))))));
        holder.inventory = inv;
        inv.setItem(shopGui.getInt("buy-spawner.slot", 11), configuredGuiItem(shopGui, "buy-spawner", Material.SPAWNER,
                Map.of("price", economy == null ? "N/A" : formatEconomy(pluginConfig.getDouble("shop.spawner-price", 250000.0)))));
        inv.setItem(shopGui.getInt("my-spawners.slot", 13), configuredGuiItem(shopGui, "my-spawners", Material.BOOK, Map.of()));
        if (spawnIntervalUpgrades.getBoolean("enabled", true)) inv.setItem(shopGui.getInt("spawn-interval-upgrades.slot", 15), configuredGuiItem(shopGui, "spawn-interval-upgrades", Material.CLOCK, Map.of()));
        inv.setItem(shopGui.getInt("sell.slot", 29), configuredGuiItem(shopGui, "sell", Material.CHEST, Map.of()));
        inv.setItem(shopGui.getInt("settings.slot", 31), configuredGuiItem(shopGui, "settings", Material.COMPARATOR, Map.of()));
        inv.setItem(shopGui.getInt("close.slot", 49), configuredGuiItem(shopGui, "close", Material.IRON_DOOR, Map.of()));
        if (shopGui.contains("player-head.slot")) {
            inv.setItem(shopGui.getInt("player-head.slot", 45), createPlayerInfoHead(player, shopGui, "player-head"));
        }
        player.openInventory(inv);
    }

    /** Main upgrade navigation: tier and interval upgrades are separate working pages. */
    private void openUpgradeCategoriesMenu(Player player) {
        UpgradeCategoryHolder holder = new UpgradeCategoryHolder();
        Inventory inv = Bukkit.createInventory(holder, upgradeCategoriesGui.getInt("size", 54),legacy(
                parseText(guiText(upgradeCategoriesGui.getString("title", "<gradient:#ffcf42:#fff0a0:#d78b16><bold>Upgrades</bold></gradient>")))));
        holder.inventory = inv;
        inv.setItem(upgradeCategoriesGui.getInt("tier.slot", 20), configuredGuiItem(upgradeCategoriesGui, "tier", Material.PAPER, Map.of()));
        inv.setItem(upgradeCategoriesGui.getInt("interval.slot", 22), configuredGuiItem(upgradeCategoriesGui, "interval", Material.PAPER, Map.of()));
        int stackLevel = getStackUpgradeLevel(player.getUniqueId());
        int currentCapacity = getMaxStack(player.getUniqueId());
        int nextCapacity = Math.min(getConfiguredMaximumStack(), currentCapacity + getStackUpgradeIncrease());
        boolean stackAvailable = pluginConfig.getBoolean("stack-upgrades.enabled", true) && nextCapacity > currentCapacity;
        String nextPrice = stackAvailable && economy != null ? formatEconomy(getNextStackUpgradePrice(stackLevel)) : (stackAvailable ? "N/A" : guiText("MAX"));
        inv.setItem(upgradeCategoriesGui.getInt("stack.slot", 24), configuredGuiItem(upgradeCategoriesGui, "stack", Material.PAPER, Map.of(
                "level", String.valueOf(stackLevel), "current", String.valueOf(currentCapacity),
                "next", String.valueOf(stackAvailable ? nextCapacity : currentCapacity), "price", nextPrice)));
        inv.setItem(upgradeCategoriesGui.getInt("back.slot", 49), configuredGuiItem(upgradeCategoriesGui, "back", Material.PAPER, Map.of()));
        player.openInventory(inv);
    }

    private void openSellMenu(Player player) {
        InventoryHolder holder = new SellMenuHolder();
        Inventory inv = Bukkit.createInventory(holder, sellGui.getInt("size", 54), legacy(
                parseText(guiText(sellGui.getString("title", "<gold><bold>Sell Drops</bold></gold>")))));
        ((SellMenuHolder) holder).inventory = inv;

        int sellableItems = 0;
        double total = 0.0;
        org.bukkit.configuration.ConfigurationSection prices = pluginConfig.getConfigurationSection("sell.prices");
        Map<Integer, Integer> tierAmounts = new java.util.TreeMap<>();
        Map<Integer, Double> tierTotals = new java.util.TreeMap<>();
        Map<String, Integer> otherAmounts = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, Double> otherTotals = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (prices != null) {
            for (ItemStack item : player.getInventory().getContents()) {
                if (item == null || item.getType().isAir()) continue;
                String priceKey = salePriceKey(item);
                String configuredKey = prices.getKeys(false).stream()
                        .filter(key -> key.equalsIgnoreCase(priceKey)).findFirst().orElse(null);
                if (configuredKey == null) continue;
                double unitPrice = prices.getDouble(configuredKey, -1.0);
                if (!Double.isFinite(unitPrice) || unitPrice <= 0.0) continue;
                int amount = item.getAmount();
                double subtotal = unitPrice * amount;
                sellableItems += amount;
                total += subtotal;
                int tier = saleTier(priceKey);
                if (tier >= 0) {
                    tierAmounts.merge(tier, amount, Integer::sum);
                    tierTotals.merge(tier, subtotal, Double::sum);
                } else {
                    otherAmounts.merge(priceKey, amount, Integer::sum);
                    otherTotals.merge(priceKey, subtotal, Double::sum);
                }
            }
        }

        String payout = economy == null || !Double.isFinite(total) ? "N/A" : formatEconomy(total);
        ItemStack summaryItem = configuredGuiItem(sellGui, "summary", Material.PAPER,
                Map.of("spawners", "0", "items", String.valueOf(sellableItems), "price", payout));
        ItemMeta summaryMeta = summaryItem.getItemMeta();
        List<String> summaryLore = summaryMeta == null || summaryMeta.getLore() == null
                ? new ArrayList<>() : new ArrayList<>(summaryMeta.getLore());
        List<String> tierLore = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : tierAmounts.entrySet()) {
            int tier = entry.getKey();
            String line = sellBreakdownLine(entry.getValue(), tierMaterialNameText(tier),
                    tierTotals.getOrDefault(tier, 0.0));
            tierLore.add(legacy(parseText(guiText(line))));
        }
        for (Map.Entry<String, Integer> entry : otherAmounts.entrySet()) {
            String line = sellBreakdownLine(entry.getValue(), salePriceDisplayName(entry.getKey()),
                    otherTotals.getOrDefault(entry.getKey(), 0.0));
            tierLore.add(legacy(parseText(guiText(line))));
        }
        // Put each sellable tier on its own lore line, directly below the item count.
        int insertAt = Math.min(1, summaryLore.size());
        summaryLore.addAll(insertAt, tierLore);
        if (summaryMeta != null) {
            summaryMeta.setLore(summaryLore);
            summaryItem.setItemMeta(summaryMeta);
        }
        inv.setItem(sellGui.getInt("summary.slot", 22), summaryItem);

        // Item previews are intentionally disabled: slot 22 contains the complete sale breakdown.
        int confirmSlot = sellGui.getInt("confirm.slot", 29);
        if (confirmSlot >= 0 && confirmSlot < inv.getSize()) {
            inv.setItem(confirmSlot, configuredGuiItem(sellGui, "confirm", Material.LIME_STAINED_GLASS_PANE, Map.of()));
        }
        int cancelSlot = sellGui.getInt("cancel.slot", 33);
        if (cancelSlot >= 0 && cancelSlot < inv.getSize()) {
            inv.setItem(cancelSlot, configuredGuiItem(sellGui, "cancel", Material.RED_STAINED_GLASS_PANE, Map.of()));
        }
        player.openInventory(inv);
    }

    private double getSpawnerSalePrice() {
        double price = pluginConfig.getDouble("sell.spawner-price", pluginConfig.getDouble("shop.spawner-price", 125000.0));
        return Double.isFinite(price) && price > 0.0 ? price : 0.0;
    }

    /**
     * Reads every tracked owned spawner location for this player. Existing chunks are
     * loaded only when a tracked location requires them; no new chunks are generated.
     */
    private List<SpawnerData> collectOwnedPlacedSpawners(Player player) {
        UUID ownerId = player.getUniqueId();
        YamlConfiguration data = loadPlayerSpawnerData(ownerId);
        Map<String, SpawnerData> found = new java.util.LinkedHashMap<>();
        for (String stored : new ArrayList<>(data.getStringList("locations"))) {
            String[] parts = splitLocationKey(stored);
            if (parts.length != 4) continue;
            World world = Bukkit.getWorld(parts[0]);
            if (world == null) continue;
            try {
                int x = Integer.parseInt(parts[1]);
                int y = Integer.parseInt(parts[2]);
                int z = Integer.parseInt(parts[3]);
                int chunkX = x >> 4;
                int chunkZ = z >> 4;
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    if (!world.isChunkGenerated(chunkX, chunkZ)) {
                        untrackSpawnerLocation(ownerId, stored);
                        continue;
                    }
                    world.getChunkAt(chunkX, chunkZ);
                }
                Block block = world.getBlockAt(x, y, z);
                if (block.getType() == Material.SPAWNER && block.getState() instanceof CreatureSpawner spawner
                        && ownerId.equals(getBlockOwner(spawner))) {
                    SpawnerData snapshot = createSpawnerSnapshot(block, spawner);
                    if (snapshot != null) found.put(stored, snapshot);
                } else {
                    untrackSpawnerLocation(ownerId, stored);
                }
            } catch (NumberFormatException ignored) {
                untrackSpawnerLocation(ownerId, stored);
            } catch (RuntimeException ex) {
                getLogger().warning("Could not inspect a tracked spawner for sale: " + stored + " (" + ex.getMessage() + ")");
            }
        }

        // Reconcile loaded chunks too, so a valid placed spawner missing from an older
        // index is not accidentally left out of the sale preview.
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                for (BlockState tile : chunk.getTileEntities()) {
                    if (!(tile instanceof CreatureSpawner spawner) || !ownerId.equals(getBlockOwner(spawner))) continue;
                    trackSpawner(spawner.getBlock());
                    Location location = spawner.getLocation();
                    String key = world.getName() + "," + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
                    SpawnerData snapshot = createSpawnerSnapshot(spawner.getBlock(), spawner);
                    if (snapshot != null) found.put(key, snapshot);
                }
            }
        }
        return new ArrayList<>(found.values());
    }

    private long countOwnedSpawnerItemUnits(Player player) {
        long total = 0L;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) continue;
            PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
            if (!pdc.has(itemTypeKey, PersistentDataType.STRING)) continue;
            String ownerText = pdc.get(itemOwnerKey, PersistentDataType.STRING);
            if (ownerText == null || !ownerText.equals(player.getUniqueId().toString())) continue;
            Integer units = pdc.get(itemCountKey, PersistentDataType.INTEGER);
            total += (long) item.getAmount() * Math.max(1, units == null ? 1 : units);
        }
        return total;
    }

    private long countOwnedSpawnerUnits(Player player) {
        long total = countOwnedSpawnerItemUnits(player);
        UUID ownerId = player.getUniqueId();
        YamlConfiguration data = loadPlayerSpawnerData(ownerId);
        java.util.Set<String> indexed = new java.util.HashSet<>();
        for (String stored : data.getStringList("locations")) {
            String[] parts = splitLocationKey(stored);
            if (parts.length != 4) continue;
            World world = Bukkit.getWorld(parts[0]);
            if (world == null) continue;
            try {
                int x = Integer.parseInt(parts[1]);
                int z = Integer.parseInt(parts[3]);
                if (!world.isChunkLoaded(x >> 4, z >> 4) && !world.isChunkGenerated(x >> 4, z >> 4)) continue;
            } catch (NumberFormatException ignored) {
                continue;
            }
            String normalized = String.join(",", parts);
            indexed.add(normalized);
            total += Math.max(1, data.getInt("spawners." + normalized + ".stack-count", 1));
        }
        // Include any owned spawners already in loaded chunks if an older data index
        // missed them; do not force-load chunks just to render the preview page.
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                for (BlockState tile : chunk.getTileEntities()) {
                    if (!(tile instanceof CreatureSpawner spawner) || !ownerId.equals(getBlockOwner(spawner))) continue;
                    Location location = spawner.getLocation();
                    String key = world.getName() + "," + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
                    if (indexed.add(key)) total += getBlockCount(spawner);
                }
            }
        }
        return total;
    }

    /** Sells all plugin-managed spawners owned by this player, both placed and carried. */
    private void sellOwnedSpawners(Player player) {
        if (!pluginConfig.getBoolean("sell.enabled", true) || !pluginConfig.getBoolean("sell.spawners-enabled", true)) {
            sendMessage(player, "messages.spawner-sell-disabled");
            return;
        }
        if (economy == null) {
            sendMessage(player, "messages.economy-unavailable");
            return;
        }
        double unitPrice = getSpawnerSalePrice();
        if (unitPrice <= 0.0) {
            sendMessage(player, "messages.spawner-sell-disabled");
            return;
        }

        List<SpawnerData> placed = collectOwnedPlacedSpawners(player);
        Map<Integer, ItemStack> carried = new java.util.LinkedHashMap<>();
        long carriedUnits = 0L;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) continue;
            PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
            if (!pdc.has(itemTypeKey, PersistentDataType.STRING)) continue;
            String ownerText = pdc.get(itemOwnerKey, PersistentDataType.STRING);
            if (ownerText == null || !ownerText.equals(player.getUniqueId().toString())) continue;
            Integer units = pdc.get(itemCountKey, PersistentDataType.INTEGER);
            carried.put(slot, item.clone());
            carriedUnits += (long) item.getAmount() * Math.max(1, units == null ? 1 : units);
        }

        long placedUnits = placed.stream().mapToLong(SpawnerData::stackSize).sum();
        long totalUnits = carriedUnits + placedUnits;
        double totalValue = totalUnits * unitPrice;
        if (totalUnits <= 0L || !Double.isFinite(totalValue) || totalValue <= 0.0) {
            sendMessage(player, "messages.spawner-sell-empty");
            return;
        }

        // Remove the managed spawner items before depositing currency, so item-based
        // economy providers cannot accidentally consume the spawners during payment.
        List<SpawnerData> removedPlaced = new ArrayList<>();
        long actualUnits = carriedUnits;
        double actualValue = 0.0;
        boolean paid = false;
        try {
            for (Integer slot : carried.keySet()) player.getInventory().setItem(slot, null);

            for (SpawnerData snapshot : placed) {
                World world = Bukkit.getWorld(snapshot.worldName());
                if (world == null) continue;
                int chunkX = snapshot.x() >> 4;
                int chunkZ = snapshot.z() >> 4;
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    if (!world.isChunkGenerated(chunkX, chunkZ)) continue;
                    world.getChunkAt(chunkX, chunkZ);
                }
                Block block = world.getBlockAt(snapshot.x(), snapshot.y(), snapshot.z());
                if (!(block.getState() instanceof CreatureSpawner spawner)
                        || !player.getUniqueId().equals(getBlockOwner(spawner))) continue;
                // Record before touching the block so an exception during removal can
                // still restore the original state from its immutable snapshot.
                removedPlaced.add(snapshot);
                removeHologram(block);
                untrackSpawner(block);
                block.setType(Material.AIR, false);
            }

            long actualPlacedUnits = removedPlaced.stream().mapToLong(SpawnerData::stackSize).sum();
            actualUnits += actualPlacedUnits;
            actualValue = actualUnits * unitPrice;
            paid = actualUnits > 0L && Double.isFinite(actualValue)
                    && economy.deposit(player, actualValue, "Bimmalord Spawners spawner sale");
        } catch (RuntimeException ex) {
            getLogger().severe("Spawner sale transaction failed for " + player.getUniqueId() + ": " + ex.getMessage());
            paid = false;
        }

        if (!paid) {
            restoreSpawnerSale(player, carried, removedPlaced);
            sendMessage(player, "messages.spawner-sell-failed");
            return;
        }

        sendNotification(player, message("messages.spawner-sell-success", Map.of(
                "spawners", String.valueOf(actualUnits),
                "price", formatEconomy(actualValue))));
    }

    private void restoreSpawnerSale(Player player, Map<Integer, ItemStack> carried, List<SpawnerData> removedPlaced) {
        for (Map.Entry<Integer, ItemStack> entry : carried.entrySet()) {
            player.getInventory().setItem(entry.getKey(), entry.getValue());
        }
        for (SpawnerData snapshot : removedPlaced) {
            try {
                World world = Bukkit.getWorld(snapshot.worldName());
                if (world == null) continue;
                int chunkX = snapshot.x() >> 4;
                int chunkZ = snapshot.z() >> 4;
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    if (!world.isChunkGenerated(chunkX, chunkZ)) continue;
                    world.getChunkAt(chunkX, chunkZ);
                }
                Block block = world.getBlockAt(snapshot.x(), snapshot.y(), snapshot.z());
                block.setType(Material.SPAWNER, false);
                setSpawnerState(block, snapshot.entityType(), snapshot.stackSize(), snapshot.tier(), snapshot.ownerId(), snapshot.intervalLevel());
            } catch (RuntimeException ex) {
                getLogger().severe("Could not restore a spawner after a failed sale at " + snapshot.worldName() + ","
                        + snapshot.x() + "," + snapshot.y() + "," + snapshot.z() + ": " + ex.getMessage());
            }
        }
    }

    private static final List<String> SETTINGS_CURRENCIES = List.of("USD", "EUR", "GBP", "CAD", "AUD", "JPY");

    private void openSettingsMenu(Player player) {
        SettingsMenuHolder holder = new SettingsMenuHolder();
        holder.language = pluginConfig.getString("language", "en").equalsIgnoreCase("nl") ? "nl" : "en";
        String configuredCurrency = pluginConfig.getString("settings.currency", "USD");
        holder.currency = (configuredCurrency == null ? "USD" : configuredCurrency).toUpperCase(Locale.ROOT);
        if (!SETTINGS_CURRENCIES.contains(holder.currency)) holder.currency = "USD";
        holder.notifications = pluginConfig.getBoolean("settings.notifications", true);
        holder.compactGui = pluginConfig.getBoolean("settings.compact-gui", false);
        Inventory inv = Bukkit.createInventory(holder, settingsGui.getInt("size", 54),legacy( parseText(guiText(settingsGui.getString("title", "<gradient:#ffcf42:#fff0a0:#d78b16><bold>Settings</bold></gradient>")))));
        holder.inventory = inv;
        renderSettingsMenu(player, holder);
        player.openInventory(inv);
    }

    private String settingsCurrencyLabel(String currency) {
        String symbol = languageFile == null ? null : languageFile.getString("currency-symbols." + currency);
        if (symbol == null || symbol.isBlank()) {
            symbol = switch (currency) {
                case "EUR" -> "€"; case "GBP" -> "£"; case "CAD" -> "CA$";
                case "AUD" -> "A$"; case "JPY" -> "¥"; default -> "$";
            };
        }
        return "&2&l" + symbol + " &8&l(&e&l" + currency + "&8&l)";
    }

    private void renderSettingsMenu(Player player, SettingsMenuHolder holder) {
        Inventory inv = holder.inventory;
        inv.clear();
        if (settingsGui.contains("header.slot")) {
            inv.setItem(settingsGui.getInt("header.slot", 4), configuredGuiItem(settingsGui, "header", Material.PAPER, Map.of()));
        }
        inv.setItem(settingsGui.getInt("language.icon.slot", 10), configuredGuiItem(settingsGui, "language.icon", Material.COMPASS, Map.of()));
        inv.setItem(settingsGui.getInt("language.previous.slot", 11), configuredGuiItem(settingsGui, "language.previous", Material.ARROW, Map.of()));
        inv.setItem(settingsGui.getInt("language.value.slot", 13), configuredGuiItem(settingsGui, "language.value", Material.PAPER,
                Map.of("value", holder.language.equals("nl") ? "Dutch" : "English")));
        inv.setItem(settingsGui.getInt("language.next.slot", 15), configuredGuiItem(settingsGui, "language.next", Material.ARROW, Map.of()));

        inv.setItem(settingsGui.getInt("currency.icon.slot", 19), configuredGuiItem(settingsGui, "currency.icon", Material.GOLD_INGOT, Map.of()));
        inv.setItem(settingsGui.getInt("currency.previous.slot", 20), configuredGuiItem(settingsGui, "currency.previous", Material.ARROW, Map.of()));
        inv.setItem(settingsGui.getInt("currency.value.slot", 22), configuredGuiItem(settingsGui, "currency.value", Material.PAPER,
                Map.of("value", settingsCurrencyLabel(holder.currency))));
        inv.setItem(settingsGui.getInt("currency.next.slot", 24), configuredGuiItem(settingsGui, "currency.next", Material.ARROW, Map.of()));

        inv.setItem(settingsGui.getInt("notifications.icon.slot", 28), configuredGuiItem(settingsGui, "notifications.icon", Material.BELL, Map.of()));
        inv.setItem(settingsGui.getInt("notifications.previous.slot", 29), configuredGuiItem(settingsGui, "notifications.previous", Material.ARROW, Map.of()));
        inv.setItem(settingsGui.getInt("notifications.value.slot", 31), configuredGuiItem(settingsGui, "notifications.value", Material.PAPER,
                Map.of("value", guiText(holder.notifications ? "&2&lOn" : "&4&lOff"))));
        inv.setItem(settingsGui.getInt("notifications.next.slot", 33), configuredGuiItem(settingsGui, "notifications.next", Material.ARROW, Map.of()));

        inv.setItem(settingsGui.getInt("compact.icon.slot", 37), configuredGuiItem(settingsGui, "compact.icon", Material.NETHER_STAR, Map.of()));
        inv.setItem(settingsGui.getInt("compact.previous.slot", 38), configuredGuiItem(settingsGui, "compact.previous", Material.ARROW, Map.of()));
        inv.setItem(settingsGui.getInt("compact.value.slot", 40), configuredGuiItem(settingsGui, "compact.value", Material.PAPER,
                Map.of("value", guiText(holder.compactGui ? "&2&lOn" : "&4&lOff"))));
        inv.setItem(settingsGui.getInt("compact.next.slot", 42), configuredGuiItem(settingsGui, "compact.next", Material.ARROW, Map.of()));

        inv.setItem(settingsGui.getInt("back.slot", 50), configuredGuiItem(settingsGui, "back", Material.IRON_DOOR, Map.of()));
        inv.setItem(settingsGui.getInt("save.slot", 48), configuredGuiItem(settingsGui, "save", Material.NETHER_STAR, Map.of()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSellSettingsMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (!(holder instanceof SellMenuHolder) && !(holder instanceof SettingsMenuHolder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (holder instanceof SellMenuHolder) {
            int rawSlot = event.getRawSlot();
            List<Integer> confirmSlots = sellGui.getIntegerList("confirm.slots");
            if (confirmSlots.isEmpty()) confirmSlots = List.of(sellGui.getInt("confirm.slot", 29));
            List<Integer> cancelSlots = sellGui.getIntegerList("cancel.slots");
            if (cancelSlots.isEmpty()) cancelSlots = List.of(sellGui.getInt("cancel.slot", 33));
            if (confirmSlots.contains(rawSlot)) { player.closeInventory(); sellInventory(player); }
            else if (cancelSlots.contains(rawSlot)) openMainMenu(player);
            return;
        }

        SettingsMenuHolder settings = (SettingsMenuHolder) holder;
        int slot = event.getRawSlot();
        // Back/cross discards the temporary values; only Save/check writes to config.yml.
        if (slot == settingsGui.getInt("back.slot", 50)) { openMainMenu(player); return; }
        if (slot == settingsGui.getInt("save.slot", 48)) {
            if (!player.isOp()) {
                player.sendMessage(legacy(parseText(guiText("&cOnly OP players can change server settings."))));
                openMainMenu(player);
                return;
            }
            pluginConfig.set("language", settings.language);
            pluginConfig.set("settings.currency", settings.currency);
            pluginConfig.set("settings.notifications", settings.notifications);
            pluginConfig.set("settings.compact-gui", settings.compactGui);
            savePluginConfig();
            loadExternalFiles();
            openMainMenu(player);
            return;
        }
        if (!player.isOp()) {
            player.sendMessage(legacy(parseText(guiText("&cOnly OP players can change server settings."))));
            return;
        }

        if (slot == settingsGui.getInt("language.previous.slot", 11)
                || slot == settingsGui.getInt("language.next.slot", 15)) {
            settings.language = settings.language.equals("nl") ? "en" : "nl";
        } else if (slot == settingsGui.getInt("currency.previous.slot", 20)
                || slot == settingsGui.getInt("currency.next.slot", 24)) {
            int index = SETTINGS_CURRENCIES.indexOf(settings.currency);
            int direction = slot == settingsGui.getInt("currency.previous.slot", 20) ? -1 : 1;
            settings.currency = SETTINGS_CURRENCIES.get(Math.floorMod(index + direction, SETTINGS_CURRENCIES.size()));
        } else if (slot == settingsGui.getInt("notifications.previous.slot", 29)
                || slot == settingsGui.getInt("notifications.next.slot", 33)) {
            settings.notifications = !settings.notifications;
        } else if (slot == settingsGui.getInt("compact.previous.slot", 38)
                || slot == settingsGui.getInt("compact.next.slot", 42)) {
            settings.compactGui = !settings.compactGui;
        } else return;
        renderSettingsMenu(player, settings);
    }

    private void openSpawnerTypesMenu(Player player) {
        SpawnerTypesHolder holder = new SpawnerTypesHolder();
        Inventory inv = Bukkit.createInventory(holder, spawnerTypesGui.getInt("size", 27),legacy(
                parseText(centerInventoryTitle(guiText(spawnerTypesGui.getString("title", "<gradient:#0b4c54:#4e9380:#0b4c54><bold>Spawner Shop</bold></gradient>"))))));
        holder.inventory = inv;
        int slot = 0;
        if (spawnerTypesGui.isConfigurationSection("spawners")) {
            for (String key : spawnerTypesGui.getConfigurationSection("spawners").getKeys(false)) {
                String path = "spawners." + key;
                EntityType type;
                try { type = EntityType.valueOf(spawnerTypesGui.getString(path + ".entity-type", "IRON_GOLEM").toUpperCase(Locale.ROOT)); }
                catch (IllegalArgumentException ex) { getLogger().warning("Invalid spawner entity type in gui/spawner-types.yml: " + key); continue; }
                int itemSlot = spawnerTypesGui.getInt(path + ".slot", slot++);
                double price = pluginConfig.getDouble("shop.spawner-prices." + type.name(), pluginConfig.getDouble("shop.spawner-price", 250000.0));
                Map<String, String> placeholders = Map.of(
                        "price", economy == null ? "N/A" : formatEconomy(price),
                        "type", pretty(type),
                        "unupgraded", localized("unupgraded", "Unupgraded"));
                // Respect the configured name/lore as well as a configured Vanilla/Nexo/ItemsAdder icon.
                ItemStack shopSpawner = configuredGuiItem(spawnerTypesGui, path, Material.SPAWNER, placeholders);
                inv.setItem(itemSlot, shopSpawner);
                holder.slotToType.put(itemSlot, type);
            }
        }
        inv.setItem(spawnerTypesGui.getInt("back.slot", 53), configuredGuiItem(spawnerTypesGui, "back", Material.IRON_DOOR, Map.of()));
        inv.setItem(spawnerTypesGui.getInt("player-head.slot", 45), createPlayerInfoHead(player, spawnerTypesGui, "player-head"));
        player.openInventory(inv);
    }

    private void purchaseSpawner(Player player, EntityType type) {
        double price = pluginConfig.getDouble("shop.spawner-prices." + type.name(), pluginConfig.getDouble("shop.spawner-price", 250000.0));
        if (!Double.isFinite(price) || price < 0 || economy == null) { sendMessage(player, "messages.economy-unavailable"); return; }
        if (!economy.has(player, price)) { player.sendMessage(message("messages.insufficient-funds", Map.of("price", formatEconomy(price)))); return; }
        var response = economy.withdrawPlayer(player, price);
        if (!response.transactionSuccess()) { player.sendMessage(message("messages.payment-failed", Map.of("error", String.valueOf(response.errorMessage)))); return; }
        recordSpawnerPurchase(player, type);
        ItemStack spawnerItem = createSpawnerItem(type, 1, -1, player.getUniqueId());
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(spawnerItem);
        overflow.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
        // The purchase confirmation must identify the actual base tier, not just its name.
        // A newly purchased spawner is stored as tier -1 until the first tier upgrade.
        Component unupgradedNameComponent = spawnerNameComponent(type, -1)
                .append(Component.text(" "))
                .append(tierStatusComponent(-1));
        String nextTierName = type == EntityType.IRON_GOLEM ? tierMaterialNameText(0) : "&fTier 1";
        sendNotification(player, messageWithComponents("messages.spawner-purchased", unupgradedNameComponent,
                parseText(nextTierName), Map.of("price", formatEconomy(price))));
    }

    private void loadStackUpgradeData() {
        stackUpgradeDataFile = new java.io.File(dataDirectory, "stack-upgrades.yml");
        if (!stackUpgradeDataFile.exists()) {
            try {
                if (!dataDirectory.exists()) dataDirectory.mkdirs();
                stackUpgradeDataFile.createNewFile();
            } catch (IOException ex) {
                getLogger().severe("Could not create stack-upgrades.yml: " + ex.getMessage());
            }
        }
        stackUpgradeData = YamlConfiguration.loadConfiguration(stackUpgradeDataFile);
    }

    private void saveStackUpgradeData() {
        if (stackUpgradeData == null || stackUpgradeDataFile == null) return;
        try {
            stackUpgradeData.save(stackUpgradeDataFile);
        } catch (IOException ex) {
            getLogger().severe("Could not save stack-upgrades.yml: " + ex.getMessage());
        }
    }

    private int getStackUpgradeLevel(UUID owner) {
        if (owner == null || stackUpgradeData == null) return 0;
        return Math.max(0, stackUpgradeData.getInt("players." + owner + ".level", 0));
    }

    private int getStackUpgradeIncrease() {
        return Math.max(1, pluginConfig.getInt("stack-upgrades.increase-per-level", 16));
    }

    private int getConfiguredMaximumStack() {
        return Math.max(getMaxStack(), pluginConfig.getInt("stack-upgrades.maximum-stack", 256));
    }

    private int getMaxStack(UUID owner) {
        int base = getMaxStack();
        if (owner == null || !pluginConfig.getBoolean("stack-upgrades.enabled", true)) return base;
        int level = getStackUpgradeLevel(owner);
        long capacity = (long) base + (long) level * getStackUpgradeIncrease();
        return (int) Math.min(getConfiguredMaximumStack(), Math.max(base, capacity));
    }

    private int getMaximumStackUpgradeLevel() {
        int extra = Math.max(0, getConfiguredMaximumStack() - getMaxStack());
        return (extra + getStackUpgradeIncrease() - 1) / getStackUpgradeIncrease();
    }

    private double getNextStackUpgradePrice(int currentLevel) {
        double base = pluginConfig.getDouble("stack-upgrades.base-price", 125000.0);
        double multiplier = Math.max(1.0, pluginConfig.getDouble("stack-upgrades.price-multiplier", 2.5));
        double price = base * Math.pow(multiplier, Math.max(0, currentLevel));
        return Double.isFinite(price) ? price : Double.MAX_VALUE;
    }

    private void purchaseStackUpgrade(Player player) {
        if (!pluginConfig.getBoolean("stack-upgrades.enabled", true)) {
            player.sendMessage(message("messages.stack-upgrade-disabled"));
            return;
        }
        int level = getStackUpgradeLevel(player.getUniqueId());
        int maximumLevel = getMaximumStackUpgradeLevel();
        if (level >= maximumLevel || getMaxStack(player.getUniqueId()) >= getConfiguredMaximumStack()) {
            player.sendMessage(message("messages.stack-upgrade-max"));
            return;
        }
        if (economy == null) {
            sendMessage(player, "messages.economy-unavailable");
            return;
        }
        double price = getNextStackUpgradePrice(level);
        if (!Double.isFinite(price) || price <= 0.0) {
            sendMessage(player, "messages.invalid-price");
            return;
        }
        if (!economy.has(player, price)) {
            player.sendMessage(message("messages.insufficient-funds", Map.of("price", formatEconomy(price))));
            return;
        }
        var response = economy.withdrawPlayer(player, price);
        if (!response.transactionSuccess()) {
            player.sendMessage(message("messages.payment-failed", Map.of("error", String.valueOf(response.errorMessage))));
            return;
        }
        int newLevel = level + 1;
        stackUpgradeData.set("players." + player.getUniqueId() + ".level", newLevel);
        stackUpgradeData.set("players." + player.getUniqueId() + ".last-upgrade", System.currentTimeMillis());
        saveStackUpgradeData();
        int newCapacity = getMaxStack(player.getUniqueId());
        sendNotification(player, message("messages.stack-upgrade-purchased", Map.of(
                "level", String.valueOf(newLevel), "capacity", String.valueOf(newCapacity), "price", formatEconomy(price))));
        openUpgradeCategoriesMenu(player);
    }

    private boolean isGuiContentSlot(YamlConfiguration source, int slot) {
        List<String> rows = source.getStringList("item-layout");
        if (rows.isEmpty()) return true;
        int row = slot / 9;
        int col = slot % 9;
        if (row >= rows.size()) return false;
        String line = rows.get(row).replace(" ", "");
        return col < line.length() && line.charAt(col) == '1';
    }

    /** Translates every GUI title, button name and lore line at render time. */
    private String guiText(String input) {
        if (input == null || input.isEmpty()) return input;
        boolean dutch = pluginConfig != null && pluginConfig.getString("language", "en").equalsIgnoreCase("nl");

        // Keep English as the source language used by the bundled GUI YAML files.
        // Longer phrases are replaced first so smaller words cannot break a full phrase.
        String[][] translations = {
            {"{player}'s Spawners", "Spawners van {player}"},
            {"Spawner Stack Information", "Spawnerstackinformatie"},
            {"Spawner Holograms", "Spawner Hologrammen"},
            {"Spawn Interval Upgrade", "Spawninterval-upgrade"},
            {"Spawn Interval Upgrades", "Spawninterval-upgrades"},
            {"Interval Upgrades", "Interval-upgrades"},
            {"Spawner Stacks", "Spawnerstacks"},
            {"Spawner Shop", "Spawnerwinkel"},
            {"Spawner Info", "Spawner Info"},
            {"Tier Upgrade", "Tier Upgrade"},
            {"Interval Upgrade", "Interval Upgrade"},
            {"Stack Upgrade", "Stack Upgrade"},
            {"Manage Spawners", "Spawner Beheren"},
            {"Manage Spawners", "Spawners beheren"},
            {"Back to Main Shop", "Terug naar hoofdmenu"},
            {"Back to Spawners", "Terug naar spawners"},
            {"Iron Golem Spawner", "IJzergolem-spawner"},
            {"Iron Golem", "IJzergolem"},
            {"Fire Opal Gem", "Fire Opal-edelsteen"},
            {"Copper Ingots", "Koperbaren"},
            {"Iron Ingots", "IJzerbaren"},
            {"Gold Ingots", "Goudbaren"},
            {"Current interval level:", "Huidig intervalniveau:"},
            {"Spawn Interval Level:", "Spawnintervalniveau:"},
            {"Current language:", "Huidige taal:"},
            {"Current stack capacity:", "Huidige stackcapaciteit:"},
            {"Next stack capacity:", "Nieuwe stackcapaciteit:"},
            {"Upgrade cost:", "Kosten upgrade:"},
            {"Sellable drops:", "Verkoopbare drops:"},
            {"Total Price:", "Totale prijs:"},
            {"Drops ready to sell:", "Drops klaar om te verkopen:"},
            {"Sell your drops?", "Je drops verkopen?"},
            {"Sell configured drops from your inventory.", "Verkoop ingestelde drops uit je inventaris."},
            {"drops from your inventory.", "drops uit je inventaris."},
            {"Click to purchase this upgrade", "Klik om deze upgrade te kopen"},
            {"Sellable item count:", "Aantal verkoopbare items:"},
            {"Only items listed in sell.prices are counted.", "Alleen items die in sell.prices staan tellen mee."},
            {"Sell all configured items in your inventory.", "Verkoop alle ingestelde items uit je inventaris."},
            {"Sell configured items from your inventory.", "Verkoop ingestelde items uit je inventaris."},
            {"You do not own any registered spawners.", "Je hebt geen geregistreerde spawners."},
            {"You do not own any stacks of this tier.", "Je hebt geen stacks van deze tier."},
            {"New spawners start unupgraded.", "Nieuwe spawners beginnen zonder upgrades."},
            {"Return to the main shop menu.", "Ga terug naar het hoofdmenu."},
            {"Return to the main shop.", "Ga terug naar de hoofdshop."},
            {"Return to your spawner overview.", "Ga terug naar je spawneroverzicht."},
            {"Return to your spawner stacks.", "Ga terug naar je spawnerstacks."},
            {"Return to the tier selection.", "Ga terug naar de tierselectie."},
            {"Configure the global spawner settings.", "Pas de algemene spawnerinstellingen aan."},
            {"Click to reduce the spawn interval", "Klik om de spawninterval te verkorten"},
            {"Click to purchase this spawner", "Klik om deze spawner te kopen"},
            {"Click to switch between EN and NL", "Klik om te wisselen tussen EN en NL"},
            {"Choose one of your ", "Kies een van je "},
            {" spawner stacks.", " spawnerstacks."},
            {"Unlock previous level first", "Ontgrendel eerst het vorige level"},
            {"Cost for the whole stack:", "Kosten voor de hele stack:"},
            {"Cost for whole stack:", "Kosten voor de hele stack:"},
            {"Price is calculated per spawner.", "De prijs wordt per spawner berekend."},
            {"Only items listed in sell.prices are counted.", "Alleen items uit sell.prices tellen mee."},
            {"Improve the spawn interval.", "Verbeter de spawninterval."},
            {"View your spawners and stacks.", "Bekijk je spawners en stacks."},
            {"Buy new spawners.", "Koop nieuwe spawners."},
            {"Change plugin settings.", "Wijzig de plugininstellingen."},
            {"Click to continue", "Klik om verder te gaan"},
            {"Click to purchase", "Klik om te kopen"},
            {"Click to confirm", "Klik om te bevestigen"},
            {"Click to upgrade", "Klik om te upgraden"},
            {"Click to open", "Klik om te openen"},
            {"Click to toggle", "Klik om aan of uit te zetten"},
            {"Return to the main menu.", "Ga terug naar het hoofdmenu."},
            {"Close this menu.", "Sluit dit menu."},
            {"You receive:", "Je ontvangt:"},
            {"Spawner count:", "Aantal spawners:"},
            {"Current tier:", "Huidige tier:"},
            {"Current tier", "Huidige tier"},
            {"Stack size:", "Stackgrootte:"},
            {"Price per spawner:", "Prijs per spawner:"},
            {"Total price:", "Totale prijs:"},
            {"Sellable item count:", "Aantal verkoopbare items:"},
            {"Settings", "Instellingen"},
            {"Server Settings", "Serverinstellingen"},
            {"&7Notifications &aon &7or &coff", "&7Meldingen &aaan &7of &cuit"},
            {"&7Compact GUI &aon &7or &coff", "&7Compacte GUI &aaan &7of &cuit"},
            {"&2&lOn", "&2&lAan"},
            {"&4&lOff", "&4&lUit"},
            {"&2On", "&2Aan"},
            {"&4Off", "&4Uit"},
            {"Notifications", "Meldingen"},
            {"Compact GUI", "Compacte GUI"},
            {"English", "Engels"},
            {"Dutch", "Nederlands"},
            {"Currency", "Valuta"},
            {"Choose the plugin language.", "Kies de plugintaal."},
            {"Choose the display currency.", "Kies de weergavevaluta."},
            {"Show purchase and upgrade confirmations.", "Toon aankoop- en upgradebevestigingen."},
            {"Shorten descriptive item tooltips.", "Verkort omschrijvende item-uitleg."},
            {"Previous language", "Vorige taal"},
            {"Next language", "Volgende taal"},
            {"Previous currency", "Vorige valuta"},
            {"Next currency", "Volgende valuta"},
            {"Toggle notifications", "Meldingen wisselen"},
            {"Toggle compact mode", "Compacte modus wisselen"},
            {"Discard changes and return.", "Verwerp wijzigingen en ga terug."},
            {"Save all settings and return.", "Sla alle instellingen op en ga terug."},
            {"Selected language", "Geselecteerde taal"},
            {"Save", "Opslaan"},
            {"Save Settings", "Instellingen opslaan"},
            {"Display format only, does not convert balances.", "Alleen weergave, saldo's worden niet omgerekend."},
            {"Notifications on or off", "Meldingen aan of uit"},
            {"Compact GUI on or off", "Compacte GUI aan of uit"},
            {"Current language", "Huidige taal"},
            {"Holograms: &fOn", "Hologrammen: &fAan"},
            {"&fOn", "&fAan"},
            {"Holograms: &fOff", "Hologrammen: &fUit"},
            {"&fOff", "&fUit"},
            {"Holograms:", "Hologrammen:"},
            {"Balance:", "Saldo:"},
            {"Price:", "Prijs:"},
            {"World:", "Wereld:"},
            {"Location:", "Locatie:"},
            {"Material:", "Materiaal:"},
            {"Interval:", "Interval:"},
            {"Tier:", "Tier:"},
            {"Already unlocked", "Al ontgrendeld"},
            {"No spawner stacks found", "Geen spawnerstacks gevonden"},
            {"No spawners found", "Geen spawners gevonden"},
            {"Spawner Stack", "Spawnerstack"},
            {"Sale Summary", "Verkoopoverzicht"},
            {"Confirm Sale", "Verkoop bevestigen"},
            {"Cancel", "Annuleren"},
            {"Settings", "Instellingen"},
            {"Language", "Taal"},
            {"Shop", "Winkel"},
            {"Sell", "Verkoop"},
            {"Spawner Sale", "Verkoop"},
            {"Sell your spawners?", "Verkoop je spawners?"},
            {"Sell all your own spawners.", "Verkoop al je eigen spawners."},
            {"Your own spawners", "Je eigen spawners"},
            {"Main Menu", "Hoofdmenu"},
            {"Your Spawners", "Jouw spawners"},
            {"Spawner", "Spawner"},
            {"Close", "Sluiten"},
            {"BACK", "TERUG"},
            {"Back", "Terug"},
            {"Unlocked", "Ontgrendeld"},
            {"Locked", "Vergrendeld"},
            {"Coal", "Steenkool"},
            {"Copper", "Koper"},
            {"Iron", "IJzer"},
            {"Gold", "Goud"},
            {"Diamond", "Diamant"},
            {"Emerald", "Smaragd"},
        };

        String result = input;
        java.util.Arrays.sort(translations, (a, b) -> Integer.compare(
                dutch ? b[0].length() : b[1].length(),
                dutch ? a[0].length() : a[1].length()));
        for (String[] pair : translations) {
            String source = dutch ? pair[0] : pair[1];
            String target = dutch ? pair[1] : pair[0];
            result = result.replace(source, target);
        }
        return result;
    }

    /**
     * Creates a plugin-owned Fire Opal item from a YAML provider section.
     * Existing configurations without item-id retain the original Fire Opal Gem behavior.
     */
    private ItemStack createConfiguredBuiltinFireOpalItem(YamlConfiguration source, String path) {
        String id = source.getString(path + ".item-id", "fireopal_gem");
        if (id == null || id.isBlank()) id = "fireopal_gem";
        return createFireOpalItem(id);
    }

    /** Converts a supported internal Fire Opal ID into its optional sell.prices key. */
    private String builtInFireOpalPriceKey(String id) {
        if (id == null || id.isBlank()) return "";
        return switch (id.trim().toLowerCase(Locale.ROOT)) {
            case "fireopal_gem" -> "FIRE_OPAL_GEM";
            case "fireopal_block" -> "FIRE_OPAL_BLOCK";
            case "fireopal_sword" -> "FIRE_OPAL_SWORD";
            case "fireopal_pickaxe" -> "FIRE_OPAL_PICKAXE";
            case "fireopal_axe" -> "FIRE_OPAL_AXE";
            case "fireopal_shovel" -> "FIRE_OPAL_SHOVEL";
            case "fireopal_hoe" -> "FIRE_OPAL_HOE";
            case "fireopal_helmet" -> "FIRE_OPAL_HELMET";
            case "fireopal_chestplate" -> "FIRE_OPAL_CHESTPLATE";
            case "fireopal_leggings" -> "FIRE_OPAL_LEGGINGS";
            case "fireopal_boots" -> "FIRE_OPAL_BOOTS";
            default -> "";
        };
    }

    /** Creates the configured base icon for any YAML-backed GUI item. */
    private ItemStack configuredGuiIcon(YamlConfiguration source, String path, Material fallback) {
        // An item-specific provider overrides the global GUI provider setting.
        String defaultProvider = pluginConfig.getString("gui-item-provider", "VANILLA");
        String provider = source.getString(path + ".provider", defaultProvider);
        provider = provider == null ? "VANILLA" : provider.trim().toUpperCase(Locale.ROOT);
        String id = source.getString(path + ".item-id", "");
        ItemStack custom = null;

        switch (provider) {
            case "VANILLA", "MATERIAL" -> { /* use the configured Bukkit material below */ }
            case "NEXO" -> {
                if (pluginConfig.getBoolean("integrations.nexo.enabled", true)) custom = getNexoItem(id);
                if (custom == null) warnIntegrationOnce("gui-nexo:" + path + ":" + id,
                        "GUI icon " + path + " could not load Nexo item '" + id + "'. Check that Nexo is installed, enabled and that item-id exists; using the configured material fallback.");
            }
            case "ITEMSADDER", "ITEMS_ADDER" -> {
                if (pluginConfig.getBoolean("integrations.itemsadder.enabled", true)) custom = getItemsAdderItem(id);
                if (custom == null) warnIntegrationOnce("gui-itemsadder:" + path + ":" + id,
                        "GUI icon " + path + " could not load ItemsAdder item '" + id + "'. Check that ItemsAdder is installed, enabled and that item-id exists; using the configured material fallback.");
            }
            case "BUILTIN", "INTERNAL" -> {
                custom = createConfiguredBuiltinFireOpalItem(source, path);
                if (custom == null) warnIntegrationOnce("gui-builtin:" + path + ":" + id,
                        "GUI icon " + path + " references unknown built-in item-id '" + id
                                + "'. Supported IDs: fireopal_gem, fireopal_block, fireopal_sword, fireopal_pickaxe, "
                                + "fireopal_axe, fireopal_shovel, fireopal_hoe, fireopal_helmet, fireopal_chestplate, "
                                + "fireopal_leggings and fireopal_boots; using the configured material fallback.");
            }
            default -> warnIntegrationOnce("gui-provider:" + path + ":" + provider,
                    "GUI icon " + path + " uses unknown provider '" + provider + "'. Use VANILLA, BUILTIN, NEXO or ITEMSADDER; using the configured material fallback.");
        }

        if (custom != null && !custom.getType().isAir()) return custom.clone();
        Material material = Material.matchMaterial(source.getString(path + ".material", fallback.name()));
        return new ItemStack(material == null || material.isAir() ? fallback : material);
    }

    private void warnIntegrationOnce(String key, String message) {
        if (integrationWarningKeys.add(key)) getLogger().warning(message);
    }

    private ItemStack configuredGuiItem(YamlConfiguration source, String path, Material fallback, Map<String, String> placeholders) {
        ItemStack item = configuredGuiIcon(source, path, fallback);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        String name = source.getString(path + ".name", "&f" + path);
        for (var entry : placeholders.entrySet()) name = name.replace("{" + entry.getKey() + "}", entry.getValue());
        name = guiText(name);
        meta.setDisplayName(legacy(parseText(name)));
        List<Component> lore = new ArrayList<>();
        List<String> loreLines = source.getStringList(path + ".lore");
        // Compact mode shortens descriptive GUI tooltips while preserving full dynamic price/status details.
        if (pluginConfig != null && pluginConfig.getBoolean("settings.compact-gui", false)
                && source != settingsGui && loreLines.size() > 1) {
            // Keep the first description plus any lines carrying dynamic values such as prices/counts.
            List<String> compactLore = new ArrayList<>();
            compactLore.add(loreLines.get(0));
            for (int i = 1; i < loreLines.size(); i++) {
                String line = loreLines.get(i);
                if (line.matches(".*\\{[a-zA-Z0-9_-]+}.*")) compactLore.add(line);
            }
            loreLines = compactLore;
        }
        for (String line : loreLines) {
            for (var entry : placeholders.entrySet()) line = line.replace("{" + entry.getKey() + "}", entry.getValue());
            lore.add(parseText(guiText(line)));
        }
        if (!lore.isEmpty()) meta.setLore(legacyLore(lore));
        item.setItemMeta(meta);
        return item;
    }

    private String[] splitLocationKey(String stored) {
        // Accept legacy pipe-delimited keys but write all current data with commas.
        return stored.contains(",") ? stored.split(",", 4) : stored.split("\\|", 4);
    }

    private void openSpawnerListMenu(Player player) {
        Map<String, CreatureSpawner> owned = new java.util.LinkedHashMap<>();
        UUID ownerId = player.getUniqueId();
        YamlConfiguration playerData = loadPlayerSpawnerData(ownerId);
        for (String stored : new ArrayList<>(playerData.getStringList("locations"))) {
            String[] parts = splitLocationKey(stored);
            if (parts.length != 4) continue;
            World world = Bukkit.getWorld(parts[0]);
            if (world == null) continue;
            try {
                int x = Integer.parseInt(parts[1]), y = Integer.parseInt(parts[2]), z = Integer.parseInt(parts[3]);
                world.getChunkAt(x >> 4, z >> 4);
                Block block = world.getBlockAt(x, y, z);
                if (block.getType() == Material.SPAWNER && block.getState() instanceof CreatureSpawner spawner
                        && ownerId.equals(getBlockOwner(spawner))) {
                    owned.put(stored, spawner);
                } else {
                    untrackSpawnerLocation(ownerId, stored);
                }
            } catch (NumberFormatException ignored) {
                untrackSpawnerLocation(ownerId, stored);
            }
        }
        // Reconcile loaded owned spawners into this player's file.
        for (World world : Bukkit.getWorlds()) for (Chunk chunk : world.getLoadedChunks())
            for (BlockState tile : chunk.getTileEntities()) if (tile instanceof CreatureSpawner spawner && ownerId.equals(getBlockOwner(spawner))) {
                trackSpawner(spawner.getBlock());
                Location l = spawner.getLocation();
                owned.put(world.getName()+","+l.getBlockX()+","+l.getBlockY()+","+l.getBlockZ(), spawner);
            }

        SpawnerListHolder holder = new SpawnerListHolder();
        Inventory inv = Bukkit.createInventory(holder, spawnersGui.getInt("size", 54),legacy(
                parseText(guiText(spawnersGui.getString("title", "<gradient:#ffcf42:#fff0a0:#d78b16><bold>{player}'s Spawners</bold></gradient>"))
                        .replace("{player}", player.getName()).replace("{uuid}", player.getUniqueId().toString()))));
        holder.inventory = inv;
        int backSlot = spawnersGui.getInt("back.slot", 53);
        int slot = Math.max(0, spawnersGui.getInt("first-slot", 0));
        for (CreatureSpawner spawner : owned.values()) {
            while (slot < inv.getSize() && (!isGuiContentSlot(spawnersGui, slot) || slot == backSlot)) slot++;
            if (slot >= inv.getSize()) break;
            Location l=spawner.getLocation(); int tier=getBlockTier(spawner,0); int count=getBlockCount(spawner);
            Map<String,String> values = Map.of("world", l.getWorld().getName(), "x", String.valueOf(l.getBlockX()),
                    "y", String.valueOf(l.getBlockY()), "z", String.valueOf(l.getBlockZ()), "tier", tier < 0 ? "&c" + localized("unupgraded", "Unupgraded") : tierMaterialNameText(tier), "count", String.valueOf(count));
            int itemSlot = slot++;
            inv.setItem(itemSlot, configuredGuiItem(spawnersGui, "spawner-item", Material.SPAWNER, values));
            holder.slotToLocation.put(itemSlot, l.clone());
        }
        if (owned.isEmpty()) inv.setItem(spawnersGui.getInt("empty-slot", 22), configuredGuiItem(spawnersGui, "empty", Material.BARRIER, Map.of()));
        inv.setItem(backSlot, configuredGuiItem(spawnersGui, "back", Material.IRON_DOOR, Map.of()));
        inv.setItem(spawnersGui.getInt("player-head.slot", 45), createPlayerInfoHead(player, spawnersGui, "player-head"));
        player.openInventory(inv);
    }

    private void openSpawnerDetailsMenu(Player player, Location location) {
        Block block = location.getBlock();
        if (block.getType() != Material.SPAWNER || !(block.getState() instanceof CreatureSpawner spawner)
                || !player.getUniqueId().equals(getBlockOwner(spawner))) {
            player.sendMessage(legacy(Component.text("That spawner is no longer available or is not yours.")));
            openSpawnerListMenu(player);
            return;
        }
        Location l = spawner.getLocation();
        int tier = getBlockTier(spawner, 0);
        int intervalLevel = getBlockIntervalLevel(spawner);
        String intervalPath = "tiers.tier-" + Math.max(0, tier) + ".upgrades.level-" + intervalLevel;
        double intervalMin = spawnIntervalUpgrades.getDouble(intervalPath + ".min-seconds", 20.0);
        double intervalMax = spawnIntervalUpgrades.getDouble(intervalPath + ".max-seconds", 50.0);
        String intervalText = intervalMin == intervalMax
                ? formatSeconds(intervalMin)
                : formatSeconds(intervalMin) + " - " + formatSeconds(intervalMax);
        double displayedPrice = pluginConfig.getDouble("shop.spawner-price", 125000.0);
        Map<String, String> values = Map.of(
                "type", pretty(spawner.getSpawnedType()), "world", l.getWorld().getName(),
                "x", String.valueOf(l.getBlockX()), "y", String.valueOf(l.getBlockY()),
                "z", String.valueOf(l.getBlockZ()), "tier", tier < 0 ? "&c" + localized("unupgraded", "Unupgraded") : tierMaterialNameText(tier),
                "count", String.valueOf(getBlockCount(spawner)), "interval", intervalText,
                "price", economy == null ? "N/A" : formatEconomy(displayedPrice));
        SpawnerDetailsHolder holder = new SpawnerDetailsHolder(l, player.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, detailsGui.getInt("size", 27),legacy(
                parseText(guiText(detailsGui.getString("title", "<gradient:#ffcf42:#fff0a0:#d78b16><bold>Spawner Info</bold></gradient>")))));
        holder.inventory = inv;
        inv.setItem(detailsGui.getInt("info.slot", 13), configuredGuiItem(detailsGui, "info", Material.SPAWNER, values));
        inv.setItem(detailsGui.getInt("upgrade.slot", 29), configuredGuiItem(detailsGui, "upgrade", Material.OBSERVER, Map.of()));
        inv.setItem(detailsGui.getInt("back.slot", 33), configuredGuiItem(detailsGui, "back", Material.ARROW, Map.of()));
        player.openInventory(inv);
    }

    private void addSpawnerListEntry(Map<String, String> entries, World world, CreatureSpawner spawner) {
        Location loc = spawner.getLocation();
        String key = world.getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
        int tier = getBlockTier(spawner, 0);
        entries.put(key, "&7• &f" + pretty(spawner.getSpawnedType()) + " &7| "
                + "&e" + (tier < 0 ? localized("unupgraded", "Unupgraded") : dropName(tier)) + " &7| &bx" + getBlockCount(spawner)
                + " &7| &f" + world.getName() + " " + loc.getBlockX() + ", "
                + loc.getBlockY() + ", " + loc.getBlockZ() + "");
    }

    private java.io.File playerSpawnerFolder() {
        java.io.File folder = new java.io.File(dataDirectory, "spawners");
        if (!folder.exists() && !folder.mkdirs()) {
            getLogger().severe("Could not create spawners data folder: " + folder.getAbsolutePath());
        }
        return folder;
    }

    private java.io.File playerSpawnerFile(UUID owner) {
        return new java.io.File(playerSpawnerFolder(), owner.toString() + ".yml");
    }

    /** Creates the spawners folder and preloads every valid per-player YAML file on startup. */
    private void loadAllPlayerSpawnerFiles() {
        playerSpawnerData.clear();
        java.io.File folder = playerSpawnerFolder();
        java.io.File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) return;
        for (java.io.File file : files) {
            String filename = file.getName();
            try {
                UUID owner = UUID.fromString(filename.substring(0, filename.length() - 4));
                YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
                normalizePlayerSpawnerData(data);
                // Persist legacy pipe-delimited location keys as comma-delimited keys on startup.
                data.save(file);
                playerSpawnerData.put(owner, data);
                refreshApiSpawnerCache(owner, data);
            } catch (IllegalArgumentException ex) {
                getLogger().warning("Ignoring spawner data file with invalid UUID name: " + filename);
            } catch (IOException ex) {
                getLogger().severe("Could not save normalized spawner data file " + filename + ": " + ex.getMessage());
            }
        }
        getLogger().info("Loaded " + playerSpawnerData.size() + " player spawner data file(s).");
    }

    private YamlConfiguration loadPlayerSpawnerData(UUID owner) {
        return playerSpawnerData.computeIfAbsent(owner, id -> {
            YamlConfiguration data = YamlConfiguration.loadConfiguration(playerSpawnerFile(id));
            normalizePlayerSpawnerData(data);
            refreshApiSpawnerCache(id, data);
            return data;
        });
    }

    private void normalizePlayerSpawnerData(YamlConfiguration data) {
        List<String> oldLocations = new ArrayList<>(data.getStringList("locations"));
        List<String> newLocations = new ArrayList<>();
        for (String oldKey : oldLocations) {
            String[] parts = splitLocationKey(oldKey);
            if (parts.length != 4) continue;
            String newKey = String.join(",", parts);
            if (!newLocations.contains(newKey)) newLocations.add(newKey);
            if (!oldKey.equals(newKey)) {
                String oldPath = "spawners." + oldKey;
                String newPath = "spawners." + newKey;
                if (data.contains(oldPath + ".tier")) data.set(newPath + ".tier", data.getInt(oldPath + ".tier", -1));
                if (data.contains(oldPath + ".stack-count")) data.set(newPath + ".stack-count", data.getInt(oldPath + ".stack-count", 1));
                data.set(oldPath, null);
            }
        }
        if (!oldLocations.equals(newLocations)) {
            data.set("locations", newLocations);
            // The normalized data is persisted by savePlayerSpawnerData on the next change.
        }
    }

    private void refreshApiSpawnerCache(UUID owner, YamlConfiguration data) {
        List<SpawnerData> snapshots = new ArrayList<>();
        if (data != null) {
            for (String stored : data.getStringList("locations")) {
                String[] parts = splitLocationKey(stored);
                if (parts.length != 4) continue;
                try {
                    int x = Integer.parseInt(parts[1]);
                    int y = Integer.parseInt(parts[2]);
                    int z = Integer.parseInt(parts[3]);
                    String base = "spawners." + stored;
                    String typeName = data.getString(base + ".type", "IRON_GOLEM");
                    EntityType type;
                    try { type = EntityType.valueOf(typeName.toUpperCase(Locale.ROOT)); }
                    catch (IllegalArgumentException ex) { type = EntityType.IRON_GOLEM; }
                    int tier = Math.max(-1, Math.min(6, data.getInt(base + ".tier", -1)));
                    int count = Math.max(1, Math.min(getMaxStack(owner), data.getInt(base + ".stack-count", 1)));
                    int interval = Math.max(0, Math.min(7, data.getInt(base + ".spawn-interval-level", 0)));
                    snapshots.add(new SpawnerData(owner, parts[0], x, y, z, type, tier, count, interval));
                } catch (NumberFormatException ignored) {
                    // Ignore invalid historical index entries; normal menu cleanup handles stale entries.
                }
            }
        }
        if (snapshots.isEmpty()) apiSpawnerCache.remove(owner);
        else apiSpawnerCache.put(owner, List.copyOf(snapshots));
    }

    private void savePlayerSpawnerData(UUID owner, YamlConfiguration data) {
        playerSpawnerData.put(owner, data);
        refreshApiSpawnerCache(owner, data);
        try {
            data.save(playerSpawnerFile(owner));
        } catch (IOException ex) {
            getLogger().severe("Could not save spawner locations for " + owner + ": " + ex.getMessage());
        }
    }

    /** Returns the public API facade for integrations with other plugins. */
    public BimmalordSpawnersAPI getAPI() {
        return api;
    }

    /** Internal bridge used by the public API; cached snapshots are immutable. */
    public List<SpawnerData> apiGetSpawners(UUID ownerId) {
        if (ownerId == null) return List.of();
        return apiSpawnerCache.getOrDefault(ownerId, List.of());
    }

    /** Internal bridge used by the public API; must run on the primary server thread. */
    public Optional<SpawnerData> apiGetSpawnerAt(Location location) {
        requirePrimaryThread("getSpawnerAt");
        if (location == null || location.getWorld() == null) return Optional.empty();
        World world = location.getWorld();
        int x = location.getBlockX(), y = location.getBlockY(), z = location.getBlockZ();
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return Optional.empty();
        Block block = world.getBlockAt(x, y, z);
        if (block.getType() != Material.SPAWNER || !(block.getState() instanceof CreatureSpawner spawner)) return Optional.empty();
        return Optional.ofNullable(createSpawnerSnapshot(block, spawner));
    }

    /** Internal bridge used by the public API. */
    public boolean apiIsManagedSpawnerItem(ItemStack item) {
        requirePrimaryThread("isManagedSpawnerItem");
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta() || itemTypeKey == null) return false;
        return item.getItemMeta().getPersistentDataContainer().has(itemTypeKey, PersistentDataType.STRING);
    }

    /** Internal bridge used by the public API; must run on the primary server thread. */
    public boolean apiSetSpawnerData(Location location, int stackSize, int tier, int intervalLevel) {
        requirePrimaryThread("setSpawnerData");
        Optional<SpawnerData> current = apiGetSpawnerAt(location);
        if (current.isEmpty() || location == null || location.getWorld() == null
                || stackSize < 1 || stackSize > getMaxStack(current.get().ownerId()) || tier < -1 || tier > 6
                || intervalLevel < 0 || intervalLevel > getMaxIntervalUpgradeLevel()) return false;
        Block block = location.getBlock();
        if (!(block.getState() instanceof CreatureSpawner spawner)) return false;
        setSpawnerState(block, spawner.getSpawnedType(), stackSize, tier, current.get().ownerId(), intervalLevel);
        nextManagedSpawnAt.remove(block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ());
        return true;
    }

    /** Internal bridge used by the public API; must run on the primary server thread. */
    public ItemStack apiCreateSpawnerItem(EntityType entityType, UUID ownerId, int stackSize, int tier, int intervalLevel) {
        requirePrimaryThread("createSpawnerItem");
        if (entityType == null || entityType != EntityType.IRON_GOLEM || ownerId == null
                || stackSize < 1 || stackSize > getMaxStack(ownerId)
                || tier < -1 || tier > 6 || intervalLevel < 0 || intervalLevel > 7) {
            throw new IllegalArgumentException("Invalid managed spawner item data. This plugin version currently supports IRON_GOLEM spawners only.");
        }
        return createSpawnerItem(entityType, stackSize, tier, ownerId, intervalLevel);
    }

    /** Internal bridge used by the public API; must run on the primary server thread. */
    public boolean apiGiveSpawnerItems(Player player, EntityType entityType, int totalSpawnerCount, int tier, int intervalLevel) {
        requirePrimaryThread("giveSpawnerItems");
        if (player == null || entityType != EntityType.IRON_GOLEM || !player.isOnline() || totalSpawnerCount < 1
                || totalSpawnerCount > getMaxStack(player.getUniqueId()) * 1024 || tier < -1 || tier > 6 || intervalLevel < 0 || intervalLevel > 7) return false;
        int remaining = totalSpawnerCount;
        while (remaining > 0) {
            int units = Math.min(getMaxStack(player.getUniqueId()), remaining);
            ItemStack item = createSpawnerItem(entityType, units, tier, player.getUniqueId(), intervalLevel);
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
            overflow.values().forEach(extra -> player.getWorld().dropItemNaturally(player.getLocation(), extra));
            remaining -= units;
        }
        return true;
    }

    private void requirePrimaryThread(String apiMethod) {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("BimmalordSpawners API method '" + apiMethod + "' must be called on the primary server thread.");
        }
    }

    private SpawnerData createSpawnerSnapshot(Block block, CreatureSpawner spawner) {
        UUID owner = getBlockOwner(spawner);
        if (owner == null) return null;
        return new SpawnerData(owner, block.getWorld().getName(), block.getX(), block.getY(), block.getZ(),
                spawner.getSpawnedType(), getBlockTier(spawner, -1), getBlockCount(spawner), getBlockIntervalLevel(spawner));
    }

    private void fireSpawnerEvent(org.bukkit.event.Event event) {
        Bukkit.getPluginManager().callEvent(event);
    }

    private void trackSpawner(Block block) {
        if (!(block.getState() instanceof CreatureSpawner spawner)) return;
        UUID owner = getBlockOwner(spawner);
        if (owner == null) return;
        String key = block.getWorld().getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
        YamlConfiguration data = loadPlayerSpawnerData(owner);
        List<String> locations = new ArrayList<>(data.getStringList("locations"));
        if (!locations.contains(key)) locations.add(key);
        data.set("owner-uuid", owner.toString());
        data.set("locations", locations);
        data.set("spawners." + key + ".type", spawner.getSpawnedType().name());
        data.set("spawners." + key + ".tier", getBlockTier(spawner, -1));
        data.set("spawners." + key + ".stack-count", getBlockCount(spawner));
        data.set("spawners." + key + ".spawn-interval-level", getBlockIntervalLevel(spawner));
        savePlayerSpawnerData(owner, data);
    }

    private void untrackSpawner(Block block) {
        UUID owner = null;
        if (block.getType() == Material.SPAWNER && block.getState() instanceof CreatureSpawner spawner) owner = getBlockOwner(spawner);
        if (owner != null) untrackSpawnerLocation(owner, block.getWorld().getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ());
    }

    private void untrackSpawnerLocation(UUID owner, String key) {
        YamlConfiguration data = loadPlayerSpawnerData(owner);
        List<String> locations = new ArrayList<>(data.getStringList("locations"));
        boolean changed = locations.remove(key);
        data.set("spawners." + key, null);
        if (!changed && data.getConfigurationSection("spawners") == null) return;
        data.set("locations", locations);
        savePlayerSpawnerData(owner, data);
    }

    private void migrateLegacySpawnerIndex() {
        List<String> legacy = new ArrayList<>(pluginConfig.getStringList("spawner-locations"));
        if (legacy.isEmpty()) return;
        int migrated = 0;
        for (String stored : legacy) {
            String[] parts = splitLocationKey(stored);
            if (parts.length != 4) continue;
            World world = Bukkit.getWorld(parts[0]);
            if (world == null) continue;
            try {
                int x = Integer.parseInt(parts[1]), y = Integer.parseInt(parts[2]), z = Integer.parseInt(parts[3]);
                world.getChunkAt(x >> 4, z >> 4);
                Block block = world.getBlockAt(x, y, z);
                if (block.getType() == Material.SPAWNER && block.getState() instanceof CreatureSpawner spawner) {
                    UUID owner = getBlockOwner(spawner);
                    if (owner != null) { trackSpawner(block); migrated++; }
                }
            } catch (NumberFormatException ignored) { }
        }
        pluginConfig.set("spawner-locations", null);
        savePluginConfig();
        getLogger().info("Migrated " + migrated + " legacy spawner location entries to per-player files.");
    }

    private String localized(String key, String fallback) {
        String value = languageFile == null ? fallback : languageFile.getString("labels." + key, fallback);
        // Keep existing server language files compatible with the current stack-count format.
        // Older files used "{count} spawners" and therefore missed the x and white item-name color.
        if ("stack-count".equals(key)) {
            value = value.replace("{count} spawners", "{count}x &fspawner")
                    .replace("{count}x spawners", "{count}x &fspawner")
                    .replace("{count}x &fspawners", "{count}x &fspawner");
        }
        return value;
    }

    private void sendMessage(CommandSender sender, String path) {
        sender.sendMessage(message(path));
    }

    /** Optional success/feedback messages controlled by the Settings GUI. Errors remain visible. */
    private void sendNotification(Player player, String message) {
        if (player != null && pluginConfig.getBoolean("settings.notifications", true)) player.sendMessage(message);
    }

    private String messagePrefix() {
        return languageFile == null ? "<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</gradient> &8» "
                : languageFile.getString("prefix", "<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</gradient> &8» ");
    }

    private String message(String path) { return message(path, Map.of()); }

    private String message(String path, Map<String, String> placeholders) {
        String key = path.startsWith("messages.") ? path.substring("messages.".length()) : path;
        String value = languageFile == null ? null : languageFile.getString("messages." + key);
        if (value == null) value = "&cMissing message: " + key + "";
        value = messagePrefix() + value;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) value = value.replace("{" + entry.getKey() + "}", entry.getValue());
        return legacy(parseText(value));
    }

    /** Formats a language message without the global plugin prefix. */
    private String messageWithoutPrefix(String path, Map<String, String> placeholders) {
        String key = path.startsWith("messages.") ? path.substring("messages.".length()) : path;
        String value = languageFile == null ? null : languageFile.getString("messages." + key);
        if (value == null) value = "&cMissing message: " + key;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            value = value.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return legacy(parseText(value));
    }

    /** Same as messageWithComponent, but intentionally omits the global plugin prefix. */
    private String messageWithComponentWithoutPrefix(String path, String placeholder, Component component, Map<String, String> values) {
        String key = path.startsWith("messages.") ? path.substring("messages.".length()) : path;
        String value = languageFile == null ? null : languageFile.getString("messages." + key);
        if (value == null) value = "&cMissing message: " + key;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            value = value.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        value = value.replace("{" + placeholder + "}", "<" + placeholder + ">");
        return legacy(MINI_MESSAGE.deserialize(legacyToMiniMessage(value), Placeholder.component(placeholder, component)));
    }

    /** Inserts the required tier as a real Adventure component so its gradient and tier colors are preserved. */
    private String messageWithComponent(String path, String placeholder, Component component) {
        String key = path.startsWith("messages.") ? path.substring("messages.".length()) : path;
        String value = languageFile == null ? null : languageFile.getString("messages." + key);
        if (value == null) value = "&cMissing message: " + key;
        value = messagePrefix() + value;
        // Language files use {name} placeholders; MiniMessage component resolvers use <name> tags.
        value = value.replace("{" + placeholder + "}", "<" + placeholder + ">");
        return legacy(MINI_MESSAGE.deserialize(legacyToMiniMessage(value), Placeholder.component(placeholder, component)));
    }

    private String messageWithComponent(String path, String placeholder, Component component, Map<String, String> values) {
        String key = path.startsWith("messages.") ? path.substring("messages.".length()) : path;
        String value = languageFile == null ? null : languageFile.getString("messages." + key);
        if (value == null) value = "&cMissing message: " + key;
        value = messagePrefix() + value;
        for (Map.Entry<String, String> entry : values.entrySet()) value = value.replace("{" + entry.getKey() + "}", entry.getValue());
        value = value.replace("{" + placeholder + "}", "<" + placeholder + ">");
        return legacy(MINI_MESSAGE.deserialize(legacyToMiniMessage(value), Placeholder.component(placeholder, component)));
    }

    private String messageWithComponents(String path, Component spawner, Component tier, Map<String, String> values) {
        String key = path.startsWith("messages.") ? path.substring("messages.".length()) : path;
        String value = languageFile == null ? null : languageFile.getString("messages." + key);
        if (value == null) value = "&cMissing message: " + key;
        value = messagePrefix() + value;
        for (Map.Entry<String, String> entry : values.entrySet()) value = value.replace("{" + entry.getKey() + "}", entry.getValue());
        value = value.replace("{spawner}", "<spawner>").replace("{tier}", "<tier>");
        return legacy(MINI_MESSAGE.deserialize(legacyToMiniMessage(value),
                Placeholder.component("spawner", spawner), Placeholder.component("tier", tier)));
    }

    // Fire Opal uses a NOTE_BLOCK as its resource-pack carrier. Suppress its
    // vanilla note playback so the custom block never behaves like a jukebox/note block.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onFireOpalNotePlay(NotePlayEvent event) {
        if (isFireOpalBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /**
     * Spawn eggs are disabled everywhere by default. When enabled, they may
     * only be used directly on a plugin-managed spawner (identified by its
     * persistent owner marker). Ordinary vanilla spawners and world spawning
     * remain blocked.
     */
    private boolean isSpawnEgg(ItemStack item) {
        return item != null && !item.getType().isAir()
                && item.getType().name().endsWith("_SPAWN_EGG");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onSpawnEggDispense(BlockDispenseEvent event) {
        // Dispensers cannot target a plugin spawner as an egg-use action, so
        // dispensing spawn eggs is always blocked, including when enabled.
        if (isSpawnEgg(event.getItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onSpawnEggUse(PlayerInteractEvent event) {
        if (!isSpawnEgg(event.getItem())) return;

        if (!pluginConfig.getBoolean("spawn-eggs.enabled", false)) {
            event.setCancelled(true);
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            return;
        }

        // Even when enabled, eggs cannot be used in the air or on ordinary
        // Minecraft spawners/blocks. Only spawners marked as plugin-owned pass.
        Block clicked = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || clicked == null
                || clicked.getType() != Material.SPAWNER
                || !(clicked.getState() instanceof CreatureSpawner spawner)
                || getBlockOwner(spawner) == null) {
            event.setCancelled(true);
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        }
    }

    // Do not allow right-clicking the Fire Opal carrier block to invoke the
    // vanilla NOTE_BLOCK interaction (pitch/instrument playback).
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onFireOpalInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        if (clicked != null && isFireOpalBlock(clicked)) {
            event.setCancelled(true);
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        }
    }

    // A Fire Opal Block is a NOTE_BLOCK only as a resource-pack model carrier.
    // Prevent redstone from activating it at all, so it cannot emit note sounds
    // or note particles even on server implementations that process playback
    // separately from NotePlayEvent cancellation.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onFireOpalRedstone(BlockRedstoneEvent event) {
        if (isFireOpalBlock(event.getBlock()) && event.getNewCurrent() > 0) {
            event.setNewCurrent(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawnerPlace(BlockPlaceEvent event) {
        Block placed = event.getBlockPlaced();
        ItemStack placedItem = event.getItemInHand();
        if (placedItem.hasItemMeta() && placedItem.getItemMeta().getPersistentDataContainer()
                .has(fireOpalBlockKey, PersistentDataType.BYTE)) {
            if (placed.getType() != Material.NOTE_BLOCK) {
                event.setCancelled(true);
                return;
            }
            org.bukkit.block.data.type.NoteBlock noteData =
                    (org.bukkit.block.data.type.NoteBlock) placed.getBlockData();
            noteData.setInstrument(Instrument.BELL);
            noteData.setNote(new Note(24));
            placed.setBlockData(noteData, false);
            // Store a persistent marker on the block itself as well as in the
            // location registry, so the sound guards still recognize it after
            // chunk unloads and server restarts.
            BlockState fireOpalState = placed.getState();
            if (fireOpalState instanceof TileState tileState) {
                tileState.getPersistentDataContainer().set(fireOpalBlockKey, PersistentDataType.BYTE, (byte) 1);
                tileState.update(true, false);
            }
            rememberFireOpalBlock(placed.getLocation());
            return;
        }
        if (placed.getType() != Material.SPAWNER) return;
        ItemStack inHand = event.getItemInHand();
        PersistentDataContainer itemPdc = inHand.getItemMeta() == null ? null : inHand.getItemMeta().getPersistentDataContainer();

        UUID owner = event.getPlayer().getUniqueId();
        if (itemPdc != null) {
            String ownerText = itemPdc.get(itemOwnerKey, PersistentDataType.STRING);
            if (ownerText != null) {
                try {
                    UUID itemOwner = UUID.fromString(ownerText);
                    if (!itemOwner.equals(owner)) {
                        event.setCancelled(true);
                        sendMessage(event.getPlayer(), "messages.bound-to-owner");
                        return;
                    }
                } catch (IllegalArgumentException ignored) {
                    event.setCancelled(true);
                    sendMessage(event.getPlayer(), "messages.invalid-owner");
                    return;
                }
            }
        }

        EntityType type = null;
        int incomingCount = 1;
        int storedTier = -1;
        int storedIntervalLevel = 0;
        if (itemPdc != null) {
            String typeName = itemPdc.get(itemTypeKey, PersistentDataType.STRING);
            if (typeName != null) type = parseEntityType(typeName);
            Integer c = itemPdc.get(itemCountKey, PersistentDataType.INTEGER);
            if (c != null) incomingCount = Math.max(1, Math.min(getMaxStack(event.getPlayer().getUniqueId()), c));
            Integer t = itemPdc.get(itemTierKey, PersistentDataType.INTEGER);
            if (t != null) storedTier = t;
            Integer intervalLevel = itemPdc.get(itemIntervalLevelKey, PersistentDataType.INTEGER);
            if (intervalLevel != null) storedIntervalLevel = Math.max(0, Math.min(7, intervalLevel));
        }

        if (type == null) {
            BlockState state = placed.getState();
            if (state instanceof CreatureSpawner spawner) type = spawner.getSpawnedType();
        }
        if (type == null) type = EntityType.PIG;

        // Managed spawner items retain their own tier when placed again.
        // Only ordinary, untagged spawner items use the player's scoreboard tier.
        int tier = itemPdc != null && itemPdc.has(itemTypeKey, PersistentDataType.STRING)
                ? storedTier : getPlayerTier(event.getPlayer());
        setSpawnerState(placed, type, incomingCount, tier, owner, storedIntervalLevel);
        if (placed.getState() instanceof CreatureSpawner placedSpawner) {
            SpawnerData placedData = createSpawnerSnapshot(placed, placedSpawner);
            if (placedData != null) fireSpawnerEvent(new SpawnerPlaceEvent(placedData, event.getPlayer()));
        }

        int remaining = incomingCount;
        List<Block> nearby = findNearbyMatchingSpawners(placed, type, tier, owner, storedIntervalLevel);
        for (Block target : nearby) {
            if (remaining <= 0) break;
            CreatureSpawner state = (CreatureSpawner) target.getState();
            int current = getBlockCount(state);
            int room = getMaxStack(owner) - current;
            if (room <= 0) continue;
            int move = Math.min(room, remaining);
            setSpawnerState(target, type, current + move, tier, owner);
            if (target.getState() instanceof CreatureSpawner mergedSpawner) {
                SpawnerData mergedData = createSpawnerSnapshot(target, mergedSpawner);
                if (mergedData != null) fireSpawnerEvent(new SpawnerMergeEvent(mergedData, event.getPlayer(), move));
            }
            remaining -= move;
        }

        if (remaining <= 0) {
            removeHologram(placed);
            untrackSpawner(placed);
            placed.setType(Material.AIR, false);
        } else {
            setSpawnerState(placed, type, remaining, tier, owner);
        }
    }

    /**
     * Adds the managed spawner units held in the main hand to an existing stack.
     * Only the same entity type, tier and owner can be merged. Any units that do
     * not fit remain in the player's inventory.
     */
    private boolean tryMergeHeldSpawnerInto(Block targetBlock, Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType() != Material.SPAWNER || !held.hasItemMeta()) return false;

        PersistentDataContainer itemData = held.getItemMeta().getPersistentDataContainer();
        String typeName = itemData.get(itemTypeKey, PersistentDataType.STRING);
        if (typeName == null) return false; // Not one of this plugin's managed spawner items.

        EntityType incomingType = parseEntityType(typeName);
        Integer storedCount = itemData.get(itemCountKey, PersistentDataType.INTEGER);
        Integer storedTier = itemData.get(itemTierKey, PersistentDataType.INTEGER);
        Integer storedIntervalLevel = itemData.get(itemIntervalLevelKey, PersistentDataType.INTEGER);
        String ownerText = itemData.get(itemOwnerKey, PersistentDataType.STRING);
        if (incomingType == null || ownerText == null) {
            sendMessage(player, "messages.invalid-spawner-item");
            return true;
        }

        UUID itemOwner;
        try {
            itemOwner = UUID.fromString(ownerText);
        } catch (IllegalArgumentException ex) {
            sendMessage(player, "messages.invalid-owner");
            return true;
        }
        if (!itemOwner.equals(player.getUniqueId())) {
            sendMessage(player, "messages.bound-to-owner");
            return true;
        }

        if (!(targetBlock.getState() instanceof CreatureSpawner target)) return true;
        UUID targetOwner = getBlockOwner(target);
        if (!player.getUniqueId().equals(targetOwner)) {
            player.sendMessage(message(targetOwner == null ? "messages.unclaimed-spawner" : "messages.not-owner", Map.of("player", player.getName())));
            return true;
        }

        int incomingTier = storedTier == null ? -1 : storedTier;
        int targetTier = getBlockTier(target, -1);
        int incomingIntervalLevel = storedIntervalLevel == null ? 0 : Math.max(0, Math.min(7, storedIntervalLevel));
        if (target.getSpawnedType() != incomingType || targetTier != incomingTier || getBlockIntervalLevel(target) != incomingIntervalLevel) {
            sendMessage(player, "messages.stack-mismatch");
            return true;
        }

        int currentCount = getBlockCount(target);
        int room = getMaxStack(player.getUniqueId()) - currentCount;
        if (room <= 0) {
            sendMessage(player, "messages.stack-full");
            return true;
        }

        int unitsPerItem = storedCount == null ? 1 : Math.max(1, storedCount);
        long totalHeldUnits = (long) held.getAmount() * unitsPerItem;
        int moved = (int) Math.min((long) room, totalHeldUnits);
        if (moved <= 0) {
            sendMessage(player, "messages.stack-full");
            return true;
        }

        setSpawnerState(targetBlock, incomingType, currentCount + moved, incomingTier, itemOwner, incomingIntervalLevel);
        if (targetBlock.getState() instanceof CreatureSpawner mergedSpawner) {
            SpawnerData mergedData = createSpawnerSnapshot(targetBlock, mergedSpawner);
            if (mergedData != null) fireSpawnerEvent(new SpawnerMergeEvent(mergedData, player, moved));
        }

        // Replace the consumed physical item stack with managed item(s) for any remainder.
        long remaining = totalHeldUnits - moved;
        player.getInventory().setItemInMainHand(null);
        while (remaining > 0) {
            int itemUnits = (int) Math.min((long) getMaxStack(player.getUniqueId()), remaining);
            ItemStack remainderItem = createSpawnerItem(incomingType, itemUnits, incomingTier, itemOwner, incomingIntervalLevel);
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(remainderItem);
            for (ItemStack overflowItem : overflow.values()) {
                targetBlock.getWorld().dropItemNaturally(player.getLocation(), overflowItem);
            }
            remaining -= itemUnits;
        }

        Component spawnerDisplay = parseText("<gradient:#a5037f:#ffffff:#a5037f><bold>Iron Golem Spawners</bold></gradient>");
        Component tierDisplay = tierNameComponent(incomingTier);
        sendNotification(player, messageWithComponents("messages.stack-merge-success", spawnerDisplay, tierDisplay,
                Map.of("added", String.valueOf(moved), "total", String.valueOf(currentCount + moved))));
        return true;
    }

    private String fireOpalBlockLocationKey(Location location) {
        return location.getWorld().getUID() + "," + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
    }

    private void rememberFireOpalBlock(Location location) {
        List<String> locations = new ArrayList<>(pluginConfig.getStringList("fireopal-block-locations"));
        String key = fireOpalBlockLocationKey(location);
        if (!locations.contains(key)) locations.add(key);
        pluginConfig.set("fireopal-block-locations", locations);
        savePluginConfig();
    }

    private void forgetFireOpalBlock(Location location) {
        List<String> locations = new ArrayList<>(pluginConfig.getStringList("fireopal-block-locations"));
        if (locations.remove(fireOpalBlockLocationKey(location))) {
            pluginConfig.set("fireopal-block-locations", locations);
            savePluginConfig();
        }
    }

    private boolean isFireOpalBlock(Block block) {
        if (block.getType() != Material.NOTE_BLOCK) return false;
        if (pluginConfig.getStringList("fireopal-block-locations").contains(fireOpalBlockLocationKey(block.getLocation()))) return true;
        BlockState state = block.getState();
        if (state instanceof TileState tileState
                && tileState.getPersistentDataContainer().has(fireOpalBlockKey, PersistentDataType.BYTE)) return true;

        // Backwards-compatible identification for Fire Opal blocks placed by
        // earlier builds before their location/PDC marker was stored. The plugin
        // assigns this exact NOTE_BLOCK state when placing a Fire Opal block.
        if (block.getBlockData() instanceof org.bukkit.block.data.type.NoteBlock noteData) {
            return noteData.getInstrument() == Instrument.BELL && noteData.getNote().getId() == 24;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawnerBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() == Material.NOTE_BLOCK && isFireOpalBlock(block)) {
            event.setCancelled(true);
            forgetFireOpalBlock(block.getLocation());
            block.setType(Material.AIR, false);
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), createFireOpalItem("fireopal_block"));
            return;
        }
        if (block.getType() != Material.SPAWNER) return;

        CreatureSpawner state = (CreatureSpawner) block.getState();
        UUID owner = getBlockOwner(state);
        // Operators may remove spawners owned by any player; regular players remain owner-only.
        // Unclaimed spawners stay protected.
        if (owner == null || (!event.getPlayer().isOp() && !owner.equals(event.getPlayer().getUniqueId()))) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(message(owner == null ? "messages.unclaimed-spawner" : "messages.not-owner", Map.of("player", event.getPlayer().getName())));
            return;
        }

        ItemStack tool = event.getPlayer().getInventory().getItemInMainHand();
        // Silk Touch can be enabled/disabled in config.yml; operators bypass the requirement.
        if (pluginConfig.getBoolean("silk-touch-required", true)
                && !event.getPlayer().isOp()
                && tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) <= 0) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), "messages.silk-touch-required");
            return;
        }

        event.setCancelled(true);
        SpawnerData brokenData = createSpawnerSnapshot(block, state);
        EntityType type = state.getSpawnedType();
        int count = getBlockCount(state);
        int placedTier = getBlockTier(state, -1);
        int intervalLevel = getBlockIntervalLevel(state);
        // Any owner can sneak-break the entire stack at once. Non-OP players still need Silk Touch.
        // The dropped managed spawner item stores the full stack count, so it can be placed/merged later.
        boolean removeWholeStack = event.getPlayer().isSneaking();
        boolean wholeStackRemoved = removeWholeStack || count <= 1;
        int removedCount = removeWholeStack ? count : 1;
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
                createSpawnerItem(type, removedCount, placedTier, event.getPlayer().getUniqueId(), intervalLevel));
        if (removeWholeStack) {
            Component spawnerDisplay = parseText("<gradient:#a5037f:#ffffff:#a5037f><bold>Iron Golem Spawners</bold></gradient>");
            Component tierDisplay = tierNameComponent(placedTier);
            event.getPlayer().sendMessage(messageWithComponents("messages.whole-stack-removed", spawnerDisplay, tierDisplay,
                    Map.of("count", String.valueOf(removedCount))));
        }

        if (removeWholeStack || count <= 1) {
            removeHologram(block);
            untrackSpawner(block);
            block.setType(Material.AIR, false);
        } else {
            setSpawnerState(block, type, count - 1, placedTier, owner);
        }
        if (brokenData != null) fireSpawnerEvent(new SpawnerBreakEvent(brokenData, event.getPlayer(), removedCount, wholeStackRemoved));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawnerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null || event.getClickedBlock().getType() != Material.SPAWNER) return;
        Block block = event.getClickedBlock();

        // Let an enabled spawn egg change the entity type on a managed spawner;
        // the spawn-egg protection handler has already validated this target.
        if (isSpawnEgg(event.getItem())) return;

        // Sneak + right-click with a managed spawner item adds its units to this stack.
        // This is handled before opening the upgrade menu so the two interactions do not conflict.
        if (event.getPlayer().isSneaking() && tryMergeHeldSpawnerInto(block, event.getPlayer())) {
            event.setCancelled(true);
            return;
        }

        CreatureSpawner spawner = (CreatureSpawner) block.getState();
        if (spawner.getSpawnedType() != EntityType.IRON_GOLEM) return;
        UUID owner = getBlockOwner(spawner);
        if (owner == null) {
            // One-time migration for spawners placed before ownership was introduced.
            setBlockOwner(block, event.getPlayer().getUniqueId());
            sendMessage(event.getPlayer(), "messages.claimed-spawner");
            owner = event.getPlayer().getUniqueId();
        }
        if (!owner.equals(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            sendMessage(event.getPlayer(), "messages.not-owner");
            return;
        }
        event.setCancelled(true);
        openUpgradeMenu(event.getPlayer(), block);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOtherMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        InventoryHolder top = event.getView().getTopInventory().getHolder();
        if (!(top instanceof MainMenuHolder) && !(top instanceof SpawnerListHolder)
                && !(top instanceof SpawnerDetailsHolder) && !(top instanceof SpawnerTypesHolder)
                && !(top instanceof UpgradeCategoryHolder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (top instanceof SpawnerDetailsHolder detailsHolder) {
            if (event.getRawSlot() == detailsGui.getInt("back.slot", 33)) {
                openSpawnerListMenu(player);
                return;
            }
            if (event.getRawSlot() == detailsGui.getInt("upgrade.slot", 29)) {
                Block block = detailsHolder.location.getBlock();
                if (block.getType() != Material.SPAWNER || !(block.getState() instanceof CreatureSpawner spawner)
                        || !player.getUniqueId().equals(getBlockOwner(spawner))
                        || !player.getUniqueId().equals(detailsHolder.owner)) {
                    player.closeInventory();
                    sendMessage(player, "messages.not-owner");
                    return;
                }
                openUpgradeMenu(player, block);
            }
            return;
        }
        if (top instanceof UpgradeCategoryHolder) {
            int slot = event.getRawSlot();
            if (slot == upgradeCategoriesGui.getInt("back.slot", 49)) openMainMenu(player);
            else if (slot == upgradeCategoriesGui.getInt("tier.slot", 20)) openSpawnerListMenu(player);
            else if (slot == upgradeCategoriesGui.getInt("interval.slot", 22)) openIntervalTierMenu(player);
            else if (slot == upgradeCategoriesGui.getInt("stack.slot", 24)) purchaseStackUpgrade(player);
            return;
        }
        if (top instanceof SpawnerTypesHolder) {
            if (event.getRawSlot() == spawnerTypesGui.getInt("back.slot", 53)) openMainMenu(player);
            else {
                EntityType selected = ((SpawnerTypesHolder) top).slotToType.get(event.getRawSlot());
                if (selected != null) purchaseSpawner(player, selected);
            }
            return;
        }
        if (top instanceof SpawnerListHolder listHolder) {
            if (event.getRawSlot() == spawnersGui.getInt("back.slot", 53)) {
                openMainMenu(player);
                return;
            }
            Location selected = listHolder.slotToLocation.get(event.getRawSlot());
            if (selected != null) openSpawnerDetailsMenu(player, selected);
            return;
        }
        if (top instanceof MainMenuHolder) {
            int buySlot = shopGui.getInt("buy-spawner.slot", 11);
            int listSlot = shopGui.getInt("my-spawners.slot", 13);
            int closeSlot = shopGui.getInt("close.slot", 49);
            int intervalSlot = shopGui.getInt("spawn-interval-upgrades.slot", 15);
            int sellSlot = shopGui.getInt("sell.slot", 29);
            int settingsSlot = shopGui.getInt("settings.slot", 31);
            if (event.getRawSlot() == intervalSlot && spawnIntervalUpgrades.getBoolean("enabled", true)) openUpgradeCategoriesMenu(player);
            else if (event.getRawSlot() == buySlot) openSpawnerTypesMenu(player);
            else if (event.getRawSlot() == listSlot) openSpawnerListMenu(player);
            else if (event.getRawSlot() == sellSlot) openSellMenu(player);
            else if (event.getRawSlot() == settingsSlot) openSettingsMenu(player);
            else if (event.getRawSlot() == closeSlot) player.closeInventory();
        }
    }

    private static final String[] INTERVAL_TIER_NAMES = {"Coal", "Copper", "Iron", "Gold", "Diamond", "Emerald", "Fire Opal Gem"};
    private static final Material[] INTERVAL_TIER_MATERIALS = {Material.COAL, Material.COPPER_INGOT, Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND, Material.EMERALD, Material.AMETHYST_SHARD};

    private void openIntervalTierMenu(Player player) {
        IntervalTierHolder holder = new IntervalTierHolder();
        int size = intervalGui.getInt("tiers-page.size", 54);
        Inventory inv = Bukkit.createInventory(holder, size,legacy( parseText(guiText(intervalGui.getString("tiers-page.title", "<gradient:#ffcf42:#fff0a0:#d78b16><bold>Spawn Interval Tiers</bold></gradient>")))));
        holder.inventory = inv;
        for (int tier = 0; tier < 7; tier++) {
            String iconPath = "tiers-page.tier-icons.tier-" + tier;
            ItemStack item;
            if (intervalGui.contains(iconPath + ".provider") || intervalGui.contains(iconPath + ".material")) {
                // An explicit icon in the interval GUI takes precedence over the tier drop.
                item = configuredGuiIcon(intervalGui, iconPath, INTERVAL_TIER_MATERIALS[tier]);
            } else {
                // Otherwise mirror the item that this tier actually drops, including Nexo/ItemsAdder.
                ItemStack configuredDropIcon = getConfiguredTierDisplayIcon(tier);
                item = configuredDropIcon != null ? configuredDropIcon : new ItemStack(INTERVAL_TIER_MATERIALS[tier]);
            }
            ItemMeta meta = item.getItemMeta();
            if (meta == null) continue;
            String base = "tiers-page.tier-item";
            meta.setDisplayName(legacy(parseText(guiText(intervalGui.getString(base + ".name", "&e&l{tier}").replace("{tier}", intervalTierDisplayName(tier))))));
            List<Component> lore = new ArrayList<>();
            for (String line : intervalGui.getStringList(base + ".lore")) lore.add(parseText(guiText(line.replace("{tier}", intervalTierDisplayName(tier)))));
            meta.setLore(legacyLore(lore));
            item.setItemMeta(meta);
            int tierSlot = intervalGui.getInt("tiers-page.tier-slots.tier-" + tier, 10 + tier);
            inv.setItem(tierSlot, item);
            holder.slotToTier.put(tierSlot, tier);
        }
        inv.setItem(intervalGui.getInt("tiers-page.back.slot", 53), configuredGuiItem(intervalGui, "tiers-page.back", Material.ARROW, Map.of()));
        player.openInventory(inv);
    }

    private String intervalTierName(int tier) {
        return guiText(spawnIntervalUpgrades.getString("tiers.tier-" + tier + ".name", INTERVAL_TIER_NAMES[Math.max(0, Math.min(6, tier))]));
    }

    /** Returns the tier name using the same tier palette as the existing golem-tier GUI. */
    private String intervalTierDisplayName(int tier) {
        String name = intervalTierName(tier);
        // Use MiniMessage color tags around the bold text. Legacy codes such as
        // &8 are converted to <reset><dark_gray>, which would reset an already-open
        // <bold> tag and leave a literal </bold> in the rendered GUI.
        return switch (Math.max(0, Math.min(6, tier))) {
            case 0 -> "<dark_gray><bold>" + name + "</bold></dark_gray>";
            case 1 -> "<gold><bold>" + name + "</bold></gold>";
            case 2 -> "<white><bold>" + name + "</bold></white>";
            case 3 -> "<yellow><bold>" + name + "</bold></yellow>";
            case 4 -> "<aqua><bold>" + name + "</bold></aqua>";
            case 5 -> "<green><bold>" + name + "</bold></green>";
            default -> "<gradient:#ff423d:#fffd62><bold>" + name + "</bold></gradient>";
        };
    }

    private String formatSeconds(double seconds) {
        if (!Double.isFinite(seconds)) return "?s";
        if (Math.abs(seconds - Math.rint(seconds)) < 0.0001) return String.format(Locale.US, "%.0fs", seconds);
        return String.format(Locale.US, "%.1fs", seconds);
    }

    private int getMaxIntervalUpgradeLevel() {
        return Math.max(1, Math.min(7, spawnIntervalUpgrades.getInt("max-upgrade-level", 7)));
    }

    private ItemStack namedItem(Material material, String name) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(legacy(parseText(name))); item.setItemMeta(meta); return item;
    }

    private void openIntervalSpawnerMenu(Player player, int tier) {
        List<Location> locations = new ArrayList<>();
        YamlConfiguration data = loadPlayerSpawnerData(player.getUniqueId());
        for (String stored : new ArrayList<>(data.getStringList("locations"))) {
            String[] parts = splitLocationKey(stored);
            if (parts.length != 4) continue;
            World world = Bukkit.getWorld(parts[0]); if (world == null) continue;
            try {
                int x = Integer.parseInt(parts[1]), y = Integer.parseInt(parts[2]), z = Integer.parseInt(parts[3]);
                world.getChunkAt(x >> 4, z >> 4);
                Block block = world.getBlockAt(x, y, z);
                if (block.getType() == Material.SPAWNER && block.getState() instanceof CreatureSpawner spawner
                        && player.getUniqueId().equals(getBlockOwner(spawner)) && getBlockTier(spawner, 0) == tier) locations.add(block.getLocation());
            } catch (NumberFormatException ignored) { }
        }
        IntervalSpawnerHolder holder = new IntervalSpawnerHolder(tier);
        Inventory inv = Bukkit.createInventory(holder, intervalGui.getInt("stacks-page.size", 54),legacy( parseText(guiText(intervalGui.getString("stacks-page.title", "<gradient:#ffcf42:#fff0a0:#d78b16><bold>{tier} Spawner Stacks</bold></gradient>").replace("{tier}", intervalTierDisplayName(tier))))));
        holder.inventory = inv;
        int slot = intervalGui.getInt("stacks-page.first-slot", 0);
        int lastSlot = intervalGui.getInt("stacks-page.last-slot", 44);
        for (Location location : locations) {
            while (slot <= lastSlot && slot < inv.getSize() && !isGuiSectionContentSlot(intervalGui, "stacks-page", slot)) slot++;
            if (slot > lastSlot || slot >= inv.getSize()) break;
            CreatureSpawner spawner = (CreatureSpawner) location.getBlock().getState();
            int level = getBlockIntervalLevel(spawner);
            String currentPath = "tiers.tier-" + tier + ".upgrades.level-" + level;
            String maxPath = "tiers.tier-" + tier + ".upgrades.level-" + getMaxIntervalUpgradeLevel();
            String currentInterval = spawnIntervalUpgrades.getDouble(currentPath + ".min-seconds", 10 - level) + " - " + spawnIntervalUpgrades.getDouble(currentPath + ".max-seconds", 40 - level * 4) + "s";
            String maxInterval = spawnIntervalUpgrades.getDouble(maxPath + ".min-seconds", 5) + " - " + spawnIntervalUpgrades.getDouble(maxPath + ".max-seconds", 20) + "s";
            ItemStack icon = configuredGuiItem(intervalGui, "stacks-page.spawner-item", Material.SPAWNER, Map.of(
                    "tier", intervalTierDisplayName(tier), "count", String.valueOf(getBlockCount(spawner)),
                    "current-interval", currentInterval, "max-interval", maxInterval,
                    "x", String.valueOf(location.getBlockX()), "y", String.valueOf(location.getBlockY()), "z", String.valueOf(location.getBlockZ())));
            inv.setItem(slot, icon); holder.slotToLocation.put(slot, location.clone()); slot++;
        }
        if (locations.isEmpty()) inv.setItem(intervalGui.getInt("stacks-page.empty-slot", 22), configuredGuiItem(intervalGui, "stacks-page.empty", Material.BARRIER, Map.of()));
        inv.setItem(intervalGui.getInt("stacks-page.back.slot", 53), configuredGuiItem(intervalGui, "stacks-page.back", Material.ARROW, Map.of()));
        player.openInventory(inv);
    }

    private void openIntervalLevelsMenu(Player player, Location location) {
        Block block = location.getBlock();
        if (block.getType() != Material.SPAWNER || !(block.getState() instanceof CreatureSpawner spawner)
                || !player.getUniqueId().equals(getBlockOwner(spawner))) { player.sendMessage(legacy(parseText("&cSpawner not found or not yours."))); openMainMenu(player); return; }
        int tier = Math.max(0, Math.min(6, getBlockTier(spawner, 0)));
        int current = getBlockIntervalLevel(spawner);
        IntervalLevelHolder holder = new IntervalLevelHolder(location, tier);
        Inventory inv = Bukkit.createInventory(holder, intervalGui.getInt("levels-page.size", 54),legacy( parseText(guiText(intervalGui.getString("levels-page.title", "<gradient:#ffcf42:#fff0a0:#d78b16><bold>{tier} Interval Upgrades</bold></gradient>").replace("{tier}", intervalTierDisplayName(tier))))));
        holder.inventory = inv;
        for (int level = 1; level <= getMaxIntervalUpgradeLevel(); level++) {
            String path = "tiers.tier-" + tier + ".upgrades.level-" + level;
            double cost = spawnIntervalUpgrades.getDouble(path + ".cost", level * 1000.0);
            double min = spawnIntervalUpgrades.getDouble(path + ".min-seconds", 10 - level);
            double max = spawnIntervalUpgrades.getDouble(path + ".max-seconds", 40 - level * 4);
            boolean unlocked = level <= current;
            boolean next = level == current + 1;
            String itemPath = unlocked ? "levels-page.unlocked-item" : next ? "levels-page.next-item" : "levels-page.locked-item";
            ItemStack item = configuredGuiItem(intervalGui, itemPath, unlocked ? Material.LIME_DYE : next ? Material.GOLD_INGOT : Material.GRAY_DYE, Map.of(
                    "level", String.valueOf(level), "min-seconds", String.valueOf(min), "max-seconds", String.valueOf(max), "cost", economy == null ? "N/A" : formatEconomy(cost)));
            // Existing installations keep their editable GUI YAML. Ensure locked levels
            // still show the price even when that older file has no {cost} placeholder.
            if (!unlocked && !next && intervalGui.getStringList(itemPath + ".lore").stream()
                    .noneMatch(line -> line.contains("{cost}"))) {
                ItemMeta lockedMeta = item.getItemMeta();
                List<String> lockedLore = lockedMeta.getLore() == null
                        ? new ArrayList<>() : new ArrayList<>(lockedMeta.getLore());
                String costLine = legacy(parseText(guiText("&7Cost for whole stack: &c" + (economy == null ? "N/A" : formatEconomy(cost)))));
                lockedLore.add(Math.max(0, lockedLore.size() - 1), costLine);
                lockedMeta.setLore(lockedLore);
                item.setItemMeta(lockedMeta);
            }
            int levelSlot = intervalGui.getInt("levels-page.level-slots.level-" + level, 9 + level);
            inv.setItem(levelSlot, item);
        }
        inv.setItem(intervalGui.getInt("levels-page.back.slot", 53), configuredGuiItem(intervalGui, "levels-page.back", Material.ARROW, Map.of()));
        player.openInventory(inv);
    }

    private void purchaseIntervalUpgrade(Player player, IntervalLevelHolder holder, int level) {
        Block block = holder.location.getBlock();
        if (block.getType() != Material.SPAWNER || !(block.getState() instanceof CreatureSpawner spawner)
                || !player.getUniqueId().equals(getBlockOwner(spawner))) { player.sendMessage(legacy(parseText("&cSpawner not found or not yours."))); player.closeInventory(); return; }
        int current = getBlockIntervalLevel(spawner);
        if (level != current + 1 || level < 1 || level > getMaxIntervalUpgradeLevel()) { player.sendMessage(legacy(parseText("&cYou must unlock the previous upgrade first."))); return; }
        String path = "tiers.tier-" + holder.tier + ".upgrades.level-" + level;
        double cost = spawnIntervalUpgrades.getDouble(path + ".cost", level * 1000.0);
        if (!Double.isFinite(cost) || cost < 0 || economy == null || !economy.has(player, cost)) {
            player.sendMessage(legacy(parseText("&cYou do not have enough money for this upgrade."))); return;
        }
        var response = economy.withdrawPlayer(player, cost);
        if (!response.transactionSuccess()) { player.sendMessage(legacy(parseText("&cPayment failed: " + response.errorMessage))); return; }
        setSpawnerState(block, spawner.getSpawnedType(), getBlockCount(spawner), getBlockTier(spawner, 0), player.getUniqueId(), level);
        if (block.getState() instanceof CreatureSpawner upgradedSpawner) {
            SpawnerData upgradedData = createSpawnerSnapshot(block, upgradedSpawner);
            if (upgradedData != null) fireSpawnerEvent(new SpawnerIntervalUpgradeEvent(upgradedData, player, current, level, cost));
        }
        nextManagedSpawnAt.remove(block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ());
        sendNotification(player, legacy(parseText("&aSpawninterval upgrade " + level + " purchased for the entire stack.")));
        openIntervalLevelsMenu(player, holder.location);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onIntervalMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        InventoryHolder top = event.getView().getTopInventory().getHolder();
        if (!(top instanceof IntervalTierHolder) && !(top instanceof IntervalSpawnerHolder) && !(top instanceof IntervalLevelHolder)) return;
        if (!spawnIntervalUpgrades.getBoolean("enabled", true)) { event.setCancelled(true); player.closeInventory(); return; }
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (top instanceof IntervalTierHolder tiers) {
            if (event.getRawSlot() == intervalGui.getInt("tiers-page.back.slot", 53)) { openUpgradeCategoriesMenu(player); return; }
            Integer tier = tiers.slotToTier.get(event.getRawSlot()); if (tier != null) openIntervalSpawnerMenu(player, tier);
        } else if (top instanceof IntervalSpawnerHolder stacks) {
            if (event.getRawSlot() == intervalGui.getInt("stacks-page.back.slot", 53)) { openIntervalTierMenu(player); return; }
            Location location = stacks.slotToLocation.get(event.getRawSlot()); if (location != null) openIntervalLevelsMenu(player, location);
        } else if (top instanceof IntervalLevelHolder levels) {
            if (event.getRawSlot() == intervalGui.getInt("levels-page.back.slot", 53)) { openIntervalSpawnerMenu(player, levels.tier); return; }
            for (int level = 1; level <= getMaxIntervalUpgradeLevel(); level++) {
                if (event.getRawSlot() == intervalGui.getInt("levels-page.level-slots.level-" + level, 9 + level)) {
                    purchaseIntervalUpgrade(player, levels, level); return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUpgradeMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getView().getTopInventory().getHolder() instanceof UpgradeMenuHolder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory()) return;
        if (event.getRawSlot() == upgradeGui.getInt("close.slot", 53)) {
            openUpgradeCategoriesMenu(player);
            return;
        }
        if (event.getRawSlot() == upgradeGui.getInt("spawn-interval.slot", 31)
                && spawnIntervalUpgrades.getBoolean("enabled", true)) {
            Block intervalBlock = holder.location.getBlock();
            if (intervalBlock.getType() != Material.SPAWNER) {
                player.closeInventory();
                sendMessage(player, "messages.spawner-missing");
                return;
            }
            CreatureSpawner intervalSpawner = (CreatureSpawner) intervalBlock.getState();
            UUID intervalOwner = getBlockOwner(intervalSpawner);
            if (intervalOwner == null || !intervalOwner.equals(player.getUniqueId()) || !intervalOwner.equals(holder.owner)) {
                player.closeInventory();
                sendMessage(player, "messages.not-owner");
                return;
            }
            openIntervalLevelsMenu(player, intervalBlock.getLocation());
            return;
        }
        int tier = holder.slotToTier.getOrDefault(event.getRawSlot(), -1);
        if (tier < 0) return;
        Block block = holder.location.getBlock();
        if (block.getType() != Material.SPAWNER) {
            player.closeInventory();
            sendMessage(player, "messages.spawner-missing");
            return;
        }
        CreatureSpawner spawner = (CreatureSpawner) block.getState();
        UUID owner = getBlockOwner(spawner);
        if (owner == null || !owner.equals(player.getUniqueId()) || !owner.equals(holder.owner)) {
            player.closeInventory();
            sendMessage(player, "messages.not-owner");
            return;
        }
        int currentTier = getBlockTier(spawner, 0);
        if (currentTier >= 6) {
            sendMessage(player, "messages.max-tier-reached");
            return;
        }
        if (tier != currentTier + 1) {
            player.sendMessage(messageWithComponent(
                    "messages.next-tier-only", "required_tier", tierUpgradeMessage(currentTier + 1)
            ));
            return;
        }
        int count = getBlockCount(spawner);
        double priceEach = pluginConfig.getDouble("upgrade-prices.tier-" + tier, defaultUpgradePrice(tier));
        double totalPrice = priceEach * count;
        if (!Double.isFinite(totalPrice) || priceEach < 0 || totalPrice < 0) {
            sendMessage(player, "messages.invalid-price");
            return;
        }
        if (economy == null) {
            sendMessage(player, "messages.economy-unavailable");
            return;
        }
        if (!economy.has(player, totalPrice)) {
            player.sendMessage(message("messages.insufficient-funds", Map.of("price", formatEconomy(totalPrice))));
            return;
        }
        var response = economy.withdrawPlayer(player, totalPrice);
        if (!response.transactionSuccess()) {
            player.sendMessage(message("messages.payment-failed", Map.of("error", String.valueOf(response.errorMessage))));
            return;
        }
        setSpawnerState(block, spawner.getSpawnedType(), count, tier, owner);
        if (block.getState() instanceof CreatureSpawner upgradedSpawner) {
            SpawnerData upgradedData = createSpawnerSnapshot(block, upgradedSpawner);
            if (upgradedData != null) fireSpawnerEvent(new SpawnerUpgradeEvent(upgradedData, player, currentTier, tier, totalPrice));
        }
        Component spawnerDisplay = spawnerNameComponent(spawner.getSpawnedType(), tier);
        Component tierDisplay = tierNameComponent(tier);
        sendNotification(player, messageWithComponents("messages.upgrade-success", spawnerDisplay, tierDisplay,
                Map.of("price", formatEconomy(totalPrice))));
        openUpgradeMenu(player, block);
    }

    private void openUpgradeMenu(Player player, Block block) {
        CreatureSpawner spawner = (CreatureSpawner) block.getState();
        UUID owner = getBlockOwner(spawner);
        if (owner == null || !owner.equals(player.getUniqueId())) return;
        int currentTier = getBlockTier(spawner, 0);
        int count = getBlockCount(spawner);
        UpgradeMenuHolder holder = new UpgradeMenuHolder(block.getLocation(), owner);
        Inventory inventory = Bukkit.createInventory(holder, upgradeGui.getInt("size", 27),legacy(
                parseText(guiText(upgradeGui.getString("title", "<gradient:#ffcf42:#fff0a0:#d78b16><bold>Upgrades</bold></gradient>")))));
        holder.inventory = inventory;
        int[] defaultSlots = {10, 11, 12, 13, 14, 15, 16};
        for (int tier = 0; tier <= 6; tier++) {
            int slot = upgradeGui.getInt("tier-slots.tier-" + tier, defaultSlots[tier]);
            holder.slotToTier.put(slot, tier);
            double each = pluginConfig.getDouble("upgrade-prices.tier-" + tier, defaultUpgradePrice(tier));
            double total = each * count;
            ItemStack icon = createTierIcon(tier, currentTier, count, each, total);
            inventory.setItem(slot, icon);
        }
        ItemStack info = configuredGuiItem(upgradeGui, "info", Material.BOOK, Map.of(
                "count", String.valueOf(count),
                // Keep the tier placeholder in the same tier-specific color used by the upgrade icons.
                "tier", currentTier < 0 ? "&c" + localized("unupgraded", "Unupgraded") : tierMaterialNameText(currentTier)));
        inventory.setItem(upgradeGui.getInt("info.slot", 49), info);
        inventory.setItem(upgradeGui.getInt("close.slot", 53), configuredGuiItem(upgradeGui, "close", Material.ARROW, Map.of()));
        if (spawnIntervalUpgrades.getBoolean("enabled", true)) {
            int intervalLevel = getBlockIntervalLevel(spawner);
            int maxIntervalLevel = getMaxIntervalUpgradeLevel();
            String intervalName = spawnIntervalUpgrades.getString("tiers.tier-" + Math.max(0, currentTier) + ".name", intervalTierName(Math.max(0, currentTier)));
            inventory.setItem(upgradeGui.getInt("spawn-interval.slot", 31), configuredGuiItem(upgradeGui, "spawn-interval", Material.CLOCK, Map.of(
                    "current-level", String.valueOf(intervalLevel),
                    "max-level", String.valueOf(maxIntervalLevel),
                    "tier", intervalTierDisplayName(Math.max(0, currentTier))
            )));
        }
        inventory.setItem(upgradeGui.getInt("player-head.slot", 45), createPlayerInfoHead(player, upgradeGui, "player-head"));
        player.openInventory(inventory);
    }

    private ItemStack createPlayerInfoHead(Player player, YamlConfiguration source, String path) {
        String balance = economy == null ? "N/A" : formatEconomy(economy.getBalance(player));
        String prefix = getVaultChatValue(player, "getPlayerPrefix");
        String suffix = getVaultChatValue(player, "getPlayerSuffix");
        String formattedPlayer = (prefix == null ? "" : prefix) + player.getName() + (suffix == null ? "" : suffix);
        Map<String, String> placeholders = Map.of("player", formattedPlayer, "balance", balance);
        ItemStack head = configuredGuiItem(source, path, Material.PLAYER_HEAD, placeholders);
        if (!(head.getItemMeta() instanceof SkullMeta meta)) return head;
        // Re-apply the final display name after placeholder replacement so prefix/suffix
        // formatting from Vault/LuckPerms is parsed as text, not translated as GUI copy.
        String configuredName = source.getString(path + ".name", "&6&l{player}");
        configuredName = configuredName.replace("{player}", formattedPlayer).replace("{balance}", balance);
        meta.setDisplayName(legacy(parseText(configuredName)));
        meta.setOwningPlayer(player);
        List<String> lore = new ArrayList<>(meta.getLore() == null ? List.of() : meta.getLore());
        List<String> purchasedLines = new ArrayList<>();
        int longestLine = 0;
        if (spawnerTypesGui != null && spawnerTypesGui.isConfigurationSection("spawners")) {
            for (String key : spawnerTypesGui.getConfigurationSection("spawners").getKeys(false)) {
                String typeName = spawnerTypesGui.getString("spawners." + key + ".entity-type", key).toUpperCase(Locale.ROOT);
                String displayName = spawnerTypesGui.getString("spawners." + key + ".name", prettyTypeName(typeName) + " Spawner");
                displayName = displayName
                        .replace("{type}", prettyTypeName(typeName))
                        .replace("{TYPE}", prettyTypeName(typeName))
                        .replace("(TYPE)", prettyTypeName(typeName));
                // The player-info head shows the base spawner name only. The tier status
                // (for example "Unupgraded") belongs on the actual spawner item, not here.
                String lowerDisplayName = displayName.toLowerCase(Locale.ROOT);
                int unupgradedIndex = lowerDisplayName.indexOf("unupgraded");
                if (unupgradedIndex >= 0) {
                    int suffixStart = displayName.lastIndexOf('(', unupgradedIndex);
                    if (suffixStart >= 0) {
                        displayName = displayName.substring(0, suffixStart)
                                .replaceAll("(?:&[0-9a-fk-orx]|&#[A-Fa-f0-9]{6})\\s*$", "")
                                .trim();
                    } else {
                        displayName = displayName.substring(0, unupgradedIndex).trim();
                    }
                }
                long purchased = getPurchasedSpawnerCount(player, typeName);
                String line = "&7" + displayName + " &8» &f" + purchased + "x";
                purchasedLines.add(line);
                String plainLine = line.replaceAll("<[^>]*>", "").replaceAll("(?i)&[0-9a-fk-orx]", "");
                longestLine = Math.max(longestLine, plainLine.length());
            }
        }
        // Match the divider length to the longest spawner statistic line.
        int dividerLength = Math.max(8, Math.min(40, longestLine));
        String divider = "&8" + "-".repeat(dividerLength);
        lore.add(legacy(parseText(divider)));
        for (String line : purchasedLines) lore.add(legacy(parseText(guiText(line))));
        lore.add(legacy(parseText(divider)));
        meta.setLore(lore);
        head.setItemMeta(meta);
        return head;
    }

    private String prettyTypeName(String typeName) {
        try { return pretty(EntityType.valueOf(typeName)); }
        catch (IllegalArgumentException ignored) { return typeName; }
    }

    private void loadPurchaseStats() {
        purchaseStatsFile = new java.io.File(dataDirectory, "purchase-stats.yml");
        if (!purchaseStatsFile.exists()) {
            try { dataDirectory.mkdirs(); purchaseStatsFile.createNewFile(); }
            catch (IOException ex) { getLogger().warning("Could not create purchase-stats.yml: " + ex.getMessage()); }
        }
        purchaseStats = YamlConfiguration.loadConfiguration(purchaseStatsFile);
    }

    private void recordSpawnerPurchase(Player player, EntityType type) {
        if (purchaseStats == null) loadPurchaseStats();
        String path = player.getUniqueId() + "." + type.name();
        purchaseStats.set(path, purchaseStats.getLong(path, 0L) + 1L);
        try { purchaseStats.save(purchaseStatsFile); }
        catch (IOException ex) { getLogger().warning("Could not save spawner purchase statistics: " + ex.getMessage()); }
    }

    private long getPurchasedSpawnerCount(Player player, String typeName) {
        return purchaseStats == null ? 0L : purchaseStats.getLong(player.getUniqueId() + "." + typeName, 0L);
    }

    private ItemStack createTierIcon(int tier, int currentTier, int count, double each, double total) {
        Material material = switch (tier) {
            case 0 -> Material.COAL;
            case 1 -> Material.COPPER_INGOT;
            case 2 -> Material.IRON_INGOT;
            case 3 -> Material.GOLD_INGOT;
            case 4 -> Material.DIAMOND;
            case 5 -> Material.EMERALD;
            default -> Material.PAPER;
        };
        Material configuredMaterial = Material.matchMaterial(upgradeGui.getString("tier-icons.tier-" + tier + ".material", material.name()));
        if (configuredMaterial != null) material = configuredMaterial;
        final Material displayMaterial = material;
        String guiIconPath = "tier-icons.tier-" + tier;
        ItemStack item;
        if (upgradeGui.contains(guiIconPath + ".provider")) {
            item = configuredGuiIcon(upgradeGui, guiIconPath, displayMaterial);
        } else {
            // Backward compatibility: when no GUI provider is configured, keep using
            // the item configured for the corresponding spawner drop (if custom).
            ItemStack configuredIcon = getConfiguredTierItem(tier);
            item = configuredIcon != null ? configuredIcon : configuredGuiIcon(upgradeGui, guiIconPath, displayMaterial);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        String statusKey = tier <= currentTier ? "unlocked" : tier == currentTier + 1 ? "available" : "locked";
        String status = guiText(upgradeGui.getString("tier-status." + statusKey,
                statusKey.equals("unlocked") ? "&aUnlocked" : statusKey.equals("available") ? "&eClick to upgrade" : "&cLocked"));
        List<Component> lore = new ArrayList<>();
        for (String line : upgradeGui.getStringList("tier-lore")) {
            lore.add(parseText(guiText(line.replace("{material}", tierMaterialNameText(tier))
                    .replace("{count}", String.valueOf(count))
                    .replace("{price_each}", formatEconomy(each))
                    .replace("{price_total}", formatEconomy(total))
                    .replace("{status}", status)
                    .replace("{current}", tier == currentTier ? guiText(upgradeGui.getString("current-tier-text", "&bCurrent tier")) : ""))));
        }
        String tierName = upgradeGui.getString("tier-names.tier-" + tier, dropName(tier));
        meta.setDisplayName(legacy(parseText(guiText(upgradeGui.getString("tier-name-format", "<gradient:#a5037f:#ffffff:#a5037f><bold>Iron Golem</bold></gradient> &7(&f{tier}&7)").replace("{tier}", tierMaterialNameText(tier))))));
        meta.setLore(legacyLore(lore));
        item.setItemMeta(meta);
        return item;
    }

    private void setupIntegrationConfigDefaults() {
        pluginConfig.addDefault("gui-item-provider", "VANILLA");
        pluginConfig.addDefault("integrations.nexo.enabled", true);
        pluginConfig.addDefault("integrations.itemsadder.enabled", true);
        pluginConfig.addDefault("integrations.placeholderapi.enabled", true);
        pluginConfig.options().copyDefaults(true);
        savePluginConfig();
    }

    private void unregisterPlaceholderApiExpansion() {
        if (placeholderExpansion == null) return;
        try {
            placeholderExpansion.getClass().getMethod("unregister").invoke(placeholderExpansion);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            getLogger().warning("Could not unregister the PlaceholderAPI expansion cleanly: " + ex.getMessage());
        } finally {
            placeholderExpansion = null;
        }
    }

    private void registerPlaceholderApiExpansion() {
        unregisterPlaceholderApiExpansion();
        if (!pluginConfig.getBoolean("integrations.placeholderapi.enabled", true)) {
            getLogger().info("PlaceholderAPI integration is disabled in config.yml.");
            return;
        }
        if (!getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) return;
        try {
            // Load the expansion only when PlaceholderAPI is installed and enabled.
            // This keeps the optional dependency from affecting servers that do not use it.
            Class<?> expansionType = Class.forName(
                    "nl.bimmalord.spawners.integration.BimmalordSpawnersExpansion",
                    true,
                    getClass().getClassLoader()
            );
            Object expansion = expansionType.getConstructor(BimmalordSpawners.class).newInstance(this);
            boolean registered = Boolean.TRUE.equals(expansionType.getMethod("register").invoke(expansion));
            if (registered) {
                placeholderExpansion = expansion;
                getLogger().info("Registered PlaceholderAPI expansion: %bimmalordspawners_<placeholder>%");
            } else {
                getLogger().warning("Could not register the BimmalordSpawners PlaceholderAPI expansion.");
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            placeholderExpansion = null;
            getLogger().warning("PlaceholderAPI integration could not be initialized: " + ex.getMessage());
        }
    }

    private double defaultUpgradePrice(int tier) {
        return switch (tier) {
            case 0 -> 1000000.0;
            case 1 -> 2500000.0;
            case 2 -> 5000000.0;
            case 3 -> 7500000.0;
            case 4 -> 10000000.0;
            case 5 -> 15000000.0;
            case 6 -> 25000000.0;
            default -> 1000000.0;
        };
    }

    private void setupUpgradePriceDefaults() {
        pluginConfig.addDefault("language", "en");
        pluginConfig.addDefault("stack-radius", 5.0);
        pluginConfig.addDefault("max-stack", 64);
        pluginConfig.addDefault("show-hologram", true);
        pluginConfig.addDefault("settings.currency", "USD");
        pluginConfig.addDefault("settings.notifications", true);
        pluginConfig.addDefault("settings.compact-gui", false);
        pluginConfig.addDefault("shop.spawner-price", 250000.0);
        pluginConfig.addDefault("stack-upgrades.enabled", true);
        pluginConfig.addDefault("stack-upgrades.increase-per-level", 16);
        pluginConfig.addDefault("stack-upgrades.maximum-stack", 256);
        pluginConfig.addDefault("stack-upgrades.base-price", 125000.0);
        pluginConfig.addDefault("stack-upgrades.price-multiplier", 2.5);
        for (int tier = 0; tier <= 6; tier++) {
            pluginConfig.addDefault("upgrade-prices.tier-" + tier, defaultUpgradePrice(tier));
        }
        pluginConfig.options().copyDefaults(true);
        savePluginConfig();
    }

    private void loadExternalFiles() {
        // Keep interval lookups safe even if an external file cannot be loaded.
        // The configured values replace this empty fallback when loading succeeds.
        spawnIntervalUpgrades = new YamlConfiguration();
        try {
            java.io.File legacyDropsFile = new java.io.File(dataDirectory, "drops/irongolem.yml");
            java.io.File golemDropsFile = new java.io.File(dataDirectory, "spawner-drops/irongolem.yml");
            if (!golemDropsFile.exists() && legacyDropsFile.isFile()) {
                golemDropsFile.getParentFile().mkdirs();
                Files.move(legacyDropsFile.toPath(), golemDropsFile.toPath());
                getLogger().info("Migrated drops/irongolem.yml to spawner-drops/irongolem.yml.");
            }
            boolean newGolemDropsFile = !golemDropsFile.exists();
            if (newGolemDropsFile) {
                golemDropsFile.getParentFile().mkdirs();
                copyBundledResource("spawner-drops/irongolem.yml", new java.io.File(dataDirectory, "spawner-drops/irongolem.yml"));
                // Migrate existing per-tier settings from older config.yml files.
                if (pluginConfig.isConfigurationSection("drops")) {
                    YamlConfiguration migrated = YamlConfiguration.loadConfiguration(golemDropsFile);
                    for (int tier = 0; tier <= 6; tier++) {
                        String oldPath = "drops.tier-" + tier;
                        String newPath = "drops.tier-" + tier;
                        if (pluginConfig.isConfigurationSection(oldPath)) {
                            for (String key : pluginConfig.getConfigurationSection(oldPath).getKeys(false)) {
                                migrated.set(newPath + "." + key, pluginConfig.get(oldPath + "." + key));
                            }
                        }
                    }
                    migrated.save(golemDropsFile);
                    pluginConfig.set("drops", null);
                    savePluginConfig();
                }
            }
            ironGolemDrops = YamlConfiguration.loadConfiguration(golemDropsFile);
            // Migrate the former Nexo Fire Opal drop to the built-in item automatically.
            if ("NEXO".equalsIgnoreCase(ironGolemDrops.getString("drops.tier-6.provider", ""))
                    && "fireopal_gem".equalsIgnoreCase(ironGolemDrops.getString("drops.tier-6.item-id", ""))) {
                ironGolemDrops.set("drops.tier-6.provider", "BUILTIN");
                ironGolemDrops.save(golemDropsFile);
                getLogger().info("Migrated Tier 6 Fire Opal Gem from Nexo to the built-in item.");
            }
            // Since 26.3.10, gui/upgrades.yml is the visible upgrade-category screen.
            // Preserve the former tier-selection screen as gui/tier-upgrades.yml and
            // retain the previous category file's custom settings when migrating.
            java.io.File guiDirectory = new java.io.File(dataDirectory, "gui");
            if (!guiDirectory.exists()) guiDirectory.mkdirs();
            java.io.File upgradesFile = new java.io.File(guiDirectory, "upgrades.yml");
            java.io.File tierUpgradesFile = new java.io.File(guiDirectory, "tier-upgrades.yml");
            java.io.File legacyCategoriesFile = new java.io.File(guiDirectory, "upgrade-categories.yml");
            java.io.File upgradeGuiMigrationMarker = new java.io.File(guiDirectory, ".upgrade-gui-migrated");
            java.io.File legacyCategoryBackup = new java.io.File(guiDirectory, "upgrade-categories.yml.legacy");
            // Detect an already-migrated GUI layout from its resulting files. This keeps
            // existing installations safe without depending on version-specific marker names.
            boolean migrationOutputAlreadyPresent = legacyCategoryBackup.isFile()
                    || (upgradesFile.isFile() && tierUpgradesFile.isFile() && !legacyCategoriesFile.exists());
            boolean upgradeGuiMigrationAlreadyDone = upgradeGuiMigrationMarker.exists() || migrationOutputAlreadyPresent;
            if (!upgradeGuiMigrationMarker.exists() && migrationOutputAlreadyPresent) {
                try {
                    upgradeGuiMigrationMarker.createNewFile();
                    getLogger().info("Detected an existing upgrade GUI layout; recorded the migration as complete.");
                } catch (IOException ex) {
                    // The file layout itself is sufficient to skip the migration this startup.
                    getLogger().warning("Could not create the upgrade GUI migration marker for the existing GUI layout: " + ex.getMessage());
                }
            }
            if (!upgradeGuiMigrationAlreadyDone) {
                try {
                    boolean hadOldUpgradeConfig = upgradesFile.isFile();
                    if (!tierUpgradesFile.exists() && hadOldUpgradeConfig) {
                        Files.copy(upgradesFile.toPath(), tierUpgradesFile.toPath());
                    }
                    if (legacyCategoriesFile.isFile()) {
                        Files.copy(legacyCategoriesFile.toPath(), upgradesFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        java.io.File legacyBackup = new java.io.File(guiDirectory, "upgrade-categories.yml.legacy");
                        if (!legacyBackup.exists()) Files.move(legacyCategoriesFile.toPath(), legacyBackup.toPath());
                        else Files.delete(legacyCategoriesFile.toPath());
                        getLogger().info("Migrated gui/upgrade-categories.yml to gui/upgrades.yml; the former tier GUI was preserved as gui/tier-upgrades.yml.");
                    } else if (hadOldUpgradeConfig && !tierUpgradesFile.equals(upgradesFile)) {
                        try (java.io.InputStream input = getResource("gui/upgrades.yml")) {
                            if (input == null) throw new IOException("Bundled gui/upgrades.yml is missing");
                            Files.copy(input, upgradesFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        }
                        getLogger().info("Migrated the former gui/upgrades.yml tier screen to gui/tier-upgrades.yml and installed the new Upgrades overview.");
                    }
                    upgradeGuiMigrationMarker.createNewFile();
                } catch (IOException ex) {
                    getLogger().severe("Could not migrate the upgrade GUI configuration: " + ex.getMessage());
                }
            }
            for (String path : List.of("languages/en.yml", "languages/nl.yml", "gui/shop.yml", "gui/upgrades.yml", "gui/tier-upgrades.yml", "gui/spawners.yml", "gui/spawner-details.yml", "gui/spawner-types.yml", "gui/interval-upgrades.yml", "gui/sell.yml", "gui/settings.yml")) {
                java.io.File file = new java.io.File(dataDirectory, path);
                if (!file.exists()) {
                    file.getParentFile().mkdirs();
                    copyBundledResource(path, new java.io.File(dataDirectory, path));
                }
            }
            // Existing language files are user-editable, so only append keys that are
            // absent; never replace the server owner's customized translations.
            migrateLanguageDefaults("en");
            migrateLanguageDefaults("nl");
            for (String langFileName : List.of("en", "nl")) {
                java.io.File langPath = new java.io.File(dataDirectory, "languages/" + langFileName + ".yml");
                YamlConfiguration langConfig = YamlConfiguration.loadConfiguration(langPath);
                boolean dutch = langFileName.equals("nl");
                List<String> previousSellSuccessDefaults = dutch
                        ? List.of("&7Je hebt &e{items}x {tier} &7verkocht voor &a{symbol}{price}",
                                "&7Je hebt &e{items}x {tier} &7verkocht voor &c{symbol}{price}",
                                "&7Je verkocht &e{items}x\n{breakdown}\n&8-----[ &7Totaal ontvangen: &a{price} &8]-----",
                                "&7Je verkocht &e{items}x &7Totaal\n{breakdown}\n&8&l-----[ &7&lTotaal ontvangen: &l&a{price} &l&8]-----",
                                "<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</gradient>\n&8&l-----[ &7Je verkocht &e{items}x &7items totaal &8&l]-----\n{breakdown}\n&8&l-----[ &f&lTotaal ontvangen: &a&l{price} &8&l]-----",
                                "&8&l-----[ <gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</gradient> &8&l]-----\n&8&l-----[ &7Je verkocht &e{items}x &7items totaal &8&l]-----\n{breakdown}\n&8&l-----[ &f&lTotaal ontvangen: &a&l{price} &8&l]-----")
                        : List.of("&7You sold &e{items}x {tier} &7for &a{symbol}{price}",
                                "&7You sold &e{items}x {tier} &7for &c{symbol}{price}",
                                "&7You sold &e{items}x\n{breakdown}\n&8-----[ &7Total received: &a{price} &8]-----",
                                "&7You sold &e{items}x &7Total\n{breakdown}\n&8&l-----[ &7&lTotal received: &l&a{price} &l&8]-----",
                                "<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</gradient>\n&8&l-----[ &7You sold &e{items}x &7items Total &8&l]-----\n{breakdown}\n&8&l-----[ &f&lTotal received: &a&l{price} &8&l]-----",
                                "&8&l-----[ <gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</gradient> &8&l]-----\n&8&l-----[ &7You sold &e{items}x &7items Total &8&l]-----\n{breakdown}\n&8&l-----[ &f&lTotal received: &a&l{price} &8&l]-----");
                String currentSellSuccess = langConfig.getString("messages.sell-success", "");
                if (previousSellSuccessDefaults.contains(currentSellSuccess)) {
                    langConfig.set("messages.sell-success", dutch
                            ? "&8&l---[ <gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</gradient> &8» &fJe verkocht &e{items}x items &fTotaal &8&l]---\n{breakdown}\n&8&l---[ &f&lTotaal ontvangen: &a&l{price} &8&l]---"
                            : "&8&l---[ <gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</gradient> &8» &fYou sold &e{items}x items &fTotal &8&l]---\n{breakdown}\n&8&l---[ &f&lTotal received: &a&l{price} &8&l]---");
                    try { langConfig.save(langPath); }
                    catch (IOException ex) { getLogger().warning("Could not update sell-success layout in " + langFileName + ".yml: " + ex.getMessage()); }
                }
            }
            java.io.File intervalFile = new java.io.File(dataDirectory, "interval-upgrades.yml");
            if (!intervalFile.exists()) {
                intervalFile.getParentFile().mkdirs();
                copyBundledResource("interval-upgrades.yml", new java.io.File(dataDirectory, "interval-upgrades.yml"));
                getLogger().info("Created interval-upgrades.yml with default spawn interval upgrades.");
            }
            spawnIntervalUpgrades = YamlConfiguration.loadConfiguration(intervalFile);
            String language = pluginConfig.getString("language", "en").toLowerCase(Locale.ROOT);
            if (!language.equals("nl")) language = "en";
            java.io.File selectedLanguage = new java.io.File(dataDirectory, "languages/" + language + ".yml");
            languageFile = YamlConfiguration.loadConfiguration(selectedLanguage);
            if (languageFile.getKeys(true).isEmpty() && !language.equals("en")) {
                languageFile = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "languages/en.yml"));
            }
            upgradeCategoriesGui = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "gui/upgrades.yml"));
            upgradeGui = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "gui/tier-upgrades.yml"));

            // Match the exact Back button wording used by gui/spawners.yml while
            // preserving text that a server owner has deliberately customized.
            boolean upgradesGuiTextChanged = false;
            String previousDefaultUpgradesTitle = "<gradient:#ffcf42:#fff0a0:#d78b16><bold>Upgrades</bold></gradient>";
            String requestedIronGolemUpgradesTitle = "<gradient:#000000:#ba1145:#64a554><bold>Iron Golem Upgrades</bold></gradient>";
            if (previousDefaultUpgradesTitle.equals(upgradeCategoriesGui.getString("title", ""))) {
                upgradeCategoriesGui.set("title", requestedIronGolemUpgradesTitle);
                upgradesGuiTextChanged = true;
            }
            if ("&c&lBack".equals(upgradeCategoriesGui.getString("back.name", ""))) {
                upgradeCategoriesGui.set("back.name", "&c&lBack to Main Shop");
                upgradesGuiTextChanged = true;
            }
            if (upgradeCategoriesGui.getStringList("back.lore").equals(List.of("&7Return to the main menu."))) {
                upgradeCategoriesGui.set("back.lore", List.of("&7Return to the main shop menu."));
                upgradesGuiTextChanged = true;
            }
            if (upgradesGuiTextChanged) {
                try { upgradeCategoriesGui.save(upgradesFile); }
                catch (IOException ex) { getLogger().warning("Could not update gui/upgrades.yml Back text: " + ex.getMessage()); }
            }

            List<String> oldStackLore = upgradeCategoriesGui.getStringList("stack.lore");
            boolean oldStackPlaceholder = oldStackLore.stream().anyMatch(line -> line.toLowerCase(Locale.ROOT).contains("not available"));
            if (oldStackPlaceholder || !upgradeCategoriesGui.contains("stack.lore")) {
                upgradeCategoriesGui.set("stack.material", "PAPER");
                upgradeCategoriesGui.set("stack.name", "&6&lStack Upgrade");
                upgradeCategoriesGui.set("stack.lore", List.of(
                        "&7Current stack capacity: &f{current}",
                        "&7Next stack capacity: &a{next}",
                        "&7Upgrade cost: &6{price}",
                        "&eClick to purchase this upgrade"));
                try { upgradeCategoriesGui.save(upgradesFile); }
                catch (IOException ex) { getLogger().warning("Could not update gui/upgrades.yml defaults: " + ex.getMessage()); }
            }
            List<String> currentStackLore = upgradeCategoriesGui.getStringList("stack.lore");
            List<String> previousStackLore = List.of("&7Current stack capacity: &f{current}", "&7Next stack capacity: &a{next}", "&7Upgrade cost: &6{price}", "&eClick to purchase this upgrade");
            if (currentStackLore.equals(previousStackLore)) {
                upgradeCategoriesGui.set("stack.lore", List.of("&7Current stack capacity: &a{current}", "&7Next stack capacity: &e{next}", "&7Upgrade cost: &c{price}", "&eClick to purchase this upgrade"));
                try { upgradeCategoriesGui.save(upgradesFile); }
                catch (IOException ex) { getLogger().warning("Could not update gui/upgrades.yml stack colors: " + ex.getMessage()); }
            }
            java.io.File shopGuiFile = new java.io.File(dataDirectory, "gui/shop.yml");
            shopGui = YamlConfiguration.loadConfiguration(shopGuiFile);
            boolean shopHeadDefaultsAdded = false;
            String mainMenuTitle = shopGui.getString("title", "");
            String legacyMainMenuSuffix = " &8| &6Hoofdmenu";
            String legacyEnglishMainMenuSuffix = " &8| &6Main Menu";
            if (mainMenuTitle.endsWith(legacyMainMenuSuffix)) {
                shopGui.set("title", mainMenuTitle.substring(0, mainMenuTitle.length() - legacyMainMenuSuffix.length()));
                shopHeadDefaultsAdded = true;
            } else if (mainMenuTitle.endsWith(legacyEnglishMainMenuSuffix)) {
                shopGui.set("title", mainMenuTitle.substring(0, mainMenuTitle.length() - legacyEnglishMainMenuSuffix.length()));
                shopHeadDefaultsAdded = true;
            }
            // Older menu files can still be 27 slots; the restored player profile is in slot 45.
            if (shopGui.getInt("size", 54) < 54) {
                shopGui.set("size", 54);
                shopGui.set("item-layout", List.of(
                        "0 0 0 0 0 0 0 0 0", "0 1 1 1 1 1 1 1 0",
                        "0 1 1 1 1 1 1 1 0", "0 1 1 1 1 1 1 1 0",
                        "0 1 1 1 1 1 1 1 0", "0 0 0 0 0 0 0 0 0"));
                shopHeadDefaultsAdded = true;
            }
            if (!shopGui.contains("player-head.slot")) { shopGui.set("player-head.slot", 45); shopHeadDefaultsAdded = true; }
            if (!shopGui.contains("player-head.material")) { shopGui.set("player-head.material", "PLAYER_HEAD"); shopHeadDefaultsAdded = true; }
            if (!shopGui.contains("player-head.name")) { shopGui.set("player-head.name", "&6&l{player}"); shopHeadDefaultsAdded = true; }
            if (!shopGui.contains("player-head.lore")) { shopGui.set("player-head.lore", List.of("&7Balance: &a{balance}")); shopHeadDefaultsAdded = true; }
            // The Sell button opens the configured drops/items sale page.
            List<String> oldSellButtonLore = shopGui.getStringList("sell.lore");
            if (oldSellButtonLore.stream().anyMatch(line -> line.toLowerCase(Locale.ROOT).contains("your own spawners"))) {
                shopGui.set("sell.lore", List.of("&7Sell drops from your inventory.", "&eClick to open"));
                shopHeadDefaultsAdded = true;
            }
            // Restore the shipped Spawner Shop gradient on the main page. Only known
            // bundled titles are migrated; any server-customized title is preserved.
            String previousMainMenuTitle = "<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>";
            String previousSpawnerShopTitle = "<gradient:#0b4c54:#4e9380:#0b4c54><bold>Spawner Shop</bold></gradient>";
            String currentMainMenuTitle = "<gradient:#ffcf42:#fff0a0:#d78b16><bold>Bimmalord</bold></gradient> <white><bold>Spawners</bold></white>";
            String restoredMainMenuTitle = "<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>";
            String configuredMainMenuTitle = shopGui.getString("title", "");
            if (configuredMainMenuTitle.equals(previousMainMenuTitle)
                    || configuredMainMenuTitle.equals(previousSpawnerShopTitle)
                    || configuredMainMenuTitle.equals(currentMainMenuTitle)) {
                shopGui.set("title", restoredMainMenuTitle);
                shopHeadDefaultsAdded = true;
            }
            if (shopHeadDefaultsAdded) {
                try { shopGui.save(shopGuiFile); getLogger().info("Migrated gui/shop.yml main-menu styling and defaults."); }
                catch (IOException ex) { getLogger().warning("Could not update gui/shop.yml: " + ex.getMessage()); }
            }
            spawnersGui = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "gui/spawners.yml"));
            detailsGui = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "gui/spawner-details.yml"));
            spawnerTypesGui = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "gui/spawner-types.yml"));
            intervalGui = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "gui/interval-upgrades.yml"));
            sellGui = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "gui/sell.yml"));
            settingsGui = YamlConfiguration.loadConfiguration(new java.io.File(dataDirectory, "gui/settings.yml"));

            // Update only known bundled GUI title defaults on existing installations.
            // Any title customized by a server owner is preserved.
            boolean shopTitleChanged = false;
            if ("<gradient:#2E3192:#1BFFFF><bold>Bimmalord Spawners</bold></gradient>".equals(shopGui.getString("title", ""))) {
                shopGui.set("title", "<gradient:#0b4c54:#4e9380:#0b4c54><bold>Bimmalord Spawner Shop</bold></gradient>");
                shopTitleChanged = true;
            }
            if (shopTitleChanged) shopGui.save(shopGuiFile);

            boolean sellTitleChanged = false;
            if ("<gold><bold>Sell Drops</bold></gold>".equals(sellGui.getString("title", ""))) {
                sellGui.set("title", "<gradient:#02c529:#000000><bold>Sell Drops</bold></gradient>");
                sellTitleChanged = true;
            }
            if (sellTitleChanged) sellGui.save(new java.io.File(dataDirectory, "gui/sell.yml"));

            boolean upgradesTitleChanged = false;
            if ("<gradient:#000000:#ba1145:#64a554><bold>Iron Golem Upgrades</bold></gradient>".equals(upgradeCategoriesGui.getString("title", ""))) {
                upgradeCategoriesGui.set("title", "<gradient:#5e00a3:#bb03bb:#5e00a3><bold>Upgrades</bold></gradient>");
                upgradesTitleChanged = true;
            }
            if (upgradesTitleChanged) upgradeCategoriesGui.save(upgradesFile);

            boolean intervalTitleChanged = false;
            if ("<gradient:#ffcf42:#fff0a0:#d78b16><bold>Spawn Interval Tiers</bold></gradient>".equals(intervalGui.getString("tiers-page.title", ""))) {
                intervalGui.set("tiers-page.title", "<gradient:#5e00a3:#bb03bb:#5e00a3:#1f820c:#bfd438:#1f820c><bold>Upgrade Spawn Interval</bold></gradient>");
                intervalTitleChanged = true;
            }
            if (intervalTitleChanged) intervalGui.save(new java.io.File(dataDirectory, "gui/interval-upgrades.yml"));

            boolean settingsTitleChanged = false;
            if ("<gradient:#ffcf42:#fff0a0:#d78b16><bold>Settings</bold></gradient>".equals(settingsGui.getString("title", ""))) {
                settingsGui.set("title", "&8&lSettings");
                settingsTitleChanged = true;
            }
            if (settingsTitleChanged) settingsGui.save(new java.io.File(dataDirectory, "gui/settings.yml"));

            boolean detailsTitleChanged = false;
            if ("<gradient:#ffcf42:#fff0a0:#d78b16><bold>Spawner Info</bold></gradient>".equals(detailsGui.getString("title", ""))) {
                detailsGui.set("title", "<gradient:#0b4c54:#4e9380:#0b4c54><bold>Spawner</bold></gradient> &8&lInfo");
                detailsTitleChanged = true;
            }
            if (detailsTitleChanged) detailsGui.save(new java.io.File(dataDirectory, "gui/spawner-details.yml"));

            boolean spawnerTypesTitleChanged = false;
            if ("<gradient:#ffcf42:#fff0a0:#d78b16><bold>Spawner Shop</bold></gradient>".equals(spawnerTypesGui.getString("title", ""))) {
                spawnerTypesGui.set("title", "<gradient:#0b4c54:#4e9380:#0b4c54><bold>Spawner Shop</bold></gradient>");
                spawnerTypesTitleChanged = true;
            }
            if (spawnerTypesTitleChanged) spawnerTypesGui.save(new java.io.File(dataDirectory, "gui/spawner-types.yml"));

            // Apply the requested icon updates to existing server-side GUI files as well
            // as to the bundled defaults. Only the old PAPER defaults are changed.
            boolean shopMaterialsChanged = false;
            shopMaterialsChanged |= migrateGuiMaterial(shopGui, "buy-spawner.material", "SPAWNER");
            shopMaterialsChanged |= migrateGuiMaterial(shopGui, "my-spawners.material", "OBSERVER");
            shopMaterialsChanged |= migrateGuiMaterial(shopGui, "spawn-interval-upgrades.material", "ENDER_EYE");
            shopMaterialsChanged |= migrateGuiMaterial(shopGui, "sell.material", "EMERALD");
            shopMaterialsChanged |= migrateGuiMaterial(shopGui, "settings.material", "REDSTONE_TORCH");
            shopMaterialsChanged |= migrateGuiMaterial(shopGui, "close.material", "IRON_DOOR");
            if (shopMaterialsChanged) shopGui.save(new java.io.File(dataDirectory, "gui/shop.yml"));

            boolean typeMaterialsChanged = false;
            typeMaterialsChanged |= migrateGuiMaterial(spawnerTypesGui, "spawners.iron-golem.material", "SPAWNER");
            String previousDefaultSpawnerName = "<gradient:#a5037f:#ffffff:#a5037f><bold>Iron Golem Spawner</bold></gradient>";
            if (previousDefaultSpawnerName.equals(spawnerTypesGui.getString("spawners.iron-golem.name", ""))) {
                spawnerTypesGui.set("spawners.iron-golem.name",
                        "<gradient:#a5037f:#ffffff:#a5037f><bold>{type} Spawner</bold></gradient> &7(&c{unupgraded}&7)");
                typeMaterialsChanged = true;
            }
            typeMaterialsChanged |= migrateGuiMaterial(spawnerTypesGui, "back.material", "ARROW");
            typeMaterialsChanged |= migrateGuiMaterialFrom(spawnerTypesGui, "back.material", "ARROW", "IRON_DOOR");
            if (typeMaterialsChanged) spawnerTypesGui.save(new java.io.File(dataDirectory, "gui/spawner-types.yml"));

            boolean spawnerMaterialsChanged = migrateGuiMaterial(spawnersGui, "back.material", "ARROW");
            spawnerMaterialsChanged |= migrateGuiMaterialFrom(spawnersGui, "back.material", "ARROW", "IRON_DOOR");
            if (spawnerMaterialsChanged) spawnersGui.save(new java.io.File(dataDirectory, "gui/spawners.yml"));

            boolean tierUpgradeButtonChanged = false;
            tierUpgradeButtonChanged |= migrateGuiMaterialFrom(upgradeGui, "close.material", "IRON_DOOR", "ARROW");
            if ("&c&lClose".equals(upgradeGui.getString("close.name", ""))) {
                upgradeGui.set("close.name", "&c&lBack to Main Shop");
                tierUpgradeButtonChanged = true;
            }
            if (upgradeGui.getStringList("close.lore").equals(List.of("&7Close this menu."))) {
                upgradeGui.set("close.lore", List.of("&7Return to the upgrades menu."));
                tierUpgradeButtonChanged = true;
            }
            if (tierUpgradeButtonChanged) upgradeGui.save(new java.io.File(dataDirectory, "gui/tier-upgrades.yml"));

            boolean upgradeMaterialsChanged = false;
            upgradeMaterialsChanged |= migrateGuiMaterial(upgradeCategoriesGui, "tier.material", "SPAWNER");
            upgradeMaterialsChanged |= migrateGuiMaterial(upgradeCategoriesGui, "interval.material", "RECOVERY_COMPASS");
            upgradeMaterialsChanged |= migrateGuiMaterial(upgradeCategoriesGui, "stack.material", "CHEST");
            upgradeMaterialsChanged |= migrateGuiMaterial(upgradeCategoriesGui, "back.material", "ARROW");
            upgradeMaterialsChanged |= migrateGuiSlot(upgradeCategoriesGui, "back.slot", 49, 53);
            if (upgradeMaterialsChanged) upgradeCategoriesGui.save(new java.io.File(dataDirectory, "gui/upgrades.yml"));

            boolean sellMaterialsChanged = false;
            sellMaterialsChanged |= migrateGuiMaterial(sellGui, "summary.material", "EMERALD");
            if (sellMaterialsChanged) sellGui.save(new java.io.File(dataDirectory, "gui/sell.yml"));

            boolean settingsMaterialsChanged = false;
            settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, "header.material", "BEACON");
            settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, "language.icon.material", "WRITABLE_BOOK");
            settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, "currency.icon.material", "EMERALD");
            settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, "notifications.icon.material", "REDSTONE_TORCH");
            settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, "compact.icon.material", "COMPARATOR");
            settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, "back.material", "IRON_DOOR");
            settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, "save.material", "NETHER_STAR");
            for (String section : List.of("language", "currency", "notifications", "compact")) {
                settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, section + ".previous.material", "ARROW");
                settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, section + ".next.material", "ARROW");
                settingsMaterialsChanged |= migrateGuiMaterial(settingsGui, section + ".value.material", "OAK_SIGN");
            }
            if (settingsMaterialsChanged) settingsGui.save(new java.io.File(dataDirectory, "gui/settings.yml"));

            // Upgrade legacy 27-slot settings/sell pages to the shared 54-slot framed layout.
            if (settingsGui.getInt("size", 27) == 27 || settingsGui.contains("silk-touch")) {
                settingsGui.set("size", 54);
                settingsGui.set("item-layout", List.of(
                        "0 0 0 0 0 0 0 0 0", "0 1 1 1 1 1 1 1 0",
                        "0 1 1 1 1 1 1 1 0", "0 1 1 1 1 1 1 1 0",
                        "0 1 1 1 1 1 1 1 0", "0 0 0 0 0 0 0 0 0"));
                settingsGui.set("header.slot", 4);
                settingsGui.set("header.material", "BEACON");
                settingsGui.set("header.name", "&e&lServer Settings");
                settingsGui.set("header.lore", List.of("&7Configure the global spawner settings."));
                settingsGui.set("language.slot", 20);
                settingsGui.set("language.name", "&b&lLanguage");
                settingsGui.set("language.lore", List.of("&7Current language: &f{value}", "&eClick to switch between EN and NL"));
                settingsGui.set("holograms.slot", 24);
                settingsGui.set("holograms.name", "&e&lSpawner Holograms");
                settingsGui.set("holograms.lore", List.of("&7Holograms: &f{value}", "&eClick to toggle"));
                settingsGui.set("back.slot", 48);
                settingsGui.set("back.material", "IRON_DOOR");
                settingsGui.set("back.name", "&e&lBack");
                settingsGui.set("back.lore", List.of("&7Return to the main menu."));
                settingsGui.set("save.slot", 50);
                settingsGui.set("save.material", "NETHER_STAR");
                settingsGui.set("save.name", "&a&lSave");
                settingsGui.set("save.lore", List.of("&7Return to the main menu."));
                settingsGui.set("silk-touch", null);
                settingsGui.set("title", "&8&lSettings");
                settingsGui.save(new java.io.File(dataDirectory, "gui/settings.yml"));
            }
            // Replace only the old shipped blank/legacy header name; preserve custom names.
            String settingsHeaderName = settingsGui.getString("header.name", "");
            if (settingsHeaderName == null || settingsHeaderName.isBlank()
                    || "&e&lServer Settings".equals(settingsHeaderName)) {
                settingsGui.set("header.name", "&f&lSettings");
                try { settingsGui.save(new java.io.File(dataDirectory, "gui/settings.yml")); }
                catch (IOException ex) { getLogger().warning("Could not update gui/settings.yml header name: " + ex.getMessage()); }
            }
            if (sellGui.getInt("size", 27) == 27) {
                sellGui.set("size", 54);
                sellGui.set("item-layout", List.of(
                        "0 0 0 0 0 0 0 0 0", "0 1 1 1 1 1 1 1 0",
                        "0 1 1 1 1 1 1 1 0", "0 1 1 1 1 1 1 1 0",
                        "0 1 1 1 1 1 1 1 0", "0 0 0 0 0 0 0 0 0"));
                sellGui.set("summary.slot", 22);
                sellGui.set("confirm.slot", 29);
                sellGui.set("cancel.slot", 33);
                sellGui.set("title", "<gradient:#02c529:#000000><bold>Sell Drops</bold></gradient>");
                sellGui.save(new java.io.File(dataDirectory, "gui/sell.yml"));
            }
            // Restore the original drops-selling page. The Sell GUI is for configured
            // inventory drops/items only; spawners are never sold from this screen.
            boolean dropsSellGuiChanged = false;
            if (sellGui.getString("title", "").toLowerCase(Locale.ROOT).contains("spawner sale")) {
                sellGui.set("title", "<gradient:#02c529:#000000><bold>Sell Drops</bold></gradient>");
                dropsSellGuiChanged = true;
            }
            String summaryName = sellGui.getString("summary.name", "");
            if (summaryName.toLowerCase(Locale.ROOT).contains("you receive")
                    || summaryName.toLowerCase(Locale.ROOT).contains("sale summary")) {
                sellGui.set("summary.material", "PAPER");
                sellGui.set("summary.name", "&e&lDrops ready to sell:");
                sellGui.set("summary.lore", List.of("&7Sellable items: &d{items}", "&a{price}", "&eSell your drops?") );
                dropsSellGuiChanged = true;
            }
            if (sellGui.getStringList("confirm.lore").stream().anyMatch(line -> line.toLowerCase(Locale.ROOT).contains("your own spawners"))) {
                sellGui.set("confirm.name", "&a&lConfirm Sale");
                sellGui.set("confirm.lore", List.of("&7Sell configured drops from your inventory.", "&eClick to confirm"));
                dropsSellGuiChanged = true;
            }
            if (dropsSellGuiChanged) {
                try { sellGui.save(new java.io.File(dataDirectory, "gui/sell.yml")); }
                catch (IOException ex) { getLogger().warning("Could not restore drops-based gui/sell.yml: " + ex.getMessage()); }
            }
            pluginConfig.set("sell.spawners-enabled", false);
            // Migrate only the known 26.3.2 shipped defaults to the 26.3.3 main-menu order.
            // Custom slot values that differ from those defaults are preserved.
            boolean shopSlotsChanged = false;
            shopSlotsChanged |= migrateGuiSlot(shopGui, "my-spawners.slot", 11, 13);
            shopSlotsChanged |= migrateGuiSlot(shopGui, "buy-spawner.slot", 15, 11);
            shopSlotsChanged |= migrateGuiSlot(shopGui, "spawn-interval-upgrades.slot", 13, 15);
            shopSlotsChanged |= migrateGuiSlot(shopGui, "close.slot", 33, 49);
            if (shopSlotsChanged) shopGui.save(new java.io.File(dataDirectory, "gui/shop.yml"));

            boolean detailSlotsChanged = false;
            detailSlotsChanged |= migrateGuiSlot(detailsGui, "info.slot", 13, 22);
            detailSlotsChanged |= migrateGuiSlot(detailsGui, "back.slot", 53, 33);
            if (detailSlotsChanged) detailsGui.save(new java.io.File(dataDirectory, "gui/spawner-details.yml"));

            // Migrate old two-option settings GUI to the four-row reference layout.
            if (!settingsGui.contains("currency.icon.slot") || !settingsGui.contains("notifications.icon.slot")
                    || !settingsGui.contains("compact.icon.slot")) {
                java.io.File settingsFile = new java.io.File(dataDirectory, "gui/settings.yml");
                try {
                    java.io.File defaultsFile = new java.io.File(dataDirectory, "gui/settings-defaults.yml");
                    if (defaultsFile.exists()) defaultsFile.delete();
                    copyBundledResource("gui/settings.yml", defaultsFile);
                    YamlConfiguration defaults = YamlConfiguration.loadConfiguration(defaultsFile);
                    for (String key : defaults.getKeys(true)) {
                        if (!defaults.isConfigurationSection(key)) settingsGui.set(key, defaults.get(key));
                    }
                    settingsGui.save(settingsFile);
                    defaultsFile.delete();
                } catch (IOException ex) {
                    getLogger().warning("Could not migrate gui/settings.yml: " + ex.getMessage());
                }
            }
            boolean settingsActionSlotsChanged = false;
            // Move the action buttons to the new symmetric positions. Support both the
            // 26.3.10 defaults and the immediately preceding legacy positions.
            settingsActionSlotsChanged |= migrateGuiSlot(settingsGui, "back.slot", 47, 50);
            settingsActionSlotsChanged |= migrateGuiSlot(settingsGui, "back.slot", 48, 50);
            settingsActionSlotsChanged |= migrateGuiSlot(settingsGui, "save.slot", 51, 48);
            settingsActionSlotsChanged |= migrateGuiSlot(settingsGui, "save.slot", 50, 48);
            boolean settingsAppearanceChanged = false;
            if ("&f&l{value}".equals(settingsGui.getString("language.value.name", ""))) {
                settingsGui.set("language.value.name", "&3&l{value}");
                settingsAppearanceChanged = true;
            }
            if (settingsGui.getStringList("currency.value.lore").contains("&7Display format only; does not convert balances.")) {
                settingsGui.set("currency.value.lore", List.of("&7Display format only, does not convert balances."));
                settingsAppearanceChanged = true;
            }
            if (settingsGui.getStringList("notifications.value.lore").contains("&7Notifications on or off")) {
                settingsGui.set("notifications.value.lore", List.of("&7Notifications &aon &7or &coff"));
                settingsAppearanceChanged = true;
            }
            if (settingsGui.getStringList("compact.value.lore").contains("&7Compact GUI on or off")) {
                settingsGui.set("compact.value.lore", List.of("&7Compact GUI &aon &7or &coff"));
                settingsAppearanceChanged = true;
            }
            if ("&c&lBack".equals(settingsGui.getString("back.name", ""))) {
                settingsGui.set("back.name", "&c&lBack to Main Shop");
                settingsAppearanceChanged = true;
            }
            if (settingsActionSlotsChanged || settingsAppearanceChanged) {
                try { settingsGui.save(new java.io.File(dataDirectory, "gui/settings.yml")); }
                catch (IOException ex) { getLogger().warning("Could not update Settings GUI defaults: " + ex.getMessage()); }
            }

            if (!detailsGui.isConfigurationSection("upgrade")) {
                detailsGui.set("upgrade.slot", 29);
                detailsGui.set("upgrade.material", "PAPER");
                detailsGui.set("upgrade.name", "&d&lUpgrade");
                detailsGui.set("upgrade.lore", List.of("&7Upgrade this spawner.", "&eClick to continue"));
            }
            if ("&b&l{type} Spawner".equals(detailsGui.getString("info.name", ""))) {
                detailsGui.set("info.name", "<gradient:#a5037f:#ffffff:#a5037f><bold>Iron Golem Spawner</bold></gradient>");
            }
            if ("&f&lBack".equals(detailsGui.getString("back.name", ""))) {
                detailsGui.set("back.name", "&c&lBack");
            }
            List<String> detailsLore = detailsGui.getStringList("info.lore");
            List<String> previousDetailsLore = List.of("&7Tier: &e{tier}", "&7Interval: &e{interval}", "&7Stacks: &f{count}", "&7Price: &6{price}");
            if (detailsLore.equals(previousDetailsLore)) {
                detailsGui.set("info.lore", List.of("&7Tier: &e{tier}", "&7Interval: &e{interval}", "&7Stacks: &5{count}", "&7Price: &c{price}"));
            }
            migrateGuiMaterial(detailsGui, "upgrade.material", "OBSERVER");
            migrateGuiMaterial(detailsGui, "back.material", "ARROW");
            detailsGui.save(new java.io.File(dataDirectory, "gui/spawner-details.yml"));

            // The Sell Drops page now uses one explicit confirm and cancel button.
            // Legacy hitbox layouts are migrated below; custom layouts remain untouched.
            boolean sellSlotsChanged = false;
            boolean sellTextChanged = false;
            if (!sellGui.contains("summary.tier-line-format")) {
                sellGui.set("summary.tier-line-format", "&7• &e{items}x &7- {tier} &7- &a{price}");
                sellTextChanged = true;
            }
            List<String> sellSummaryLore = sellGui.getStringList("summary.lore");
            List<String> updatedSellSummaryLore = sellSummaryLore.stream().map(line -> {
                if (line.equals("&7Sellable items: &d{items}")) return "&7Sellable drops: &d{items}";
                if (line.equals("&a{price}")) return "&7Total Price: &a{price}";
                return line;
            }).toList();
            if (!sellSummaryLore.equals(updatedSellSummaryLore)) {
                sellGui.set("summary.lore", updatedSellSummaryLore);
                sellTextChanged = true;
            }
            if (sellGui.getStringList("confirm.lore").stream().anyMatch(line -> line.toLowerCase(Locale.ROOT).contains("iron golem"))) {
                sellGui.set("confirm.lore", List.of("&7Sell configured drops from your inventory.", "&eClick to confirm"));
                sellTextChanged = true;
            }
            boolean sellHitboxesChanged = false;
            // Remove the retired Sell Drops bitmap-font title from existing configurations.
            String configuredSellTitle = sellGui.getString("title", "");
            if (configuredSellTitle.contains("<font:bimmalord:sell_drops>")) {
                sellGui.set("title", "<gradient:#02c529:#000000><bold>Sell Drops</bold></gradient>");
                sellHitboxesChanged = true;
            }
            List<Integer> previousConfirmHitboxes = List.of(36, 37, 38, 39, 45, 46, 47, 48);
            List<Integer> previousCancelHitboxes = List.of(40, 41, 42, 43, 49, 50, 51, 52);
            List<Integer> expectedConfirmHitboxes = List.of(29);
            List<Integer> expectedCancelHitboxes = List.of(33);
            List<Integer> currentConfirmHitboxes = sellGui.getIntegerList("confirm.slots");
            List<Integer> currentCancelHitboxes = sellGui.getIntegerList("cancel.slots");
            if (currentConfirmHitboxes.isEmpty()
                    || currentConfirmHitboxes.equals(previousConfirmHitboxes)
                    || currentConfirmHitboxes.equals(List.of(45, 46, 47, 48))
                    || currentConfirmHitboxes.equals(List.of(29, 30, 31, 32))) {
                sellGui.set("confirm.slots", expectedConfirmHitboxes);
                sellGui.set("confirm.slot", 29);
                sellGui.set("confirm.material", "LIME_STAINED_GLASS_PANE");
                sellHitboxesChanged = true;
            }
            if (currentCancelHitboxes.isEmpty()
                    || currentCancelHitboxes.equals(previousCancelHitboxes)
                    || currentCancelHitboxes.equals(List.of(50, 51, 52, 53))
                    || currentCancelHitboxes.equals(List.of(33, 34, 35, 36))
                    || currentCancelHitboxes.equals(List.of(51))) {
                sellGui.set("cancel.slots", expectedCancelHitboxes);
                sellGui.set("cancel.slot", 33);
                sellGui.set("cancel.material", "RED_STAINED_GLASS_PANE");
                sellHitboxesChanged = true;
            }
            if (migrateGuiSlot(sellGui, "cancel.slot", 51, 33)) sellHitboxesChanged = true;
            if (migrateGuiMaterial(sellGui, "confirm.material", "LIME_STAINED_GLASS_PANE")) sellHitboxesChanged = true;
            if (migrateGuiMaterial(sellGui, "cancel.material", "RED_STAINED_GLASS_PANE")) sellHitboxesChanged = true;
            // The sell menu now shows the complete tier breakdown in the summary item.
            // Remove the obsolete display.slots setting from existing configurations.
            if (sellGui.contains("display")) {
                sellGui.set("display", null);
                sellHitboxesChanged = true;
            }
            if (sellSlotsChanged || sellTextChanged || sellHitboxesChanged) sellGui.save(new java.io.File(dataDirectory, "gui/sell.yml"));

            // Remove legacy GUI image/model/layout settings from existing server configs.
            // Functional menu slots, labels, lore and click handling are deliberately kept.
            cleanupLegacyGuiAppearance();

            // Keep the main upgrade-category buttons balanced on one centered row.
            boolean upgradeCategoryGuiChanged = false;
            upgradeCategoryGuiChanged |= migrateGuiSlot(upgradeCategoriesGui, "interval.slot", 29, 22);
            upgradeCategoryGuiChanged |= migrateGuiSlot(upgradeCategoriesGui, "stack.slot", 38, 24);
            if (upgradeCategoryGuiChanged) {
                try { upgradeCategoriesGui.save(new java.io.File(dataDirectory, "gui/upgrades.yml")); }
                catch (IOException ex) { getLogger().warning("Could not update gui/upgrades.yml: " + ex.getMessage()); }
            }

            // Bring the interval menu's tier page and return controls in line with the
            // common gold-frame GUI style, without overwriting custom titles or models.
            boolean intervalGuiChanged = false;
            for (String page : List.of("tiers-page", "stacks-page", "levels-page")) {
                intervalGuiChanged |= migrateGuiSlot(intervalGui, page + ".back.slot", 49, 53);
                intervalGuiChanged |= migrateGuiMaterial(intervalGui, page + ".back.material", "ARROW");
            }
            intervalGuiChanged |= migrateGuiMaterial(intervalGui, "levels-page.next-item.material", "LIME_DYE");
            for (String page : List.of("stacks-page")) {
                String intervalLorePath = page + ".spawner-item.lore";
                List<String> pageLore = intervalGui.getStringList(intervalLorePath);
                List<String> recoloredLore = pageLore.stream().map(line -> line.equals("&7Spawn Interval Level: &c{current-interval}&8/&a{max-interval}")
                        ? "&7Spawn Interval Level: &a{current-interval}&8/&e{max-interval}" : line).toList();
                if (!pageLore.equals(recoloredLore)) { intervalGui.set(intervalLorePath, recoloredLore); intervalGuiChanged = true; }
            }
            String oldIntervalTitle = intervalGui.getString("tiers-page.title", "");
            if (oldIntervalTitle.contains("#0b4c54") || oldIntervalTitle.contains("SPAWNINTERVAL TIERS")) {
                intervalGui.set("tiers-page.title", "<gradient:#5e00a3:#bb03bb:#5e00a3:#1f820c:#bfd438:#1f820c><bold>Upgrade Spawn Interval</bold></gradient>");
                intervalGuiChanged = true;
            }
            List<String> tierBackLore = intervalGui.getStringList("tiers-page.back.lore");
            if (tierBackLore.stream().anyMatch(line -> line.equalsIgnoreCase("&7Return to the main shop."))) {
                intervalGui.set("tiers-page.back.lore", List.of("&7Return to the upgrades menu."));
                intervalGuiChanged = true;
            }
            if (intervalGuiChanged) {
                try { intervalGui.save(new java.io.File(dataDirectory, "gui/interval-upgrades.yml")); }
                catch (IOException ex) { getLogger().warning("Could not update gui/interval-upgrades.yml: " + ex.getMessage()); }
            }

        } catch (IOException | IllegalArgumentException ex) {
            getLogger().severe("Could not load language/GUI/drop files: " + ex.getMessage());
        }
    }

    private void cleanupLegacyGuiAppearance() {
        cleanupLegacyGuiAppearance(shopGui, "gui/shop.yml");
        cleanupLegacyGuiAppearance(upgradeCategoriesGui, "gui/upgrades.yml");
        cleanupLegacyGuiAppearance(upgradeGui, "gui/tier-upgrades.yml");
        cleanupLegacyGuiAppearance(spawnersGui, "gui/spawners.yml");
        cleanupLegacyGuiAppearance(detailsGui, "gui/spawner-details.yml");
        cleanupLegacyGuiAppearance(spawnerTypesGui, "gui/spawner-types.yml");
        cleanupLegacyGuiAppearance(intervalGui, "gui/interval-upgrades.yml");
        cleanupLegacyGuiAppearance(sellGui, "gui/sell.yml");
        cleanupLegacyGuiAppearance(settingsGui, "gui/settings.yml");
    }

    private void cleanupLegacyGuiAppearance(YamlConfiguration gui, String relativePath) {
        if (gui == null) return;
        boolean changed = false;
        for (String key : new ArrayList<>(gui.getKeys(true))) {
            String lower = key.toLowerCase(Locale.ROOT);
            if (lower.equals("model") || lower.endsWith(".model")
                    || lower.equals("fill-item") || lower.startsWith("fill-item.")
                    || lower.equals("content-item") || lower.startsWith("content-item.")
                    || lower.equals("item-layout") || lower.endsWith(".item-layout")) {
                gui.set(key, null);
                changed = true;
                continue;
            }
            if (gui.isConfigurationSection(key)) continue;
            Object value = gui.get(key);
            if (value instanceof String text) {
                String cleaned = text.replace("\uE000", "").replace("\uE001", "");
                if (!cleaned.equals(text)) { gui.set(key, cleaned); changed = true; }
            } else if (value instanceof List<?> values) {
                List<Object> cleaned = new ArrayList<>(values.size());
                boolean listChanged = false;
                for (Object entry : values) {
                    if (entry instanceof String text) {
                        String cleanedText = text.replace("\uE000", "").replace("\uE001", "");
                        cleaned.add(cleanedText);
                        listChanged |= !cleanedText.equals(text);
                    } else cleaned.add(entry);
                }
                if (listChanged) { gui.set(key, cleaned); changed = true; }
            }
        }
        if (changed) {
            try {
                gui.save(new java.io.File(dataDirectory, relativePath));
                getLogger().info("Removed legacy GUI image settings from " + relativePath + ".");
            } catch (IOException ex) {
                getLogger().warning("Could not clean legacy GUI settings in " + relativePath + ": " + ex.getMessage());
            }
        }
    }

    private void migrateLanguageDefaults(String language) {
        java.io.File languageFileOnDisk = new java.io.File(dataDirectory, "languages/" + language + ".yml");
        java.io.File defaultsFile = new java.io.File(dataDirectory, "languages/" + language + "-defaults.yml");
        try {
            if (defaultsFile.exists()) defaultsFile.delete();
            copyBundledResource("languages/" + language + ".yml", defaultsFile);
            if (!defaultsFile.exists() || !languageFileOnDisk.exists()) return;
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(defaultsFile);
            YamlConfiguration current = YamlConfiguration.loadConfiguration(languageFileOnDisk);
            boolean changed = false;
            if (!current.contains("prefix") && defaults.contains("prefix")) {
                current.set("prefix", defaults.get("prefix"));
                changed = true;
            }
            if (defaults.isConfigurationSection("messages")) {
                for (String key : defaults.getConfigurationSection("messages").getKeys(false)) {
                    String path = "messages." + key;
                    if (!current.contains(path)) {
                        current.set(path, defaults.get(path));
                        changed = true;
                    }
                }
            }
            // Older installations may already have a language file from before
            // Fire Opal was added. Add missing tier labels/display formats, including
            // tier 6's gradient, without overwriting any server-owner customizations.
            for (String section : List.of("tiers", "tier-display", "labels")) {
                if (!defaults.isConfigurationSection(section)) continue;
                for (String key : defaults.getConfigurationSection(section).getKeys(false)) {
                    String path = section + "." + key;
                    if (!current.contains(path)) {
                        current.set(path, defaults.get(path));
                        changed = true;
                    }
                }
            }
            if (changed) {
                current.save(languageFileOnDisk);
                getLogger().info("Added missing default message keys to languages/" + language + ".yml.");
            }
        } catch (IOException ex) {
            getLogger().warning("Could not migrate missing language keys in " + language + ".yml: " + ex.getMessage());
        } finally {
            if (defaultsFile.exists()) defaultsFile.delete();
        }
    }

    private boolean migrateGuiSlot(YamlConfiguration gui, String path, int oldDefault, int newDefault) {
        if (gui.getInt(path, oldDefault) != oldDefault) return false;
        gui.set(path, newDefault);
        return true;
    }

    private boolean migrateGuiMaterial(YamlConfiguration gui, String path, String newMaterial) {
        if (!"PAPER".equalsIgnoreCase(gui.getString(path, ""))) return false;
        gui.set(path, newMaterial);
        return true;
    }

    private boolean migrateGuiMaterialFrom(YamlConfiguration gui, String path, String oldMaterial, String newMaterial) {
        if (!oldMaterial.equalsIgnoreCase(gui.getString(path, ""))) return false;
        gui.set(path, newMaterial);
        return true;
    }

    private boolean isGuiSectionContentSlot(YamlConfiguration source, String section, int slot) {
        List<String> rows = source.getStringList(section + ".item-layout");
        if (rows.isEmpty()) return true;
        int row = slot / 9;
        int col = slot % 9;
        if (row >= rows.size()) return false;
        String line = rows.get(row).replace(" ", "");
        return col < line.length() && line.charAt(col) == '1';
    }

    private void refreshAllHolograms() {
        for (World world : Bukkit.getWorlds()) for (Chunk chunk : world.getLoadedChunks()) {
            for (BlockState state : chunk.getTileEntities()) {
                if (!(state instanceof CreatureSpawner spawner)) continue;
                if (getBlockOwner(spawner) != null) {
                    ensureSpawnerTracked(spawner.getBlock(), spawner);
                    refreshHologram(spawner.getBlock(), getBlockCount(spawner));
                } else {
                    // Remove labels accidentally created on vanilla/natural spawners by older versions.
                    removeHologram(spawner.getBlock());
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUpgradeMenuDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof UpgradeMenuHolder || holder instanceof MainMenuHolder || holder instanceof SpawnerListHolder || holder instanceof SpawnerTypesHolder || holder instanceof IntervalTierHolder || holder instanceof IntervalSpawnerHolder || holder instanceof IntervalLevelHolder || holder instanceof SellMenuHolder || holder instanceof SettingsMenuHolder || holder instanceof UpgradeCategoryHolder || holder instanceof SpawnerDetailsHolder) {
            event.setCancelled(true);
        }
    }

    private String selectedDisplayCurrency() {
        String selectedCurrency = pluginConfig == null ? "USD" : pluginConfig.getString("settings.currency", "USD");
        if (selectedCurrency == null || selectedCurrency.isBlank()) selectedCurrency = "USD";
        selectedCurrency = selectedCurrency.trim().toUpperCase(Locale.ROOT);
        return SETTINGS_CURRENCIES.contains(selectedCurrency) ? selectedCurrency : "USD";
    }

    private String currencySymbol() {
        String selectedCurrency = selectedDisplayCurrency();
        String symbol = languageFile == null ? null : languageFile.getString("currency-symbols." + selectedCurrency);
        if (symbol == null || symbol.isBlank()) {
            symbol = switch (selectedCurrency) {
                case "EUR" -> "€"; case "GBP" -> "£"; case "CAD" -> "CA$";
                case "AUD" -> "A$"; case "JPY" -> "¥"; default -> "$";
            };
        }
        return symbol;
    }

    private String formatEconomyNumber(double amount) {
        String selectedCurrency = selectedDisplayCurrency();
        String numberPattern = languageFile == null ? "#,##0.00"
                : languageFile.getString("currency-formats.number-by-currency."
                        + selectedCurrency);
        if (numberPattern == null || numberPattern.isBlank()) {
            numberPattern = languageFile == null ? "#,##0.00"
                    : languageFile.getString("currency-formats.number", "#,##0.00");
        }
        try {
            return new java.text.DecimalFormat(numberPattern,
                    java.text.DecimalFormatSymbols.getInstance(Locale.US)).format(amount);
        } catch (IllegalArgumentException ex) {
            getLogger().warning("Invalid currency number format in language file; using #,##0.00.");
            return new java.text.DecimalFormat("#,##0.00",
                    java.text.DecimalFormatSymbols.getInstance(Locale.US)).format(amount);
        }
    }

    private String formatEconomy(double amount) {
        if (economy == null) return "N/A";
        String displayPattern = languageFile == null ? "{symbol}{amount}"
                : languageFile.getString("currency-formats.display", "{symbol}{amount}");
        return displayPattern.replace("{symbol}", currencySymbol())
                .replace("{amount}", formatEconomyNumber(amount));
    }

    private int saleTier(String priceKey) {
        if (priceKey == null) return -1;
        int vanillaTier = switch (priceKey.toUpperCase(Locale.ROOT)) {
            case "COAL" -> 0;
            case "COPPER_INGOT" -> 1;
            case "IRON_INGOT" -> 2;
            case "GOLD_INGOT" -> 3;
            case "DIAMOND" -> 4;
            case "EMERALD" -> 5;
            case "FIRE_OPAL_GEM", "FIRE_OPAL_BLOCK" -> 6;
            default -> -1;
        };
        if (vanillaTier >= 0 || ironGolemDrops == null) return vanillaTier;

        // Custom sale items are assigned to a tier when their provider and item-id
        // match the configured drop for that tier.
        for (int tier = 0; tier <= 6; tier++) {
            String path = "drops.tier-" + tier;
            String provider = ironGolemDrops.getString(path + ".provider", tier == 6 ? "BUILTIN" : "VANILLA");
            String itemId = ironGolemDrops.getString(path + ".item-id", "");
            String configuredKey = switch (provider == null ? "" : provider.toUpperCase(Locale.ROOT)) {
                case "NEXO" -> "NEXO:" + itemId;
                case "ITEMSADDER", "ITEMS_ADDER" -> "ITEMSADDER:" + itemId;
                case "BUILTIN", "INTERNAL" -> builtInFireOpalPriceKey(
                        ironGolemDrops.getString(path + ".item-id", "fireopal_gem"));
                default -> "";
            };
            if (!configuredKey.isBlank() && configuredKey.equalsIgnoreCase(priceKey)) return tier;
        }
        return -1;
    }

    private boolean setupEconomy() {
        String selectedProvider = pluginConfig.getString("economy-provider", "VAULT");
        try {
            economy = EconomyBridge.create(this, selectedProvider, dataDirectory);
            getLogger().info("Economy provider initialized: " + economy.getConfiguredProvider());
            return true;
        } catch (RuntimeException ex) {
            economy = null;
            getLogger().severe("Could not initialize economy-provider '" + selectedProvider + "': " + ex.getMessage());
            return false;
        }
    }

    /** Vault Chat is optional; support both Vault API method signatures without a hard dependency. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private String getVaultChatValue(Player player, String methodName) {
        org.bukkit.plugin.Plugin vaultPlugin = getServer().getPluginManager().getPlugin("Vault");
        if (vaultPlugin != null) {
            try {
                Class<?> chatApi = Class.forName("net.milkbowl.vault.chat.Chat", false, vaultPlugin.getClass().getClassLoader());
                RegisteredServiceProvider<?> registration = getServer().getServicesManager().getRegistration((Class) chatApi);
                if (registration != null && registration.getProvider() != null) {
                    Object provider = registration.getProvider();
                    String value = invokeChatPrefixMethod(chatApi, provider, methodName, player);
                    if (value != null && !value.isBlank()) return value;
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Continue to PlaceholderAPI. Some Vault-compatible chat providers expose
                // only the world-aware method or a provider-specific implementation.
            }
        }
        return getPlaceholderChatValue(player, methodName);
    }

    private String invokeChatPrefixMethod(Class<?> chatApi, Object provider, String methodName, Player player) {
        for (Class<?> type : List.of(chatApi, provider.getClass())) {
            try {
                java.lang.reflect.Method method = type.getMethod(methodName, org.bukkit.OfflinePlayer.class);
                Object value = method.invoke(provider, player);
                if (value != null && !String.valueOf(value).isBlank()) return String.valueOf(value);
            } catch (ReflectiveOperationException ignored) { }
            try {
                java.lang.reflect.Method method = type.getMethod(methodName, String.class, org.bukkit.OfflinePlayer.class);
                Object value = method.invoke(provider, player.getWorld().getName(), player);
                if (value != null && !String.valueOf(value).isBlank()) return String.valueOf(value);
            } catch (ReflectiveOperationException ignored) { }
        }
        return "";
    }

    /** Optional PlaceholderAPI fallback for Vault and LuckPerms prefix/suffix expansions. */
    private String getPlaceholderChatValue(Player player, String methodName) {
        org.bukkit.plugin.Plugin placeholderPlugin = getServer().getPluginManager().getPlugin("PlaceholderAPI");
        if (placeholderPlugin == null || !placeholderPlugin.isEnabled()) return "";
        String[] placeholders = methodName.toLowerCase(Locale.ROOT).contains("prefix")
                ? new String[] {"%vault_prefix%", "%luckperms_prefix%"}
                : new String[] {"%vault_suffix%", "%luckperms_suffix%"};
        try {
            Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI", false, placeholderPlugin.getClass().getClassLoader());
            java.lang.reflect.Method expand = api.getMethod("setPlaceholders", org.bukkit.OfflinePlayer.class, String.class);
            for (String placeholder : placeholders) {
                Object expanded = expand.invoke(null, player, placeholder);
                if (expanded != null) {
                    String value = String.valueOf(expanded);
                    if (!value.isBlank() && !value.equals(placeholder)) return value;
                }
            }
        } catch (ReflectiveOperationException | LinkageError ignored) { }
        return "";
    }

    private UUID getBlockOwner(CreatureSpawner spawner) {
        String value = spawner.getPersistentDataContainer().get(blockOwnerKey, PersistentDataType.STRING);
        if (value == null) return null;
        try { return UUID.fromString(value); } catch (IllegalArgumentException ignored) { return null; }
    }

    private void setBlockOwner(Block block, UUID owner) {
        BlockState state = block.getState();
        if (!(state instanceof CreatureSpawner spawner)) return;
        spawner.getPersistentDataContainer().set(blockOwnerKey, PersistentDataType.STRING, owner.toString());
        spawner.update(true, false);
        trackSpawner(block);
    }

    private final class IntervalTierHolder implements InventoryHolder {
        private Inventory inventory; private final Map<Integer,Integer> slotToTier = new HashMap<>();
        @Override public Inventory getInventory() { return inventory; }
    }
    private final class IntervalSpawnerHolder implements InventoryHolder {
        private final int tier; private Inventory inventory; private final Map<Integer,Location> slotToLocation = new HashMap<>();
        private IntervalSpawnerHolder(int tier) { this.tier = tier; }
        @Override public Inventory getInventory() { return inventory; }
    }
    private final class IntervalLevelHolder implements InventoryHolder {
        private final Location location; private final int tier; private Inventory inventory;
        private IntervalLevelHolder(Location location, int tier) { this.location = location.clone(); this.tier = tier; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private final class SellMenuHolder implements InventoryHolder { private Inventory inventory; @Override public Inventory getInventory() { return inventory; } }
    private final class UpgradeCategoryHolder implements InventoryHolder { private Inventory inventory; @Override public Inventory getInventory() { return inventory; } }
    private final class SettingsMenuHolder implements InventoryHolder {
        private Inventory inventory;
        private String language;
        private String currency;
        private boolean notifications;
        private boolean compactGui;
        @Override public Inventory getInventory() { return inventory; }
    }

    private final class MainMenuHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }
    private final class SpawnerListHolder implements InventoryHolder {
        private Inventory inventory;
        private final Map<Integer, Location> slotToLocation = new HashMap<>();
        @Override public Inventory getInventory() { return inventory; }
    }
    private final class SpawnerTypesHolder implements InventoryHolder {
        private Inventory inventory;
        private final Map<Integer, EntityType> slotToType = new HashMap<>();
        @Override public Inventory getInventory() { return inventory; }
    }
    private final class SpawnerDetailsHolder implements InventoryHolder {
        private final Location location;
        private final UUID owner;
        private Inventory inventory;
        private SpawnerDetailsHolder(Location location, UUID owner) { this.location = location.clone(); this.owner = owner; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private final class UpgradeMenuHolder implements InventoryHolder {
        private final Location location;
        private final UUID owner;
        private final Map<Integer, Integer> slotToTier = new HashMap<>();
        private Inventory inventory;
        private UpgradeMenuHolder(Location location, UUID owner) { this.location = location.clone(); this.owner = owner; }
        @Override public Inventory getInventory() { return inventory; }
    }

    /**
     * Ticks loaded, owned Iron Golem spawners using a plugin-managed timer.
     * Vanilla spawner clearance, water, light and player-distance checks are not used.
     */
    private void tickManagedSpawners() {
        long now = System.currentTimeMillis();
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                for (BlockState tile : chunk.getTileEntities()) {
                    if (!(tile instanceof CreatureSpawner spawner)
                            || spawner.getSpawnedType() != EntityType.IRON_GOLEM
                            || getBlockOwner(spawner) == null) continue;

                    Block block = spawner.getBlock();
                    String key = world.getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();

                    // Keep the classic 16-block activation radius: without a nearby player,
                    // the spawner is inactive and its countdown is paused/reset.
                    boolean playerNearby = world.getPlayers().stream()
                            .anyMatch(player -> player.getLocation().distanceSquared(block.getLocation().add(0.5, 0.5, 0.5)) <= 256.0);
                    if (!playerNearby) {
                        nextManagedSpawnAt.remove(key);
                        continue;
                    }

                    long next = nextManagedSpawnAt.computeIfAbsent(key, ignored -> now + getRandomSpawnDelayMillis(spawner));
                    if (now < next) continue;

                    Location spawnLocation = findGolemSpawnLocation(block);
                    // Retry soon if every nearby position is physically occupied.
                    if (spawnLocation == null) {
                        nextManagedSpawnAt.put(key, now + 1000L);
                        continue;
                    }

                    nextManagedSpawnAt.put(key, now + getRandomSpawnDelayMillis(spawner));
                    SpawnerData spawnData = createSpawnerSnapshot(block, spawner);
                    if (spawnData == null) continue;
                    SpawnerSpawnEvent spawnEvent = new SpawnerSpawnEvent(spawnData, spawnLocation);
                    fireSpawnerEvent(spawnEvent);
                    if (spawnEvent.isCancelled()) continue;
                    // Carry the exact source-spawner metadata into the spawn event. This prevents
                    // nearby or third-party CUSTOM spawns from being mistaken for our managed golems.
                    world.spawn(spawnEvent.getSpawnLocation(), IronGolem.class, CreatureSpawnEvent.SpawnReason.CUSTOM, true, golem -> {
                        PersistentDataContainer spawnDataContainer = golem.getPersistentDataContainer();
                        spawnDataContainer.set(managedSpawnKey, PersistentDataType.BYTE, (byte) 1);
                        spawnDataContainer.set(managedSpawnTierKey, PersistentDataType.INTEGER, spawnData.tier());
                        spawnDataContainer.set(managedSpawnCountKey, PersistentDataType.INTEGER, spawnData.stackSize());
                    });
                }
            }
        }
    }

    private long getRandomSpawnDelayMillis(CreatureSpawner spawner) {
        int tier = Math.max(0, Math.min(6, getBlockTier(spawner, 0)));
        int level = getBlockIntervalLevel(spawner);
        String base = "tiers.tier-" + tier + ".upgrades.level-" + level;
        double minSeconds = spawnIntervalUpgrades.getDouble(base + ".min-seconds", Math.max(5, 10 - level));
        double maxSeconds = spawnIntervalUpgrades.getDouble(base + ".max-seconds", Math.max(minSeconds, 40 - (4 * level)));
        if (!Double.isFinite(minSeconds) || minSeconds <= 0) minSeconds = 10;
        if (!Double.isFinite(maxSeconds) || maxSeconds < minSeconds) maxSeconds = minSeconds;
        long minTicks = Math.max(1L, Math.round(minSeconds * 20.0));
        long maxTicks = Math.max(minTicks, Math.round(maxSeconds * 20.0));
        return ThreadLocalRandom.current().nextLong(minTicks, maxTicks + 1L) * 50L;
    }

    /** Finds a two-block-wide, three-block-tall location; water is deliberately allowed. */
    private Location findGolemSpawnLocation(Block spawner) {
        World world = spawner.getWorld();
        List<int[]> offsets = new ArrayList<>();
        for (int dy = 1; dy <= 3; dy++) {
            for (int radius = 0; radius <= 3; radius++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) == radius) offsets.add(new int[]{dx, dy, dz});
                    }
                }
            }
        }
        for (int[] offset : offsets) {
            int x = spawner.getX() + offset[0];
            int y = spawner.getY() + offset[1];
            int z = spawner.getZ() + offset[2];
            Block feet = world.getBlockAt(x, y, z);
            Block body = world.getBlockAt(x, y + 1, z);
            Block head = world.getBlockAt(x, y + 2, z);
            // Liquids are accepted; solid collision blocks are not. No floor is required.
            if (isGolemSpaceClear(feet) && isGolemSpaceClear(body) && isGolemSpaceClear(head)) {
                return new Location(world, x + 0.5, y, z + 0.5);
            }
        }
        return null;
    }

    private boolean isGolemSpaceClear(Block block) {
        return block.isPassable() || block.isLiquid();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpawnerMobSpawn(CreatureSpawnEvent event) {
        if (event.getEntity().getType() != EntityType.IRON_GOLEM) return;

        // Vanilla spawner spawning is replaced only for nearby plugin-managed spawners.
        if (event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER) {
            if (findNearestManagedSpawner(event.getLocation(), EntityType.IRON_GOLEM) != null) {
                event.setCancelled(true);
            }
            return;
        }

        // Do not claim arbitrary CUSTOM spawns from other plugins. Only the timer above
        // writes this one-time marker and the exact tier/stack size of its source spawner.
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM) return;
        Entity entity = event.getEntity();
        PersistentDataContainer spawnDataContainer = entity.getPersistentDataContainer();
        if (!spawnDataContainer.has(managedSpawnKey, PersistentDataType.BYTE)) return;

        Integer sourceTier = spawnDataContainer.get(managedSpawnTierKey, PersistentDataType.INTEGER);
        Integer sourceCount = spawnDataContainer.get(managedSpawnCountKey, PersistentDataType.INTEGER);
        spawnDataContainer.remove(managedSpawnKey);
        spawnDataContainer.remove(managedSpawnTierKey);
        spawnDataContainer.remove(managedSpawnCountKey);

        // Preserve -1 as the explicit unupgraded state. Clamping to 0 here
        // incorrectly turned unupgraded spawners into Coal-tier golems.
        int managedTier = sourceTier == null ? -1 : Math.max(-1, Math.min(6, sourceTier));
        int unitsToAdd = sourceCount == null ? 1 : Math.max(1, Math.min(getMaxStack(), sourceCount));
        entity.addScoreboardTag(GOLEM_TAG);
        entity.addScoreboardTag(TIER_TAG_PREFIX + managedTier);

        // Fill nearby stacks of the same upgrade tier before keeping this spawn as a new stack.
        List<Entity> nearbyStacks = new ArrayList<>(entity.getWorld().getNearbyEntities(entity.getLocation(), 8, 8, 8,
                nearby -> nearby != entity && nearby.getType() == EntityType.IRON_GOLEM
                        && nearby.getScoreboardTags().contains(GOLEM_TAG)
                        && nearby.getScoreboardTags().contains(TIER_TAG_PREFIX + managedTier)));
        nearbyStacks.sort(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(entity.getLocation())));
        int maxMobStack = getMaxGolemStack();
        for (Entity existing : nearbyStacks) {
            int current = getGolemStackCount(existing);
            int moved = Math.min(maxMobStack - current, unitsToAdd);
            if (moved <= 0) continue;
            setGolemStackCount(existing, current + moved, managedTier);
            unitsToAdd -= moved;
            if (unitsToAdd == 0) {
                event.setCancelled(true);
                return;
            }
        }

        if (unitsToAdd > 0) setGolemStackCount(entity, Math.min(maxMobStack, unitsToAdd), managedTier);
    }

    private int getMaxGolemStack() {
        return Math.max(1, pluginConfig.getInt("max-iron-golem-stack", 250));
    }

    private int getGolemStackCount(Entity entity) {
        Integer count = entity.getPersistentDataContainer().get(golemStackCountKey, PersistentDataType.INTEGER);
        return count == null ? 1 : Math.max(1, Math.min(getMaxGolemStack(), count));
    }

    private void setGolemStackCount(Entity entity, int count, int tier) {
        int safeCount = Math.max(1, Math.min(getMaxGolemStack(), count));
        entity.getPersistentDataContainer().set(golemStackCountKey, PersistentDataType.INTEGER, safeCount);
        Component name = tier < 0
                ? unupgradedIronGolemMobNameMessage()
                : ironGolemMobNameMessage(tier);
        if (safeCount > 1) name = Component.text(safeCount + "x ", NamedTextColor.WHITE).append(name);
        setEntityCustomName(entity, name, tier);
        entity.setCustomNameVisible(true);
    }

    /**
     * Set spawned-mob names with Adventure components whenever the server supports
     * Paper's component API. Serializing two RGB gradients to the legacy String API
     * expands each glyph into many formatting characters; the vanilla entity-name
     * limit can then cut tier 6 off after "Fire". On Spigot, keep the full Fire Opal
     * gradient and shorten only the mob-name gradient if the legacy value exceeds
     * the entity-name limit.
     */
    private void setEntityCustomName(Entity entity, Component name, int tier) {
        try {
            Method componentName = entity.getClass().getMethod("customName", Component.class);
            componentName.invoke(entity, name);
            return;
        } catch (ReflectiveOperationException | SecurityException ignored) {
            // Spigot does not expose Paper's Adventure-component name setter.
        }

        String legacyName = legacy(name);
        if (legacyName.length() > 256 && tier >= 0) {
            // The Fire Opal suffix itself uses a long RGB gradient. Keep that exact
            // configured suffix, but use one matching light-purple color for the
            // mob label so the entire tier name fits the legacy entity-name limit.
            Component compactMobName = Component.text(
                    localized("golem-name", "Iron Golem"), NamedTextColor.LIGHT_PURPLE)
                    .decoration(TextDecoration.BOLD, TextDecoration.State.TRUE);
            Component compactName = compactMobName.append(Component.text(" "))
                    .append(tierDisplaySuffixComponent(tier));
            legacyName = legacy(compactName);
        }
        entity.setCustomName(legacyName);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawnerGolemDeath(EntityDeathEvent event) {
        Entity entity = event.getEntity();
        if (entity.getType() != EntityType.IRON_GOLEM || !entity.getScoreboardTags().contains(GOLEM_TAG)) return;

        int tier = -1;
        for (String tag : entity.getScoreboardTags()) {
            if (tag.startsWith(TIER_TAG_PREFIX)) {
                try { tier = Math.max(-1, Math.min(6, Integer.parseInt(tag.substring(TIER_TAG_PREFIX.length())))); }
                catch (NumberFormatException ignored) { tier = -1; }
                break;
            }
        }

        // Cancel vanilla iron-ingot/poppy drops only for golems created by managed spawners.
        event.getDrops().clear();
        event.setDroppedExp(0);
        if (tier < 0) return;
        int mobStackCount = getGolemStackCount(entity);
        ItemStack configuredDrop = createConfiguredTierDrop(tier);
        if (configuredDrop != null) {
            int total = (int) Math.min(Integer.MAX_VALUE, (long) configuredDrop.getAmount() * mobStackCount);
            Location dropLocation = entity.getLocation().clone();
            final int dropTier = tier;
            // Spawn one managed ground item after the death event has completed.
            // Unlike normal inventory stacks, the ground entity deliberately keeps
            // the full amount (e.g. 192) instead of splitting it into 64s.
            Bukkit.getScheduler().runTaskLater(this,
                    () -> spawnOrMergeGolemDrop(dropLocation, configuredDrop, total, dropTier), 1L);
        }
    }

    private void spawnOrMergeGolemDrop(Location location, ItemStack configuredDrop, int amount, int tier) {
        if (location.getWorld() == null || amount <= 0 || !location.getChunk().isLoaded()) return;

        Item target = location.getWorld().getNearbyEntities(location, 1.5, 1.5, 1.5,
                nearby -> nearby instanceof Item item
                        && item.getPersistentDataContainer().has(golemDropKey, PersistentDataType.BYTE)
                        && item.getItemStack().isSimilar(configuredDrop))
                .stream().map(nearby -> (Item) nearby)
                .min(Comparator.comparingDouble(item -> item.getLocation().distanceSquared(location)))
                .orElse(null);

        if (target == null) {
            ItemStack groundStack = configuredDrop.clone();
            groundStack.setAmount(amount);
            target = location.getWorld().dropItemNaturally(location, groundStack);
            target.getPersistentDataContainer().set(golemDropKey, PersistentDataType.BYTE, (byte) 1);
            target.setCustomName(legacy(Component.text(amount + "x ", NamedTextColor.WHITE).append(tierNameComponent(tier))));
            target.setCustomNameVisible(true);
            return;
        }

        ItemStack existing = target.getItemStack();
        long combined = (long) existing.getAmount() + amount;
        existing.setAmount((int) Math.min(Integer.MAX_VALUE, combined));
        target.setItemStack(existing);
        target.setCustomName(legacy(Component.text(combined + "x ", NamedTextColor.WHITE).append(tierNameComponent(tier))));
        target.setCustomNameVisible(true);
    }

    private ItemStack createConfiguredTierDrop(int tier) {
        String path = "drops.tier-" + tier;
        String provider = ironGolemDrops.getString(path + ".provider", tier == 6 ? "BUILTIN" : "VANILLA").toUpperCase(Locale.ROOT);
        int min = Math.max(1, ironGolemDrops.getInt(path + ".min", tier <= 2 ? 3 : tier == 3 ? 2 : 1));
        int max = Math.max(min, ironGolemDrops.getInt(path + ".max", tier <= 2 ? 5 : tier == 3 ? 4 : 3));
        int amount = ThreadLocalRandom.current().nextInt(min, max + 1);
        ItemStack result;
        switch (provider) {
            case "VANILLA" -> {
                String materialName = ironGolemDrops.getString(path + ".material", defaultDropMaterial(tier));
                Material material = Material.matchMaterial(materialName == null ? "" : materialName);
                if (material == null || material.isAir()) {
                    getLogger().warning("Invalid vanilla drop material at " + path + ".material: " + materialName);
                    return null;
                }
                result = new ItemStack(material);
            }
            case "BUILTIN", "INTERNAL" -> {
                result = createConfiguredBuiltinFireOpalItem(ironGolemDrops, path);
                if (result == null) {
                    String id = ironGolemDrops.getString(path + ".item-id", "fireopal_gem");
                    warnIntegrationOnce("drop-builtin:" + path + ":" + id,
                            "Unknown built-in Fire Opal item-id '" + id + "' at " + path
                                    + "; expected one of the supported fireopal_* IDs.");
                    return null;
                }
            }
            case "NEXO" -> {
                if (!pluginConfig.getBoolean("integrations.nexo.enabled", true)) return null;
                String id = ironGolemDrops.getString(path + ".item-id", "");
                result = getNexoItem(id);
                if (result == null) {
                    getLogger().warning("Nexo drop unavailable for " + path + ". Check integrations.nexo.enabled, Nexo and item-id ('" + id + "').");
                    return null;
                }
            }
            case "ITEMSADDER", "ITEMS_ADDER" -> {
                if (!pluginConfig.getBoolean("integrations.itemsadder.enabled", true)) return null;
                String id = ironGolemDrops.getString(path + ".item-id", "");
                result = getItemsAdderItem(id);
                if (result == null) {
                    getLogger().warning("ItemsAdder drop unavailable for " + path + ". Check integrations.itemsadder.enabled, ItemsAdder and item-id ('" + id + "').");
                    return null;
                }
            }
            default -> {
                getLogger().warning("Unknown drop provider '" + provider + "' at " + path + ".provider. Use VANILLA, BUILTIN, NEXO or ITEMSADDER.");
                return null;
            }
        }
        result.setAmount(Math.min(amount, result.getMaxStackSize()));
        return result;
    }

    /**
     * Resolves the icon for an interval-tier entry from the configured spawner drop.
     * An explicit tiers-page.tier-icons entry in gui/interval-upgrades.yml overrides this.
     */
    private ItemStack getConfiguredTierDisplayIcon(int tier) {
        String path = "drops.tier-" + tier;
        String provider = ironGolemDrops.getString(path + ".provider", tier == 6 ? "BUILTIN" : "VANILLA");
        if (provider == null) provider = "VANILLA";
        switch (provider.trim().toUpperCase(Locale.ROOT)) {
            case "VANILLA", "MATERIAL" -> {
                String materialName = ironGolemDrops.getString(path + ".material", defaultDropMaterial(tier));
                Material material = Material.matchMaterial(materialName == null ? "" : materialName);
                if (material == null || material.isAir()) {
                    warnIntegrationOnce("interval-drop-material:" + tier + ":" + materialName,
                            "Invalid vanilla drop material at " + path + ".material: " + materialName
                                    + "; using the interval GUI's default icon.");
                    return null;
                }
                return new ItemStack(material);
            }
            case "BUILTIN", "INTERNAL" -> {
                ItemStack item = createConfiguredBuiltinFireOpalItem(ironGolemDrops, path);
                if (item == null) {
                    String id = ironGolemDrops.getString(path + ".item-id", "fireopal_gem");
                    warnIntegrationOnce("interval-drop-builtin:" + tier + ":" + id,
                            "Unknown built-in Fire Opal item-id '" + id + "' at " + path
                                    + "; using the interval GUI's default icon.");
                }
                return item;
            }
            case "NEXO" -> {
                String id = ironGolemDrops.getString(path + ".item-id", "");
                ItemStack item = pluginConfig.getBoolean("integrations.nexo.enabled", true) ? getNexoItem(id) : null;
                if (item == null) warnIntegrationOnce("interval-drop-nexo:" + tier + ":" + id,
                        "Could not load Nexo drop icon for " + path + " (item-id '" + id
                                + "'); using the interval GUI's default icon.");
                return item;
            }
            case "ITEMSADDER", "ITEMS_ADDER" -> {
                String id = ironGolemDrops.getString(path + ".item-id", "");
                ItemStack item = pluginConfig.getBoolean("integrations.itemsadder.enabled", true) ? getItemsAdderItem(id) : null;
                if (item == null) warnIntegrationOnce("interval-drop-itemsadder:" + tier + ":" + id,
                        "Could not load ItemsAdder drop icon for " + path + " (item-id '" + id
                                + "'); using the interval GUI's default icon.");
                return item;
            }
            default -> {
                warnIntegrationOnce("interval-drop-provider:" + tier + ":" + provider,
                        "Unknown drop provider '" + provider + "' at " + path + ".provider; using the interval GUI's default icon.");
                return null;
            }
        }
    }

    private ItemStack getConfiguredTierItem(int tier) {
        String path = "drops.tier-" + tier;
        String provider = ironGolemDrops.getString(path + ".provider", tier == 6 ? "BUILTIN" : "VANILLA");
        if (provider == null) return null;
        return switch (provider.toUpperCase(Locale.ROOT)) {
            case "BUILTIN", "INTERNAL" -> createConfiguredBuiltinFireOpalItem(ironGolemDrops, path);
            case "NEXO" -> getNexoItem(ironGolemDrops.getString(path + ".item-id", ""));
            case "ITEMSADDER", "ITEMS_ADDER" -> getItemsAdderItem(ironGolemDrops.getString(path + ".item-id", ""));
            default -> null;
        };
    }

    private ItemStack createFireOpalItem(String id) {
        if (id == null || id.isBlank()) return null;
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("fireopal_gem")) return createFireOpalGem();
        Material material = switch (normalized) {
            case "fireopal_block" -> Material.NOTE_BLOCK;
            case "fireopal_sword" -> Material.NETHERITE_SWORD;
            case "fireopal_pickaxe" -> Material.NETHERITE_PICKAXE;
            case "fireopal_axe" -> Material.NETHERITE_AXE;
            case "fireopal_shovel" -> Material.NETHERITE_SHOVEL;
            case "fireopal_hoe" -> Material.NETHERITE_HOE;
            case "fireopal_helmet" -> Material.NETHERITE_HELMET;
            case "fireopal_chestplate" -> Material.NETHERITE_CHESTPLATE;
            case "fireopal_leggings" -> Material.NETHERITE_LEGGINGS;
            case "fireopal_boots" -> Material.NETHERITE_BOOTS;
            default -> null;
        };
        if (material == null) return null;
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("bimmalord", normalized));
        meta.setDisplayName(legacy(parseText("<gradient:#ff423d:#fffd62>" + prettyFireOpalName(normalized) + "</gradient>")));
        if (normalized.equals("fireopal_block")) {
            meta.getPersistentDataContainer().set(fireOpalBlockKey, PersistentDataType.BYTE, (byte) 1);
        } else {
            meta.getPersistentDataContainer().set(fireOpalItemKey, PersistentDataType.STRING, normalized);
            // Intermediate durability: better than diamond, below netherite.
            int durability = switch (normalized) {
                case "fireopal_sword", "fireopal_pickaxe", "fireopal_axe", "fireopal_shovel", "fireopal_hoe" -> 1800;
                case "fireopal_helmet" -> 385;
                case "fireopal_chestplate" -> 560;
                case "fireopal_leggings" -> 525;
                case "fireopal_boots" -> 455;
                default -> -1;
            };
            if (durability > 0) setCustomMaxDamage(meta, durability);
            if (normalized.endsWith("helmet") || normalized.endsWith("chestplate")
                    || normalized.endsWith("leggings") || normalized.endsWith("boots")) {
                setFireOpalArmorAsset(meta, normalized);
            }
        }
        item.setItemMeta(meta);
        return item;
    }

    private String prettyFireOpalName(String id) {
        return switch (id) {
            case "fireopal_block" -> "Fire Opal Block";
            case "fireopal_sword" -> "Fire Opal Sword";
            case "fireopal_pickaxe" -> "Fire Opal Pickaxe";
            case "fireopal_axe" -> "Fire Opal Axe";
            case "fireopal_shovel" -> "Fire Opal Shovel";
            case "fireopal_hoe" -> "Fire Opal Hoe";
            case "fireopal_helmet" -> "Fire Opal Helmet";
            case "fireopal_chestplate" -> "Fire Opal Chestplate";
            case "fireopal_leggings" -> "Fire Opal Leggings";
            case "fireopal_boots" -> "Fire Opal Boots";
            default -> "Fire Opal";
        };
    }

    private void setCustomMaxDamage(ItemMeta meta, int amount) {
        try {
            // Paper exposes this on modern ItemMeta; reflection keeps compatibility with API variants.
            try { meta.getClass().getMethod("setMaxDamage", Integer.class).invoke(meta, amount); }
            catch (NoSuchMethodException ex) { meta.getClass().getMethod("setMaxDamage", int.class).invoke(meta, amount); }
        } catch (ReflectiveOperationException ex) {
            getLogger().warning("Could not set custom Fire Opal durability: " + ex.getMessage());
        }
    }

    private void setFireOpalArmorAsset(ItemMeta meta, String itemId) {
        try {
            Method getter = meta.getClass().getMethod("getEquippable");
            Object equippable = getter.invoke(meta);
            if (equippable == null) {
                getLogger().warning("Paper did not provide an equippable component for Fire Opal armor.");
                return;
            }
            Class<?> componentType = getter.getReturnType();

            // Every piece must declare its own equipment slot. Without this,
            // the component's default slot can cause all four pieces to equip on the head.
            EquipmentSlot slot = switch (itemId) {
                case "fireopal_helmet" -> EquipmentSlot.HEAD;
                case "fireopal_chestplate" -> EquipmentSlot.CHEST;
                case "fireopal_leggings" -> EquipmentSlot.LEGS;
                case "fireopal_boots" -> EquipmentSlot.FEET;
                default -> throw new IllegalArgumentException("Unknown Fire Opal armor item: " + itemId);
            };
            Method slotSetter = componentType.getMethod("setSlot", EquipmentSlot.class);
            slotSetter.invoke(equippable, slot);

            // Paper 26.3's equippable model points to assets/<namespace>/equipment/<id>.json.
            Method modelSetter = componentType.getMethod("setModel", NamespacedKey.class);
            modelSetter.invoke(equippable, new NamespacedKey("bimmalord", "fireopal"));

            Method componentSetter = null;
            for (Method method : meta.getClass().getMethods()) {
                if (method.getName().equals("setEquippable") && method.getParameterCount() == 1
                        && method.getParameterTypes()[0].isAssignableFrom(componentType)) {
                    componentSetter = method;
                    break;
                }
            }
            if (componentSetter == null) {
                throw new NoSuchMethodException("No compatible setEquippable component setter found");
            }
            componentSetter.invoke(meta, equippable);
        } catch (ReflectiveOperationException ex) {
            getLogger().warning("Could not apply Fire Opal armor slot/equipment asset: " + ex.getMessage());
        }
    }

    private void registerFireOpalRecipes() {
        fireOpalRecipeKeys.clear();

        // IMPORTANT: use material-only choices for the client recipe book.
        // The vanilla client evaluates the green "show craftable" filter from
        // the base item types in the player's inventory. Custom item identity
        // is enforced below by the PDC checks in PrepareItemCraftEvent and
        // CraftItemEvent, so ordinary PAPER/NOTE_BLOCK cannot be crafted.
        RecipeChoice gem = new RecipeChoice.MaterialChoice(Material.PAPER);
        RecipeChoice fireOpalBlock = new RecipeChoice.MaterialChoice(Material.NOTE_BLOCK);

        addFireOpalShaped("fireopal_block", new String[]{"GGG", "GGG", "GGG"}, Map.of('G', gem));

        ItemStack unpackedGems = createFireOpalGem();
        unpackedGems.setAmount(9);
        NamespacedKey unpackKey = persistentKey("fireopal_gem_from_block");
        ShapelessRecipe unpack = new ShapelessRecipe(unpackKey, unpackedGems);
        unpack.addIngredient(fireOpalBlock);
        unpack.setCategory(CraftingBookCategory.MISC);
        Bukkit.removeRecipe(unpackKey);
        if (Bukkit.addRecipe(unpack)) {
            fireOpalRecipeKeys.add(unpack.getKey());
        } else {
            getLogger().warning("Could not register Fire Opal recipe: " + unpackKey);
        }

        addFireOpalShaped("fireopal_sword", new String[]{"G", "G", "S"}, Map.of('G', gem, 'S', new RecipeChoice.MaterialChoice(Material.STICK)));
        addFireOpalShaped("fireopal_pickaxe", new String[]{"GGG", " S ", " S "}, Map.of('G', gem, 'S', new RecipeChoice.MaterialChoice(Material.STICK)));
        addFireOpalShaped("fireopal_axe", new String[]{"GG ", "GS ", " S "}, Map.of('G', gem, 'S', new RecipeChoice.MaterialChoice(Material.STICK)));
        addFireOpalShaped("fireopal_shovel", new String[]{"G", "S", "S"}, Map.of('G', gem, 'S', new RecipeChoice.MaterialChoice(Material.STICK)));
        addFireOpalShaped("fireopal_hoe", new String[]{"GG ", " S ", " S "}, Map.of('G', gem, 'S', new RecipeChoice.MaterialChoice(Material.STICK)));
        addFireOpalShaped("fireopal_helmet", new String[]{"GGG", "G G"}, Map.of('G', gem));
        addFireOpalShaped("fireopal_chestplate", new String[]{"G G", "GGG", "GGG"}, Map.of('G', gem));
        addFireOpalShaped("fireopal_leggings", new String[]{"GGG", "G G", "G G"}, Map.of('G', gem));
        addFireOpalShaped("fireopal_boots", new String[]{"G G", "G G"}, Map.of('G', gem));

        getLogger().info("Registered " + fireOpalRecipeKeys.size() + " Fire Opal crafting recipes.");
    }

    private void addFireOpalShaped(String id, String[] shape, Map<Character, RecipeChoice> ingredients) {
        ItemStack result = createFireOpalItem(id);
        ShapedRecipe recipe = new ShapedRecipe(persistentKey(id), result);
        recipe.shape(shape);
        ingredients.forEach(recipe::setIngredient);
        // Explicit recipe-book categories: the block belongs under building,
        // while Fire Opal tools and armor belong under equipment.
        recipe.setCategory(id.equals("fireopal_block")
                ? CraftingBookCategory.BUILDING
                : CraftingBookCategory.EQUIPMENT);
        Bukkit.removeRecipe(recipe.getKey());
        if (Bukkit.addRecipe(recipe)) {
            fireOpalRecipeKeys.add(recipe.getKey());
        } else {
            getLogger().warning("Could not register Fire Opal recipe: " + recipe.getKey());
        }
    }

    private boolean isFireOpalRecipe(Recipe recipe) {
        return recipe instanceof Keyed keyed && fireOpalRecipeKeys.contains(keyed.getKey());
    }

    // Recipe-book ingredients use MaterialChoice so the vanilla client can
    // evaluate craftability from base item types. This server-side PDC check
    // ensures only genuine plugin-created Fire Opal items can actually craft.
    private boolean isValidFireOpalCraft(Recipe recipe, ItemStack[] matrix) {
        if (!isFireOpalRecipe(recipe)) return true;
        for (ItemStack ingredient : matrix) {
            if (ingredient == null || ingredient.getType().isAir()) continue;
            if (ingredient.getType() == Material.PAPER) {
                if (!ingredient.hasItemMeta()
                        || !ingredient.getItemMeta().getPersistentDataContainer()
                        .has(fireOpalGemKey, PersistentDataType.BYTE)) return false;
            } else if (ingredient.getType() == Material.NOTE_BLOCK) {
                if (!ingredient.hasItemMeta()
                        || !ingredient.getItemMeta().getPersistentDataContainer()
                        .has(fireOpalBlockKey, PersistentDataType.BYTE)) return false;
            }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareFireOpalCraft(PrepareItemCraftEvent event) {
        Recipe recipe = event.getRecipe();
        if (isFireOpalRecipe(recipe)
                && !isValidFireOpalCraft(recipe, event.getInventory().getMatrix())) {
            event.getInventory().setResult(new ItemStack(Material.AIR));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFireOpalCraft(CraftItemEvent event) {
        Recipe recipe = event.getRecipe();
        if (isFireOpalRecipe(recipe)
                && !isValidFireOpalCraft(recipe, event.getInventory().getMatrix())) {
            event.setCancelled(true);
        }
    }

    /** Unlocks Fire Opal recipes after the player obtains a genuine plugin Fire Opal Gem. */
    private boolean hasFireOpalGem(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.getType().isAir() || !item.hasItemMeta()) continue;
            if (item.getItemMeta().getPersistentDataContainer().has(fireOpalGemKey, PersistentDataType.BYTE)) return true;
        }
        return false;
    }

    private void discoverFireOpalRecipes(Player player) {
        // Always unlock the recipe definitions. The craftable-only filter is
        // responsible for hiding recipes whose ingredients are not available.
        // Actual crafting still requires the Fire Opal PDC marker checked above.
        if (!fireOpalRecipeKeys.isEmpty()) {
            player.discoverRecipes(fireOpalRecipeKeys);
        }
    }

    private void scheduleFireOpalRecipeDiscovery(Player player) {
        Bukkit.getScheduler().runTask(this, () -> {
            if (player.isOnline()) discoverFireOpalRecipes(player);
        });
    }

    @EventHandler
    public void onFireOpalPlayerJoin(PlayerJoinEvent event) {
        scheduleFireOpalRecipeDiscovery(event.getPlayer());
        scheduleResourcePackRequest(event.getPlayer());
        sendFirstPublicWelcome(event.getPlayer());
        sendFirstOpAnnouncement();
        notifyOperatorOfUpdateStatus(event.getPlayer());
    }

    /** Loads the UUID list used to ensure each player receives the public welcome only once. */
    private void loadAnnouncementData() {
        announcementDataFile = new java.io.File(dataDirectory, "announcement-data.yml");
        if (!announcementDataFile.exists()) {
            try {
                if (!dataDirectory.exists()) dataDirectory.mkdirs();
                announcementDataFile.createNewFile();
            } catch (IOException ex) {
                getLogger().severe("Could not create announcement-data.yml: " + ex.getMessage());
            }
        }
        announcementData = YamlConfiguration.loadConfiguration(announcementDataFile);
        playersWithPublicWelcome.clear();
        for (String value : announcementData.getStringList("public-welcome-received")) {
            try {
                playersWithPublicWelcome.add(UUID.fromString(value));
            } catch (IllegalArgumentException ex) {
                getLogger().warning("Ignoring invalid player UUID in announcement-data.yml: " + value);
            }
        }
    }

    /** Persists the players who have already received their private first-join welcome. */
    private void saveAnnouncementData() {
        if (announcementData == null || announcementDataFile == null) return;
        List<String> received = playersWithPublicWelcome.stream()
                .map(UUID::toString)
                .sorted()
                .toList();
        announcementData.set("public-welcome-received", received);
        try {
            if (!dataDirectory.exists()) dataDirectory.mkdirs();
            announcementData.save(announcementDataFile);
        } catch (IOException ex) {
            getLogger().severe("Could not save announcement-data.yml: " + ex.getMessage());
        }
    }

    /** Starts a non-blocking update check and reports its result in the server console. */
    private void startPluginUpdateCheck() {
        if (pluginConfig == null || !pluginConfig.getBoolean("update-check.enabled", true)) {
            getLogger().info("Update check is disabled in config.yml.");
            return;
        }

        final String currentVersion = getDescription().getVersion();
        String configuredVersionUrl = pluginConfig.getString("update-check.latest-version-url", DEFAULT_UPDATE_CHECK_URL);
        if (configuredVersionUrl == null || configuredVersionUrl.isBlank()) {
            configuredVersionUrl = DEFAULT_UPDATE_CHECK_URL;
            pluginConfig.set("update-check.latest-version-url", configuredVersionUrl);
            savePluginConfig();
            getLogger().info("Filled in the default GitHub update URL in config.yml.");
        }
        final String versionUrl = configuredVersionUrl.trim();
        getLogger().info("Checking for Bimmalord Spawners updates... Installed version: " + currentVersion + ".");

        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            final String remoteVersion;
            try {
                remoteVersion = fetchLatestPluginVersion(versionUrl.trim(), currentVersion);
            } catch (Exception ex) {
                getLogger().warning("Could not check for Bimmalord Spawners updates (installed version: "
                        + currentVersion + "): " + ex.getMessage());
                return;
            }

            getServer().getScheduler().runTask(this, () -> {
                if (!isEnabled()) return;
                int comparison = comparePluginVersions(remoteVersion, currentVersion);
                if (comparison > 0) {
                    latestAvailablePluginVersion = remoteVersion;
                    latestCheckedPluginVersion = remoteVersion;
                    updateAvailable = true;
                    updateCheckCompleted = true;
                    getLogger().warning("A new Bimmalord Spawners version is available! Current version: "
                            + currentVersion + " | Available version: " + remoteVersion + ".");
                    for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                        notifyOperatorOfUpdateStatus(onlinePlayer);
                    }
                } else {
                    // The installed plugin is equal to or newer than the latest published release.
                    // This is a valid completed check (for example, a locally built version may be
                    // ahead of the latest GitHub Release), so OPs must still receive both versions.
                    latestAvailablePluginVersion = null;
                    latestCheckedPluginVersion = remoteVersion;
                    updateAvailable = false;
                    updateCheckCompleted = true;
                    if (comparison == 0) {
                        getLogger().info("Bimmalord Spawners is up to date! Current version: "
                                + currentVersion + " | Latest version: " + remoteVersion + ".");
                    } else {
                        getLogger().info("Installed Bimmalord Spawners version is newer than the latest published GitHub release. "
                                + "Current version: " + currentVersion + " | Latest published version: " + remoteVersion + ".");
                    }
                    for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                        notifyOperatorOfUpdateStatus(onlinePlayer);
                    }
                }
            });
        });
    }

    /** Fetches either a plain-text version string or the tag_name from a GitHub release API response. */
    private String fetchLatestPluginVersion(String versionUrl, String currentVersion) throws IOException {
        java.net.URI uri;
        try {
            uri = java.net.URI.create(versionUrl);
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid update-check URL.", ex);
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) {
            throw new IOException("The update-check URL must use HTTP or HTTPS.");
        }

        java.net.HttpURLConnection connection = (java.net.HttpURLConnection) uri.toURL().openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "BimmalordSpawners/" + currentVersion);
        connection.setRequestProperty("Accept", "application/vnd.github+json, text/plain, application/json");
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IOException("Version endpoint returned HTTP " + status + ".");
            }
            String response;
            try (java.io.InputStream input = connection.getInputStream()) {
                response = new String(input.readNBytes(8192), StandardCharsets.UTF_8).trim();
            }
            if (response.isEmpty()) throw new IOException("Version endpoint returned an empty response.");

            Matcher releaseTag = Pattern.compile("\\\"tag_name\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").matcher(response);
            String version;
            if (releaseTag.find()) {
                version = releaseTag.group(1).trim();
            } else {
                version = response.lines().map(String::trim).filter(line -> !line.isEmpty()).findFirst().orElse("");
                if (version.startsWith("version=")) version = version.substring("version=".length()).trim();
            }
            version = version.replaceFirst("(?i)^v(?=\\d)", "");
            if (!version.matches("\\d+(?:\\.\\d+){1,5}(?:[-+][A-Za-z0-9.-]+)?")) {
                throw new IOException("Could not read a valid version number from the endpoint response.");
            }
            return version;
        } finally {
            connection.disconnect();
        }
    }

    /** Compares numeric dotted version components so multi-digit version components sort correctly. */
    private int comparePluginVersions(String first, String second) {
        Matcher firstMatcher = Pattern.compile("\\d+").matcher(first == null ? "" : first);
        Matcher secondMatcher = Pattern.compile("\\d+").matcher(second == null ? "" : second);
        List<Long> firstParts = new ArrayList<>();
        List<Long> secondParts = new ArrayList<>();
        while (firstMatcher.find()) {
            try { firstParts.add(Long.parseLong(firstMatcher.group())); }
            catch (NumberFormatException ignored) { firstParts.add(Long.MAX_VALUE); }
        }
        while (secondMatcher.find()) {
            try { secondParts.add(Long.parseLong(secondMatcher.group())); }
            catch (NumberFormatException ignored) { secondParts.add(Long.MAX_VALUE); }
        }
        int count = Math.max(firstParts.size(), secondParts.size());
        for (int i = 0; i < count; i++) {
            long left = i < firstParts.size() ? firstParts.get(i) : 0L;
            long right = i < secondParts.size() ? secondParts.get(i) : 0L;
            int comparison = Long.compare(left, right);
            if (comparison != 0) return comparison;
        }
        return 0;
    }

    /** Sends the update status privately to each OP once per server session. */
    private void notifyOperatorOfUpdateStatus(Player player) {
        String latestVersion = latestCheckedPluginVersion;
        if (player == null || !player.isOp() || !updateCheckCompleted || latestVersion == null
                || !operatorsNotifiedOfUpdate.add(player.getUniqueId())) return;

        String currentVersion = getDescription().getVersion();
        String configPath = updateAvailable ? "update-check.message" : "update-check.up-to-date-message";
        String fallback = updateAvailable ? DEFAULT_UPDATE_CHECK_MESSAGE : DEFAULT_UPDATE_UP_TO_DATE_MESSAGE;
        String template = pluginConfig.getString(configPath, fallback);
        if (template == null || template.isBlank()) template = fallback;
        String fullMessage = template.replace("{current-version}", currentVersion)
                .replace("{latest-version}", latestVersion);
        player.sendMessage(legacy(parseText(fullMessage)));
    }

    /** Sends the configurable public welcome privately to this player, once per UUID. */
    private void sendFirstPublicWelcome(Player player) {
        if (pluginConfig == null || announcementData == null || player == null) return;
        UUID playerId = player.getUniqueId();
        if (playersWithPublicWelcome.contains(playerId)) return;

        String configuredPrefix = pluginConfig.getString(
                "announcements.prefix", DEFAULT_FIRST_LOAD_ANNOUNCEMENT_PREFIX);
        String prefixWithSpacing = configuredPrefix == null || configuredPrefix.isEmpty()
                ? "" : configuredPrefix + " ";
        String publicTemplate = pluginConfig.getString(
                "announcements.public-message", DEFAULT_FIRST_LOAD_PUBLIC_MESSAGE);
        if (publicTemplate == null) publicTemplate = DEFAULT_FIRST_LOAD_PUBLIC_MESSAGE;

        String publicMessage = prefixWithSpacing + publicTemplate.replace("{player}", player.getName());
        player.sendMessage(legacy(parseText(publicMessage)));
        playersWithPublicWelcome.add(playerId);
        saveAnnouncementData();
    }

    /** Sends the server-wide first-install thank-you only to online operators, once. */
    private void sendFirstOpAnnouncement() {
        if (pluginConfig == null || pluginConfig.getBoolean("announcements.first-op-message-sent", false)) return;

        String configuredPrefix = pluginConfig.getString(
                "announcements.prefix", DEFAULT_FIRST_LOAD_ANNOUNCEMENT_PREFIX);
        String prefixWithSpacing = configuredPrefix == null || configuredPrefix.isEmpty()
                ? "" : configuredPrefix + " ";
        String opTemplate = pluginConfig.getString(
                "announcements.op-message", DEFAULT_FIRST_LOAD_OP_MESSAGE);
        if (opTemplate == null) opTemplate = DEFAULT_FIRST_LOAD_OP_MESSAGE;
        String opMessage = legacy(parseText(prefixWithSpacing + opTemplate));

        boolean deliveredToOperator = false;
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            if (!onlinePlayer.isOp()) continue;
            onlinePlayer.sendMessage(opMessage);
            deliveredToOperator = true;
        }
        if (deliveredToOperator) {
            pluginConfig.set("announcements.first-op-message-sent", true);
            savePluginConfig();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFireOpalPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) scheduleFireOpalRecipeDiscovery(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFireOpalInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) scheduleFireOpalRecipeDiscovery(player);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFireOpalInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) scheduleFireOpalRecipeDiscovery(player);
    }

    /** Creates the plugin-owned Fire Opal Gem; its model is supplied by the companion resource pack. */
    private ItemStack createFireOpalGem() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("bimmalord", "fireopal_gem"));
        meta.setDisplayName(legacy(parseText("<gradient:#ff423d:#fffd62>Fire Opal Gem</gradient>")));
        meta.getPersistentDataContainer().set(fireOpalGemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private String defaultDropMaterial(int tier) {
        return switch (tier) {
            case 0 -> "COAL";
            case 1 -> "COPPER_INGOT";
            case 2 -> "IRON_INGOT";
            case 3 -> "GOLD_INGOT";
            case 4 -> "DIAMOND";
            case 5 -> "EMERALD";
            default -> "PAPER";
        };
    }

    /** Returns the exact Nexo item ID for an inventory stack, without linking Nexo at compile time. */
    private String getNexoItemId(ItemStack item) {
        if (item == null || !Bukkit.getPluginManager().isPluginEnabled("Nexo")
                || !pluginConfig.getBoolean("integrations.nexo.enabled", true)) return null;
        try {
            var plugin = Bukkit.getPluginManager().getPlugin("Nexo");
            if (plugin == null) return null;
            Class<?> api = plugin.getClass().getClassLoader().loadClass("com.nexomc.nexo.api.NexoItems");
            Object result = api.getMethod("idFromItem", ItemStack.class).invoke(null, item);
            return result instanceof String id && !id.isBlank() ? id : null;
        } catch (ReflectiveOperationException | LinkageError ex) {
            warnIntegrationOnce("nexo-identify", "Could not identify Nexo inventory items through the Nexo API: " + ex.getMessage());
            return null;
        }
    }

    /** Returns the exact ItemsAdder namespaced ID for an inventory stack, without a hard dependency. */
    private String getItemsAdderItemId(ItemStack item) {
        if (item == null || !Bukkit.getPluginManager().isPluginEnabled("ItemsAdder")
                || !pluginConfig.getBoolean("integrations.itemsadder.enabled", true)) return null;
        try {
            var plugin = Bukkit.getPluginManager().getPlugin("ItemsAdder");
            if (plugin == null) return null;
            Class<?> customStack = plugin.getClass().getClassLoader().loadClass("dev.lone.itemsadder.api.CustomStack");
            Object stack = customStack.getMethod("byItemStack", ItemStack.class).invoke(null, item);
            if (stack == null) return null;
            Object id;
            try {
                id = customStack.getMethod("getNamespacedID").invoke(stack);
            } catch (NoSuchMethodException olderApi) {
                Object shortId = customStack.getMethod("getId").invoke(stack);
                try {
                    Object namespace = customStack.getMethod("getNamespace").invoke(stack);
                    id = namespace instanceof String ns && !ns.isBlank() && shortId instanceof String name
                            ? ns + ":" + name : shortId;
                } catch (NoSuchMethodException noNamespaceMethod) {
                    id = shortId;
                }
            }
            return id instanceof String itemId && !itemId.isBlank() ? itemId : null;
        } catch (ReflectiveOperationException | LinkageError ex) {
            warnIntegrationOnce("itemsadder-identify", "Could not identify ItemsAdder inventory items through the ItemsAdder API: " + ex.getMessage());
            return null;
        }
    }

    /** Optional Nexo lookup through reflection so Nexo is not a hard runtime dependency. */
    private ItemStack getNexoItem(String id) {
        if (id == null || id.isBlank() || !Bukkit.getPluginManager().isPluginEnabled("Nexo")
                || !pluginConfig.getBoolean("integrations.nexo.enabled", true)) return null;
        try {
            var plugin = Bukkit.getPluginManager().getPlugin("Nexo");
            if (plugin == null) return null;
            Class<?> api = plugin.getClass().getClassLoader().loadClass("com.nexomc.nexo.api.NexoItems");
            Method lookup = api.getMethod("optionalItemFromId", String.class);
            Object optional = lookup.invoke(null, id);
            if (!(optional instanceof java.util.Optional<?> value) || value.isEmpty()) return null;
            Object builder = value.get();
            Object built = builder.getClass().getMethod("build").invoke(builder);
            return built instanceof ItemStack stack && !stack.getType().isAir() ? stack.clone() : null;
        } catch (ReflectiveOperationException | LinkageError ex) {
            warnIntegrationOnce("nexo-lookup:" + id, "Could not retrieve Nexo item '" + id + "': " + ex.getMessage());
            return null;
        }
    }

    /** Optional ItemsAdder lookup through its public CustomStack API. */
    private ItemStack getItemsAdderItem(String id) {
        if (id == null || id.isBlank() || !Bukkit.getPluginManager().isPluginEnabled("ItemsAdder")
                || !pluginConfig.getBoolean("integrations.itemsadder.enabled", true)) return null;
        try {
            var plugin = Bukkit.getPluginManager().getPlugin("ItemsAdder");
            if (plugin == null) return null;
            Class<?> customStack = plugin.getClass().getClassLoader().loadClass("dev.lone.itemsadder.api.CustomStack");
            Object stack = customStack.getMethod("getInstance", String.class).invoke(null, id);
            if (stack == null) return null;
            Object item = customStack.getMethod("getItemStack").invoke(stack);
            return item instanceof ItemStack itemStack && !itemStack.getType().isAir() ? itemStack.clone() : null;
        } catch (ReflectiveOperationException | LinkageError ex) {
            warnIntegrationOnce("itemsadder-lookup:" + id, "Could not retrieve ItemsAdder item '" + id + "': " + ex.getMessage());
            return null;
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        Bukkit.getScheduler().runTask(this, () -> refreshChunk(event.getChunk()));
    }

    private void refreshChunk(Chunk chunk) {
        for (BlockState tile : chunk.getTileEntities()) {
            if (!(tile instanceof CreatureSpawner spawner)) continue;
            if (getBlockOwner(spawner) != null) {
                ensureSpawnerTracked(spawner.getBlock(), spawner);
                refreshHologram(spawner.getBlock(), getBlockCount(spawner));
            } else {
                // Vanilla spawners must remain visually untouched; clean up any stale plugin label.
                removeHologram(spawner.getBlock());
            }
        }
    }

    private void ensureSpawnerTracked(Block block, CreatureSpawner spawner) {
        UUID owner = getBlockOwner(spawner);
        if (owner == null) return;
        String key = block.getWorld().getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
        YamlConfiguration data = loadPlayerSpawnerData(owner);
        String base = "spawners." + key;
        boolean missingOrOutdated = !data.getStringList("locations").contains(key)
                || !spawner.getSpawnedType().name().equalsIgnoreCase(data.getString(base + ".type", ""))
                || data.getInt(base + ".tier", -99) != getBlockTier(spawner, -1)
                || data.getInt(base + ".stack-count", -1) != getBlockCount(spawner)
                || data.getInt(base + ".spawn-interval-level", -1) != getBlockIntervalLevel(spawner);
        if (missingOrOutdated) trackSpawner(block);
    }

    private Block findNearestManagedSpawner(Location location, EntityType type) {
        Block best = null;
        double bestDistance = Double.MAX_VALUE;
        int radius = 5;
        World world = location.getWorld();
        int bx = location.getBlockX(), by = location.getBlockY(), bz = location.getBlockZ();
        for (int x = bx - radius; x <= bx + radius; x++) {
            for (int y = by - radius; y <= by + radius; y++) {
                for (int z = bz - radius; z <= bz + radius; z++) {
                    Block candidate = world.getBlockAt(x, y, z);
                    if (candidate.getType() != Material.SPAWNER) continue;
                    BlockState state = candidate.getState();
                    if (!(state instanceof CreatureSpawner spawner) || spawner.getSpawnedType() != type
                            || getBlockOwner(spawner) == null) continue;
                    double distance = candidate.getLocation().add(0.5, 0.5, 0.5).distanceSquared(location);
                    if (distance < bestDistance) { bestDistance = distance; best = candidate; }
                }
            }
        }
        return bestDistance <= 36.0 ? best : null;
    }

    private List<Block> findNearbyMatchingSpawners(Block origin, EntityType type, int tier, UUID owner, int intervalLevel) {
        List<Block> found = new ArrayList<>();
        int radius = (int) Math.ceil(pluginConfig.getDouble("stack-radius", 5.0));
        Location center = origin.getLocation().add(0.5, 0.5, 0.5);
        for (int x = origin.getX() - radius; x <= origin.getX() + radius; x++) {
            for (int y = origin.getY() - radius; y <= origin.getY() + radius; y++) {
                for (int z = origin.getZ() - radius; z <= origin.getZ() + radius; z++) {
                    Block candidate = origin.getWorld().getBlockAt(x, y, z);
                    if (candidate.equals(origin) || candidate.getType() != Material.SPAWNER) continue;
                    if (candidate.getLocation().add(0.5, 0.5, 0.5).distance(center) > pluginConfig.getDouble("stack-radius", 5.0)) continue;
                    BlockState state = candidate.getState();
                    if (!(state instanceof CreatureSpawner spawner)) continue;
                    if (spawner.getSpawnedType() == type && getBlockTier(spawner, -1) == tier && getBlockIntervalLevel(spawner) == intervalLevel && owner.equals(getBlockOwner(spawner))) found.add(candidate);
                }
            }
        }
        found.sort(Comparator.comparingDouble(b -> b.getLocation().distanceSquared(center)));
        return found;
    }

    private void setSpawnerState(Block block, EntityType type, int count, int tier, UUID owner) {
        int intervalLevel = 0;
        if (block.getState() instanceof CreatureSpawner existing) intervalLevel = getBlockIntervalLevel(existing);
        setSpawnerState(block, type, count, tier, owner, intervalLevel);
    }

    private void setSpawnerState(Block block, EntityType type, int count, int tier, UUID owner, int intervalLevel) {
        BlockState state = block.getState();
        if (!(state instanceof CreatureSpawner spawner)) return;
        spawner.setSpawnedType(type);
        PersistentDataContainer pdc = spawner.getPersistentDataContainer();
        pdc.set(blockCountKey, PersistentDataType.INTEGER, count);
        pdc.set(blockTierKey, PersistentDataType.INTEGER, Math.max(-1, Math.min(6, tier)));
        pdc.set(blockIntervalLevelKey, PersistentDataType.INTEGER, Math.max(0, Math.min(7, intervalLevel)));
        if (owner != null) pdc.set(blockOwnerKey, PersistentDataType.STRING, owner.toString());
        spawner.update(true, false);
        trackSpawner(block);
        refreshHologram(block, count);
    }

    private int getBlockIntervalLevel(CreatureSpawner spawner) {
        Integer level = spawner.getPersistentDataContainer().get(blockIntervalLevelKey, PersistentDataType.INTEGER);
        return level == null ? 0 : Math.max(0, Math.min(7, level));
    }

    private int getBlockCount(CreatureSpawner spawner) {
        Integer count = spawner.getPersistentDataContainer().get(blockCountKey, PersistentDataType.INTEGER);
        UUID owner = getBlockOwner(spawner);
        return count == null ? 1 : Math.max(1, Math.min(getMaxStack(owner), count));
    }

    private int getBlockTier(CreatureSpawner spawner, int fallback) {
        Integer tier = spawner.getPersistentDataContainer().get(blockTierKey, PersistentDataType.INTEGER);
        return tier == null ? Math.max(-1, Math.min(6, fallback)) : Math.max(-1, Math.min(6, tier));
    }

    private ItemStack createSpawnerItem(EntityType type, int count, int tier, UUID owner) {
        return createSpawnerItem(type, count, tier, owner, 0);
    }

    private ItemStack createSpawnerItem(EntityType type, int count, int tier, UUID owner, int intervalLevel) {
        ItemStack item = new ItemStack(Material.SPAWNER);
        ItemMeta meta = item.getItemMeta();
        int savedTier = Math.max(-1, Math.min(6, tier));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(itemTypeKey, PersistentDataType.STRING, type.getKey().getKey());
        pdc.set(itemCountKey, PersistentDataType.INTEGER, count);
        pdc.set(itemTierKey, PersistentDataType.INTEGER, savedTier);
        pdc.set(itemIntervalLevelKey, PersistentDataType.INTEGER, Math.max(0, Math.min(7, intervalLevel)));
        if (owner != null) pdc.set(itemOwnerKey, PersistentDataType.STRING, owner.toString());
        Component itemName = spawnerNameComponent(type, savedTier)
                .append(Component.text(" "))
                .append(tierStatusComponent(savedTier));
        setItemDisplayName(meta, itemName);
        String stackLore = localized("stack-count", "&7Stack size: &5{count}x &fspawner")
                .replace("{count}", String.valueOf(Math.max(1, count)));
        // The tier is shown in the item display name. Keep the lore limited to
        // stack size so the tier color is not repeated after the stack-count line.
        meta.setLore(legacyLore(List.of(parseText(stackLore))));
        item.setItemMeta(meta);
        return item;
    }

    /**
     * Returns the colored tier suffix shared by inventory item names,
     * purchase messages and placed-spawner holograms. Tier -1 is an internal
     * storage value and is never displayed to players.
     */
    private Component tierDisplaySuffixComponent(int tier) {
        Component suffix;
        if (tier < 0) {
            suffix = parseText("&7(&c" + localized("unupgraded", "Unupgraded") + "&7)");
        } else {
            // Read the colored suffix from the configured tier display so every tier
            // uses the exact language-file color (including the Fire Opal gradient).
            String configuredMessage = tierUpgradeMessageText(tier);
            int opening = configuredMessage.lastIndexOf("&7(");
            int closing = configuredMessage.lastIndexOf("&7)");
            if (opening >= 0 && closing > opening) {
                suffix = parseText(configuredMessage.substring(opening, closing + 3));
            } else {
                suffix = parseText("&7(" + tierMaterialNameText(tier) + "&7)");
            }
        }

        // Explicitly turn bold off. This prevents the bold decoration from the
        // gradient spawner name from carrying into the tier suffix in the item name.
        return suffix.decoration(TextDecoration.BOLD, TextDecoration.State.FALSE);
    }

    /** Returns the same normal-weight tier suffix wherever the tier is displayed. */
    private Component tierStatusComponent(int tier) {
        return tierDisplaySuffixComponent(tier);
    }

    private void refreshHologram(Block block, int count) {
        // Remove every previous line first, including stale holograms from older versions.
        removeHologram(block);
        if (!pluginConfig.getBoolean("show-hologram", true)) return;
        BlockState state = block.getState();
        if (!(state instanceof CreatureSpawner spawner) || getBlockOwner(spawner) == null) return;

        int tier = getBlockTier(spawner, -1);
        EntityType type = spawner.getSpawnedType();

        // Preserve the existing stack count prefix, then use the exact same
        // name and tier components as the spawner item shown in the inventory.
        // This keeps every tier name and color in sync without changing stacks.
        Component hologramLine = Component.text(count + "x ", NamedTextColor.WHITE)
                .append(spawnerNameComponent(type, tier))
                .append(Component.text(" "))
                .append(tierStatusComponent(tier));
        Location hologramLocation = block.getLocation().add(0.5, 1.35, 0.5);
        spawnHologramLine(block, hologramLocation, hologramLine);
    }

    /**
     * Spawns the hologram as a TextDisplay instead of an ArmorStand nameplate.
     * ArmorStand custom names are sent through the legacy string API; a hex
     * gradient adds many formatting characters and can cause the end of a long
     * name (most importantly the tier suffix) to be cut off. TextDisplay keeps
     * the full line, including the same gradient and tier component as the item.
     */
    private void spawnHologramLine(Block block, Location location, Component text) {
        block.getWorld().spawn(location, TextDisplay.class, display -> {
            display.setPersistent(true);
            display.setInvulnerable(true);
            display.setSilent(true);
            display.setBillboard(Display.Billboard.CENTER);
            display.setAlignment(TextDisplay.TextAlignment.CENTER);
            display.setLineWidth(1000);
            display.setSeeThrough(false);
            display.setShadowed(true);
            display.setDefaultBackground(true);
            setTextDisplayContent(display, text);

            PersistentDataContainer pdc = display.getPersistentDataContainer();
            pdc.set(holoKey, PersistentDataType.BYTE, (byte) 1);
            pdc.set(holoXKey, PersistentDataType.INTEGER, block.getX());
            pdc.set(holoYKey, PersistentDataType.INTEGER, block.getY());
            pdc.set(holoZKey, PersistentDataType.INTEGER, block.getZ());
        });
    }

    /**
     * Use Paper's Adventure component API when it exists so RGB gradients are
     * preserved without expanding into a very long legacy string. Fall back to
     * the Spigot TextDisplay string API on servers without that Paper method.
     */
    private void setTextDisplayContent(TextDisplay display, Component text) {
        try {
            // Look up the Paper overload on the public Bukkit API interface. Looking
            // it up on CraftTextDisplay can fail on implementations with a
            // non-public concrete class, even though the Paper API method exists.
            Method componentText = TextDisplay.class.getMethod("text", Component.class);
            componentText.invoke(display, text);
        } catch (ReflectiveOperationException | SecurityException ex) {
            // Spigot does not expose the Adventure component overload.
            display.setText(legacy(text));
        }
    }

    /**
     * Set spawner item names through Paper's Adventure API when available.
     * The placed-spawner hologram already uses TextDisplay.text(Component), so
     * this keeps both visible names on the same component-rendering path on
     * Paper. Spigot falls back to the existing RGB legacy serializer.
     */
    private void setItemDisplayName(ItemMeta meta, Component text) {
        try {
            Method componentName = ItemMeta.class.getMethod("displayName", Component.class);
            componentName.invoke(meta, text);
        } catch (ReflectiveOperationException | SecurityException ex) {
            meta.setDisplayName(legacy(text));
        }
    }

    private void removeHologram(Block block) {
        // Match by our persistent marker rather than entity type so this also
        // removes ArmorStand holograms created by earlier plugin versions.
        for (Entity entity : block.getWorld().getNearbyEntities(block.getLocation().add(0.5, 1.25, 0.5), 1.0, 1.5, 1.0)) {
            PersistentDataContainer pdc = entity.getPersistentDataContainer();
            Byte marker = pdc.get(holoKey, PersistentDataType.BYTE);
            if (marker == null || marker != (byte) 1) continue;
            Integer x = pdc.get(holoXKey, PersistentDataType.INTEGER);
            Integer y = pdc.get(holoYKey, PersistentDataType.INTEGER);
            Integer z = pdc.get(holoZKey, PersistentDataType.INTEGER);
            if (x != null && y != null && z != null && x == block.getX() && y == block.getY() && z == block.getZ()) entity.remove();
        }
    }

    private int getPlayerTier(Player player) {
        Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective objective = scoreboard.getObjective("golem_tier");
        if (objective == null) return 0;
        Score score = objective.getScore(player.getName());
        return clampTier(score.getScore());
    }

    private EntityType parseEntityType(String input) {
        String key = input.toLowerCase(Locale.ROOT);
        if (key.startsWith("minecraft:")) key = key.substring("minecraft:".length());
        try { return Registry.ENTITY_TYPE.get(NamespacedKey.minecraft(key)); }
        catch (IllegalArgumentException ex) { return null; }
    }

    private String pretty(EntityType type) {
        String[] parts = type.getKey().getKey().split("_");
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (out.length() > 0) out.append(' ');
            out.append(part.substring(0, 1).toUpperCase(Locale.ROOT)).append(part.substring(1));
        }
        return out.toString();
    }

    /**
     * Returns the exact configured {spawner} name portion from the tier display.
     * Using the language-file component keeps the hologram, inventory item and
     * message placeholder on the same full-name gradient (rather than creating
     * separate gradients for the mob name and the word "Spawner").
     */
    private Component spawnerNameComponent(EntityType type, int tier) {
        if (type == EntityType.IRON_GOLEM) {
            String configuredDisplay = tierUpgradeMessageText(Math.max(0, tier));
            int suffixStart = configuredDisplay.lastIndexOf("&7(");
            if (suffixStart > 0) {
                String configuredSpawnerName = configuredDisplay.substring(0, suffixStart).trim();
                if (!configuredSpawnerName.isBlank()) {
                    try {
                        return parseText(configuredSpawnerName);
                    } catch (RuntimeException ex) {
                        getLogger().warning("Invalid configured Iron Golem spawner name gradient; using the built-in gradient.");
                    }
                }
            }
        }
        return spawnerMobNameComponent(type).append(Component.text(" ")).append(spawnerWordComponent());
    }

    private Component spawnerMobNameComponent(EntityType type) {
        return parseText("<gradient:#a5037f:#ffffff:#a5037f><bold>" + pretty(type) + "</bold></gradient>");
    }

    private Component spawnerWordComponent() {
        return parseText("<gradient:#a5037f:#ffffff:#a5037f><bold>Spawner</bold></gradient>");
    }

    private Component tierNameComponent(int tier) {
        if (tier < 0) return parseText("&c" + localized("unupgraded", "Unupgraded"));
        String text = tierUpgradeMessageText(tier);
        int close = text.lastIndexOf("&7)");
        int open = text.lastIndexOf("&7(");
        if (open >= 0 && close > open) return parseText(text.substring(open + 3, close));
        return parseText(dropName(tier));
    }

    private String dropName(int tier) {
        int index = clampTier(tier);
        String fallback = switch (index) {
            case 0 -> "Coal";
            case 1 -> "Copper Ingots";
            case 2 -> "Iron Ingots";
            case 3 -> "Gold Ingots";
            case 4 -> "Diamond";
            case 5 -> "Emerald";
            default -> "Fire Opal Gem";
        };
        String language = pluginConfig.getString("language", "en").toLowerCase(Locale.ROOT);
        return languageFile == null ? fallback : languageFile.getString("tiers.tier-" + index, fallback);
    }

    private void loadTierMessages() {
        try {
            List<String> lines = Files.readAllLines(dataDirectory.toPath().resolve("tier-upgrade-messages.txt"), StandardCharsets.UTF_8);
            List<String> loaded = new ArrayList<>();
            for (String line : lines) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("#")) loaded.add(trimmed);
            }
            if (loaded.size() >= 7) {
                tierMessages = List.copyOf(loaded.subList(0, 7));
                getLogger().info("Loaded all 7 tier messages from tier-upgrade-messages.txt.");
            } else {
                getLogger().warning("tier-upgrade-messages.txt must contain 7 non-empty MiniMessage lines; using built-in fallback messages.");
            }
        } catch (IOException ex) {
            getLogger().warning("Could not read tier-upgrade-messages.txt: " + ex.getMessage());
        }
    }

    private Component tierUpgradeMessage(int tier) {
        return parseText(tierUpgradeMessageText(tier));
    }

    // The name above a spawned Iron Golem uses the localized mob name, not the
    // placed-block name ending in "Spawner". Keep the configured tier suffix/colors.
    private Component ironGolemMobNameMessage(int tier) {
        // Use the very same suffix component as the inventory item and placed-spawner
        // hologram. This is important for tier 6: its Fire Opal gradient must not be
        // lost when the spawned Iron Golem's name is assembled.
        Component mobName = parseText("<gradient:#a5037f:#ffffff:#a5037f><bold>"
                + localized("golem-name", "Iron Golem") + "</bold></gradient>");
        return mobName.append(Component.text(" ")).append(tierDisplaySuffixComponent(tier));
    }

    private Component unupgradedIronGolemMobNameMessage() {
        return ironGolemMobNameMessage(-1);
    }

    private String tierUpgradeMessageText(int tier) {
        int index = clampTier(tier);
        String language = pluginConfig.getString("language", "en").toLowerCase(Locale.ROOT);
        String configured = languageFile == null ? null : languageFile.getString("tier-display.tier-" + index);
        if (configured != null && !configured.isBlank()) return configured;
        if (tierMessages.size() == 7) {
            String loaded = tierMessages.get(index);
            try {
                parseText(loaded);
                return loaded;
            } catch (RuntimeException ex) {
                getLogger().warning("Invalid MiniMessage for tier " + index + "; using fallback message.");
            }
        }
        return switch (index) {
            case 0 -> "&d&lIron Golem Spawner &7(&8Coal&7)";
            case 1 -> "&d&lIron Golem Spawner &7(&6Copper Ingots&7)";
            case 2 -> "&d&lIron Golem Spawner &7(&fIron Ingots&7)";
            case 3 -> "&d&lIron Golem Spawner &7(&eGold Ingots&7)";
            case 4 -> "&d&lIron Golem Spawner &7(&bDiamond&7)";
            case 5 -> "&d&lIron Golem Spawner &7(&aEmerald&7)";
            default -> "&d&lIron Golem Spawner &7(&cFire Opal Gem&7)";
        };
    }

    private String tierMaterialNameText(int tier) {
        int index = clampTier(tier);
        String fallback = switch (index) {
            case 0 -> "Coal";
            case 1 -> "Copper Ingots";
            case 2 -> "Iron Ingots";
            case 3 -> "Gold Ingots";
            case 4 -> "Diamond";
            case 5 -> "Emerald";
            default -> "Fire Opal Gem";
        };
        String name = languageFile == null ? fallback : languageFile.getString("tiers.tier-" + index, fallback);
        name = guiText(name);
        return switch (index) {
            case 0 -> "&8" + name;
            case 1 -> "&6" + name;
            case 2 -> "&f" + name;
            case 3 -> "&e" + name;
            case 4 -> "&b" + name;
            case 5 -> "&a" + name;
            default -> "<gradient:#ff423d:#fffd62>" + name + "</gradient>";
        };
    }

    private Component tierMaterialName(int tier) {
        return parseText(tierMaterialNameText(tier));
    }

    private int clampTier(int tier) { return Math.max(0, Math.min(6, tier)); }
    private int getMaxStack() { return Math.max(1, pluginConfig.getInt("max-stack", 64)); }

    private Component color(String input) { return parseText(input); }

    /** Supports Bukkit legacy ampersand codes (&2, &c, &l, etc.), both hex formats, and MiniMessage tags. */
    /** Centers inventory titles using Minecraft's default bitmap-font advance widths. */
    private String centerInventoryTitle(String input) {
        if (input == null || input.isEmpty()) return input;

        int pixelWidth = 0;
        boolean bold = false;
        for (int i = 0; i < input.length();) {
            char c = input.charAt(i);

            // MiniMessage tags (including gradient/color tags) do not render as glyphs.
            if (c == '<') {
                int close = input.indexOf('>', i + 1);
                if (close >= 0) {
                    String tag = input.substring(i + 1, close).toLowerCase(Locale.ROOT);
                    if (tag.equals("bold") || tag.startsWith("bold:")) bold = true;
                    else if (tag.equals("/bold") || tag.equals("reset")) bold = false;
                    i = close + 1;
                    continue;
                }
            }

            // Legacy formatting codes have no visual width.
            if ((c == '&' || c == '\u00a7') && i + 1 < input.length()) {
                char code = Character.toLowerCase(input.charAt(i + 1));
                if (code == 'x' && i + 13 < input.length()) { i += 14; bold = false; continue; }
                if (code == '#' && i + 7 < input.length()) { i += 8; bold = false; continue; }
                if ("0123456789abcdef".indexOf(code) >= 0) { i += 2; bold = false; continue; }
                if (code == 'l') { bold = true; i += 2; continue; }
                if ("mnokr".indexOf(code) >= 0) { if (code == 'r') bold = false; i += 2; continue; }
            }

            // The font's advance is glyph width + one pixel; spaces advance four pixels.
            pixelWidth += minecraftGlyphWidth(c) + (c == ' ' ? 0 : 1) + (bold && c != ' ' ? 1 : 0);
            i++;
        }

        // Chest GUI is 176 px wide. The title begins at x=8, so its center is 80 px
        // from the title origin. Round to the nearest 4 px space advance.
        int spaces = Math.max(0, (int) Math.round((80.0 - pixelWidth / 2.0) / 4.0));
        return " ".repeat(spaces) + input;
    }

    /** Approximate visible glyph widths in Minecraft's default ASCII bitmap font. */
    private int minecraftGlyphWidth(char c) {
        if (c == ' ') return 4;
        return switch (c) {
            case '!', '.', ',', ':', ';', '\'', 'i', '|' -> 1;
            case '`' -> 2;
            case '[', ']', '(', ')', '{', '}', 'f', 't', 'I', '"' -> 3;
            case 'l' -> 2;
            case 'k', 'J', 'r' -> 4;
            case '<', '>', '*', '+', '-', '=', '\\', '_', '~' -> 5;
            case '@', '%', '&', 'M', 'W', 'm', 'w' -> 6;
            default -> 5;
        };
    }

    /** Converts Adventure components to legacy text so Spigot and Paper use the same Bukkit API calls. */
    private String legacy(Component component) {
        return component == null ? "" : LEGACY_SERIALIZER.serialize(component);
    }

    private List<String> legacyLore(List<Component> components) {
        return components == null ? List.of() : components.stream().map(this::legacy).toList();
    }

    private Component parseText(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return MINI_MESSAGE.deserialize(legacyToMiniMessage(input));
    }

    /** Converts Bukkit legacy ampersand colors to MiniMessage while leaving existing MiniMessage tags intact. */
    private String legacyToMiniMessage(String input) {
        // Convert the legacy &#RRGGBB format before ordinary legacy codes.
        String converted = input.replace('§', '&').replaceAll("(?i)&#([0-9a-f]{6})", "<reset><#$1>");

        // Convert the older &#x&R&R&G&G&B&B format.
        Matcher legacyHex = Pattern.compile("(?i)&x(?:&([0-9a-f])){6}").matcher(converted);
        StringBuffer hexBuffer = new StringBuffer();
        while (legacyHex.find()) {
            String hex = legacyHex.group().replaceAll("(?i)&x|&", "");
            legacyHex.appendReplacement(hexBuffer, Matcher.quoteReplacement("<reset><#" + hex + ">"));
        }
        legacyHex.appendTail(hexBuffer);
        converted = hexBuffer.toString();

        Matcher legacy = Pattern.compile("(?i)&([0-9a-fk-or])").matcher(converted);
        StringBuffer result = new StringBuffer();
        while (legacy.find()) {
            String tag = switch (legacy.group(1).toLowerCase(Locale.ROOT)) {
                case "0" -> "<reset><black>";
                case "1" -> "<reset><dark_blue>";
                case "2" -> "<reset><dark_green>";
                case "3" -> "<reset><dark_aqua>";
                case "4" -> "<reset><dark_red>";
                case "5" -> "<reset><dark_purple>";
                case "6" -> "<reset><gold>";
                case "7" -> "<reset><gray>";
                case "8" -> "<reset><dark_gray>";
                case "9" -> "<reset><blue>";
                case "a" -> "<reset><green>";
                case "b" -> "<reset><aqua>";
                case "c" -> "<reset><red>";
                case "d" -> "<reset><light_purple>";
                case "e" -> "<reset><yellow>";
                case "f" -> "<reset><white>";
                case "k" -> "<obfuscated>";
                case "l" -> "<bold>";
                case "m" -> "<strikethrough>";
                case "n" -> "<underlined>";
                case "o" -> "<italic>";
                case "r" -> "<reset>";
                default -> legacy.group();
            };
            legacy.appendReplacement(result, Matcher.quoteReplacement(tag));
        }
        legacy.appendTail(result);
        return result.toString();
    }
}
