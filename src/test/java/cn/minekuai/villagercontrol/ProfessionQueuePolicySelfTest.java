package cn.minekuai.villagercontrol;

import java.util.List;
import java.util.UUID;

public final class ProfessionQueuePolicySelfTest {
    private ProfessionQueuePolicySelfTest() {
    }

    public static void main(String[] args) {
        UUID oldest = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID sameAgeFirst = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID sameAgeSecond = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID youngest = UUID.fromString("00000000-0000-0000-0000-000000000004");

        List<ProfessionQueuePolicy.Candidate> candidates = List.of(
                new ProfessionQueuePolicy.Candidate(youngest, 400L),
                new ProfessionQueuePolicy.Candidate(sameAgeSecond, 200L),
                new ProfessionQueuePolicy.Candidate(oldest, 100L),
                new ProfessionQueuePolicy.Candidate(sameAgeFirst, 200L)
        );
        expect(List.of(oldest, sameAgeFirst), ProfessionQueuePolicy.selectOldest(candidates, 2));
        expect(List.of(), ProfessionQueuePolicy.selectOldest(candidates, 0));

        expectBlock(ProfessionQueuePolicy.StartBlock.NONE, 0, 2, 0, 8, 5, 6);
        expectBlock(ProfessionQueuePolicy.StartBlock.LOCAL_SEEKER_CAPACITY, 2, 2, 2, 8, 3, 6);
        expectBlock(ProfessionQueuePolicy.StartBlock.GLOBAL_SEEKER_CAPACITY, 1, 2, 8, 8, 3, 6);
        expectBlock(ProfessionQueuePolicy.StartBlock.LOCAL_AI_CAPACITY, 1, 2, 7, 8, 6, 6);

        require(ProfessionQueuePolicy.leaseDeadline(1_000L, 20_000L) == 21_000L, "20 second lease");
        require(ProfessionQueuePolicy.retryAt(21_000L, 10_000L) == 31_000L, "10 second retry");
        System.out.println("ProfessionQueuePolicySelfTest: PASS");
    }

    private static void expect(List<UUID> expected, List<UUID> actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void expectBlock(
            ProfessionQueuePolicy.StartBlock expected,
            int localSeekers,
            int maxLocalSeekers,
            int globalSeekers,
            int maxGlobalSeekers,
            int localActive,
            int maxLocalActive
    ) {
        ProfessionQueuePolicy.StartBlock actual = ProfessionQueuePolicy.startBlock(
                localSeekers,
                maxLocalSeekers,
                globalSeekers,
                maxGlobalSeekers,
                localActive,
                maxLocalActive
        );
        if (actual != expected) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Failed: " + name);
        }
    }
}
