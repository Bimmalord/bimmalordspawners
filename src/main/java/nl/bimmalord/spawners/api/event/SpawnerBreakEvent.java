package nl.bimmalord.spawners.api.event;

import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** Fired after a managed spawner has been mined successfully. */
public final class SpawnerBreakEvent extends SpawnerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final int removedCount;
    private final boolean wholeStack;

    public SpawnerBreakEvent(SpawnerData data, Player player, int removedCount, boolean wholeStack) {
        super(data, player);
        this.removedCount = Math.max(1, removedCount);
        this.wholeStack = wholeStack;
    }

    public int getRemovedCount() { return removedCount; }
    public boolean isWholeStack() { return wholeStack; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
