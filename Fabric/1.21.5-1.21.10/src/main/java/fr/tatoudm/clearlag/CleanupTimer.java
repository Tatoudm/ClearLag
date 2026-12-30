package fr.tatoudm.clearlag;

import java.util.List;

/** Automatic cleanup countdown. All times are monotonic milliseconds. */
final class CleanupTimer {
    /**
     * A longer gap between two ticks means the server was paused (empty server, single-player menu).
     * Only the excess is ignored, so that cleanups still happen on an extremely slow server.
     */
    static final long PAUSE_THRESHOLD_MS = 10_000;

    private boolean enabled;
    private long nextClearAt;
    private long lastTickAt;
    private long lastRemaining;

    void start(long now, long intervalSeconds) {
        lastTickAt = now;
        schedule(now, intervalSeconds);
    }

    /** An interval of 0 disables automatic cleanups. */
    void schedule(long now, long intervalSeconds) {
        enabled = intervalSeconds > 0;
        nextClearAt = now + intervalSeconds * 1000L;
        lastRemaining = intervalSeconds;
    }

    /** Must be called every tick, so that time spent paused does not count. */
    void tick(long now) {
        long gap = now - lastTickAt;
        if (gap > PAUSE_THRESHOLD_MS) nextClearAt += gap - PAUSE_THRESHOLD_MS;
        lastTickAt = now;
    }

    long remainingSeconds(long now) {
        long effectiveNow = Math.min(now, lastTickAt + PAUSE_THRESHOLD_MS);
        return Math.max(0, (nextClearAt - effectiveNow + 999) / 1000);
    }

    boolean isEnabled() {
        return enabled;
    }

    boolean isDue(long now) {
        return enabled && now >= nextClearAt;
    }

    // A lagging server can skip whole seconds, so check every threshold crossed since the last check.
    boolean warningReached(long remaining, List<Integer> warnings) {
        long previous = lastRemaining;
        lastRemaining = remaining;
        if (!enabled || remaining <= 0) return false;
        for (int warning : warnings) {
            if (warning >= remaining && warning < previous) return true;
        }
        return false;
    }
}
