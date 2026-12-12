package nl.bimmalord.spawners;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Economy adapters for Bimmalord Spawners.
 *
 * Provider APIs are loaded lazily through reflection. This is intentional: a missing
 * optional economy plugin must not cause a NoClassDefFoundError while Bimmalord Spawners
 * is starting. The economy plugin selected in config must still be installed on the server.
 */
final class EconomyBridge {
    private enum Kind {
        VAULT, VAULTUNLOCKED, PLAYER_POINTS, EXCELLENT_ECONOMY, COINSENGINE,
        VOTING_PLUGIN, ECOBITS, ZESSENTIALS, GEMS_ECONOMY, ULTRA_ECONOMY,
        ECONOMYSHOPGUI, EXP, LEVELS, ITEM, INTERNAL
    }

    private static final String CALLER = "Bimmalord-Spawners";

    private final Plugin plugin;
    private final String configuredProvider;
    private final String currencyId;
    private final Kind kind;
    private final Object api;
    private final Object currency;
    private final Class<?> apiClass;
    private final File balanceFile;
    private final YamlConfiguration balances;
    private final Material itemMaterial;
    private String failureReason;

    private EconomyBridge(Plugin plugin, String configuredProvider, String currencyId, Kind kind,
                          Object api, Object currency, Class<?> apiClass,
                          File balanceFile, YamlConfiguration balances, Material itemMaterial) {
        this.plugin = plugin;
        this.configuredProvider = configuredProvider;
        this.currencyId = currencyId;
        this.kind = kind;
        this.api = api;
        this.currency = currency;
        this.apiClass = apiClass;
        this.balanceFile = balanceFile;
        this.balances = balances;
        this.itemMaterial = itemMaterial;
    }

    static EconomyBridge create(Plugin plugin, String rawSetting, File dataDirectory) {
        String setting = rawSetting == null || rawSetting.isBlank() ? "VAULT" : rawSetting.trim();
        String upper = setting.toUpperCase(Locale.ROOT);
        String type = upper;
        String currencyId = "default";
        int colon = upper.indexOf(':');
        if (colon >= 0) {
            type = upper.substring(0, colon).trim();
            currencyId = setting.substring(colon + 1).trim();
            if (currencyId.isBlank()) throw new IllegalArgumentException("Currency name after ':' cannot be empty");
        }

        if (type.equals("INTERNAL")) {
            File file = new File(dataDirectory, "economy-balances.yml");
            return new EconomyBridge(plugin, setting, "default", Kind.INTERNAL, null, null, null,
                    file, YamlConfiguration.loadConfiguration(file), null);
        }
        if (type.equals("ITEM")) {
            String[] parts = setting.split(":", 3);
            if (parts.length != 3 || !parts[1].equalsIgnoreCase("material")) {
                throw new IllegalArgumentException("Use ITEM:material:<MATERIAL>, for example ITEM:material:DIAMOND");
            }
            Material material = Material.matchMaterial(parts[2]);
            if (material == null || !material.isItem()) throw new IllegalArgumentException("Unknown item currency material: " + parts[2]);
            return new EconomyBridge(plugin, setting, material.name(), Kind.ITEM, null, null, null,
                    null, null, material);
        }

        Kind kind = switch (type) {
            case "VAULT" -> Kind.VAULT;
            case "VAULTUNLOCKED" -> Kind.VAULTUNLOCKED;
            case "PLAYER_POINTS", "PLAYERPOINTS" -> Kind.PLAYER_POINTS;
            case "EXCELLENT_ECONOMY", "EXCELLENTECONOMY" -> Kind.EXCELLENT_ECONOMY;
            case "COINSENGINE", "GAMEPOINTS" -> Kind.COINSENGINE;
            case "VOTING_PLUGIN", "VOTINGPLUGIN" -> Kind.VOTING_PLUGIN;
            case "ECOBITS" -> Kind.ECOBITS;
            case "ZESSENTIALS" -> Kind.ZESSENTIALS;
            case "GEMS_ECONOMY", "GEMSECONOMY" -> Kind.GEMS_ECONOMY;
            case "ULTRA_ECONOMY", "ULTRAECONOMY" -> Kind.ULTRA_ECONOMY;
            case "ECONOMYSHOPGUI", "ECONOMYSHOPGUI-PREMIUM", "ECONOMYSHOPGUI_PREMIUM" -> Kind.ECONOMYSHOPGUI;
            case "EXP", "EXPERIENCE" -> Kind.EXP;
            case "LEVELS", "LEVEL" -> Kind.LEVELS;
            default -> throw new IllegalArgumentException("Unknown economy-provider: " + setting);
        };

        try {
            return switch (kind) {
                case VAULT -> createVault(plugin, setting, currencyId, false);
                case ULTRA_ECONOMY -> {
                    if (!currencyId.equals("default")) throw new IllegalArgumentException("ULTRA_ECONOMY:<currency> is not available through its Vault bridge in this integration. Use ULTRA_ECONOMY for its primary currency.");
                    requirePlugin(plugin, "UltraEconomy");
                    yield createVault(plugin, setting, "default", true);
                }
                case VAULTUNLOCKED -> createVaultUnlocked(plugin, setting, currencyId);
                case PLAYER_POINTS -> createPlayerPoints(plugin, setting);
                case EXCELLENT_ECONOMY -> createExcellentEconomy(plugin, setting, currencyId);
                case COINSENGINE -> createCoinsEngine(plugin, setting, currencyId);
                case VOTING_PLUGIN -> createVotingPlugin(plugin, setting);
                case ECOBITS -> createEcoBits(plugin, setting, currencyId);
                case ZESSENTIALS -> createZEssentials(plugin, setting, currencyId);
                case GEMS_ECONOMY -> createGemsEconomy(plugin, setting, currencyId);
                case ECONOMYSHOPGUI -> createEconomyShopGui(plugin, setting);
                case EXP, LEVELS -> new EconomyBridge(plugin, setting, "default", kind,
                        null, null, null, null, null, null);
                default -> throw new IllegalArgumentException("Unsupported economy provider: " + setting);
            };
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw ex;
        } catch (ReflectiveOperationException | LinkageError ex) {
            throw new IllegalStateException("Could not load " + setting + " API: " + rootMessage(ex), ex);
        }
    }

