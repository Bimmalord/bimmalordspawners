package nl.bimmalord.spawners.api.event;

import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** Fired after managed spawner units have been merged into an existing stack. */
public final class SpawnerMergeEvent extends SpawnerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final int addedCount;

    public SpawnerMergeEvent(SpawnerData data, Player player, int addedCount) {
        super(data, player);
        this.addedCount = Math.max(1, addedCount);
    }

    public int getAddedCount() { return addedCount; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
