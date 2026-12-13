package nl.bimmalord.spawners.api.event;

import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

import java.util.Objects;

/** Base type shared by BimmalordSpawners custom events. */
public abstract class SpawnerEvent extends Event {
    private final SpawnerData spawnerData;
    private final Player player;

    protected SpawnerEvent(SpawnerData spawnerData, Player player) {
        this.spawnerData = Objects.requireNonNull(spawnerData, "spawnerData");
        this.player = player;
    }

    /** Returns the immutable spawner snapshot associated with this event. */
    public SpawnerData getSpawnerData() {
        return spawnerData;
    }

    /** Returns the player responsible for the action, or null for automatic spawns. */
    public Player getPlayer() {
        return player;
    }
}
