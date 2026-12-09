// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The standalone launcher: the app's MAIN/LAUNCHER entry point.
 *
 * <p>It is a plain {@link Activity}, deliberately <em>not</em> an SDL
 * activity: showing it, validating game files and sharing diagnostics never
 * load the native engine library. The engine starts only when PLAY hands
 * off to {@link MainActivity} (the SDL game activity, in its own {@code
 * :game} process, so a native crash cannot take this launcher with it).
 *
 * <p>Only three actions exist: PLAY, LOCATE GAME FILES and SHARE
 * DIAGNOSTICS. Everything else — settings, mods, saves — stays inside the
 * game, exactly as upstream Open Annihilation ships it.
 */
public final class LauncherActivity extends Activity {

    private static final String PREFS = "launcher";
    private static final String KEY_GAME_DIR_PATH = "game_dir_path";
    private static final String KEY_GAME_DIR_URI = "game_dir_tree_uri";

    private static final int REQUEST_PICKER = 7701;
    private static final int REQUEST_STORAGE_PERMISSION = 7702;

    private static final String LAUNCHER_DIR = "launcher";
    private static final String LAUNCHER_LOG = "launcher.log";
    private static final String LAUNCHER_LOG_PREVIOUS = "launcher.log.1";
    private static final String GAME_SESSION_LOG = "game-session.log";
    private static final String DIAGNOSTICS_DIR = "diagnostics";

    private static final long LOG_ROTATE_BYTES = 256L * 1024L;
    private static final int MAX_DIAGNOSTIC_ENTRY_BYTES = 1024 * 1024;

    private SharedPreferences prefs;
    private TextView statusView;
    private TextView dirView;
    private TextView versionView;
    private TextView noteView;
    private Button playButton;
    private Button locateButton;
    private Button shareButton;

    private volatile File selectedDir;
    private volatile boolean filesValid;
    private volatile boolean busy;
    private volatile int scanGeneration;
    private final Object logLock = new Object();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        buildUi();
        appendLog("launcher session start (" + deviceSummary() + ")");
        refreshAsync(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        appendLog("launcher resumed");
        // A revoked permission, a moved folder or a game session that ended
        // in a crash are all picked up here, every time the launcher returns
        // to the foreground.
        refreshAsync(false);
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(24);
        root.setPadding(pad, dp(32), pad, dp(24));
        root.setBackgroundColor(0xFF10151B);

        TextView title = new TextView(this);
        title.setText("TOTAL ANNIHILATION");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFFE8EEF4);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Open Annihilation for Android");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subtitle.setTextColor(0xFF9FB0BE);
        root.addView(subtitle);

        statusView = text(16, 0xFFE8EEF4);
        statusView.setPadding(0, dp(20), 0, 0);
        root.addView(statusView);

        dirView = text(12, 0xFF9FB0BE);
        dirView.setTypeface(Typeface.MONOSPACE);
        dirView.setPadding(0, dp(6), 0, 0);
        root.addView(dirView);

        versionView = text(12, 0xFF71808E);
        versionView.setPadding(0, dp(4), 0, 0);
        versionView.setText("Version " + versionText());
        root.addView(versionView);

        playButton = button("PLAY", 0xFF2E6B34);
        playButton.setOnClickListener(v -> play());
        root.addView(playButton, topMarginParams(dp(20)));

        locateButton = button("LOCATE GAME FILES", 0xFF2B343E);
        locateButton.setOnClickListener(v -> locateGameFiles());
        root.addView(locateButton, topMarginParams(dp(12)));

        shareButton = button("SHARE DIAGNOSTICS", 0xFF2B343E);
        shareButton.setOnClickListener(v -> shareDiagnostics());
        root.addView(shareButton, topMarginParams(dp(12)));

