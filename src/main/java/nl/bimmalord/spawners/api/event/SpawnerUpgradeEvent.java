package nl.bimmalord.spawners.api.event;

import nl.bimmalord.spawners.api.SpawnerData;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** Fired after a managed spawner stack has successfully purchased a tier upgrade. */
public final class SpawnerUpgradeEvent extends SpawnerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final int previousTier;
    private final int newTier;
    private final double price;

    public SpawnerUpgradeEvent(SpawnerData data, Player player, int previousTier, int newTier, double price) {
        super(data, player);
        this.previousTier = previousTier;
        this.newTier = newTier;
        this.price = price;
    }

    public int getPreviousTier() { return previousTier; }
    public int getNewTier() { return newTier; }
    public double getPrice() { return price; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
