package cn.minekuai.villagercontrol;

import java.util.UUID;

public final class PriorityRebalancePolicySelfTest {
    private PriorityRebalancePolicySelfTest() {
    }

    public static void main(String[] args) {
        UUID firstWorld = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID secondWorld = UUID.fromString("00000000-0000-0000-0000-000000000002");

        String origin = PriorityRebalancePolicy.coalesceKey(firstWorld, 0.0, 0.0);
        require(origin.equals(PriorityRebalancePolicy.coalesceKey(firstWorld, 0.0, 0.0)),
                "duplicate event position coalesces");
        require(!origin.equals(PriorityRebalancePolicy.coalesceKey(firstWorld, 15.0, 0.0)),
                "different position in one chunk remains independent");
        require(!origin.equals(PriorityRebalancePolicy.coalesceKey(firstWorld, 0.0, 15.0)),
                "different Z position remains independent");
        require(!origin.equals(PriorityRebalancePolicy.coalesceKey(secondWorld, 0.0, 0.0)),
                "different worlds remain independent");
        System.out.println("PriorityRebalancePolicySelfTest: PASS");
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Failed: " + name);
        }
    }
}
