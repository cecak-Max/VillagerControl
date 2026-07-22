package cn.minekuai.villagercontrol;

final class VillagerPolicy {
    enum Denial {
        NONE,
        TOTAL_LIMIT,
        ACTIVE_LIMIT
    }

    record Density(int total, int active) {
        Density {
            if (total < 0 || active < 0 || active > total) {
                throw new IllegalArgumentException("Invalid villager density");
            }
        }
    }

    private VillagerPolicy() {
    }

    static Denial decide(
            Density current,
            boolean newcomerWillBeActive,
            int maxTotal,
            int maxActive
    ) {
        if (current.total() >= maxTotal) {
            return Denial.TOTAL_LIMIT;
        }
        if (newcomerWillBeActive && current.active() >= maxActive) {
            return Denial.ACTIVE_LIMIT;
        }
        return Denial.NONE;
    }

    static Denial decideForBreeding(Density current, int maxTotal) {
        return current.total() >= maxTotal ? Denial.TOTAL_LIMIT : Denial.NONE;
    }
}
