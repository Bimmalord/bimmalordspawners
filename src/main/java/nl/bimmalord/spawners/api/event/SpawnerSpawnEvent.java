package nl.bimmalord.spawners.api.event;

import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.Location;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/**
 * Fired immediately before a managed spawner creates its entity.
 * Other plugins may cancel this event to prevent this individual spawn attempt.
 */
public final class SpawnerSpawnEvent extends SpawnerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Location spawnLocation;
    private boolean cancelled;

    public SpawnerSpawnEvent(SpawnerData data, Location spawnLocation) {
        super(data, null);
        this.spawnLocation = spawnLocation.clone();
    }

    /** Returns a copy of the proposed entity spawn location. */
    public Location getSpawnLocation() { return spawnLocation.clone(); }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
