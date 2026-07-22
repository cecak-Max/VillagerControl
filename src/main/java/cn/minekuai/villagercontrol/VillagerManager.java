package cn.minekuai.villagercontrol;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

final class VillagerManager {
    private static final byte TRUE = 1;
    private static final int DATA_SCHEMA = 2;
    private static final int MAX_RESTOCK_CHECKS_PER_DISPATCH = 32;
    private static final int MAX_RESTOCK_QUEUE_POLLS_PER_DISPATCH = 128;
    private static final long RESTOCK_RETRY_BACKOFF_MILLIS = 5_000L;
    private static final long RESTOCK_DAILY_LIMIT_BACKOFF_MILLIS = 60_000L;
    private static final int RESTOCK_QUEUE_COMPACTION_ALLOWANCE = 256;
    private static final int PRIORITY_QUEUE_COMPACTION_ALLOWANCE = 64;

    private final VillagerControlPlugin plugin;
    private final CitizensHook citizens;
    private final NamespacedKey managedKey;
    private final NamespacedKey tradedKey;
    private final NamespacedKey exemptKey;
    private final NamespacedKey originalAiKey;
    private final NamespacedKey originalAwareKey;
    private final NamespacedKey originalCollidableKey;
    private final NamespacedKey schemaKey;
    private final NamespacedKey restockAwakeKey;
    private final NamespacedKey restockWakeDeadlineKey;
    private final NamespacedKey restockRetryAfterKey;
    private final NamespacedKey restockObservedDayKey;
    private final NamespacedKey ageRankKey;
    private final NamespacedKey priorityActiveKey;
    private final Map<String, Long> notificationCooldowns = new HashMap<>();
    private final Map<UUID, RestockWakeSession> restockWakes = new HashMap<>();
    private final PriorityQueue<RestockQueueEntry> restockQueue = new PriorityQueue<>(
            Comparator.comparingLong(RestockQueueEntry::eligibleAtMillis)
                    .thenComparingLong(RestockQueueEntry::sequence)
    );
    private final Map<UUID, RestockQueueEntry> queuedRestocks = new HashMap<>();
    private final PriorityQueue<PriorityRebalanceEntry> priorityQueue = new PriorityQueue<>(
            Comparator.comparingLong(PriorityRebalanceEntry::eligibleAtMillis)
                    .thenComparingLong(PriorityRebalanceEntry::sequence)
    );
    private final Map<String, PriorityRebalanceEntry> queuedPriorityRebalances = new HashMap<>();

    private ControlSettings settings;
    private boolean paused;
    private long restockQueueSequence;
    private long priorityQueueSequence;

    VillagerManager(VillagerControlPlugin plugin, ControlSettings settings) {
        this.plugin = plugin;
        this.settings = settings;
        this.citizens = new CitizensHook(plugin);
        this.managedKey = new NamespacedKey(plugin, "managed_frozen");
        this.tradedKey = new NamespacedKey(plugin, "ever_traded");
        this.exemptKey = new NamespacedKey(plugin, "manual_exempt");
        this.originalAiKey = new NamespacedKey(plugin, "original_ai");
        this.originalAwareKey = new NamespacedKey(plugin, "original_aware");
        this.originalCollidableKey = new NamespacedKey(plugin, "original_collidable");
        this.schemaKey = new NamespacedKey(plugin, "data_schema");
        this.restockAwakeKey = new NamespacedKey(plugin, "restock_awake");
        this.restockWakeDeadlineKey = new NamespacedKey(plugin, "restock_wake_deadline");
        this.restockRetryAfterKey = new NamespacedKey(plugin, "restock_retry_after");
        this.restockObservedDayKey = new NamespacedKey(plugin, "restock_observed_day");
        this.ageRankKey = new NamespacedKey(plugin, "age_rank_millis");
        this.priorityActiveKey = new NamespacedKey(plugin, "priority_active");
    }

    ControlSettings settings() {
        return settings;
    }

    boolean isPaused() {
        return paused;
    }

    boolean isManagedWorld(World world) {
        return settings.isWorldEnabled(world);
    }

    boolean isNpc(Entity entity) {
        return citizens.isNpc(entity);
    }

    void updateSettings(ControlSettings next) {
        ControlSettings previous = settings;
        closeAllRestockWakes(false);
        clearPriorityQueue();
        boolean freezeShapeChanged = previous.disableAi() != next.disableAi()
                || previous.disableAwareness() != next.disableAwareness()
                || previous.disableCollision() != next.disableCollision()
                || previous.preservePhysicalMovement() != next.preservePhysicalMovement()
                || previous.freezeEnabled() != next.freezeEnabled()
                || previous.freezeAfterFirstTrade() != next.freezeAfterFirstTrade();

        for (World world : plugin.getServer().getWorlds()) {
            boolean removedWorld = previous.isWorldEnabled(world) && !next.isWorldEnabled(world);
            if (removedWorld || freezeShapeChanged) {
                restoreWorld(world, false);
            }
        }

        settings = next;
        paused = false;
        citizens.refresh();
    }