    private static EconomyBridge createVault(Plugin plugin, String setting, String currencyId, boolean ultra) throws ReflectiveOperationException {
        Plugin vaultPlugin = firstPlugin(plugin, "Vault", "VaultUnlocked", "VaultUnlockedJava8", "UltraEconomy");
        ClassLoader loader = vaultPlugin != null ? vaultPlugin.getClass().getClassLoader()
                : plugin.getClass().getClassLoader();
        Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy", false, loader);
        Object economy = getService(plugin, economyClass);
        if (economy == null) throw new IllegalStateException("No Vault economy service is registered. Install Vault and a Vault-compatible economy plugin.");
        return new EconomyBridge(plugin, setting, currencyId, ultra ? Kind.ULTRA_ECONOMY : Kind.VAULT,
                economy, null, economyClass, null, null, null);
    }

    private static EconomyBridge createVaultUnlocked(Plugin plugin, String setting, String currencyId) throws ReflectiveOperationException {
        Plugin provider = firstPlugin(plugin, "VaultUnlocked", "VaultUnlockedJava8");
        if (provider == null) throw new IllegalStateException("Install VaultUnlocked to use VAULTUNLOCKED.");
        Class<?> economyClass = Class.forName("net.milkbowl.vault2.economy.Economy", false, provider.getClass().getClassLoader());
        Object economy = getService(plugin, economyClass);
        if (economy == null) throw new IllegalStateException("VaultUnlocked v2 economy service is not registered. Check that the installed VaultUnlocked version exposes its v2 API.");
        if (!currencyId.equals("default")) {
            Object supports = invoke(economy, "hasMultiCurrencySupport");
            if (!Boolean.TRUE.equals(supports)) throw new IllegalStateException("The installed VaultUnlocked API does not expose multi-currency support.");
            Object hasCurrency = invoke(economy, "hasCurrency", currencyId);
            if (!Boolean.TRUE.equals(hasCurrency)) throw new IllegalArgumentException("VaultUnlocked currency does not exist: " + currencyId);
        }
        return new EconomyBridge(plugin, setting, currencyId, Kind.VAULTUNLOCKED,
                economy, null, economyClass, null, null, null);
    }

