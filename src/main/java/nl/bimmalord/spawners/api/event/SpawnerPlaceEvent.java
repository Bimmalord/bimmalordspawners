package nl.bimmalord.spawners.api.event;

import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** Fired after a Bimmalord-managed spawner item has been placed and initialized. */
public final class SpawnerPlaceEvent extends SpawnerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public SpawnerPlaceEvent(SpawnerData data, Player player) {
        super(data, player);
    }

    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
