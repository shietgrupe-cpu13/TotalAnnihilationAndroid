// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * Host-side tests for the frame statistics the gameplay recorder reports.
 * Expected values are computed by hand from the inputs, never fabricated:
 * the same math will summarise the POCO X7 Pro measurements.
 */
public final class GameFrameStatsTest {

    private static final double EPS = 0.35;

    @Test
    public void emptyStatsAreZero() {
        GameFrameStats stats = new GameFrameStats();
        assertEquals(0, stats.count());
        assertEquals(0.0, stats.meanMs(), EPS);
        assertEquals(0.0, stats.avgFps(), EPS);
        assertEquals(0.0, stats.low1Fps(), EPS);
        assertEquals(0.0, stats.p95Ms(), EPS);
        assertEquals(0.0, stats.maxMs(), EPS);
    }

    @Test
    public void uniformFramesGiveConsistentAverages() {
        GameFrameStats stats = new GameFrameStats();
        for (int i = 0; i < 600; i++) {
            stats.add(16.7);
        }
        assertEquals(600, stats.count());
        assertEquals(16.7, stats.meanMs(), EPS);
        assertEquals(1000.0 / 16.7, stats.avgFps(), EPS);
        assertEquals(1000.0 / 16.7, stats.low1Fps(), EPS);
        assertEquals(16.7, stats.p95Ms(), EPS);
        assertEquals(16.7, stats.p99Ms(), EPS);
        assertEquals(16.7, stats.maxMs(), EPS);
        assertEquals(0, stats.stuttersOver(50.0));
    }

    @Test
    public void spikesShowInLowsStuttersAndMaxButNotMean() {
        GameFrameStats stats = new GameFrameStats();
        for (int i = 0; i < 1000; i++) {
            stats.add(10.0);
        }
        for (int i = 0; i < 10; i++) {
            stats.add(120.0);
        }
        assertEquals(1010, stats.count());
        assertEquals(120.0, stats.maxMs(), EPS);
        assertEquals(10, stats.stuttersOver(50.0));
        assertEquals(10, stats.stuttersOver(100.0));
        // Worst 1% of 1010 = 10 samples, all spikes: 1000/120 fps.
        assertEquals(1000.0 / 120.0, stats.low1Fps(), EPS);
        // Mean is dominated by the 1000 fast frames.
        assertEquals(1000.0 / ((1000 * 10.0 + 10 * 120.0) / 1010.0), stats.avgFps(), EPS);
        // P95 still lands inside the fast majority.
        assertEquals(10.0, stats.p95Ms(), EPS);
    }

    @Test
    public void discontinuitiesAndBadValuesAreIgnored() {
        GameFrameStats stats = new GameFrameStats();
        stats.add(16.0);
        stats.add(5000.0);   // pause / background gap
        stats.add(0.0);
        stats.add(-3.0);
        stats.add(Double.NaN);
        assertEquals(1, stats.count());
        assertEquals(16.0, stats.meanMs(), EPS);
    }

    @Test
    public void ringBufferCapsSamples() {
        GameFrameStats stats = new GameFrameStats();
        for (int i = 0; i < GameFrameStats.MAX_SAMPLES + 100; i++) {
            stats.add(20.0);
        }
        assertEquals(GameFrameStats.MAX_SAMPLES, stats.count());
        assertEquals(20.0, stats.meanMs(), EPS);
        assertEquals(50.0, stats.avgFps(), EPS);
    }

    @Test
    public void clearResetsEverything() {
        GameFrameStats stats = new GameFrameStats();
        stats.add(16.0);
        stats.clear();
        assertEquals(0, stats.count());
        assertEquals(0.0, stats.avgFps(), EPS);
    }
}
