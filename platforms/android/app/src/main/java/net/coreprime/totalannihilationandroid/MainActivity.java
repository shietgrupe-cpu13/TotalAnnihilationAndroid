// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * The native game activity. The launcher (the MAIN/LAUNCHER entry point)
 * starts this activity — and only this activity loads the engine library,
 * through SDLActivity, in the dedicated {@code :game} process.
 */
public final class MainActivity extends SDLActivity {

    /** The validated Total Annihilation folder, handed over by the launcher. */
    public static final String EXTRA_GAME_DIR =
            "net.coreprime.totalannihilationandroid.extra.GAME_DIR";

    private static final String SESSION_DIR = "launcher";
    private static final String SESSION_LOG = "game-session.log";

    private static boolean javaCrashMarkerInstalled;

    private FramePerfRecorder perfRecorder;

    @Override
    protected void onCreate(Bundle state) {
        installJavaCrashMarker();
        try {
            perfRecorder = new FramePerfRecorder(
                    new File(new File(getFilesDir(), SESSION_DIR), "perf.log"));
        } catch (Exception ignored) {
            perfRecorder = null;
        }
        appendSessionLine("start");
        try {
            copyEngineAssets("");
        } catch (IOException error) {
            throw new IllegalStateException("Unable to prepare engine resources", error);
        }
        super.onCreate(state);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (perfRecorder != null) {
            perfRecorder.start();
        }
    }

    @Override
    protected void onPause() {
        if (perfRecorder != null) {
            perfRecorder.stop();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        appendSessionLine("destroyed");
        super.onDestroy();
    }

    /**
     * The game is landscape, full stop. SDLActivity's default picks the
     * orientation from the first window size, so a phone held upright at
     * launch rotates the game to portrait despite the manifest; override it
     * to always request sensor landscape (either landscape side).
     */
    @Override
    public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    /**
     * The folder the launcher validated becomes the engine's {@code
     * --game-dir} argument, the highest-priority folder in the engine's own
     * resolution order. Without it, the engine falls back to its remembered
     * folder exactly as on desktop.
     */
    @Override
    protected String[] getArguments() {
        try {
            Intent intent = getIntent();
            String gameDir = intent == null ? null : intent.getStringExtra(EXTRA_GAME_DIR);
            if (gameDir != null && !gameDir.isEmpty()) {
                return new String[]{"--game-dir", gameDir};
            }
        } catch (Exception ignored) {
            // Fall through to the engine's own folder resolution.
        }
        return super.getArguments();
    }

    /**
     * Records a Java-side crash in this process into the session log (the
     * first line only, bounded) before handing over to the previous handler,
     * so a Java failure is distinguishable from a native one in diagnostics.
     * Runs only when the process is already dying; no gameplay cost.
     */
    private void installJavaCrashMarker() {
        synchronized (MainActivity.class) {
            if (javaCrashMarkerInstalled) {
                return;
            }
            javaCrashMarkerInstalled = true;
        }
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            String message = error == null || error.getMessage() == null
                    ? "" : error.getMessage().replace('\n', ' ').trim();
            if (message.length() > 200) {
                message = message.substring(0, 200);
            }
            String kind = "java-crash "
                    + (error == null ? "?" : error.getClass().getSimpleName())
                    + ": " + message;
            appendSessionLine(kind);
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
    }

    /**
     * Records this session's start (and, on a clean exit, its destruction)
     * so the launcher can tell a clean exit from a native crash afterwards:
     * a crash kills this process before the {@code destroyed} line is
     * written. Best-effort only; it must never block the game from starting.
     */
    private void appendSessionLine(String kind) {
        try {
            File dir = new File(getFilesDir(), SESSION_DIR);
            if (!dir.isDirectory()) {
                dir.mkdirs();
            }
            File log = new File(dir, SESSION_LOG);
            FileOutputStream out = new FileOutputStream(log, true);
            try {
                String line = kind + " " + System.currentTimeMillis()
                        + " pid=" + android.os.Process.myPid() + "\n";
                out.write(line.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Exception ignored) {
            // The game starts regardless of its session diary.
        }
    }

    private void copyEngineAssets(String relative) throws IOException {
        String[] children = getAssets().list(relative);
        if (children == null || children.length == 0) {
            if (!relative.isEmpty()) {
                File target = new File(new File(getFilesDir(), "engine"), relative);
                if (target.isFile()) {
                    return;
                }
                File parent = target.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Cannot create " + parent);
                }
                try (InputStream input = getAssets().open(relative);
                     FileOutputStream output = new FileOutputStream(target)) {
                    byte[] buffer = new byte[16 * 1024];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        output.write(buffer, 0, read);
                    }
                }
            }
            return;
        }

        File directory = relative.isEmpty()
            ? new File(getFilesDir(), "engine")
            : new File(new File(getFilesDir(), "engine"), relative);
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Cannot create " + directory);
        }
        for (String child : children) {
            copyEngineAssets(relative.isEmpty() ? child : relative + "/" + child);
        }
    }
}