    private static EconomyBridge createPlayerPoints(Plugin plugin, String setting) throws ReflectiveOperationException {
        Plugin provider = requirePlugin(plugin, "PlayerPoints");
        Object api = invoke(provider, "getAPI");
        if (api == null) throw new IllegalStateException("PlayerPoints returned no API instance.");
        return new EconomyBridge(plugin, setting, "default", Kind.PLAYER_POINTS,
                api, null, api.getClass(), null, null, null);
    }

    private static EconomyBridge createVotingPlugin(Plugin plugin, String setting) throws ReflectiveOperationException {
        Plugin provider = requirePlugin(plugin, "VotingPlugin");
        Class<?> hooksClass = loadClass(provider, "com.bencodez.votingplugin.VotingPluginHooks");
        Object hooks = invokeStatic(hooksClass, "getInstance");
        Object userManager = invoke(hooks, "getUserManager");
        return new EconomyBridge(plugin, setting, "default", Kind.VOTING_PLUGIN,
                userManager, null, hooksClass, null, null, null);
    }

    private static EconomyBridge createEcoBits(Plugin plugin, String setting, String currencyId) throws ReflectiveOperationException {
        Plugin provider = requirePlugin(plugin, "EcoBits");
        if (currencyId.equals("default")) throw new IllegalArgumentException("Use ECOBITS:<currency>, for example ECOBITS:tokens.");
        Class<?> currencies = loadClass(provider, "com.willfp.ecobits.currencies.Currencies");
        Object currency = invokeStatic(currencies, "getByID", currencyId);
        if (currency == null) throw new IllegalArgumentException("EcoBits currency does not exist: " + currencyId);
        Class<?> utils = loadClass(provider, "com.willfp.ecobits.currencies.CurrencyUtils");
        return new EconomyBridge(plugin, setting, currencyId, Kind.ECOBITS,
                utils, currency, utils, null, null, null);
    }

    private static EconomyBridge createCoinsEngine(Plugin plugin, String setting, String currencyId) throws ReflectiveOperationException {
        Plugin provider = firstPlugin(plugin, "CoinsEngine", "ExcellentEconomy");
        if (provider == null) throw new IllegalStateException("Install CoinsEngine or ExcellentEconomy to use COINSENGINE.");
        if (currencyId.equals("default")) throw new IllegalArgumentException("Use COINSENGINE:<currency>, for example COINSENGINE:coins.");
        Class<?> apiClass = loadClass(provider, "su.nightexpress.coinsengine.api.CoinsEngineAPI");
        return new EconomyBridge(plugin, setting, currencyId, Kind.COINSENGINE,
                null, null, apiClass, null, null, null);
    }

    private static EconomyBridge createExcellentEconomy(Plugin plugin, String setting, String currencyId) throws ReflectiveOperationException {
        Plugin provider = plugin.getServer().getPluginManager().getPlugin("ExcellentEconomy");
        if (provider == null) return createCoinsEngine(plugin, setting, currencyId);
        if (currencyId.equals("default")) throw new IllegalArgumentException("Use EXCELLENT_ECONOMY:<currency>, for example EXCELLENT_ECONOMY:coins.");
        Class<?> apiClass = loadClass(provider, "su.nightexpress.excellenteconomy.api.ExcellentEconomyAPI");
        Object api = getService(plugin, apiClass);
        if (api == null) throw new IllegalStateException("ExcellentEconomy API service is not registered.");
        return new EconomyBridge(plugin, setting, currencyId, Kind.EXCELLENT_ECONOMY,
                api, null, apiClass, null, null, null);
    }

