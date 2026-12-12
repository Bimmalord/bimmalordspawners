package nl.bimmalord.spawners.api.impl;

import nl.bimmalord.spawners.BimmalordSpawners;
import nl.bimmalord.spawners.api.BimmalordSpawnersAPI;
import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Internal implementation of the public integration service. */
public final class BimmalordSpawnersAPIImpl implements BimmalordSpawnersAPI {
    private final BimmalordSpawners plugin;

    public BimmalordSpawnersAPIImpl(BimmalordSpawners plugin) {
        this.plugin = plugin;
    }

    @Override public List<SpawnerData> getSpawners(UUID ownerId) { return plugin.apiGetSpawners(ownerId); }
    @Override public Optional<SpawnerData> getSpawnerAt(Location location) { return plugin.apiGetSpawnerAt(location); }
    @Override public boolean isManagedSpawner(Location location) { return getSpawnerAt(location).isPresent(); }
    @Override public boolean setSpawnerData(Location location, int stackSize, int tier, int intervalLevel) {
        return plugin.apiSetSpawnerData(location, stackSize, tier, intervalLevel);
    }
    @Override public int getSpawnerStackCount(UUID ownerId) { return getSpawners(ownerId).size(); }
    @Override public long getTotalSpawnerCount(UUID ownerId) {
        return getSpawners(ownerId).stream().mapToLong(SpawnerData::stackSize).sum();
    }
    @Override public int getHighestTier(UUID ownerId) {
        return getSpawners(ownerId).stream().mapToInt(SpawnerData::tier).max().orElse(-1);
    }
    @Override public int getHighestIntervalLevel(UUID ownerId) {
        return getSpawners(ownerId).stream().mapToInt(SpawnerData::intervalLevel).max().orElse(0);
    }
    @Override public boolean isManagedSpawnerItem(ItemStack item) { return plugin.apiIsManagedSpawnerItem(item); }
    @Override public ItemStack createSpawnerItem(UUID ownerId, int stackSize, int tier, int intervalLevel) {
        return createSpawnerItem(EntityType.IRON_GOLEM, ownerId, stackSize, tier, intervalLevel);
    }
    @Override public ItemStack createSpawnerItem(EntityType entityType, UUID ownerId, int stackSize, int tier, int intervalLevel) {
        return plugin.apiCreateSpawnerItem(entityType, ownerId, stackSize, tier, intervalLevel);
    }
    @Override public boolean giveSpawnerItems(Player player, int totalSpawnerCount, int tier, int intervalLevel) {
        return giveSpawnerItems(player, EntityType.IRON_GOLEM, totalSpawnerCount, tier, intervalLevel);
    }
    @Override public boolean giveSpawnerItems(Player player, EntityType entityType, int totalSpawnerCount, int tier, int intervalLevel) {
        return plugin.apiGiveSpawnerItems(player, entityType, totalSpawnerCount, tier, intervalLevel);
    }
}
