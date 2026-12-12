package nl.bimmalord.spawners.integration;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import nl.bimmalord.spawners.BimmalordSpawners;
import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.OfflinePlayer;

import java.util.List;

/** Internal PlaceholderAPI expansion. Placeholder values use cached immutable snapshots. */
public final class BimmalordSpawnersExpansion extends PlaceholderExpansion {
    private final BimmalordSpawners plugin;

    public BimmalordSpawnersExpansion(BimmalordSpawners plugin) {
        this.plugin = plugin;
    }

    @Override public String getAuthor() { return "Bimmalord"; }
    @Override public String getIdentifier() { return "bimmalordspawners"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null || player.getUniqueId() == null || plugin.getAPI() == null) return "0";
        List<SpawnerData> spawners = plugin.getAPI().getSpawners(player.getUniqueId());

        return switch (params.toLowerCase(java.util.Locale.ROOT)) {
            case "spawners", "total_spawners" -> String.valueOf(spawners.stream().mapToLong(SpawnerData::stackSize).sum());
            case "stacks", "total_stacks" -> String.valueOf(spawners.size());
            case "tier", "highest_tier" -> String.valueOf(spawners.stream().mapToInt(SpawnerData::tier).max().orElse(-1));
            case "interval", "highest_interval" -> String.valueOf(spawners.stream().mapToInt(SpawnerData::intervalLevel).max().orElse(0));
            case "upgraded_stacks" -> String.valueOf(spawners.stream().filter(data -> data.tier() >= 0).count());
            case "unupgraded_stacks" -> String.valueOf(spawners.stream().filter(data -> data.tier() < 0).count());
            default -> null;
        };
    }
}
