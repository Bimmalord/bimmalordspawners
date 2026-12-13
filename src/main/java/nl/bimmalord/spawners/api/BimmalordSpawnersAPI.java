package nl.bimmalord.spawners.api;

import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Public integration service for other Bukkit/Paper plugins.
 *
 * <p>Read-only snapshot and count methods are backed by immutable cached data and may
 * be called from asynchronous contexts. Methods that inspect or modify live Bukkit
 * objects ({@link #getSpawnerAt(Location)}, {@link #isManagedSpawnerItem(ItemStack)},
 * {@link #setSpawnerData(Location, int, int, int)},
 * {@link #createSpawnerItem(UUID, int, int, int)}, and
 * {@link #giveSpawnerItems(Player, int, int, int)}) must be called on the server's
 * primary thread.</p>
 */
public interface BimmalordSpawnersAPI {
    /** Returns immutable snapshots of all indexed spawner stacks owned by the UUID. */
    List<SpawnerData> getSpawners(UUID ownerId);

    /** Returns the managed spawner at a loaded location, or empty for vanilla/unloaded blocks. */
    Optional<SpawnerData> getSpawnerAt(Location location);

    /** Returns true only for a placed spawner registered as Bimmalord-managed. */
    boolean isManagedSpawner(Location location);

    /**
     * Sets the stack size, tier and interval level of an existing managed spawner.
     * This is a trusted administrative integration operation: it bypasses player permission
     * checks and normal upgrade pricing, does not drop items when the stack size is reduced,
     * and does not fire purchase events.
     * Must be called on the primary server thread. Returns false for invalid values or
     * when the location is not a loaded Bimmalord-managed spawner.
     */
    boolean setSpawnerData(Location location, int stackSize, int tier, int intervalLevel);

    /** Returns the number of placed managed spawner blocks (stack locations) owned by a player. */
    int getSpawnerStackCount(UUID ownerId);

    /** Returns the sum of all individual spawners represented by the player's placed stacks. */
    long getTotalSpawnerCount(UUID ownerId);

    /** Returns the highest tier owned, or -1 when the player has no upgraded spawner. */
    int getHighestTier(UUID ownerId);

    /** Returns the highest interval-upgrade level owned, or zero when none are owned. */
    int getHighestIntervalLevel(UUID ownerId);

    /** Returns whether the supplied item is a Bimmalord-managed spawner item. */
    boolean isManagedSpawnerItem(ItemStack item);

    /**
     * Creates a managed Iron Golem spawner item bound to the specified owner.
     *
     * @param ownerId owner UUID to bind to the item
     * @param stackSize number of spawners represented by this item (1 through configured max-stack)
     * @param tier -1 for unupgraded, otherwise 0 through 6
     * @param intervalLevel interval level (0 through 7)
     */
    ItemStack createSpawnerItem(UUID ownerId, int stackSize, int tier, int intervalLevel);

    /** Creates a managed spawner item for the requested entity type (IRON_GOLEM is currently the only supported entity type). */
    ItemStack createSpawnerItem(EntityType entityType, UUID ownerId, int stackSize, int tier, int intervalLevel);

    /**
     * Gives a total number of Iron Golem spawners to an online player, splitting them into
     * legal item stacks and dropping inventory overflow naturally.
     *
     * @return false when the amount or upgrade values are invalid
     */
    boolean giveSpawnerItems(Player player, int totalSpawnerCount, int tier, int intervalLevel);

    /** Gives a total number of the requested entity type to an online player (IRON_GOLEM is currently the only supported entity type). */
    boolean giveSpawnerItems(Player player, EntityType entityType, int totalSpawnerCount, int tier, int intervalLevel);
}