    private static EconomyBridge createZEssentials(Plugin plugin, String setting, String currencyId) throws ReflectiveOperationException {
        Plugin provider = requirePlugin(plugin, "zEssentials");
        if (currencyId.equals("default")) throw new IllegalArgumentException("Use ZESSENTIALS:<currency>, for example ZESSENTIALS:money.");
        Object manager = invoke(provider, "getEconomyManager");
        Object found = invoke(manager, "getEconomy", currencyId);
        Object economy = found instanceof Optional<?> optional ? optional.orElse(null) : found;
        if (economy == null) throw new IllegalArgumentException("zEssentials currency does not exist: " + currencyId);
        return new EconomyBridge(plugin, setting, currencyId, Kind.ZESSENTIALS,
                manager, economy, manager.getClass(), null, null, null);
    }

    /**
     * Uses the default economy provider configured inside EconomyShopGUI itself.
     * EconomyShopGUI and EconomyShopGUI-Premium expose the same public API, so the
     * generic selector detects either edition while the Premium selector requires it.
     */
    private static EconomyBridge createEconomyShopGui(Plugin plugin, String setting) throws ReflectiveOperationException {
        boolean premiumOnly = setting.equalsIgnoreCase("ECONOMYSHOPGUI-PREMIUM")
                || setting.equalsIgnoreCase("ECONOMYSHOPGUI_PREMIUM");
        Plugin shopPlugin;
        if (premiumOnly) {
            shopPlugin = requirePlugin(plugin, "EconomyShopGUI-Premium");
        } else {
            shopPlugin = firstPlugin(plugin, "EconomyShopGUI-Premium", "EconomyShopGUI");
            if (shopPlugin == null) {
                throw new IllegalStateException("Install EconomyShopGUI or EconomyShopGUI-Premium to use " + setting + ".");
            }
        }

        Class<?> hookClass = loadClass(shopPlugin, "me.gypopo.economyshopgui.api.EconomyShopGUIHook");
        // The API documents null as the selector for EconomyShopGUI's configured default economy.
        Object economyProvider = invokeStatic(hookClass, "getEcon", (Object) null);
        if (economyProvider == null) {
            throw new IllegalStateException("EconomyShopGUI did not expose its default economy provider. Check its economy-provider setting and API version (free 3.9+ / Premium 1.12+).");
        }
        Object decimalSupport = invoke(economyProvider, "isDecimal");
        return new EconomyBridge(plugin, setting, "default", Kind.ECONOMYSHOPGUI,
                economyProvider, Boolean.TRUE.equals(decimalSupport), hookClass, null, null, null);
    }

    private static EconomyBridge createGemsEconomy(Plugin plugin, String setting, String currencyId) throws ReflectiveOperationException {
        Plugin provider = firstPlugin(plugin, "GemsEconomyReloaded", "GemsEconomy");
        if (provider == null) throw new IllegalStateException("Install GemsEconomy Reloaded to use GEMS_ECONOMY:<currency>. The original GemsEconomy API is not guaranteed to be compatible.");
        if (currencyId.equals("default")) throw new IllegalArgumentException("Use GEMS_ECONOMY:<currency>, for example GEMS_ECONOMY:gems.");
        Class<?> apiClass = loadClass(provider, "com.minekarta.gemseconomyreloaded.api.GemsEconomyAPI");
        Object api = apiClass.getDeclaredConstructor().newInstance();
        Object currency = invoke(api, "getCurrency", currencyId);
        if (currency == null) throw new IllegalArgumentException("GemsEconomy currency does not exist: " + currencyId);
        return new EconomyBridge(plugin, setting, currencyId, Kind.GEMS_ECONOMY,
                api, currency, apiClass, null, null, null);
    }

