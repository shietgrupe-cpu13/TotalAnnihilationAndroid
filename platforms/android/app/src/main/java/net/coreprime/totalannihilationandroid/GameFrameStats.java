// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import java.util.Arrays;

/**
 * Bounded frame-interval statistics for the gameplay frame recorder.
 * Pure Java (no Android types) so the math is unit-testable on the host.
 *
 * <p>Samples are frame intervals in milliseconds kept in a ring buffer.
 * Intervals above {@link #DISCONTINUITY_MS} are dropped: they are pauses
 * (activity backgrounded, dialog shown), not rendered frames, and counting
 * them would poison every average.
 */
public final class GameFrameStats {

    /** Ring capacity: at 120 fps this is ~68 s of frames; windows clear sooner. */
    static final int MAX_SAMPLES = 8192;

    /** Intervals longer than this are discontinuities, not frames. */
    static final double DISCONTINUITY_MS = 1000.0;

    private final double[] ring = new double[MAX_SAMPLES];
    private int head;
    private int count;
    private double sum;

    /** Adds one frame interval; non-positive and discontinuity values are ignored. */
    public synchronized void add(double frameMs) {
        if (!(frameMs > 0.0) || frameMs > DISCONTINUITY_MS) {
            return;
        }
        if (count < MAX_SAMPLES) {
            count++;
        } else {
            sum -= ring[head];
        }
        ring[head] = frameMs;
        sum += frameMs;
        head = (head + 1) % MAX_SAMPLES;
    }

    public synchronized void clear() {
        head = 0;
        count = 0;
        sum = 0.0;
    }

    public synchronized int count() {
        return count;
    }

    public synchronized double meanMs() {
        return count == 0 ? 0.0 : sum / count;
    }

    /** Average frames per second over the sampled intervals. */
    public synchronized double avgFps() {
        double mean = meanMs();
        return mean > 0.0 ? 1000.0 / mean : 0.0;
    }

    public synchronized double maxMs() {
        double max = 0.0;
        for (int i = 0; i < count; i++) {
            if (ring[i] > max) {
                max = ring[i];
            }
        }
        return max;
    }

    /** How many intervals were strictly longer than {@code thresholdMs}. */
    public synchronized int stuttersOver(double thresholdMs) {
        int found = 0;
        for (int i = 0; i < count; i++) {
            if (ring[i] > thresholdMs) {
                found++;
            }
        }
        return found;
    }

    /**
     * Nearest-rank percentile: the smallest interval that at least
     * {@code percentile} percent of samples are at or below.
     */
    public synchronized double percentile(double percentile) {
        if (count == 0) {
            return 0.0;
        }
        double[] sorted = sortedCopy();
        int rank = (int) Math.ceil(percentile / 100.0 * count);
        int index = Math.min(count - 1, Math.max(0, rank - 1));
        return sorted[index];
    }

    public double p95Ms() {
        return percentile(95.0);
    }

    public double p99Ms() {
        return percentile(99.0);
    }

    /**
     * 1% low: average FPS over the worst 1% of intervals (at least one),
     * the standard smoothness figure — one bad second dominates it.
     */
    public synchronized double low1Fps() {
        if (count == 0) {
            return 0.0;
        }
        double[] sorted = sortedCopy();
        int worst = Math.max(1, count / 100);
        double total = 0.0;
        for (int i = 0; i < worst; i++) {
            total += sorted[count - 1 - i];
        }
        double mean = total / worst;
        return mean > 0.0 ? 1000.0 / mean : 0.0;
    }

    private double[] sortedCopy() {
        double[] copy = Arrays.copyOf(ring, count);
        Arrays.sort(copy);
        return copy;
    }
}
