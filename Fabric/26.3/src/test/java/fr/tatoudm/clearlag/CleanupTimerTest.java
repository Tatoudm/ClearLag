package fr.tatoudm.clearlag;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CleanupTimerTest {
    private static final List<Integer> WARNINGS = List.of(60, 30, 10, 5);

    @Test
    void warnsOnceAtEachThresholdThenIsDue() {
        CleanupTimer timer = new CleanupTimer();
        timer.start(0, 600);
        List<Long> warned = new ArrayList<>();
        for (long now = 1000; now < 600_000; now += 1000) {
            timer.tick(now);
            assertFalse(timer.isDue(now));
            long remaining = timer.remainingSeconds(now);
            if (timer.warningReached(remaining, WARNINGS)) warned.add(remaining);
        }
        assertEquals(List.of(60L, 30L, 10L, 5L), warned);
        assertTrue(timer.isDue(600_000));
    }

    @Test
    void lagDoesNotSkipWarnings() {
        CleanupTimer timer = new CleanupTimer();
        timer.start(0, 65);
        timer.tick(7000);
        assertTrue(timer.warningReached(timer.remainingSeconds(7000), WARNINGS));
        assertFalse(timer.warningReached(timer.remainingSeconds(7000), WARNINGS));
    }

    @Test
    void pauseDoesNotCount() {
        CleanupTimer timer = new CleanupTimer();
        timer.start(0, 600);
        timer.tick(1000);
        assertEquals(589, timer.remainingSeconds(3_600_000), "frozen while paused");
        timer.tick(3_600_000);
        assertEquals(589, timer.remainingSeconds(3_600_000));
        assertFalse(timer.isDue(3_600_000));
    }

    @Test
    void extremelySlowServerIsStillCleaned() {
        CleanupTimer timer = new CleanupTimer();
        timer.start(0, 60);
        long now = 0;
        for (int i = 0; i < 6; i++) timer.tick(now += 15_000);
        assertTrue(timer.isDue(now));
    }

    @Test
    void zeroDisablesAutomaticCleanups() {
        CleanupTimer timer = new CleanupTimer();
        timer.start(0, 0);
        for (long now = 0; now < 100_000; now += 1000) {
            timer.tick(now);
            assertFalse(timer.isDue(now));
            assertFalse(timer.warningReached(timer.remainingSeconds(now), WARNINGS));
        }
        timer.schedule(100_000, 10);
        assertTrue(timer.isEnabled());
        assertTrue(timer.isDue(110_000));
    }
}
