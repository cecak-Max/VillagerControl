package cn.minekuai.villagercontrol;

final class RestockPolicy {
    static final int MINIMUM_WORK_WINDOW_TICKS = 1_200;

    private RestockPolicy() {
    }

    static int workWindowTicks(int start, int end) {
        if (start == end) {
            return 24_000;
        }
        return Math.floorMod(end - start, 24_000);
    }

    static boolean hasReachedDailyLimit(boolean currentDayObserved, int restocksToday, int maxRestocks) {
        return currentDayObserved && restocksToday >= maxRestocks;
    }

    static boolean isWorkTime(long worldTime, int start, int end) {
        int normalized = (int) Math.floorMod(worldTime, 24000L);
        if (start == end) {
            return true;
        }
        if (start < end) {
            return normalized >= start && normalized < end;
        }
        return normalized >= start || normalized < end;
    }

    static boolean canWake(
            boolean exhausted,
            boolean trading,
            int restocksToday,
            int maxRestocks,
            boolean newMinecraftDay,
            boolean workTime,
            long nowMillis,
            long retryAfterMillis,
            int currentlyAwake,
            int maxAwake,
            int nearbyActive,
            int maxNearbyActive
    ) {
        if (!passesGlobalConditions(
                exhausted,
                trading,
                restocksToday,
                maxRestocks,
                newMinecraftDay,
                workTime,
                nowMillis,
                retryAfterMillis,
                currentlyAwake,
                maxAwake
        )) {
            return false;
        }
        return nearbyActive < maxNearbyActive;
    }

    static boolean passesGlobalConditions(
            boolean exhausted,
            boolean trading,
            int restocksToday,
            int maxRestocks,
            boolean newMinecraftDay,
            boolean workTime,
            long nowMillis,
            long retryAfterMillis,
            int currentlyAwake,
            int maxAwake
    ) {
        return blockedBy(
                exhausted,
                trading,
                restocksToday,
                maxRestocks,
                newMinecraftDay,
                workTime,
                nowMillis,
                retryAfterMillis,
                currentlyAwake,
                maxAwake
        ) == BlockReason.NONE;
    }

    static BlockReason blockedBy(
            boolean exhausted,
            boolean trading,
            int restocksToday,
            int maxRestocks,
            boolean newMinecraftDay,
            boolean workTime,
            long nowMillis,
            long retryAfterMillis,
            int currentlyAwake,
            int maxAwake
    ) {
        if (!exhausted) {
            return BlockReason.NOT_EXHAUSTED;
        }
        if (nowMillis < retryAfterMillis) {
            return BlockReason.COOLDOWN;
        }
        if (!workTime) {
            return BlockReason.OUTSIDE_WORK_TIME;
        }
        if (!newMinecraftDay && restocksToday >= maxRestocks) {
            return BlockReason.DAILY_LIMIT;
        }
        if (trading) {
            return BlockReason.TRADING;
        }
        if (currentlyAwake >= maxAwake) {
            return BlockReason.GLOBAL_CAPACITY;
        }
        return BlockReason.NONE;
    }

    enum BlockReason {
        NONE,
        NOT_EXHAUSTED,
        COOLDOWN,
        OUTSIDE_WORK_TIME,
        DAILY_LIMIT,
        TRADING,
        GLOBAL_CAPACITY
    }
}
