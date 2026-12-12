# BimmalordSpawners-26.4.1 integration API (plugin release 26.4.1)

The public `BimmalordSpawnersAPI` interface and custom event classes are included in the main plugin JAR.

## Accessing the API

Add `BimmalordSpawners` to the integrating plugin's `softdepend` list and compile against
`BimmalordSpawners-26.4.1.jar` (for example, keep a copy in the integrating project's `libs/`
folder and add it as a `compileOnly` dependency). Do not shade or relocate the API classes.

```java
RegisteredServiceProvider<BimmalordSpawnersAPI> registration =
        Bukkit.getServicesManager().getRegistration(BimmalordSpawnersAPI.class);
if (registration != null) {
    BimmalordSpawnersAPI api = registration.getProvider();
    List<SpawnerData> spawners = api.getSpawners(player.getUniqueId());

    long totalIndividualSpawners = api.getTotalSpawnerCount(player.getUniqueId());
    int placedStackCount = api.getSpawnerStackCount(player.getUniqueId());
}
```

`SpawnerData` is an immutable record containing owner UUID, world name, coordinates, entity type,
tier, stack size and interval-upgrade level. Integrations may alternatively obtain the plugin
instance by name (`BimmalordSpawners`) and call `getAPI()` directly; the ServicesManager route
avoids coupling to the main plugin class. `getSpawners(UUID)` returns an immutable cached
snapshot list and is safe for asynchronous reads. It does not load chunks. `getSpawnerAt(Location)`
reads a live block, returns empty when the block is not managed or its chunk is unloaded, and must
be called on the primary server thread. `SpawnerData.getLoadedLocation()` also requires the primary
thread and never loads a chunk.

The API supports:

- `getSpawners(UUID)`, `getSpawnerAt(Location)`, `isManagedSpawner(Location)`
- `getSpawnerStackCount(UUID)`, `getTotalSpawnerCount(UUID)`
- `getHighestTier(UUID)`, `getHighestIntervalLevel(UUID)`
- `setSpawnerData(Location, int, int, int)` (primary server thread; trusted integrations only)
- `isManagedSpawnerItem(ItemStack)` (primary server thread)
- `createSpawnerItem(UUID, int, int, int)` and the overload with an `EntityType`
- `giveSpawnerItems(Player, int, int, int)` and the overload with an `EntityType`

`getSpawnerAt`, `setSpawnerData`, item inspection, and creation/giving methods must run on the primary
thread. The short creation/giving overloads use `IRON_GOLEM`. This plugin version currently supports
managed Iron Golem spawners only; overloads accepting `EntityType` are provided for forward
compatibility and reject unsupported entity types. Items are owner-bound and use the same
persistent-data keys as the plugin's native managed spawner items.

The API is a trusted server-side integration surface and does not apply player permission checks.
`setSpawnerData` also bypasses normal upgrade pricing, does not create item drops when reducing a
stack, and does not fire upgrade purchase events. Do not expose these API methods directly to
untrusted players; validate permissions and inputs in the integrating plugin.

## Event reference

Register normal Bukkit listeners for the following event classes:

- `SpawnerPlaceEvent`: post-initialization notice when a managed spawner item is placed.
- `SpawnerBreakEvent`: post-break notice; `getRemovedCount()` returns removed units and
  `isWholeStack()` indicates a full-stack removal. The event snapshot is the pre-break state.
- `SpawnerMergeEvent`: notice after a stack merge; `getAddedCount()` returns merged units and
  the data snapshot reflects the resulting stack.
- `SpawnerUpgradeEvent`: notice after a tier purchase; exposes `getPreviousTier()`, `getNewTier()`
  and `getPrice()`.
- `SpawnerIntervalUpgradeEvent`: notice after an interval purchase; exposes `getPreviousLevel()`,
  `getNewLevel()` and `getPrice()`.
- `SpawnerSpawnEvent`: pre-spawn event for the currently supported managed Iron Golem spawn cycle;
  `getSpawnLocation()` returns a copy and the event may be cancelled to suppress that spawn attempt.

All events inherit `SpawnerEvent`, which exposes `getSpawnerData()` and `getPlayer()` (the player
is null for automatic spawns). Except for `SpawnerSpawnEvent`, these events are notifications and
are not cancellable.

Example listener:

```java
@EventHandler
public void onSpawnerUpgrade(SpawnerUpgradeEvent event) {
    UUID owner = event.getSpawnerData().ownerId();
    int tier = event.getNewTier();
    getLogger().info(owner + " upgraded a spawner to tier " + tier);
}

@EventHandler
public void onManagedSpawnerSpawn(SpawnerSpawnEvent event) {
    // Uncomment to cancel this one spawn attempt:
    // event.setCancelled(true);
}
```

## PlaceholderAPI

PlaceholderAPI is optional and appears in `softdepend`. When present and
`integrations.placeholderapi.enabled: true`, the internal expansion is registered automatically.

| Placeholder | Result |
|---|---|
| `%bimmalordspawners_spawners%` / `%bimmalordspawners_total_spawners%` | Sum of all individual units in a player's placed spawner stacks |
| `%bimmalordspawners_stacks%` / `%bimmalordspawners_total_stacks%` | Number of placed managed stack blocks |
| `%bimmalordspawners_tier%` / `%bimmalordspawners_highest_tier%` | Highest tier owned (`-1` if none are upgraded) |
| `%bimmalordspawners_interval%` / `%bimmalordspawners_highest_interval%` | Highest interval upgrade level owned |
| `%bimmalordspawners_upgraded_stacks%` | Number of owned stacks with tier 0 or higher |
| `%bimmalordspawners_unupgraded_stacks%` | Number of owned stacks at tier -1 |

Placeholder values use immutable player-spawner snapshots, so they can be resolved for offline
players and do not load chunks. Toggle the expansion with `integrations.placeholderapi.enabled`.
