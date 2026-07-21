package cn.minekuai.villagercontrol;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Pure, deterministic ordering for the local full-AI seats. */
final class AgePriorityPolicy {
    private AgePriorityPolicy() {
    }

    static List<UUID> selectOldest(Collection<Candidate> candidates, int capacity) {
        if (capacity <= 0 || candidates.isEmpty()) {
            return List.of();
        }
        return candidates.stream()
                .sorted(Comparator.comparingLong(Candidate::bornAtMillis)
                        .thenComparing(Candidate::entityId))
                .limit(capacity)
                .map(Candidate::entityId)
                .toList();
    }

    static int availableSeats(int maxActive, int fixedActive, int reservedRestockSeats) {
        return Math.max(0, maxActive - Math.max(0, fixedActive) - Math.max(0, reservedRestockSeats));
    }

    record Candidate(UUID entityId, long bornAtMillis) {
        Candidate {
            if (entityId == null) {
                throw new IllegalArgumentException("entityId cannot be null");
            }
        }
    }
}