    double getBalance(Player player) {
        if (player == null) return 0.0;
        try {
            return switch (kind) {
                case INTERNAL -> balances.getDouble("balances." + player.getUniqueId(), 0.0);
                case VAULT, ULTRA_ECONOMY -> number(invoke(api, "getBalance", (OfflinePlayer) player));
                case ECONOMYSHOPGUI -> number(invoke(api, "getBalance", (OfflinePlayer) player));
                case VAULTUNLOCKED -> getVaultUnlockedBalance(player);
                case PLAYER_POINTS -> number(invokeAlternatives(api, "look", new Object[]{player.getUniqueId()}, new Object[]{player.getName()}));
                case VOTING_PLUGIN -> number(invoke(getVotingUser(player), "getPoints"));
                case ECOBITS -> number(invokeStatic(apiClass, "getBalance", (OfflinePlayer) player, currency));
                case COINSENGINE -> number(invokeStatic(apiClass, "getBalance", player.getUniqueId(), currencyId));
                case EXCELLENT_ECONOMY -> number(await(invoke(api, "getBalanceAsync", player.getUniqueId(), currencyId)));
                case ZESSENTIALS -> number(invoke(api, "getBalance", (OfflinePlayer) player, currency));
                case GEMS_ECONOMY -> number(invoke(api, "getBalance", player.getUniqueId(), currency));
                case EXP -> currentTotalExperience(player);
                case LEVELS -> player.getLevel();
                case ITEM -> countItems(player, itemMaterial);
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            recordFailure("Balance lookup failed for " + configuredProvider + ": " + rootMessage(ex));
            return 0.0;
        }
    }

    boolean has(Player player, double amount) {
        if (!Double.isFinite(amount) || amount < 0.0) return false;
        if (usesWholeUnits() && amount != Math.rint(amount)) return false;
        return getBalance(player) + 1.0E-9 >= amount;
    }

    PaymentResult withdrawPlayer(Player player, double amount) {
        if (player == null || !Double.isFinite(amount) || amount < 0.0) return new PaymentResult(false, "Invalid transaction amount");
        if (usesWholeUnits() && amount != Math.rint(amount)) return new PaymentResult(false, "This economy provider only supports whole-number amounts");
        if (amount == 0.0) return new PaymentResult(true, "Success");
        if (!has(player, amount)) return new PaymentResult(false, "Insufficient funds");
        try {
            boolean success = switch (kind) {
                case INTERNAL -> { saveInternalBalance(player.getUniqueId(), getBalance(player) - amount); yield true; }
                case VAULT, ULTRA_ECONOMY -> responseSuccess(invoke(api, "withdrawPlayer", (OfflinePlayer) player, amount));
                case ECONOMYSHOPGUI -> { invoke(api, "withdrawBalance", (OfflinePlayer) player, amount); yield true; }
                case VAULTUNLOCKED -> vaultUnlockedTransaction(player, amount, false);
                case PLAYER_POINTS -> booleanResult(invokeAlternatives(api, "take", new Object[]{player.getUniqueId(), (int) amount}, new Object[]{player.getName(), (int) amount}));
                case VOTING_PLUGIN -> booleanResult(invoke(getVotingUser(player), "removePoints", (int) amount));
                case ECOBITS -> { invokeStatic(apiClass, "adjustBalance", (OfflinePlayer) player, currency, BigDecimal.valueOf(-amount)); yield true; }
                case COINSENGINE -> booleanResult(invokeStatic(apiClass, "removeBalance", player.getUniqueId(), currencyId, amount));
                case EXCELLENT_ECONOMY -> excellentTransaction(player, amount, false);
                case ZESSENTIALS -> booleanResult(invoke(api, "withdraw", player.getUniqueId(), currency, BigDecimal.valueOf(amount), "Bimmalord Spawners purchase"));
                case GEMS_ECONOMY -> { invoke(api, "withdraw", player.getUniqueId(), amount, currency); yield true; }
                case EXP -> { setTotalExperience(player, (int) Math.round(currentTotalExperience(player) - amount)); yield true; }
                case LEVELS -> { player.setLevel(Math.max(0, player.getLevel() - (int) amount)); yield true; }
                case ITEM -> { removeItems(player, itemMaterial, (int) amount); yield true; }
            };
            return new PaymentResult(success, success ? "Success" : "Economy provider rejected the withdrawal");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            String error = "Economy withdrawal failed for " + configuredProvider + ": " + rootMessage(ex);
            recordFailure(error);
            return new PaymentResult(false, error);
        }
    }

    boolean deposit(Player player, double amount, String reason) {
        if (player == null || !Double.isFinite(amount) || amount < 0.0) return false;
        if (usesWholeUnits() && amount != Math.rint(amount)) return false;
        if (amount == 0.0) return true;
        String detail = reason == null ? "Bimmalord Spawners deposit" : reason;
        try {
            return switch (kind) {
                case INTERNAL -> { saveInternalBalance(player.getUniqueId(), getBalance(player) + amount); yield true; }
                case VAULT, ULTRA_ECONOMY -> responseSuccess(invoke(api, "depositPlayer", (OfflinePlayer) player, amount));
                case ECONOMYSHOPGUI -> { invoke(api, "depositBalance", (OfflinePlayer) player, amount); yield true; }
                case VAULTUNLOCKED -> vaultUnlockedTransaction(player, amount, true);
                case PLAYER_POINTS -> booleanResult(invokeAlternatives(api, "give", new Object[]{player.getUniqueId(), (int) amount}, new Object[]{player.getName(), (int) amount}));
                case VOTING_PLUGIN -> booleanResult(invoke(getVotingUser(player), "addPoints", (int) amount));
                case ECOBITS -> { invokeStatic(apiClass, "adjustBalance", (OfflinePlayer) player, currency, BigDecimal.valueOf(amount)); yield true; }
                case COINSENGINE -> booleanResult(invokeStatic(apiClass, "addBalance", player.getUniqueId(), currencyId, amount));
                case EXCELLENT_ECONOMY -> excellentTransaction(player, amount, true);
                case ZESSENTIALS -> booleanResult(invoke(api, "deposit", player.getUniqueId(), currency, BigDecimal.valueOf(amount), detail));
                case GEMS_ECONOMY -> { invoke(api, "deposit", player.getUniqueId(), amount, currency); yield true; }
                case EXP -> { setTotalExperience(player, (int) Math.round(currentTotalExperience(player) + amount)); yield true; }
                case LEVELS -> { player.setLevel(player.getLevel() + (int) amount); yield true; }
                case ITEM -> { giveItems(player, itemMaterial, (int) amount); yield true; }
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            recordFailure("Economy deposit failed for " + configuredProvider + ": " + rootMessage(ex));
            return false;
        }
    }

    String format(double amount) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        return new DecimalFormat("#,##0.00", symbols).format(amount);
    }

    String getConfiguredProvider() { return configuredProvider; }
    String getFailureReason() { return failureReason; }

    private boolean usesWholeUnits() {
        return kind == Kind.PLAYER_POINTS || kind == Kind.VOTING_PLUGIN || kind == Kind.EXP
                || kind == Kind.LEVELS || kind == Kind.ITEM
                || (kind == Kind.ECONOMYSHOPGUI && !Boolean.TRUE.equals(currency));
    }

    private double getVaultUnlockedBalance(Player player) throws ReflectiveOperationException {
        if (currencyId.equals("default")) return number(invoke(api, "balance", CALLER, player.getUniqueId()));
        return number(invoke(api, "balance", CALLER, player.getUniqueId(), player.getWorld().getName(), currencyId));
    }

    private boolean vaultUnlockedTransaction(Player player, double amount, boolean deposit) throws ReflectiveOperationException {
        Object response;
        BigDecimal value = BigDecimal.valueOf(amount);
        if (currencyId.equals("default")) {
            response = invoke(api, deposit ? "deposit" : "withdraw", CALLER, player.getUniqueId(), value);
        } else {
            response = invoke(api, deposit ? "deposit" : "withdraw", CALLER, player.getUniqueId(), player.getWorld().getName(), currencyId, value);
        }
        return responseSuccess(response);
    }

    private boolean excellentTransaction(Player player, double amount, boolean deposit) throws ReflectiveOperationException {
        String[] contextClassNames = {
                "su.nightexpress.excellenteconomy.api.currency.operation.OperationContext",
                "su.nightexpress.excellenteconomy.api.operation.OperationContext",
                "su.nightexpress.excellenteconomy.api.OperationContext"
        };
        Class<?> contextClass = null;
        for (String name : contextClassNames) {
            try { contextClass = Class.forName(name, false, apiClass.getClassLoader()); break; }
            catch (ClassNotFoundException ignored) { }
        }
        if (contextClass == null) throw new ClassNotFoundException("ExcellentEconomy OperationContext class was not found");
        Object context = invokeStatic(contextClass, "custom", "Bimmalord Spawners transaction");
        Object future = invoke(api, deposit ? "depositAsync" : "withdrawAsync",
                player.getUniqueId(), currencyId, amount, context);
        Object result = await(future);
        return booleanResult(invoke(result, "success"));
    }

    private Object getVotingUser(Player player) throws ReflectiveOperationException {
        Object user = invoke(api, "getVotingPluginUser", player.getUniqueId());
        if (user == null) throw new IllegalStateException("VotingPlugin has no user record for " + player.getName());
        return user;
    }

    private void saveInternalBalance(UUID uuid, double value) {
        balances.set("balances." + uuid, Math.max(0.0, value));
        try {
            File parent = balanceFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Could not create economy data directory");
            balances.save(balanceFile);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not save internal economy balance: " + ex.getMessage(), ex);
        }
    }

    private static int countItems(Player player, Material material) {
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == material) total += item.getAmount();
        }
        return total;
    }

    private static void removeItems(Player player, Material material, int amount) {
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType() != material) continue;
            int take = Math.min(remaining, item.getAmount());
            int left = item.getAmount() - take;
            if (left <= 0) contents[i] = null;
            else item.setAmount(left);
            remaining -= take;
        }
        player.getInventory().setStorageContents(contents);
    }

    private static void giveItems(Player player, Material material, int amount) {
        ItemStack stack = new ItemStack(material, 1);
        int remaining = amount;
        while (remaining > 0) {
            int give = Math.min(remaining, stack.getMaxStackSize());
            var overflow = player.getInventory().addItem(new ItemStack(material, give));
            overflow.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            remaining -= give;
        }
    }

    private static int currentTotalExperience(Player player) {
        return Math.max(0, player.getTotalExperience());
    }

    private static void setTotalExperience(Player player, int total) {
        int remaining = Math.max(0, total);
        int level = 0;
        while (level < 21863 && totalExperienceAtLevel(level + 1) <= remaining) level++;
        int base = totalExperienceAtLevel(level);
        int needed = experienceToNextLevel(level);
        int intoLevel = Math.max(0, remaining - base);
        player.setLevel(level);
        player.setExp(needed <= 0 ? 0.0f : Math.min(0.999f, (float) intoLevel / (float) needed));
        player.setTotalExperience(remaining);
    }

    private static int totalExperienceAtLevel(int level) {
        if (level <= 16) return level * level + 6 * level;
        if (level <= 31) return (int) Math.floor(2.5 * level * level - 40.5 * level + 360);
        return (int) Math.floor(4.5 * level * level - 162.5 * level + 2220);
    }

    private static int experienceToNextLevel(int level) {
        if (level >= 0 && level <= 15) return 2 * level + 7;
        if (level <= 30) return 5 * level - 38;
        return 9 * level - 158;
    }

    private void recordFailure(String message) {
        failureReason = message;
        plugin.getLogger().warning(message);
    }

    private static Plugin requirePlugin(Plugin plugin, String name) {
        Plugin provider = plugin.getServer().getPluginManager().getPlugin(name);
        if (provider == null || !provider.isEnabled()) throw new IllegalStateException("Required economy plugin '" + name + "' is not installed or enabled.");
        return provider;
    }

    private static Plugin firstPlugin(Plugin plugin, String... names) {
        for (String name : names) {
            Plugin provider = plugin.getServer().getPluginManager().getPlugin(name);
            if (provider != null && provider.isEnabled()) return provider;
        }
        return null;
    }

    private static Class<?> loadClass(Plugin provider, String name) throws ClassNotFoundException {
        return Class.forName(name, false, provider.getClass().getClassLoader());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Object getService(Plugin plugin, Class<?> serviceClass) {
        RegisteredServiceProvider registration = plugin.getServer().getServicesManager().getRegistration((Class) serviceClass);
        return registration == null ? null : registration.getProvider();
    }

    private static Object await(Object value) throws ReflectiveOperationException {
        if (value instanceof CompletableFuture<?> future) return future.join();
        if (value != null && value.getClass().getName().startsWith("java.util.concurrent.")) return invoke(value, "join");
        return value;
    }

    private static double number(Object value) {
        if (value instanceof Number number) return number.doubleValue();
        if (value instanceof BigDecimal decimal) return decimal.doubleValue();
        throw new IllegalStateException("Economy provider returned a non-numeric balance: " + (value == null ? "null" : value.getClass().getName()));
    }

    private static boolean booleanResult(Object value) {
        return value == null || Boolean.TRUE.equals(value);
    }

    private static boolean responseSuccess(Object response) throws ReflectiveOperationException {
        if (response == null) return false;
        try {
            Object result = invoke(response, "transactionSuccess");
            return Boolean.TRUE.equals(result);
        } catch (NoSuchMethodException ignored) {
            Object type;
            try { type = invoke(response, "getType"); }
            catch (NoSuchMethodException ignoredAgain) { type = invoke(response, "type"); }
            return "SUCCESS".equalsIgnoreCase(String.valueOf(type));
        }
    }

    private static Object invokeAlternatives(Object target, String methodName, Object[]... alternatives) throws ReflectiveOperationException {
        ReflectiveOperationException last = null;
        for (Object[] args : alternatives) {
            try { return invoke(target, methodName, args); }
            catch (NoSuchMethodException ex) { last = ex; }
        }
        throw last == null ? new NoSuchMethodException("No compatible method found for " + methodName) : last;
    }

    private static Object invokeStatic(Class<?> type, String methodName, Object... args) throws ReflectiveOperationException {
        return invokeMethod(type, null, methodName, args, true);
    }

    private static Object invoke(Object target, String methodName, Object... args) throws ReflectiveOperationException {
        if (target == null) throw new IllegalStateException("Economy API object is null while calling " + methodName);
        return invokeMethod(target.getClass(), target, methodName, args, false);
    }

    private static Object invokeMethod(Class<?> type, Object target, String methodName, Object[] args, boolean requireStatic) throws ReflectiveOperationException {
        Method best = null;
        for (Method method : type.getMethods()) {
            if (!method.getName().equals(methodName) || method.getParameterCount() != args.length) continue;
            if (requireStatic != Modifier.isStatic(method.getModifiers())) continue;
            Class<?>[] params = method.getParameterTypes();
            boolean matches = true;
            for (int i = 0; i < params.length; i++) {
                if (args[i] == null) continue;
                if (!wrap(params[i]).isAssignableFrom(args[i].getClass())) { matches = false; break; }
            }
            if (matches) { best = method; break; }
        }
        if (best == null) throw new NoSuchMethodException(type.getName() + "." + methodName + " with " + args.length + " arguments");
        try {
            return best.invoke(target, args);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new ReflectiveOperationException(cause == null ? ex.getMessage() : cause.getMessage(), cause == null ? ex : cause);
        }
    }

    private static Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == boolean.class) return Boolean.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == double.class) return Double.class;
        if (type == float.class) return Float.class;
        if (type == short.class) return Short.class;
        if (type == byte.class) return Byte.class;
        if (type == char.class) return Character.class;
        return type;
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) current = current.getCause();
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    static final class PaymentResult {
        public final String errorMessage;
        private final boolean success;
        private PaymentResult(boolean success, String errorMessage) {
            this.success = success;
            this.errorMessage = errorMessage;
        }
        boolean transactionSuccess() { return success; }
    }
}
