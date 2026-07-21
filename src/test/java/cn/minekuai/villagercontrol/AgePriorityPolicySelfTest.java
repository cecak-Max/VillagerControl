package cn.minekuai.villagercontrol;

import java.util.List;
import java.util.UUID;

public final class AgePriorityPolicySelfTest {
    private AgePriorityPolicySelfTest() {
    }

    public static void main(String[] args) {
        UUID oldest = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID sameAgeFirst = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID sameAgeSecond = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID youngest = UUID.fromString("00000000-0000-0000-0000-000000000004");

        List<AgePriorityPolicy.Candidate> candidates = List.of(
                new AgePriorityPolicy.Candidate(youngest, 400L),
                new AgePriorityPolicy.Candidate(sameAgeSecond, 200L),
                new AgePriorityPolicy.Candidate(oldest, 100L),
                new AgePriorityPolicy.Candidate(sameAgeFirst, 200L)
        );

        expect(List.of(oldest, sameAgeFirst), AgePriorityPolicy.selectOldest(candidates, 2));
        expect(List.of(oldest, sameAgeFirst, sameAgeSecond), AgePriorityPolicy.selectOldest(candidates, 3));
        expect(List.of(), AgePriorityPolicy.selectOldest(candidates, 0));
        expect(List.of(), AgePriorityPolicy.selectOldest(List.of(), 6));
        require(AgePriorityPolicy.availableSeats(6, 0, 0) == 6, "all seats free");
        require(AgePriorityPolicy.availableSeats(6, 5, 1) == 0, "restock reservation keeps hard cap");
        require(AgePriorityPolicy.availableSeats(6, 8, 0) == 0, "external active villagers can fill all seats");
        System.out.println("AgePriorityPolicySelfTest: PASS");
    }

    private static void expect(List<UUID> expected, List<UUID> actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError("Failed: " + name);
        }
    }
}