        noteView = text(13, 0xFFC8A15A);
        noteView.setPadding(0, dp(20), 0, 0);
        root.addView(noteView);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        setContentView(scroll);
        applyState(null, "Checking game files…");
    }

    private TextView text(float sizeSp, int color) {
        TextView view = new TextView(this);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        return view;
    }

    private Button button(String label, int background) {
        Button view = new Button(this);
        view.setText(label);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        view.setTextColor(Color.WHITE);
        view.setAllCaps(true);
        view.setMinHeight(dp(56));
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(background);
        drawable.setCornerRadius(dp(8));
        view.setBackground(drawable);
        return view;
    }

    private LinearLayout.LayoutParams topMarginParams(int topMarginPx) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = topMarginPx;
        return params;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,
                value, getResources().getDisplayMetrics()));
    }

    // ------------------------------------------------------------- PLAY

    private void play() {
        File dir = selectedDir;
        if (!filesValid || dir == null) {
            locateGameFiles();
            return;
        }
        appendLog("handoff to game: " + dir.getAbsolutePath());
        try {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra(MainActivity.EXTRA_GAME_DIR, dir.getAbsolutePath());
            startActivity(intent);
        } catch (Exception error) {
            // The launcher itself must survive a failed handoff: report it
            // where the player can act on it, and keep the log line.
            appendLog("handoff failed: " + error);
            applyState(null, "The game could not be started (" + error.getMessage()
                    + "). Your game folder is unchanged; tap PLAY to try again.");
        }
    }

    // ------------------------------------------------- LOCATE GAME FILES

    private void locateGameFiles() {
        if (busy) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            appendLog("locate: all-files access not granted; opening its settings page");
            applyState(null, "All files access is off. Android needs it so the game can open "
                    + "your Total Annihilation folder directly. Turn it on for this app, "
                    + "then tap LOCATE GAME FILES again.");
            openAllFilesSettings();
            return;
        }
        if (Build.VERSION.SDK_INT < 30
                && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            applyState(null, "Storage permission is needed to look for the game files…");
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                    REQUEST_STORAGE_PERMISSION);
            return;
        }
        discoverAsync(true);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_STORAGE_PERMISSION) {
            return;
        }
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            appendLog("storage permission granted");
            discoverAsync(true);
        } else {
            appendLog("storage permission denied");
            applyState(null, "Storage permission was denied. Without it the launcher cannot "
                    + "see the game folder; tap LOCATE GAME FILES to try again.");
        }
    }

    /** Automatic discovery first; the system folder picker is the fallback. */
    private void discoverAsync(boolean openPickerWhenNotFound) {
        if (busy) {
            return;
        }
        busy = true;
        updateButtons();
        final int generation = ++scanGeneration;
        applyState(null, "Searching this device for Total Annihilation files…");
        new Thread(() -> {
            File found = GameFiles.findGameDirectory(storageRoots());
            GameFiles.Validation validation = found == null ? null : GameFiles.validate(found);
            runOnUiThread(() -> {
                busy = false;
                if (generation != scanGeneration) {
                    return;
                }
                if (validation != null && validation.valid) {
                    persistSelection(validation.dir, null);
                    appendLog("auto-discovery found game files: " + validation.dir.getAbsolutePath());
                    applyValidation(validation);
                } else if (openPickerWhenNotFound) {
                    appendLog("auto-discovery found nothing; opening the folder picker");
                    applyState(null, "No game files found automatically. "
                            + "Choose the folder that holds totala1.hpi.");
                    launchPicker();
                } else {
                    applyState(null, "No game files found on this device yet. "
                            + "Tap LOCATE GAME FILES to choose the folder.");
                }
                updateButtons();
            });
        }, "ta-launcher-discovery").start();
    }

    private void launchPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        String storedUri = prefs.getString(KEY_GAME_DIR_URI, null);
        if (!TextUtils.isEmpty(storedUri)) {
            try {
                intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(storedUri));
            } catch (Exception ignored) {
                // A stale initial location must never block picking a folder.
            }
        }
        try {
            startActivityForResult(intent, REQUEST_PICKER);
        } catch (Exception error) {
            appendLog("folder picker unavailable: " + error);
            applyState(null, "No folder picker is available on this device (" + error.getMessage() + "). "
                    + "Grant All files access in Settings, then tap LOCATE GAME FILES.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PICKER) {
            return;
        }
        // Cancelling the picker delivers no data at all; dereferencing it
        // (or an extras bundle inside it) is what used to crash the flow.
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            appendLog("folder selection cancelled");
            applyState(null, "Folder selection cancelled. Tap LOCATE GAME FILES to choose "
                    + "the folder that holds totala1.hpi.");
            return;
        }
        Uri treeUri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) {
            // Persisting is best-effort; the mapped device path is what the
            // game itself will open.
        }
        String documentId = null;
        try {
            documentId = DocumentsContract.getTreeDocumentId(treeUri);
        } catch (Exception ignored) {
            // Handled below as an unmappable selection.
        }
        String path = GameFiles.treeDocumentIdToPath(documentId,
                Environment.getExternalStorageDirectory().getAbsolutePath());
        if (path == null) {
            appendLog("folder selection could not be mapped to a device path: " + documentId);
            prefs.edit().putString(KEY_GAME_DIR_URI, treeUri.toString()).apply();
            applyState(null, "That folder cannot be mapped to a device path. Grant All files "
                    + "access in Settings, then tap LOCATE GAME FILES and the folder will be found.");
            return;
        }
        File picked = new File(path);
        busy = true;
        updateButtons();
        new Thread(() -> {
            GameFiles.Validation validation = GameFiles.validate(picked);
            runOnUiThread(() -> {
                busy = false;
                if (validation.valid) {
                    persistSelection(picked, treeUri);
                    appendLog("folder confirmed: " + picked.getAbsolutePath());
                    applyValidation(validation);
                } else {
                    prefs.edit().putString(KEY_GAME_DIR_URI, treeUri.toString()).apply();
                    appendLog("folder rejected: " + picked.getAbsolutePath()
                            + " (" + validation.message + ")");
                    applyValidation(validation);
                }
                updateButtons();
            });
        }, "ta-launcher-pick").start();
    }

    private void openAllFilesSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception first) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (Exception second) {
                appendLog("all-files settings unavailable: " + second);
                statusView.setText("All files access is off and its settings page could not be "
                        + "opened. Enable it for Total Annihilation in Android Settings, then return here.");
            }
        }
    }

    // ---------------------------------------------------- SHARE DIAGNOSTICS

    private void shareDiagnostics() {
        if (busy) {
            return;
        }
        busy = true;
        updateButtons();
        new Thread(() -> {
            File zip;
            try {
                zip = buildDiagnosticsZip();
            } catch (Exception error) {
                appendLog("diagnostics build failed: " + error);
                runOnUiThread(() -> {
                    busy = false;
                    applyState(null, "Diagnostics could not be built (" + error.getMessage() + "). "
                            + "The launcher log is kept in the app folder.");
                    updateButtons();
                });
                return;
            }
            runOnUiThread(() -> {
                busy = false;
                updateButtons();
                try {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("application/zip");
                    share.putExtra(Intent.EXTRA_SUBJECT, "Total Annihilation Android diagnostics");
                    share.putExtra(Intent.EXTRA_STREAM, DiagnosticsProvider.uriFor(zip));
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(share, "Share diagnostics"));
                    appendLog("diagnostics shared: " + zip.getName());
                } catch (Exception error) {
                    appendLog("diagnostics share failed: " + error);
                    applyState(null, "No app is available to share the diagnostics file "
                            + "(" + error.getMessage() + ").");
                }
            });
        }, "ta-launcher-share").start();
    }

    private File buildDiagnosticsZip() throws IOException {
        File launcherDir = new File(getFilesDir(), LAUNCHER_DIR);
        File outDir = new File(getFilesDir(), DIAGNOSTICS_DIR);
        if (!outDir.isDirectory() && !outDir.mkdirs()) {
            throw new IOException("Cannot create " + outDir);
        }
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        File zipFile = new File(outDir, "diagnostics-" + stamp + ".zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(zipFile))) {
            addEntry(zip, "report.txt", diagnosticsReport().getBytes("UTF-8"));
            addFileEntry(zip, LAUNCHER_LOG, new File(launcherDir, LAUNCHER_LOG));
            addFileEntry(zip, LAUNCHER_LOG_PREVIOUS, new File(launcherDir, LAUNCHER_LOG_PREVIOUS));
            addFileEntry(zip, GAME_SESSION_LOG, new File(launcherDir, GAME_SESSION_LOG));
            addFileEntry(zip, "perf.log", new File(launcherDir, "perf.log"));
            // The engine's own log (stdout+stderr under files/logs) persists
            // across a native crash because the streams are unbuffered; the
            // newest two files travel tail-capped.
            List<File> nativeLogs = GameFiles.newestNativeLogs(
                    new File(getFilesDir(), "logs"), 2);
            List<FrameStatsCsv.Source> statsSources = new ArrayList<>();
            if (!nativeLogs.isEmpty()) {
                String text = addTailEntry(zip, "native-log.txt", nativeLogs.get(0));
                statsSources.add(new FrameStatsCsv.Source("native-log.txt", text));
            }
            if (nativeLogs.size() > 1) {
                String text = addTailEntry(zip, "native-log-prev.txt", nativeLogs.get(1));
                statsSources.add(new FrameStatsCsv.Source("native-log-prev.txt", text));
            }
            // The engine's frame lines and memory samples as CSV: a row a
            // second, a column a field, so a profiling pass reads them
            // without a parser and the columns never shift between builds.
            addEntry(zip, "frame-stats.csv",
                    FrameStatsCsv.frameStats(statsSources).getBytes("UTF-8"));
            addEntry(zip, "perf.csv",
                    FrameStatsCsv.perfSamples(readText(new File(launcherDir, "perf.log")))
                            .getBytes("UTF-8"));
            // Own-UID logcat, captured only now (on SHARE): SDL/stderr tail
            // plus fatal-signal and tombstone headers from a crashed :game
            // process, which the log file cannot contain.
            String logcat = dumpLogcat();
            if (logcat != null && !logcat.isEmpty()) {
                addEntry(zip, "logcat.txt", logcat.getBytes("UTF-8"));
            }
        }
        return zipFile;
    }

    private String addTailEntry(ZipOutputStream zip, String name, File file) throws IOException {
        if (file == null || !file.isFile()) {
            return "";
        }
        String text = readText(file);
        if (file.length() > MAX_DIAGNOSTIC_ENTRY_BYTES) {
            int firstBreak = text.indexOf('\n');
            if (firstBreak >= 0) {
                text = text.substring(firstBreak + 1);
            }
        }
        addEntry(zip, name, text.getBytes("UTF-8"));
        return text;
    }

    private static String readText(File file) throws IOException {
        if (file == null || !file.isFile()) {
            return "";
        }
        return new String(GameFiles.readTail(file, MAX_DIAGNOSTIC_ENTRY_BYTES), "UTF-8");
    }

    /**
     * Dumps this app's own recent logcat (same UID, so the :game process's
     * lines are visible) bounded to the last few thousand lines and about a
     * megabyte. Returns null when logcat is unavailable on this device.
     */
    private String dumpLogcat() {
        Process process = null;
        try {
            process = new ProcessBuilder(
                    "logcat", "-d", "-v", "threadtime", "-b", "main,system,crash", "-t", "6000")
                    .redirectErrorStream(true)
                    .start();
            StringBuilder out = new StringBuilder();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), "UTF-8"));
            String line;
            int maxChars = MAX_DIAGNOSTIC_ENTRY_BYTES;
            while ((line = reader.readLine()) != null) {
                out.append(line).append('\n');
                if (out.length() > maxChars) {
                    out.delete(0, out.length() - maxChars);
                }
            }
            boolean finished = process.waitFor(15, TimeUnit.SECONDS);
            if (!finished) {
                process.destroy();
                appendLog("logcat dump timed out; keeping what was read");
            }
            return out.length() == 0 ? null : out.toString();
        } catch (Exception error) {
            appendLog("logcat unavailable: " + error);
            if (process != null) {
                process.destroy();
            }
            return null;
        }
    }

    private void addFileEntry(ZipOutputStream zip, String name, File file) throws IOException {
        if (file == null || !file.isFile()) {
            return;
        }
        byte[] data = readBounded(file, MAX_DIAGNOSTIC_ENTRY_BYTES);
        addEntry(zip, name, data);
    }

    private void addEntry(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }

    private byte[] readBounded(File file, int maxBytes) throws IOException {
        try (FileInputStream input = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = input.read(chunk)) != -1 && buffer.size() < maxBytes) {
                int allowed = Math.min(read, maxBytes - buffer.size());
                buffer.write(chunk, 0, allowed);
            }
            return buffer.toByteArray();
        }
    }

    private String diagnosticsReport() {
        StringBuilder report = new StringBuilder();
        report.append("Total Annihilation Android — launcher diagnostics\n");
        report.append("generated: ").append(now()).append("\n");
        report.append("app version: ").append(versionText()).append("\n");
        report.append("build number: ").append(BuildConfig.TA_BUILD_NUMBER).append("\n");
        report.append("git sha: ").append(BuildConfig.TA_GIT_SHA).append("\n");
        report.append("device: ").append(deviceSummary()).append("\n");
        report.append("all-files access: ").append(hasDirectAccess() ? "granted" : "not granted").append("\n");
        File dir = selectedDir;
        String external = Environment.getExternalStorageDirectory().getAbsolutePath();
        report.append("selected game folder: ")
                .append(dir == null ? "(none)" : GameFiles.redactPath(dir.getAbsolutePath(), external))
                .append("\n");
        if (dir != null) {
            report.append("validation: ").append(GameFiles.validate(dir).message).append("\n");
        }
        report.append("previous game session ended without a clean exit: ")
                .append(hasIncompleteGameSession() ? "yes" : "no").append("\n");
        report.append("launcher log lines kept: ").append(readTailLines(launcherLogFile(), 400).size()).append("\n");
        File engineDir = new File(getFilesDir(), "engine");
        report.append("engine assets folder: ").append(engineDir.isDirectory() ? "present" : "absent").append("\n");
        // SDL's Android pref path is the internal files directory itself
        // (SDL_SYS_GetPrefPath appends only a slash), so the engine's
        // preferences file is files/preferences.conf and its logs folder is
        // files/logs — not a per-vendor subdirectory.
        File preferencesFile = new File(getFilesDir(), "preferences.conf");
        if (preferencesFile.isFile()) {
            report.append("native preferences file: present (")
                    .append(preferencesFile.length()).append(" bytes)\n");
            report.append("native preferences stored game-directory key: ")
                    .append(GameFiles.containsText(preferencesFile, "open-annihilation.game-directory")
                            ? "yes" : "no").append("\n");
        } else {
            report.append("native preferences file: absent\n");
        }
        List<File> nativeLogs = GameFiles.newestNativeLogs(new File(getFilesDir(), "logs"), 1);
        if (!nativeLogs.isEmpty()) {
            File newest = nativeLogs.get(0);
            report.append("newest native log: ").append(newest.getName())
                    .append(" (").append(newest.length()).append(" bytes)\n");
            report.append("--- native log digest ---\n");
            report.append(GameFiles.nativeLogDigest(readTailLogLines(newest, 512 * 1024)));
        } else {
            report.append("newest native log: none\n");
        }
        report.append("--- memory recorder windows (perf.log; gameplay frame stats are in the native log above) ---\n");
        List<String> perfLines = new ArrayList<>();
        for (String line : readTailLogLines(new File(launcherFolder(), "perf.log"), 256 * 1024)) {
            if (!line.trim().isEmpty()) {
                perfLines.add(line.trim());
            }
        }
        if (perfLines.isEmpty()) {
            report.append("(no perf.log yet — play a session, then share again)\n");
        } else {
            int from = Math.max(0, perfLines.size() - 12);
            for (int i = from; i < perfLines.size(); i++) {
                report.append(perfLines.get(i)).append("\n");
            }
        }
        return report.toString();
    }

    /** Decodes the tail of {@code file}, dropping a partial first line. */
    private List<String> readTailLogLines(File file, int maxBytes) {
        List<String> lines = new ArrayList<>();
        try {
            byte[] tail = GameFiles.readTail(file, maxBytes);
            String text = new String(tail, "UTF-8");
            if (file.length() > maxBytes) {
                int firstBreak = text.indexOf('\n');
                if (firstBreak >= 0) {
                    text = text.substring(firstBreak + 1);
                }
            }
            String[] split = text.split("\n");
            for (String line : split) {
                lines.add(line);
            }
        } catch (Exception ignored) {
            // An unreadable native log digests as empty.
        }
        return lines;
    }

    // ------------------------------------------------------------ refresh

    /** Re-validates the stored selection; optionally re-runs auto-discovery. */
    private void refreshAsync(final boolean autoDiscoverWhenMissing) {
        final int generation = ++scanGeneration;
        new Thread(() -> {
            String stored = prefs.getString(KEY_GAME_DIR_PATH, null);
            File storedDir = TextUtils.isEmpty(stored) ? null : new File(stored);
            GameFiles.Validation validation = storedDir == null ? null : GameFiles.validate(storedDir);
            boolean incomplete = hasIncompleteGameSession();
            runOnUiThread(() -> {
                if (generation != scanGeneration) {
                    return;
                }
                showIncompleteSessionNote(incomplete);
                if (validation != null && validation.valid) {
                    applyValidation(validation);
                    return;
                }
                if (validation != null) {
                    // A remembered folder that stopped working (moved,
                    // revoked permission, card removed) is reported as-is;
                    // the player fixes it with LOCATE GAME FILES.
                    applyValidation(validation);
                    if (!autoDiscoverWhenMissing || !hasDirectAccess()) {
                        return;
                    }
                }
                if (autoDiscoverWhenMissing && hasDirectAccess()) {
                    discoverAsync(false);
                } else if (validation == null && !filesValid) {
                    // !filesValid: a picker confirmation that landed while
                    // this refresh was running keeps its result.
                    applyState(null, "No game folder selected yet. "
                            + "Tap LOCATE GAME FILES to choose the folder that holds totala1.hpi.");
                }
            });
        }, "ta-launcher-refresh").start();
    }

    private void showIncompleteSessionNote(boolean incomplete) {
        if (incomplete) {
            noteView.setText("The previous game session ended unexpectedly (no clean exit was "
                    + "recorded). The launcher and your files are unaffected: change the game "
                    + "folder, share diagnostics, or tap PLAY to try again.");
            appendLog("previous game session has no clean exit");
        } else {
            noteView.setText("");
        }
    }

    private boolean hasIncompleteGameSession() {
        List<String> lines = readTailLines(new File(launcherFolder(), GAME_SESSION_LOG), 200);
        return GameFiles.hasIncompleteSession(lines);
    }

    private void applyValidation(GameFiles.Validation validation) {
        selectedDir = validation.dir;
        filesValid = validation.valid;
        applyState(validation.dir, validation.message);
    }

    private void applyState(File dir, String message) {
        statusView.setText(message);
        dirView.setText(dir == null
                ? "Game folder: (none selected)"
                : "Game folder: " + dir.getAbsolutePath());
        updateButtons();
    }

    private void updateButtons() {
        boolean ready = filesValid && selectedDir != null;
        playButton.setEnabled(ready && !busy);
        locateButton.setEnabled(!busy);
        shareButton.setEnabled(!busy);
    }

    private void persistSelection(File dir, Uri treeUri) {
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(KEY_GAME_DIR_PATH, dir.getAbsolutePath());
        if (treeUri != null) {
            editor.putString(KEY_GAME_DIR_URI, treeUri.toString());
        }
        editor.apply();
    }

    // -------------------------------------------------------------- roots

    private boolean hasDirectAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Internal storage first, then memory cards and USB drives (RA3-style). */
    private List<File> storageRoots() {
        List<File> roots = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        List<File> candidates = new ArrayList<>();
        candidates.add(Environment.getExternalStorageDirectory());
        try {
            StorageManager manager = (StorageManager) getSystemService(STORAGE_SERVICE);
            if (manager != null) {
                for (StorageVolume volume : manager.getStorageVolumes()) {
                    File directory = null;
                    if (Build.VERSION.SDK_INT >= 30) {
                        directory = volume.getDirectory();
                    }
                    if (directory != null) {
                        candidates.add(directory);
                    }
                }
            }
        } catch (Exception ignored) {
            // The plain external-storage root below still covers the common case.
        }
        File[] storageChildren = new File("/storage").listFiles();
        if (storageChildren != null) {
            for (File child : storageChildren) {
                if (!child.getName().equals("emulated") && !child.getName().equals("self")) {
                    candidates.add(child);
                }
            }
        }
        for (File candidate : candidates) {
            String key;
            try {
                key = candidate.getCanonicalPath();
            } catch (Exception ignored) {
                key = candidate.getAbsolutePath();
            }
            if (seen.contains(key) || !candidate.isDirectory()) {
                continue;
            }
            seen.add(key);
            roots.add(candidate);
        }
        return roots;
    }

    // -------------------------------------------------------------- logging

    private File launcherFolder() {
        File dir = new File(getFilesDir(), LAUNCHER_DIR);
        if (!dir.isDirectory()) {
            dir.mkdirs();
        }
        return dir;
    }

    private File launcherLogFile() {
        return new File(launcherFolder(), LAUNCHER_LOG);
    }

    private void appendLog(String line) {
        synchronized (logLock) {
            try {
                File folder = launcherFolder();
                File log = new File(folder, LAUNCHER_LOG);
                if (log.length() > LOG_ROTATE_BYTES) {
                    File previous = new File(folder, LAUNCHER_LOG_PREVIOUS);
                    if (previous.exists()) {
                        previous.delete();
                    }
                    log.renameTo(previous);
                }
                FileOutputStream out = new FileOutputStream(log, true);
                try {
                    out.write((now() + " " + line + "\n").getBytes("UTF-8"));
                } finally {
                    out.close();
                }
            } catch (Exception ignored) {
                // Logging must never take the launcher down.
            }
        }
    }

    private List<String> readTailLines(File file, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (file == null || !file.isFile()) {
            return lines;
        }
        try {
            byte[] data = readBounded(file, 512 * 1024);
            String text = new String(data, "UTF-8");
            String[] split = text.split("\n");
            for (int i = Math.max(0, split.length - maxLines); i < split.length; i++) {
                lines.add(split[i]);
            }
        } catch (Exception ignored) {
            // An unreadable log reads as empty; diagnostics stay available.
        }
        return lines;
    }

    // ---------------------------------------------------------------- misc

    private String deviceSummary() {
        String abi = "";
        try {
            String[] abis = Build.SUPPORTED_ABIS;
            if (abis != null && abis.length > 0) {
                abi = abis[0];
            }
        } catch (Exception ignored) {
            // A summary must never fail the launcher.
        }
        return Build.MANUFACTURER + " " + Build.MODEL + ", Android "
                + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + "), " + abi;
    }

    private String versionText() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode()
                    : info.versionCode;
            return info.versionName + " (" + code + ")";
        } catch (Exception ignored) {
            return "unknown";
        }
    }

    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
    }
}
