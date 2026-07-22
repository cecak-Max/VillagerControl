package cn.minekuai.villagercontrol;

import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;

public final class VillagerPolicySelfTest {
    private VillagerPolicySelfTest() {
    }

    public static void main(String[] args) {
        expect(VillagerPolicy.Denial.NONE, 23, 5, true);
        expect(VillagerPolicy.Denial.TOTAL_LIMIT, 24, 5, true);
        expect(VillagerPolicy.Denial.ACTIVE_LIMIT, 12, 6, true);
        expect(VillagerPolicy.Denial.NONE, 12, 6, false);
        expect(VillagerPolicy.Denial.TOTAL_LIMIT, 24, 6, false);
        expectBreeding(VillagerPolicy.Denial.NONE, 23, 6);
        expectBreeding(VillagerPolicy.Denial.TOTAL_LIMIT, 24, 0);
        if (!ControlSettings.mustBypassPopulationLimit(SpawnReason.CURED)) {
            throw new AssertionError("Cured villagers must bypass population limits");
        }

        boolean rejected = false;
        try {
            new VillagerPolicy.Density(2, 3);
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        if (!rejected) {
            throw new AssertionError("Density must reject active > total");
        }

        System.out.println("VillagerPolicySelfTest: PASS");
    }

    private static void expect(
            VillagerPolicy.Denial expected,
            int total,
            int active,
            boolean newcomerWillBeActive
    ) {
        VillagerPolicy.Denial actual = VillagerPolicy.decide(
                new VillagerPolicy.Density(total, active),
                newcomerWillBeActive,
                24,
                6
        );
        if (actual != expected) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void expectBreeding(VillagerPolicy.Denial expected, int total, int active) {
        VillagerPolicy.Denial actual = VillagerPolicy.decideForBreeding(
                new VillagerPolicy.Density(total, active),
                24
        );
        if (actual != expected) {
            throw new AssertionError("Expected breeding " + expected + " but got " + actual);
        }
    }
}
