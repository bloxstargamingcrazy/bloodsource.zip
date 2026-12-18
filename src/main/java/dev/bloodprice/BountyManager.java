package dev.bloodprice;

import java.util.List;

/** Percentage-based Blood Price rules, read from config.yml. */
public final class BountyManager {

    private final BloodPricePlugin plugin;

    public BountyManager(BloodPricePlugin plugin) {
        this.plugin = plugin;
    }

    private long pct(String key, long def, long max) {
        return Math.max(0, Math.min(max, plugin.getConfig().getLong(key, def)));
    }

    /** Bounty taken from a victim with this bounty (and given to the killer). */
    public long transferFor(long bounty) {
        return bounty * pct("bounty-transfer-percent", 100, 100) / 100;
    }

    /** Coins a killer earns for killing a victim with this bounty. */
    public long coinsFor(long bounty) {
        return bounty * pct("coin-percent", 40, 1000) / 100;
    }

    private List<Long> milestones() {
        List<Long> l = plugin.getConfig().getLongList("milestones");
        return l.isEmpty() ? List.of(500L, 1000L, 2500L, 5000L, 10000L) : l;
    }

    /** Highest milestone crossed going from before to after, or 0. */
    public long milestoneCrossed(long before, long after) {
        long hit = 0;
        for (long m : milestones()) {
            if (before < m && after >= m && m > hit) hit = m;
        }
        return hit;
    }

    /** Next milestone above this bounty, or -1 if none. */
    public long nextMilestone(long bounty) {
        long best = -1;
        for (long m : milestones()) {
            if (m > bounty && (best < 0 || m < best)) best = m;
        }
        return best;
    }
}
