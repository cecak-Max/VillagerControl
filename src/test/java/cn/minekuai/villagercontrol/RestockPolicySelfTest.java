package cn.minekuai.villagercontrol;

public final class RestockPolicySelfTest {
    private RestockPolicySelfTest() {
    }

    public static void main(String[] args) {
        require(RestockPolicy.isWorkTime(2000, 2000, 9000), "work start is inclusive");
        require(RestockPolicy.isWorkTime(8999, 2000, 9000), "work end previous tick");
        require(!RestockPolicy.isWorkTime(9000, 2000, 9000), "work end is exclusive");
        require(RestockPolicy.isWorkTime(23000, 22000, 2000), "wrapped late time");
        require(RestockPolicy.isWorkTime(1000, 22000, 2000), "wrapped early time");
        require(!RestockPolicy.isWorkTime(12000, 22000, 2000), "wrapped outside time");
        require(RestockPolicy.workWindowTicks(2000, 9000) == 7000, "normal work window length");
        require(RestockPolicy.workWindowTicks(22000, 2000) == 4000, "wrapped work window length");
        require(RestockPolicy.workWindowTicks(2000, 2000) == 24000, "equal endpoints mean all day");
        require(RestockPolicy.workWindowTicks(23999, 0) == 1, "one tick wrapped window");
        require(RestockPolicy.hasReachedDailyLimit(true, 2, 2), "current day limit closes lease");
        require(!RestockPolicy.hasReachedDailyLimit(false, 2, 2), "old day count cannot close new day lease");

        require(canWake(true, false, 0, false, true, 0, 4), "normal exhausted trade");
        require(!canWake(false, false, 0, false, true, 0, 4), "not exhausted");
        require(!canWake(true, true, 0, false, true, 0, 4), "currently trading");
        require(!canWake(true, false, 2, false, true, 0, 4), "daily limit");
        require(canWake(true, false, 2, true, true, 0, 4), "new day allows vanilla reset");
        require(!canWake(true, false, 0, false, false, 0, 4), "outside work time");
        require(!canWake(true, false, 0, false, true, 4, 4), "simultaneous cap");
        require(!canWake(true, false, 0, false, true, 0, 4, 1000L, 0L, 6, 6), "nearby active cap");
        require(!canWake(true, false, 0, false, true, 0, 4, 1000L, 1001L), "cooldown");

        expectBlock(RestockPolicy.BlockReason.NOT_EXHAUSTED, false, false, 0, false, true, 0, 4, 1000L, 0L);
        expectBlock(RestockPolicy.BlockReason.COOLDOWN, true, true, 2, false, false, 4, 4, 1000L, 1001L);
        expectBlock(RestockPolicy.BlockReason.OUTSIDE_WORK_TIME, true, true, 2, false, false, 4, 4, 1000L, 0L);
        expectBlock(RestockPolicy.BlockReason.DAILY_LIMIT, true, true, 2, false, true, 4, 4, 1000L, 0L);
        expectBlock(RestockPolicy.BlockReason.TRADING, true, true, 0, false, true, 4, 4, 1000L, 0L);
        expectBlock(RestockPolicy.BlockReason.GLOBAL_CAPACITY, true, false, 0, false, true, 4, 4, 1000L, 0L);
        expectBlock(RestockPolicy.BlockReason.NONE, true, false, 2, true, true, 0, 4, 1000L, 0L);
        System.out.println("RestockPolicySelfTest: PASS");
    }

    private static boolean canWake(
            boolean exhausted,
            boolean trading,
            int restocks,
            boolean newDay,
            boolean workTime,
            int awake,
            int maxAwake
    ) {
        return canWake(exhausted, trading, restocks, newDay, workTime, awake, maxAwake, 1000L, 0L, 0, 6);
    }

    private static boolean canWake(
            boolean exhausted,
            boolean trading,
            int restocks,
            boolean newDay,
            boolean workTime,
            int awake,
            int maxAwake,
            long now,
            long retryAfter
    ) {
        return canWake(exhausted, trading, restocks, newDay, workTime, awake, maxAwake, now, retryAfter, 0, 6);
    }

    private static boolean canWake(
            boolean exhausted,
            boolean trading,
            int restocks,
            boolean newDay,
            boolean workTime,
            int awake,
            int maxAwake,
            long now,
            long retryAfter,
            int nearbyActive,
            int maxNearbyActive
    ) {
        return RestockPolicy.canWake(
                exhausted,
                trading,
                restocks,
                2,
                newDay,
                workTime,
                now,
                retryAfter,
                awake,
                maxAwake,
                nearbyActive,
                maxNearbyActive
        );
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Failed: " + name);
        }
    }

    private static void expectBlock(
            RestockPolicy.BlockReason expected,
            boolean exhausted,
            boolean trading,
            int restocks,
            boolean newDay,
            boolean workTime,
            int awake,
            int maxAwake,
            long now,
            long retryAfter
    ) {
        RestockPolicy.BlockReason actual = RestockPolicy.blockedBy(
                exhausted,
                trading,
                restocks,
                2,
                newDay,
                workTime,
                now,
                retryAfter,
                awake,
                maxAwake
        );
        if (actual != expected) {
            throw new AssertionError("Expected block " + expected + " but got " + actual);
        }
    }
}
