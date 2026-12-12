package nl.bimmalord.spawners.api.event;

import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** Fired after a managed spawner stack has successfully purchased an interval upgrade. */
public final class SpawnerIntervalUpgradeEvent extends SpawnerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final int previousLevel;
    private final int newLevel;
    private final double price;

    public SpawnerIntervalUpgradeEvent(SpawnerData data, Player player, int previousLevel, int newLevel, double price) {
        super(data, player);
        this.previousLevel = previousLevel;
        this.newLevel = newLevel;
        this.price = price;
    }

    public int getPreviousLevel() { return previousLevel; }
    public int getNewLevel() { return newLevel; }
    public double getPrice() { return price; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
