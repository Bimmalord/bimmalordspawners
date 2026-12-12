package nl.bimmalord.spawners.api;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.EntityType;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Immutable snapshot of a Bimmalord-managed placed spawner.
 *
 * <p>The snapshot is safe to retain and read from another thread. It contains no live
 * Bukkit block or world state. Use {@link #getLoadedLocation()} when a live Location is
 * needed; it returns empty if the world or chunk is not currently loaded.</p>
 *
 * @param ownerId UUID of the player who owns the spawner
 * @param worldName name of the world containing the spawner
 * @param x block X coordinate
 * @param y block Y coordinate
 * @param z block Z coordinate
 * @param entityType entity spawned by the spawner
 * @param tier upgrade tier, where -1 means unupgraded and 0-6 are configured tiers
 * @param stackSize number of spawners represented by this placed block
 * @param intervalLevel spawn-interval upgrade level
 */
public record SpawnerData(
        UUID ownerId,
        String worldName,
        int x,
        int y,
        int z,
        EntityType entityType,
        int tier,
        int stackSize,
        int intervalLevel
) {
    public SpawnerData {
        Objects.requireNonNull(ownerId, "ownerId");
        Objects.requireNonNull(worldName, "worldName");
        Objects.requireNonNull(entityType, "entityType");
        if (stackSize < 1) throw new IllegalArgumentException("stackSize must be at least 1");
        if (tier < -1 || tier > 6) throw new IllegalArgumentException("tier must be between -1 and 6");
        if (intervalLevel < 0 || intervalLevel > 7) throw new IllegalArgumentException("intervalLevel must be between 0 and 7");
    }

    /**
     * Resolves this snapshot to a Bukkit Location only when its world and chunk are
     * already loaded. This method never loads a chunk and must be called on the primary
     * server thread.
     */
    public Optional<Location> getLoadedLocation() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("SpawnerData.getLoadedLocation() must be called on the primary server thread.");
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null || !world.isChunkLoaded(x >> 4, z >> 4)) return Optional.empty();
        return Optional.of(new Location(world, x, y, z));
    }
}
