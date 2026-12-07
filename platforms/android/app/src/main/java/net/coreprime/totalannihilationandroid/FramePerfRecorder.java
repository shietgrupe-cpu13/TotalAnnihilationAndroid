// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.os.Debug;
import android.view.Choreographer;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/**
 * Lightweight gameplay frame recorder for the game process. Driven by
 * Choreographer vsync callbacks (no engine hooks, no per-frame allocation
 * beyond the callback), it appends one summary line per 10-second window
 * to {@code perf.log}: average FPS, 1% low, P95/P99 frame times, stutter
 * counts, worst frame and a PSS memory sample. The launcher harvests the
 * file into diagnostics shares; nothing here runs while the game is
 * backgrounded, and a crashed game process simply leaves the last written
 * windows behind.
 */
final class FramePerfRecorder {

    private static final long WINDOW_MS = 10_000L;
    private static final int MIN_WINDOW_FRAMES = 30;
    private static final long MAX_LOG_BYTES = 512L * 1024L;
    private static final int ROTATE_TAIL_BYTES = 256 * 1024;

    private final File logFile;
    private final Choreographer choreographer;
    private final GameFrameStats window = new GameFrameStats();
    private final Choreographer.FrameCallback callback = this::onFrame;

    private boolean running;
    private long lastFrameNanos = -1L;
    private long windowStartMs;
    private int framesSinceWindowCheck;
    private long totalFrames;
    private double totalFrameMs;

    FramePerfRecorder(File logFile) {
        this.logFile = logFile;
        this.choreographer = Choreographer.getInstance();
    }

    synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        lastFrameNanos = -1L;
        window.clear();
        windowStartMs = System.currentTimeMillis();
        framesSinceWindowCheck = 0;
        choreographer.postFrameCallback(callback);
    }

    synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        choreographer.removeFrameCallback(callback);
        writeWindow("stop");
    }

    private void onFrame(long frameTimeNanos) {
        synchronized (this) {
            if (!running) {
                return;
            }
            if (lastFrameNanos >= 0L) {
                double intervalMs = (frameTimeNanos - lastFrameNanos) / 1_000_000.0;
                int before = window.count();
                window.add(intervalMs);
                if (window.count() > before) {
                    totalFrames++;
                    totalFrameMs += intervalMs;
                }
            }
            lastFrameNanos = frameTimeNanos;
            if (++framesSinceWindowCheck >= 30) {
                framesSinceWindowCheck = 0;
                if (System.currentTimeMillis() - windowStartMs >= WINDOW_MS) {
                    writeWindow("window");
                }
            }
        }
        choreographer.postFrameCallback(callback);
    }

    private void writeWindow(String reason) {
        long now = System.currentTimeMillis();
        int frames = window.count();
        if (frames >= MIN_WINDOW_FRAMES) {
            double cumulativeMean = totalFrames > 0 ? totalFrameMs / totalFrames : 0.0;
            String line = String.format(Locale.US,
                    "perf %s t=%d frames=%d span_ms=%d avg_fps=%.1f avg_ms=%.2f low1_fps=%.1f "
                            + "p95_ms=%.1f p99_ms=%.1f stutter33=%d stutter50=%d stutter100=%d max_ms=%.1f "
                            + "cum_frames=%d cum_avg_fps=%.1f pss_mb=%d",
                    reason, now, frames, now - windowStartMs,
                    window.avgFps(), window.meanMs(), window.low1Fps(),
                    window.p95Ms(), window.p99Ms(),
                    window.stuttersOver(33.0), window.stuttersOver(50.0), window.stuttersOver(100.0),
                    window.maxMs(),
                    totalFrames, cumulativeMean > 0.0 ? 1000.0 / cumulativeMean : 0.0,
                    memoryPssMb());
            appendLine(line);
        }
        window.clear();
        windowStartMs = now;
        framesSinceWindowCheck = 0;
    }

    private int memoryPssMb() {
        try {
            Debug.MemoryInfo info = new Debug.MemoryInfo();
            Debug.getMemoryInfo(info);
            return info.getTotalPss() / 1024;
        } catch (Exception ignored) {
            return -1;
        }
    }

    private void appendLine(String line) {
        try {
            File parent = logFile.getParentFile();
            if (parent != null && !parent.isDirectory()) {
                parent.mkdirs();
            }
            if (logFile.length() > MAX_LOG_BYTES) {
                byte[] tail = GameFiles.readTail(logFile, ROTATE_TAIL_BYTES);
                String text = new String(tail, "UTF-8");
                int firstBreak = text.indexOf('\n');
                if (firstBreak >= 0) {
                    text = text.substring(firstBreak + 1);
                }
                FileOutputStream rewrite = new FileOutputStream(logFile);
                try {
                    rewrite.write(text.getBytes("UTF-8"));
                } finally {
                    rewrite.close();
                }
            }
            FileOutputStream out = new FileOutputStream(logFile, true);
            try {
                out.write((line + "\n").getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Exception ignored) {
            // Diagnostics must never disturb gameplay.
        }
    }
}
