package cn.minekuai.villagercontrol;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;

record ControlSettings(
        Set<String> enabledWorlds,
        double radius,
        int maxTotal,
        int maxActive,
        Set<SpawnReason> blockedSpawnReasons,
        boolean blockTeleportsIntoFullArea,
        boolean freezeEnabled,
        boolean freezeAfterFirstTrade,
        boolean disableAi,
        boolean disableAwareness,
        boolean disableCollision,
        boolean preservePhysicalMovement,
        long scanIntervalTicks,
        boolean agePriorityEnabled,
        long priorityRebalanceDelayMillis,
        int maxPriorityRebalancesPerDispatch,
        boolean professionQueueEnabled,
        boolean freezeUnassignedBabies,
        int maxSeekingProfessionPerArea,
        int maxSeekingProfessionGlobal,
        long professionSeekTimeoutMillis,
        long professionRetryCooldownMillis,
        boolean restockEnabled,
        int maxRestocksPerDay,
        boolean skipRestockWhileTrading,
        int restockWorkTimeStart,
        int restockWorkTimeEnd,
        long restockWakeTimeoutMillis,
        long restockRetryCooldownMillis,
        int maxSimultaneouslyAwake,
        boolean notificationsEnabled,
        double notificationRadius,
        long notificationCooldownMillis,
        String messagePrefix,
        String totalLimitMessage,
        String activeLimitMessage,
        String teleportLimitMessage
) {
    static ControlSettings load(VillagerControlPlugin plugin) {
        FileConfiguration config = plugin.getConfig();
        Logger logger = plugin.getLogger();

        Set<String> worlds = new LinkedHashSet<>();
        for (String world : config.getStringList("enabled-worlds")) {
            if (world != null && !world.isBlank()) {
                worlds.add(world.trim().toLowerCase(Locale.ROOT));
            }
        }
        if (worlds.isEmpty()) {
            logger.warning("enabled-worlds is empty; VillagerControl will not modify any world.");
        }

        double radius = clamp(
                config.getDouble("limits.horizontal-radius", 48.0),
                8.0,
                256.0,
                "limits.horizontal-radius",
                logger
        );
        int maxTotal = clamp(
                config.getInt("limits.max-total-villagers", 24),
                1,
                500,
                "limits.max-total-villagers",
                logger
        );
        int maxActive = clamp(
                config.getInt("limits.max-active-ai-villagers", 6),
                1,
                maxTotal,
                "limits.max-active-ai-villagers",
                logger
        );

        EnumSet<SpawnReason> reasons = EnumSet.noneOf(SpawnReason.class);
        List<String> configuredReasons = config.getStringList("limits.blocked-spawn-reasons");
        for (String rawReason : configuredReasons) {
            try {
                reasons.add(SpawnReason.valueOf(rawReason.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                logger.warning("Ignoring unknown spawn reason in config: " + rawReason);
            }
        }

        long scanSeconds = clamp(
                config.getLong("freeze.scan-interval-seconds", 0L),
                0L,
                3600L,
                "freeze.scan-interval-seconds",
                logger
        );
        long priorityDelayTicks = clamp(
                config.getLong("priority.rebalance-delay-ticks", 10L),
                1L,
                200L,
                "priority.rebalance-delay-ticks",
                logger
        );
        int maxPriorityRebalances = clamp(
                config.getInt("priority.max-rebalances-per-dispatch", 4),
                1,
                32,
                "priority.max-rebalances-per-dispatch",
                logger
        );
        int maxSeekingPerArea = clamp(
                config.getInt("profession-queue.max-simultaneously-seeking-per-area", 2),
                1,
                maxActive,
                "profession-queue.max-simultaneously-seeking-per-area",
                logger
        );
        int maxSeekingGlobal = clamp(
                config.getInt("profession-queue.max-simultaneously-seeking-global", 8),
                1,
                128,
                "profession-queue.max-simultaneously-seeking-global",
                logger
        );
        long professionSeekTimeoutSeconds = clamp(
                config.getLong("profession-queue.seek-timeout-seconds", 20L),
                5L,
                120L,
                "profession-queue.seek-timeout-seconds",
                logger
        );
        long professionRetryCooldownSeconds = clamp(
                config.getLong("profession-queue.retry-cooldown-seconds", 10L),
                1L,
                300L,
                "profession-queue.retry-cooldown-seconds",
                logger
        );
        int maxRestocks = clamp(
                config.getInt("restock.max-restocks-per-minecraft-day", 2),
                0,
                2,
                "restock.max-restocks-per-minecraft-day",
                logger
        );
        int workTimeStart = clamp(
                config.getInt("restock.work-time-start", 2000),
                0,
                23999,
                "restock.work-time-start",
                logger
        );
        int workTimeEnd = clamp(
                config.getInt("restock.work-time-end", 9000),
                0,
                23999,
                "restock.work-time-end",
                logger
        );
        int workWindowTicks = RestockPolicy.workWindowTicks(workTimeStart, workTimeEnd);
        if (workWindowTicks < RestockPolicy.MINIMUM_WORK_WINDOW_TICKS) {
            int configuredEnd = workTimeEnd;
            workTimeEnd = Math.floorMod(
                    workTimeStart + RestockPolicy.MINIMUM_WORK_WINDOW_TICKS,
                    24_000
            );
            logger.warning("restock work window " + workTimeStart + '-' + configuredEnd
                    + " is too short for the 20-tick dispatcher; work-time-end was changed to "
                    + workTimeEnd + '.');
        }
        long wakeTimeoutSeconds = clamp(
                config.getLong("restock.wake-timeout-seconds", 60L),
                10L,
                300L,
                "restock.wake-timeout-seconds",
                logger
        );
        long retryCooldownSeconds = clamp(
                config.getLong("restock.retry-cooldown-seconds", 300L),
                30L,
                3600L,
                "restock.retry-cooldown-seconds",
                logger
        );
        int maxAwake = clamp(
                config.getInt("restock.max-simultaneously-awake", 4),
                1,
                16,
                "restock.max-simultaneously-awake",
                logger
        );
        double notificationRadius = clamp(
                config.getDouble("notifications.nearby-player-radius", 32.0),
                0.0,
                128.0,
                "notifications.nearby-player-radius",
                logger
        );
        long cooldownSeconds = clamp(
                config.getLong("notifications.cooldown-seconds", 10L),
                1L,
                300L,
                "notifications.cooldown-seconds",
                logger
        );

        return new ControlSettings(
                Collections.unmodifiableSet(worlds),
                radius,
                maxTotal,
                maxActive,
                Collections.unmodifiableSet(reasons),
                config.getBoolean("limits.block-teleports-into-full-area", true),
                config.getBoolean("freeze.enabled", true),
                config.getBoolean("freeze.freeze-after-first-trade", true),
                config.getBoolean("freeze.disable-ai", true),
                config.getBoolean("freeze.disable-awareness", true),
                config.getBoolean("freeze.disable-collision", true),
                config.getBoolean("freeze.preserve-physical-movement", true),
                scanSeconds * 20L,
                config.getBoolean("priority.enabled", true),
                priorityDelayTicks * 50L,
                maxPriorityRebalances,
                config.getBoolean("profession-queue.enabled", true),
                config.getBoolean("profession-queue.freeze-babies", true),
                maxSeekingPerArea,
                maxSeekingGlobal,
                professionSeekTimeoutSeconds * 1000L,
                professionRetryCooldownSeconds * 1000L,
                config.getBoolean("restock.enabled", true),
                maxRestocks,
                config.getBoolean("restock.skip-while-player-is-trading", true),
                workTimeStart,
                workTimeEnd,
                wakeTimeoutSeconds * 1000L,
                retryCooldownSeconds * 1000L,
                maxAwake,
                config.getBoolean("notifications.enabled", false),
                notificationRadius,
                cooldownSeconds * 1000L,
                config.getString("messages.prefix", "&8[&6VillagerControl&8] &r"),
                config.getString("messages.total-limit", "&eThe nearby villager limit has been reached."),
                config.getString("messages.active-limit", "&eThe nearby active villager limit has been reached."),
                config.getString("messages.teleport-limit", "&eThe destination villager area is full.")
        );
    }

    boolean isWorldEnabled(World world) {
        return enabledWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    boolean blocks(SpawnReason reason) {
        return !mustBypassPopulationLimit(reason) && blockedSpawnReasons.contains(reason);
    }

    static boolean mustBypassPopulationLimit(SpawnReason reason) {
        // A cure replaces a zombie villager; it must never be treated as a new villager.
        return reason == SpawnReason.CURED;
    }

    double radiusSquared() {
        return radius * radius;
    }

    boolean disablesAiForFreeze() {
        return disableAi && !preservePhysicalMovement;
    }

    boolean freezesBehavior() {
        return disablesAiForFreeze() || disableAwareness;
    }

    private static int clamp(int value, int minimum, int maximum, String path, Logger logger) {
        int clamped = Math.max(minimum, Math.min(maximum, value));
        if (clamped != value) {
            logger.warning(path + " was outside the safe range and was changed to " + clamped + '.');
        }
        return clamped;
    }

    private static long clamp(long value, long minimum, long maximum, String path, Logger logger) {
        long clamped = Math.max(minimum, Math.min(maximum, value));
        if (clamped != value) {
            logger.warning(path + " was outside the safe range and was changed to " + clamped + '.');
        }
        return clamped;
    }

    private static double clamp(double value, double minimum, double maximum, String path, Logger logger) {
        double safeValue = Double.isFinite(value) ? value : minimum;
        double clamped = Math.max(minimum, Math.min(maximum, safeValue));
        if (Double.compare(clamped, value) != 0) {
            logger.warning(path + " was outside the safe range and was changed to " + clamped + '.');
        }
        return clamped;
    }
}
