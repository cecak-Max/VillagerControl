package cn.minekuai.villagercontrol;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Pure limits and ordering rules for the temporary vanilla job-search leases.
 */
final class ProfessionQueuePolicy {
    private ProfessionQueuePolicy() {
    }

    static StartBlock startBlock(
            int localSeekers,
            int maxLocalSeekers,
            int globalSeekers,
            int maxGlobalSeekers,
            int localActiveVillagers,
            int maxLocalActiveVillagers
    ) {
        if (localSeekers >= maxLocalSeekers) {
            return StartBlock.LOCAL_SEEKER_CAPACITY;
        }
        if (globalSeekers >= maxGlobalSeekers) {
            return StartBlock.GLOBAL_SEEKER_CAPACITY;
        }
        if (localActiveVillagers >= maxLocalActiveVillagers) {
            return StartBlock.LOCAL_AI_CAPACITY;
        }
        return StartBlock.NONE;
    }

    static List<UUID> selectOldest(List<Candidate> candidates, int maximum) {
        if (maximum <= 0 || candidates.isEmpty()) {
            return List.of();
        }
        return candidates.stream()
                .sorted(Comparator.comparingLong(Candidate::ageRankMillis)
                        .thenComparing(candidate -> candidate.entityId().toString()))
                .limit(maximum)
                .map(Candidate::entityId)
                .toList();
    }

    static long leaseDeadline(long nowMillis, long leaseDurationMillis) {
        return Math.addExact(nowMillis, Math.max(1L, leaseDurationMillis));
    }

    static long retryAt(long nowMillis, long cooldownMillis) {
        return Math.addExact(nowMillis, Math.max(1L, cooldownMillis));
    }

    enum StartBlock {
        NONE,
        LOCAL_SEEKER_CAPACITY,
        GLOBAL_SEEKER_CAPACITY,
        LOCAL_AI_CAPACITY
    }

    record Candidate(UUID entityId, long ageRankMillis) {
    }
}
