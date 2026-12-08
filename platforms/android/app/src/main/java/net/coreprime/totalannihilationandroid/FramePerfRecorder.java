// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.os.Debug;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/**
 * Lightweight memory recorder for the game process. Every 10 seconds it
 * appends one PSS sample line to {@code perf.log}; the launcher harvests
 * the file into diagnostics shares. Nothing here runs while the game is
 * backgrounded, and a crashed game process simply leaves the last written
 * windows behind.
 *
 * <p>Gameplay FPS is deliberately not measured here. A Choreographer
 * callback fires on every vsync whether or not the engine presented a
 * frame, so on TA01 it reported a flat 119 FPS (the panel's refresh)
 * through a session whose engine rendered at roughly 10 FPS. The
 * engine's own per-second {@code frame stats} lines in the native log
 * are the frame-rate record; this recorder only keeps the memory
 * windows, which the native log does not have.
 */
final class FramePerfRecorder {

    private static final long WINDOW_MS = 10_000L;
    private static final long MIN_STOP_SPAN_MS = 250L;
    private static final long MAX_LOG_BYTES = 512L * 1024L;
    private static final int ROTATE_TAIL_BYTES = 256 * 1024;

    private final File logFile;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean running;
    private long windowStartMs;

    private final Runnable sampleTask = new Runnable() {
        @Override
        public void run() {
            synchronized (FramePerfRecorder.this) {
                if (!running) {
                    return;
                }
                writeWindow("window");
                handler.postDelayed(this, WINDOW_MS);
            }
        }
    };

    FramePerfRecorder(File logFile) {
        this.logFile = logFile;
    }

    synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        windowStartMs = System.currentTimeMillis();
        handler.removeCallbacks(sampleTask);
        handler.postDelayed(sampleTask, WINDOW_MS);
    }

    synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        handler.removeCallbacks(sampleTask);
        if (System.currentTimeMillis() - windowStartMs >= MIN_STOP_SPAN_MS) {
            writeWindow("stop");
        }
    }

    private void writeWindow(String reason) {
        long now = System.currentTimeMillis();
        String line = String.format(Locale.US,
                "perf %s t=%d span_ms=%d pss_mb=%d",
                reason, now, now - windowStartMs, memoryPssMb());
        appendLine(line);
        windowStartMs = now;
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
