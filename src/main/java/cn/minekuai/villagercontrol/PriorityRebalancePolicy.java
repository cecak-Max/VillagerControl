package cn.minekuai.villagercontrol;

import java.util.UUID;

/** Pure queue-key policy so nearby but distinct trading halls are never merged. */
final class PriorityRebalancePolicy {
    private PriorityRebalancePolicy() {
    }

    static String coalesceKey(UUID worldId, double x, double z) {
        if (worldId == null) {
            throw new IllegalArgumentException("worldId cannot be null");
        }
        return worldId
                + ":" + Long.toUnsignedString(Double.doubleToLongBits(x), 16)
                + ':' + Long.toUnsignedString(Double.doubleToLongBits(z), 16);
    }
}