    boolean isTraded(Villager villager) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        if (isTrue(data, tradedKey)) {
            return true;
        }
        if (villager.getVillagerExperience() > 0 || villager.getVillagerLevel() > 1) {
            return true;
        }
        for (MerchantRecipe recipe : villager.getRecipes()) {
            if (recipe.getUses() > 0) {
                return true;
            }
        }
        return false;
    }

    void recordSuccessfulTrade(Villager villager) {
        if (paused
                || !villager.isValid()
                || !isManagedWorld(villager.getWorld())
                || isNpc(villager)) {
            return;
        }
        PersistentDataContainer data = villager.getPersistentDataContainer();
        data.set(tradedKey, PersistentDataType.BYTE, TRUE);
        ensureAgeRank(villager);
        processVillager(villager);
        queueRestockCheck(villager);
    }

    void processVillager(Villager villager) {
        if (!villager.isValid()) {
            return;
        }

        if (!isManagedWorld(villager.getWorld()) || isNpc(villager)) {
            restore(villager);
            return;
        }
        if (paused) {
            restore(villager);
            return;
        }

        PersistentDataContainer data = villager.getPersistentDataContainer();
        if (isTrue(data, exemptKey)) {
            restore(villager);
            return;
        }
        // An unassigned villager needs normal awareness to find and claim a workstation.
        if (villager.getProfession() == Villager.Profession.NONE) {
            data.remove(tradedKey);
            restore(villager);
            return;
        }
        if (isTrue(data, managedKey)) {
            ensureAgeRank(villager);
            if (!settings.freezeEnabled() || !settings.freezeAfterFirstTrade()) {
                restore(villager);
                return;
            }
            if (isActiveRestockWake(villager)) {
                enforceRestockWakeState(villager);
                return;
            }
            enforceManagedIdleState(villager);
            queueRestockCheck(villager);
            queuePriorityRebalance(villager.getLocation());
            return;
        }
        if (!settings.freezeEnabled() || !settings.freezeAfterFirstTrade() || !isTraded(villager)) {
            return;
        }

        data.set(tradedKey, PersistentDataType.BYTE, TRUE);
        freeze(villager);
        queueRestockCheck(villager);
    }

    private FreezeResult freeze(Villager villager) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        if (isTrue(data, managedKey)) {
            ensureAgeRank(villager);
            enforceManagedIdleState(villager);
            return FreezeResult.ALREADY_FROZEN;
        }
        if (!villager.hasAI() || !villager.isAware()) {
            return FreezeResult.EXTERNALLY_CONTROLLED;
        }
        if (!settings.disablesAiForFreeze()
                && !settings.disableAwareness()
                && !settings.disableCollision()) {
            return FreezeResult.SKIPPED;
        }

        ensureAgeRank(villager);
        setBoolean(data, originalAiKey, villager.hasAI());
        setBoolean(data, originalAwareKey, villager.isAware());
        setBoolean(data, originalCollidableKey, villager.isCollidable());
        data.set(schemaKey, PersistentDataType.INTEGER, DATA_SCHEMA);
        data.set(managedKey, PersistentDataType.BYTE, TRUE);
        enforceFrozenState(villager);
        queuePriorityRebalance(villager.getLocation());
        return FreezeResult.FROZEN;
    }

    private void enforceFrozenState(Villager villager) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        boolean staleWake = isTrue(data, restockAwakeKey);
        if (staleWake && data.get(restockRetryAfterKey, PersistentDataType.LONG) == null) {
            data.set(
                    restockRetryAfterKey,
                    PersistentDataType.LONG,
                    System.currentTimeMillis() + settings.restockRetryCooldownMillis()
            );
        }
        if (settings.disablesAiForFreeze() && villager.hasAI()) {
            villager.setAI(false);
        } else if (settings.preservePhysicalMovement()
                && !villager.hasAI()
                && getBoolean(data, originalAiKey, true)) {
            // Keep Minecraft physics active so water/bubble-column transport still works.
            villager.setAI(true);
        }
        if (settings.disableAwareness() && villager.isAware()) {
            villager.setAware(false);
        }
        if (settings.disableCollision() && villager.isCollidable()) {
            villager.setCollidable(false);
        }
        data.remove(priorityActiveKey);
        data.remove(restockAwakeKey);
        data.remove(restockWakeDeadlineKey);
        restockWakes.remove(villager.getUniqueId());
    }

    private void enforceRestockWakeState(Villager villager) {
        if (settings.disableCollision() && villager.isCollidable()) {
            villager.setCollidable(false);
        }
        if (!villager.isAware()) {
            villager.setAware(true);
        }
        if (!villager.hasAI()) {
            villager.setAI(true);
        }
    }

    private void enforcePriorityActiveState(Villager villager) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        if (settings.disableCollision() && villager.isCollidable()) {
            villager.setCollidable(false);
        }
        if (!villager.hasAI()) {
            villager.setAI(true);
        }
        if (!villager.isAware()) {
            villager.setAware(true);
        }
        data.set(priorityActiveKey, PersistentDataType.BYTE, TRUE);
    }

    private void enforceManagedIdleState(Villager villager) {
        if (settings.agePriorityEnabled()
                && isTrue(villager.getPersistentDataContainer(), priorityActiveKey)) {
            enforcePriorityActiveState(villager);
            return;
        }
        enforceFrozenState(villager);
    }

    private boolean isActiveRestockWake(Villager villager) {
        RestockWakeSession session = restockWakes.get(villager.getUniqueId());
        if (session == null || session.deadlineMillis < System.currentTimeMillis()) {
            return false;
        }
        PersistentDataContainer data = villager.getPersistentDataContainer();
        Long storedDeadline = data.get(restockWakeDeadlineKey, PersistentDataType.LONG);
        return isTrue(data, restockAwakeKey)
                && storedDeadline != null
                && storedDeadline == session.deadlineMillis;
    }

    boolean restore(Villager villager) {
        return restore(villager, false);
    }

    private boolean restore(Villager villager, boolean preserveRestockDay) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        boolean wasManaged = isTrue(data, managedKey);
        if (wasManaged) {
            villager.setAI(getBoolean(data, originalAiKey, true));
            villager.setAware(getBoolean(data, originalAwareKey, true));
            villager.setCollidable(getBoolean(data, originalCollidableKey, true));
        }
        data.remove(restockAwakeKey);
        data.remove(restockWakeDeadlineKey);
        restockWakes.remove(villager.getUniqueId());
        removeQueuedRestock(villager.getUniqueId());
        if (!preserveRestockDay) {
            data.remove(restockObservedDayKey);
            data.remove(restockRetryAfterKey);
        }
        data.remove(managedKey);
        data.remove(originalAiKey);
        data.remove(originalAwareKey);
        data.remove(originalCollidableKey);
        data.remove(priorityActiveKey);
        data.remove(schemaKey);
        return wasManaged;
    }

    ScanResult scanLoaded() {
        return inspectLoaded(true);
    }

    ScanResult snapshotLoaded() {
        return inspectLoaded(false);
    }

    private ScanResult inspectLoaded(boolean applyFreeze) {
        int total = 0;
        int active = 0;
        int traded = 0;
        int frozen = 0;
        int newlyFrozen = 0;
        int restockAwake = 0;
        int externalNpc = 0;

        for (World world : plugin.getServer().getWorlds()) {
            if (!isManagedWorld(world)) {
                if (applyFreeze) {
                    for (Villager villager : world.getEntitiesByClass(Villager.class)) {
                        if (isTrue(villager.getPersistentDataContainer(), managedKey)) {
                            restore(villager);
                        }
                    }
                }
                continue;
            }
            for (Villager villager : world.getEntitiesByClass(Villager.class)) {
                if (isNpc(villager)) {
                    externalNpc++;
                    if (applyFreeze) {
                        restore(villager);
                    }
                    continue;
                }
                total++;
                if (isActive(villager)) {
                    active++;
                }
                if (isTraded(villager)) {
                    traded++;
                }
                boolean wasFrozen = isManagedFrozen(villager);
                if (applyFreeze) {
                    processVillager(villager);
                }
                boolean nowFrozen = isManagedFrozen(villager);
                if (nowFrozen) {
                    frozen++;
                }
                if (isActiveRestockWake(villager)) {
                    restockAwake++;
                }
                if (!wasFrozen && nowFrozen) {
                    newlyFrozen++;
                }
            }
        }
        return new ScanResult(total, active, traded, frozen, newlyFrozen, restockAwake, externalNpc);
    }

    int pauseAndRestoreAll() {
        paused = true;
        clearPriorityQueue();
        return restoreAllLoaded();
    }

    ScanResult resumeAndScan() {
        paused = false;
        return scanLoaded();
    }

    int restoreAllLoaded() {
        return restoreAllLoaded(false);
    }

    int restoreAllLoadedForShutdown() {
        return restoreAllLoaded(true);
    }

    private int restoreAllLoaded(boolean preserveRestockDay) {
        int restored = 0;
        for (World world : plugin.getServer().getWorlds()) {
            restored += restoreWorld(world, preserveRestockDay);
        }
        return restored;
    }

    private int restoreWorld(World world, boolean preserveRestockDay) {
        int restored = 0;
        for (Villager villager : world.getEntitiesByClass(Villager.class)) {
            if (restore(villager, preserveRestockDay)) {
                restored++;
            }
        }
        return restored;
    }

    int thawNearby(Location center, double radius) {
        int changed = 0;
        for (Villager villager : center.getWorld().getNearbyEntitiesByType(
                Villager.class,
                center,
                radius,
                radius,
                radius
        )) {
            if (!isManagedWorld(villager.getWorld()) || isNpc(villager)) {
                continue;
            }
            if (!isManagedFrozen(villager)) {
                continue;
            }
            villager.getPersistentDataContainer().set(exemptKey, PersistentDataType.BYTE, TRUE);
            restore(villager);
            changed++;
        }
        if (changed > 0) {
            queuePriorityRebalance(center);
        }
        return changed;
    }

    int removeNearbyExemptions(Location center, double radius) {
        int changed = 0;
        for (Villager villager : center.getWorld().getNearbyEntitiesByType(
                Villager.class,
                center,
                radius,
                radius,
                radius
        )) {
            PersistentDataContainer data = villager.getPersistentDataContainer();
            if (isTrue(data, exemptKey)) {
                data.remove(exemptKey);
                changed++;
                processVillager(villager);
            }
        }
        if (changed > 0) {
            queuePriorityRebalance(center);
        }
        return changed;
    }

    void recordVillagerArrival(Villager villager) {
        if (villager.isValid() && isManagedWorld(villager.getWorld()) && !isNpc(villager)) {
            ensureAgeRank(villager);
            queuePriorityRebalance(villager.getLocation());
        }
    }

    private boolean hasManagedOrTradedState(Villager villager) {
        if (isNpc(villager)) {
            return false;
        }
        PersistentDataContainer data = villager.getPersistentDataContainer();
        return isTrue(data, managedKey) || isTrue(data, tradedKey) || isTraded(villager);
    }

    boolean needsArrivalProcessing(Villager villager) {
        return villager.isValid() && hasManagedOrTradedState(villager);
    }

    void handleVillagerArrival(Villager villager) {
        if (!needsArrivalProcessing(villager)) {
            return;
        }
        recordVillagerArrival(villager);
        processVillager(villager);
    }

    void handlePostTeleport(Villager villager, Location previousLocation) {
        boolean needsReconciliation = needsArrivalProcessing(villager);
        if (needsReconciliation) {
            queuePriorityRebalance(previousLocation);
        }
        processVillager(villager);
        if (needsReconciliation) {
            queuePriorityRebalance(villager.getLocation());
        }
    }

    private long ensureAgeRank(Villager villager) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        Long stored = data.get(ageRankKey, PersistentDataType.LONG);
        if (stored != null && stored >= 0L) {
            return stored;
        }

        long now = System.currentTimeMillis();
        long livedMillis = Math.max(0L, (long) villager.getTicksLived()) * 50L;
        long inferredBirthMillis = Math.max(0L, now - Math.min(now, livedMillis));
        data.set(ageRankKey, PersistentDataType.LONG, inferredBirthMillis);
        return inferredBirthMillis;
    }

    private void queuePriorityRebalance(Location location) {
        if (!settings.agePriorityEnabled()
                || paused
                || location == null
                || location.getWorld() == null
                || !isManagedWorld(location.getWorld())) {
            return;
        }

        World world = location.getWorld();
        // A chunk key can merge two distinct 48-block trading halls at its edge.
        // Keep only truly duplicate event locations together; dispatcher limits cap the work.
        String coalesceKey = PriorityRebalancePolicy.coalesceKey(
                world.getUID(),
                location.getX(),
                location.getZ()
        );
        if (queuedPriorityRebalances.containsKey(coalesceKey)) {
            return;
        }

        PriorityRebalanceEntry entry = new PriorityRebalanceEntry(
                coalesceKey,
                world.getUID(),
                location.getX(),
                location.getZ(),
                System.currentTimeMillis() + settings.priorityRebalanceDelayMillis(),
                priorityQueueSequence++
        );
        queuedPriorityRebalances.put(coalesceKey, entry);
        priorityQueue.add(entry);
    }

    int tickPriorityDispatcher() {
        if (paused || !settings.agePriorityEnabled()) {
            clearPriorityQueue();
            return 0;
        }

        long now = System.currentTimeMillis();
        int processed = 0;
        compactPriorityQueueIfNeeded();
        while (processed < settings.maxPriorityRebalancesPerDispatch()) {
            PriorityRebalanceEntry entry = priorityQueue.peek();
            if (entry == null || entry.eligibleAtMillis > now) {
                break;
            }
            priorityQueue.poll();
            if (queuedPriorityRebalances.get(entry.coalesceKey) != entry) {
                continue;
            }
            queuedPriorityRebalances.remove(entry.coalesceKey);

            World world = plugin.getServer().getWorld(entry.worldId);
            if (world != null && isManagedWorld(world)) {
                rebalancePriorityAround(new Location(world, entry.x, world.getMinHeight(), entry.z), null);
            }
            processed++;
        }
        compactPriorityQueueIfNeeded();
        return processed;
    }

    private void rebalancePriorityAround(Location center, UUID reservedRestockId) {
        if (!settings.agePriorityEnabled()
                || paused
                || center == null
                || center.getWorld() == null
                || !isManagedWorld(center.getWorld())) {
            return;
        }

        List<Villager> nearby = nearbyRegularVillagers(center);
        if (nearby.isEmpty()) {
            return;
        }

        int occupiedSeats = reservedRestockId == null ? 0 : 1;
        List<Villager> eligible = new ArrayList<>();
        for (Villager villager : nearby) {
            UUID entityId = villager.getUniqueId();
            if (isActiveRestockWake(villager)) {
                if (!entityId.equals(reservedRestockId)) {
                    occupiedSeats++;
                }
                continue;
            }
            if (!isManagedFrozen(villager) || isTrue(villager.getPersistentDataContainer(), exemptKey)) {
                if (!entityId.equals(reservedRestockId) && isActive(villager)) {
                    occupiedSeats++;
                }
                continue;
            }
            if (!entityId.equals(reservedRestockId)) {
                ensureAgeRank(villager);
                eligible.add(villager);
            }
        }

        int availablePrioritySeats = AgePriorityPolicy.availableSeats(
                settings.maxActive(),
                occupiedSeats,
                0
        );
        Set<UUID> selected = new HashSet<>(AgePriorityPolicy.selectOldest(
                eligible.stream()
                        .map(villager -> new AgePriorityPolicy.Candidate(
                                villager.getUniqueId(),
                                ensureAgeRank(villager)
                        ))
                        .toList(),
                availablePrioritySeats
        ));

        for (Villager villager : eligible) {
            if (selected.contains(villager.getUniqueId())) {
                enforcePriorityActiveState(villager);
            } else {
                enforceFrozenState(villager);
            }
        }
    }

    private List<Villager> nearbyRegularVillagers(Location center) {
        World world = center.getWorld();
        if (world == null) {
            return List.of();
        }
        double radius = settings.radius();
        BoundingBox bounds = new BoundingBox(
                center.getX() - radius,
                world.getMinHeight() - 1.0,
                center.getZ() - radius,
                center.getX() + radius,
                world.getMaxHeight() + 1.0,
                center.getZ() + radius
        );

        List<Villager> villagers = new ArrayList<>();
        for (Entity entity : world.getNearbyEntities(bounds, candidate -> candidate instanceof Villager)) {
            Villager villager = (Villager) entity;
            if (!villager.isValid() || isNpc(villager)) {
                continue;
            }
            double deltaX = villager.getX() - center.getX();
            double deltaZ = villager.getZ() - center.getZ();
            if ((deltaX * deltaX) + (deltaZ * deltaZ) <= settings.radiusSquared()) {
                villagers.add(villager);
            }
        }
        return villagers;
    }

    VillagerPolicy.Density countNearby(Location center, UUID excludedEntityId) {
        World world = center.getWorld();
        double radius = settings.radius();
        BoundingBox bounds = new BoundingBox(
                center.getX() - radius,
                world.getMinHeight() - 1.0,
                center.getZ() - radius,
                center.getX() + radius,
                world.getMaxHeight() + 1.0,
                center.getZ() + radius
        );

        int total = 0;
        int active = 0;
        for (Entity entity : world.getNearbyEntities(bounds, candidate -> candidate instanceof Villager)) {
            Villager villager = (Villager) entity;
            if ((excludedEntityId != null && excludedEntityId.equals(villager.getUniqueId()))
                    || !villager.isValid()
                    || isNpc(villager)) {
                continue;
            }
            double deltaX = villager.getX() - center.getX();
            double deltaZ = villager.getZ() - center.getZ();
            if ((deltaX * deltaX) + (deltaZ * deltaZ) > settings.radiusSquared()) {
                continue;
            }
            total++;
            if (isActive(villager)) {
                active++;
            }
        }
        return new VillagerPolicy.Density(total, active);
    }

    VillagerPolicy.Denial checkIncoming(Villager incoming) {
        return checkIncomingAt(incoming, incoming.getLocation());
    }

    VillagerPolicy.Denial checkIncomingForBreeding(Villager incoming) {
        VillagerPolicy.Density density = countNearby(incoming.getLocation(), incoming.getUniqueId());
        return VillagerPolicy.decideForBreeding(density, settings.maxTotal());
    }

    VillagerPolicy.Denial checkIncomingAt(Villager incoming, Location destination) {
        VillagerPolicy.Density density = countNearby(destination, incoming.getUniqueId());
        return VillagerPolicy.decide(
                density,
                isActive(incoming),
                settings.maxTotal(),
                settings.maxActive()
        );
    }

    void notifyDenied(
            Location location,
            VillagerPolicy.Denial denial,
            boolean teleport,
            UUID excludedEntityId
    ) {
        if (!settings.notificationsEnabled() || denial == VillagerPolicy.Denial.NONE) {
            return;
        }

        int gridX = (int) Math.floor(location.getX() / settings.radius());
        int gridZ = (int) Math.floor(location.getZ() / settings.radius());
        String cooldownKey = location.getWorld().getUID() + ":" + gridX + ':' + gridZ + ':' + denial;
        long now = System.currentTimeMillis();
        long last = notificationCooldowns.getOrDefault(cooldownKey, 0L);
        if (now - last < settings.notificationCooldownMillis()) {
            return;
        }
        notificationCooldowns.put(cooldownKey, now);
        if (notificationCooldowns.size() > 2048) {
            notificationCooldowns.entrySet().removeIf(
                    entry -> now - entry.getValue() > settings.notificationCooldownMillis() * 2L
            );
        }

        VillagerPolicy.Density density = countNearby(location, excludedEntityId);
        String template;
        if (teleport) {
            template = settings.teleportLimitMessage();
        } else if (denial == VillagerPolicy.Denial.TOTAL_LIMIT) {
            template = settings.totalLimitMessage();
        } else {
            template = settings.activeLimitMessage();
        }
        String message = color(settings.messagePrefix() + replacePlaceholders(template, density));
        for (Player player : location.getWorld().getNearbyPlayers(location, settings.notificationRadius())) {
            player.sendMessage(message);
        }
    }

    void queueRestockCheck(Villager villager) {
        if (!settings.restockEnabled()
                || settings.maxRestocksPerDay() <= 0
                || paused
                || !villager.isValid()
                || !isManagedWorld(villager.getWorld())
                || isNpc(villager)
                || !isManagedFrozen(villager)
                || isActiveRestockWake(villager)
                || !hasExhaustedTrade(villager)) {
            return;
        }
        queueRestockId(villager.getUniqueId(), System.currentTimeMillis());
    }

    RestockTickResult tickRestockDispatcher() {
        long now = System.currentTimeMillis();
        int closed = tickRestockWakeSessions(now);

        if (paused || !settings.restockEnabled() || settings.maxRestocksPerDay() <= 0) {
            closeAllRestockWakes(false);
            clearRestockQueue();
            return new RestockTickResult(0, closed);
        }

        int awakened = 0;
        int checks = 0;
        int polls = 0;
        compactRestockQueueIfNeeded();
        while (checks < MAX_RESTOCK_CHECKS_PER_DISPATCH
                && polls < MAX_RESTOCK_QUEUE_POLLS_PER_DISPATCH) {
            RestockQueueEntry entry = restockQueue.peek();
            if (entry == null || entry.eligibleAtMillis > now) {
                break;
            }
            restockQueue.poll();
            polls++;
            if (queuedRestocks.get(entry.entityId) != entry) {
                continue;
            }
            queuedRestocks.remove(entry.entityId);
            checks++;

            UUID entityId = entry.entityId;
            Entity entity = plugin.getServer().getEntity(entityId);
            if (!(entity instanceof Villager villager) || !villager.isValid()) {
                continue;
            }

            RestockWakeAttempt attempt = tryWakeForRestock(villager, now);
            if (attempt.outcome == RestockWakeOutcome.STARTED) {
                awakened++;
            } else if (attempt.outcome == RestockWakeOutcome.RETRY) {
                queueRestockId(entityId, attempt.retryAtMillis);
            }
        }
        if (polls >= MAX_RESTOCK_QUEUE_POLLS_PER_DISPATCH
                && checks < MAX_RESTOCK_CHECKS_PER_DISPATCH) {
            compactRestockQueue();
        } else {
            compactRestockQueueIfNeeded();
        }
        return new RestockTickResult(awakened, closed);
    }

    private int tickRestockWakeSessions(long now) {
        int closed = 0;
        for (RestockWakeSession session : new ArrayList<>(restockWakes.values())) {
            Entity entity = plugin.getServer().getEntity(session.entityId);
            if (!(entity instanceof Villager villager) || !villager.isValid()) {
                restockWakes.remove(session.entityId);
                continue;
            }

            if (paused
                    || !isManagedWorld(villager.getWorld())
                    || isNpc(villager)
                    || !isManagedFrozen(villager)) {
                restore(villager);
                closed++;
                continue;
            }

            PersistentDataContainer data = villager.getPersistentDataContainer();
            long currentDay = Math.floorDiv(villager.getWorld().getFullTime(), 24000L);
            Long observedDay = data.get(restockObservedDayKey, PersistentDataType.LONG);
            boolean currentDayObserved = observedDay != null && observedDay == currentDay;
            boolean shouldClose = session.deadlineMillis <= now
                    || !settings.restockEnabled()
                    || !RestockPolicy.isWorkTime(
                            villager.getWorld().getTime(),
                            settings.restockWorkTimeStart(),
                            settings.restockWorkTimeEnd()
                    )
                    || !hasExhaustedTrade(villager)
                    || RestockPolicy.hasReachedDailyLimit(
                            currentDayObserved,
                            villager.getRestocksToday(),
                            settings.maxRestocksPerDay()
                    );
            if (shouldClose && finishRestockWake(villager, true, now)) {
                closed++;
            }
        }
        return closed;
    }

    private RestockWakeAttempt tryWakeForRestock(Villager villager, long now) {
        if (!settings.restockEnabled()
                || settings.maxRestocksPerDay() <= 0
                || paused
                || !villager.isValid()
                || !isManagedWorld(villager.getWorld())
                || isNpc(villager)
                || !isManagedFrozen(villager)
                || !settings.freezesBehavior()) {
            return RestockWakeAttempt.drop();
        }
        if (isActiveRestockWake(villager)) {
            return RestockWakeAttempt.drop();
        }

        boolean exhausted = hasExhaustedTrade(villager);
        if (!exhausted) {
            return RestockWakeAttempt.drop();
        }

        PersistentDataContainer data = villager.getPersistentDataContainer();
        long currentDay = Math.floorDiv(villager.getWorld().getFullTime(), 24000L);
        Long observedDay = data.get(restockObservedDayKey, PersistentDataType.LONG);
        boolean newMinecraftDay = observedDay != null && observedDay != currentDay;
        if (observedDay == null) {
            data.set(restockObservedDayKey, PersistentDataType.LONG, currentDay);
        }

        long retryAfter = data.getOrDefault(restockRetryAfterKey, PersistentDataType.LONG, 0L);
        RestockPolicy.BlockReason blockedBy = RestockPolicy.blockedBy(
                exhausted,
                settings.skipRestockWhileTrading() && villager.isTrading(),
                villager.getRestocksToday(),
                settings.maxRestocksPerDay(),
                newMinecraftDay,
                RestockPolicy.isWorkTime(
                        villager.getWorld().getTime(),
                        settings.restockWorkTimeStart(),
                        settings.restockWorkTimeEnd()
                ),
                now,
                retryAfter,
                restockWakes.size(),
                settings.maxSimultaneouslyAwake()
        );
        if (blockedBy != RestockPolicy.BlockReason.NONE) {
            return switch (blockedBy) {
                case COOLDOWN -> RestockWakeAttempt.retryAt(retryAfter);
                case OUTSIDE_WORK_TIME -> RestockWakeAttempt.retryAt(
                        now + RESTOCK_RETRY_BACKOFF_MILLIS
                );
                case DAILY_LIMIT -> RestockWakeAttempt.retryAt(
                        now + RESTOCK_DAILY_LIMIT_BACKOFF_MILLIS
                );
                case TRADING, GLOBAL_CAPACITY -> RestockWakeAttempt.retryAt(
                        now + RESTOCK_RETRY_BACKOFF_MILLIS
                );
                case NOT_EXHAUSTED -> RestockWakeAttempt.drop();
                case NONE -> throw new IllegalStateException("Unexpected ready restock state");
            };
        }

        // A refill lease has priority over the youngest ordinary full-AI seat,
        // but it still never raises the local active-AI cap.
        rebalancePriorityAround(villager.getLocation(), villager.getUniqueId());
        VillagerPolicy.Density density = countNearby(villager.getLocation(), villager.getUniqueId());
        if (density.active() >= settings.maxActive()) {
            rebalancePriorityAround(villager.getLocation(), null);
            return RestockWakeAttempt.retryAt(now + RESTOCK_RETRY_BACKOFF_MILLIS);
        }

        // Keep an old observed day until vanilla runs its own internal day reset and fires a replenish event.
        long deadline = now + settings.restockWakeTimeoutMillis();
        long crashSafeRetryAfter = deadline + settings.restockRetryCooldownMillis();
        data.set(restockWakeDeadlineKey, PersistentDataType.LONG, deadline);
        data.set(restockRetryAfterKey, PersistentDataType.LONG, crashSafeRetryAfter);
        data.set(restockAwakeKey, PersistentDataType.BYTE, TRUE);
        restockWakes.put(
                villager.getUniqueId(),
                new RestockWakeSession(villager.getUniqueId(), deadline, captureExhaustedTradeIndices(villager))
        );
        enforceRestockWakeState(villager);
        queuePriorityRebalance(villager.getLocation());
        return RestockWakeAttempt.started();
    }

    boolean observeReplenish(Villager villager, boolean successfulCandidate) {
        RestockWakeSession session = restockWakes.get(villager.getUniqueId());
        if (session == null || !isActiveRestockWake(villager)) {
            return false;
        }
        long currentDay = Math.floorDiv(villager.getWorld().getFullTime(), 24000L);
        villager.getPersistentDataContainer().set(
                restockObservedDayKey,
                PersistentDataType.LONG,
                currentDay
        );
        if (!successfulCandidate || session.completionScheduled) {
            return false;
        }
        session.completionScheduled = true;
        return true;
    }

    void finishSuccessfulRestock(Villager villager) {
        RestockWakeSession session = restockWakes.get(villager.getUniqueId());
        if (session == null) {
            return;
        }
        if (wasExhaustedTargetReplenished(villager, session)) {
            finishRestockWake(villager, true, System.currentTimeMillis());
        } else {
            session.completionScheduled = false;
        }
    }

    void handleEntityUnload(Villager villager) {
        Location location = villager.getLocation();
        boolean needsRebalance = needsArrivalProcessing(villager) || isActiveRestockWake(villager);
        finishRestockWake(villager, true, System.currentTimeMillis());
        removeQueuedRestock(villager.getUniqueId());
        if (needsRebalance) {
            queuePriorityRebalance(location);
        }
    }

    void handleEntityRemoved(Villager villager) {
        Location location = villager.getLocation();
        boolean needsRebalance = hasManagedOrTradedState(villager) || isActiveRestockWake(villager);
        restockWakes.remove(villager.getUniqueId());
        removeQueuedRestock(villager.getUniqueId());
        if (needsRebalance) {
            queuePriorityRebalance(location);
        }
    }

    private boolean finishRestockWake(Villager villager, boolean applyCooldown, long now) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        boolean hadSession = restockWakes.containsKey(villager.getUniqueId());
        boolean hadMarker = isTrue(data, restockAwakeKey);
        if (!hadSession && !hadMarker) {
            return false;
        }
        if (applyCooldown) {
            data.set(
                    restockRetryAfterKey,
                    PersistentDataType.LONG,
                    now + settings.restockRetryCooldownMillis()
            );
        }
        enforceFrozenState(villager);
        queuePriorityRebalance(villager.getLocation());
        return true;
    }

    private void closeAllRestockWakes(boolean applyCooldown) {
        long now = System.currentTimeMillis();
        for (RestockWakeSession session : new ArrayList<>(restockWakes.values())) {
            Entity entity = plugin.getServer().getEntity(session.entityId);
            if (entity instanceof Villager villager && villager.isValid()) {
                finishRestockWake(villager, applyCooldown, now);
            } else {
                restockWakes.remove(session.entityId);
            }
        }
        clearRestockQueue();
    }

    private boolean hasExhaustedTrade(Villager villager) {
        for (MerchantRecipe recipe : villager.getRecipes()) {
            if (recipe.getMaxUses() > 0 && recipe.getUses() >= recipe.getMaxUses()) {
                return true;
            }
        }
        return false;
    }

    private Set<Integer> captureExhaustedTradeIndices(Villager villager) {
        Set<Integer> indices = new HashSet<>();
        for (int index = 0; index < villager.getRecipeCount(); index++) {
            MerchantRecipe recipe = villager.getRecipe(index);
            if (recipe.getMaxUses() > 0 && recipe.getUses() >= recipe.getMaxUses()) {
                indices.add(index);
            }
        }
        return Set.copyOf(indices);
    }

    private boolean wasExhaustedTargetReplenished(Villager villager, RestockWakeSession session) {
        for (int index : session.exhaustedTradeIndices) {
            if (index >= villager.getRecipeCount()) {
                return true;
            }
            MerchantRecipe recipe = villager.getRecipe(index);
            if (recipe.getMaxUses() <= 0 || recipe.getUses() < recipe.getMaxUses()) {
                return true;
            }
        }
        return false;
    }

    private void queueRestockId(UUID entityId, long eligibleAtMillis) {
        if (queuedRestocks.containsKey(entityId)) {
            return;
        }
        RestockQueueEntry entry = new RestockQueueEntry(
                entityId,
                eligibleAtMillis,
                restockQueueSequence++
        );
        queuedRestocks.put(entityId, entry);
        restockQueue.add(entry);
    }

    private void removeQueuedRestock(UUID entityId) {
        queuedRestocks.remove(entityId);
    }

    private void compactRestockQueueIfNeeded() {
        long maximumHeapSize = ((long) queuedRestocks.size() * 2L) + RESTOCK_QUEUE_COMPACTION_ALLOWANCE;
        if (restockQueue.size() <= maximumHeapSize) {
            return;
        }
        compactRestockQueue();
    }

    private void compactRestockQueue() {
        restockQueue.clear();
        restockQueue.addAll(queuedRestocks.values());
    }

    private void clearRestockQueue() {
        restockQueue.clear();
        queuedRestocks.clear();
    }

    private void compactPriorityQueueIfNeeded() {
        long maximumHeapSize = ((long) queuedPriorityRebalances.size() * 2L)
                + PRIORITY_QUEUE_COMPACTION_ALLOWANCE;
        if (priorityQueue.size() <= maximumHeapSize) {
            return;
        }
        priorityQueue.clear();
        priorityQueue.addAll(queuedPriorityRebalances.values());
    }

    private void clearPriorityQueue() {
        priorityQueue.clear();
        queuedPriorityRebalances.clear();
    }

    List<ChunkReport> createChunkReport(String requestedWorld, int maximumRows) {
        Map<ChunkKey, MutableChunkReport> counts = new LinkedHashMap<>();
        for (World world : plugin.getServer().getWorlds()) {
            if (!isManagedWorld(world)
                    || (requestedWorld != null && !world.getName().equalsIgnoreCase(requestedWorld))) {
                continue;
            }
            for (Villager villager : world.getEntitiesByClass(Villager.class)) {
                if (isNpc(villager)) {
                    continue;
                }
                ChunkKey key = new ChunkKey(world.getName(), villager.getChunk().getX(), villager.getChunk().getZ());
                MutableChunkReport report = counts.computeIfAbsent(key, ignored -> new MutableChunkReport());
                report.total++;
                if (isActive(villager)) {
                    report.active++;
                }
                if (isManagedFrozen(villager)) {
                    report.frozen++;
                }
            }
        }

        return counts.entrySet().stream()
                .map(entry -> new ChunkReport(
                        entry.getKey().world(),
                        entry.getKey().chunkX(),
                        entry.getKey().chunkZ(),
                        entry.getValue().total,
                        entry.getValue().active,
                        entry.getValue().frozen
                ))
                .sorted(Comparator.comparingInt(ChunkReport::total).reversed()
                        .thenComparing(ChunkReport::world)
                        .thenComparingInt(ChunkReport::chunkX)
                        .thenComparingInt(ChunkReport::chunkZ))
                .limit(maximumRows)
                .toList();
    }

    boolean isManagedFrozen(Villager villager) {
        return isTrue(villager.getPersistentDataContainer(), managedKey);
    }

    boolean isActive(Villager villager) {
        return villager.hasAI() && villager.isAware();
    }

    private String replacePlaceholders(String input, VillagerPolicy.Density density) {
        return input
                .replace("%radius%", formatRadius(settings.radius()))
                .replace("%total%", Integer.toString(density.total()))
                .replace("%active%", Integer.toString(density.active()))
                .replace("%max_total%", Integer.toString(settings.maxTotal()))
                .replace("%max_active%", Integer.toString(settings.maxActive()));
    }

    static String color(String input) {
        return ChatColor.translateAlternateColorCodes('&', input == null ? "" : input);
    }

    private static String formatRadius(double radius) {
        if (radius == Math.rint(radius)) {
            return Integer.toString((int) radius);
        }
        return Double.toString(radius);
    }

    private static boolean isTrue(PersistentDataContainer data, NamespacedKey key) {
        return data.getOrDefault(key, PersistentDataType.BYTE, (byte) 0) == TRUE;
    }

    private static boolean getBoolean(PersistentDataContainer data, NamespacedKey key, boolean fallback) {
        Byte value = data.get(key, PersistentDataType.BYTE);
        return value == null ? fallback : value == TRUE;
    }

    private static void setBoolean(PersistentDataContainer data, NamespacedKey key, boolean value) {
        data.set(key, PersistentDataType.BYTE, value ? TRUE : (byte) 0);
    }

    enum FreezeResult {
        FROZEN,
        ALREADY_FROZEN,
        EXTERNALLY_CONTROLLED,
        SKIPPED
    }

    private enum RestockWakeOutcome {
        STARTED,
        RETRY,
        DROP
    }

    private record RestockWakeAttempt(RestockWakeOutcome outcome, long retryAtMillis) {
        private static RestockWakeAttempt started() {
            return new RestockWakeAttempt(RestockWakeOutcome.STARTED, 0L);
        }

        private static RestockWakeAttempt retryAt(long retryAtMillis) {
            return new RestockWakeAttempt(RestockWakeOutcome.RETRY, retryAtMillis);
        }

        private static RestockWakeAttempt drop() {
            return new RestockWakeAttempt(RestockWakeOutcome.DROP, 0L);
        }
    }

    record RestockTickResult(int awakened, int closed) {
    }

    private static final class RestockWakeSession {
        private final UUID entityId;
        private final long deadlineMillis;
        private final Set<Integer> exhaustedTradeIndices;
        private boolean completionScheduled;

        private RestockWakeSession(UUID entityId, long deadlineMillis, Set<Integer> exhaustedTradeIndices) {
            this.entityId = entityId;
            this.deadlineMillis = deadlineMillis;
            this.exhaustedTradeIndices = exhaustedTradeIndices;
        }
    }

    private record RestockQueueEntry(UUID entityId, long eligibleAtMillis, long sequence) {
    }

    private record PriorityRebalanceEntry(
            String coalesceKey,
            UUID worldId,
            double x,
            double z,
            long eligibleAtMillis,
            long sequence
    ) {
    }

    record ScanResult(
            int total,
            int active,
            int traded,
            int frozen,
            int newlyFrozen,
            int restockAwake,
            int citizensNpcs
    ) {
    }

    record ChunkReport(String world, int chunkX, int chunkZ, int total, int active, int frozen) {
        int centerX() {
            return (chunkX * 16) + 8;
        }

        int centerZ() {
            return (chunkZ * 16) + 8;
        }
    }

    private record ChunkKey(String world, int chunkX, int chunkZ) {
    }

    private static final class MutableChunkReport {
        private int total;
        private int active;
        private int frozen;
    }
}
