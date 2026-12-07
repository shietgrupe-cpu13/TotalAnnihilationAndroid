// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.app.ActivityManager;
import android.app.Application;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.MediaStore;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Small, app-UID-only session log installed before SDL loads native code. */
final class StartupDiagnostics {
    private static final String TAG = "TA-Diagnostics";
    private static final long MAX_LOGCAT_BYTES = DiagnosticsLimits.MAX_LOGCAT_BYTES;
    private static final long MAX_EVENT_BYTES = 1024L * 1024;
    private static final int MAX_SESSIONS = DiagnosticsLimits.MAX_SESSIONS;
    private static final Object LOCK = new Object();
    private static Application app;
    private static File root, session, eventsFile, logcatFile;
    private static OutputStream publicEvents;
    private static OutputStream publicLogcat;
    private static long logcatBytes;
    private static long publicEventsBytes;
    private static java.lang.Process logcat;
    private static ScheduledExecutorService worker;
    private static Thread.UncaughtExceptionHandler previousHandler;
    private static volatile long mainHeartbeat;
    private static long anrHeartbeat;
    private static boolean started;

    private StartupDiagnostics() {}

    static void install(Application application) {
        app = application;
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            recordThrowable("Uncaught Java exception on " + thread.getName(), error);
            if (previousHandler != null) previousHandler.uncaughtException(thread, error);
            else { Process.killProcess(Process.myPid()); System.exit(10); }
        });
        beginSession();
        record("INFO", "Application.attachBaseContext: diagnostics ready before Activity/native load");
    }

    static void start(Application application) {
        if (app == null) install(application);
        synchronized (LOCK) { if (started) return; started = true; }
        record("INFO", identity(application));
        recoverPreviousSessions();
        collectPreviousExits(application);
        startLogcat();
        worker = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ta-diagnostics-watch"); t.setDaemon(true); return t;
        });
        Handler main = new Handler(Looper.getMainLooper());
        Runnable pulse = new Runnable() { @Override public void run() { mainHeartbeat = android.os.SystemClock.elapsedRealtime(); main.postDelayed(this, 1000); } };
        main.post(pulse);
        worker.scheduleAtFixedRate(() -> {
            long delay = android.os.SystemClock.elapsedRealtime() - mainHeartbeat;
            if (mainHeartbeat != 0 && delay > 5000 && anrHeartbeat != mainHeartbeat) {
                anrHeartbeat = mainHeartbeat;
                StringBuilder trace = new StringBuilder("Main thread unresponsive for at least ").append(delay).append(" ms");
                for (StackTraceElement frame : Looper.getMainLooper().getThread().getStackTrace()) trace.append("\n at ").append(frame);
                record("ANR", trace.toString()); flush();
            } else if (delay <= 5000) anrHeartbeat = 0;
        }, 5, 5, TimeUnit.SECONDS);
        worker.scheduleAtFixedRate(StartupDiagnostics::flush, 1, 1, TimeUnit.SECONDS);
        pruneSessions();
    }

    static void record(String level, String message) {
        String line = timestamp() + " " + level + " " + message.replace('\0', '?') + "\n";
        synchronized (LOCK) {
            append(eventsFile, line, true);
            byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
            if (publicEvents != null && publicEventsBytes + bytes.length <= MAX_EVENT_BYTES) try { publicEvents.write(bytes); publicEvents.flush(); publicEventsBytes += bytes.length; } catch (IOException ignored) { closePublic(); }
        }
        android.util.Log.println(level.equals("ERROR") || level.equals("FATAL") || level.equals("ANR") ? android.util.Log.ERROR : android.util.Log.INFO, TAG, message);
    }

    static void activityStarting() { record("INFO", "MainActivity.onCreate entered"); }
    static void nativeLibrariesRequested(String[] libraries) {
        StringBuilder names = new StringBuilder();
        for (String library : libraries) { if (names.length() != 0) names.append(','); names.append(library); }
        record("INFO", "SDL3 native library load requested: " + names);
    }
    static void graphics(String details) { record("INFO", "Graphics: " + details); }
    static void engine(String details) { record("INFO", "Engine: " + details); }
    static void gameImport(String details) { record("INFO", "Game-file import: " + details); }

    static File sessionDirectory() { return session; }

    static void writeArchive(ZipOutputStream zip) throws IOException {
        synchronized (LOCK) { flush(); }
        File[] dirs = new File(root, "sessions").listFiles(File::isDirectory);
        if (dirs == null) return;
        java.util.Arrays.sort(dirs, (a,b) -> b.getName().compareTo(a.getName()));
        int count = Math.min(MAX_SESSIONS, dirs.length);
        for (int i = 0; i < count; i++) {
            File[] files = dirs[i].listFiles(File::isFile);
            if (files == null) continue;
            for (File file : files) {
                zip.putNextEntry(new ZipEntry("sessions/" + dirs[i].getName() + "/" + file.getName()));
                try (InputStream in = new java.io.FileInputStream(file)) {
                    byte[] b = new byte[8192]; int left = (int)Math.min(file.length(), MAX_LOGCAT_BYTES);
                    for (int n; left > 0 && (n = in.read(b, 0, Math.min(b.length, left))) > 0; left -= n) zip.write(b,0,n);
                }
                zip.closeEntry();
            }
        }
        File crashes = new File(root, "crashes"); File[] traces = crashes.listFiles(File::isFile);
        if (traces != null) for (int i = Math.max(0, traces.length - MAX_SESSIONS); i < traces.length; i++) addFile(zip, traces[i], "crashes/" + traces[i].getName());
        File[] engineLogs = nativeEngineLogs();
        if (engineLogs.length == 0) {
            record("WARN", "No native engine log file was found for the diagnostics archive");
        } else {
            File latest = engineLogs[0];
            try {
                byte[] tail = readEngineLogTail(latest);
                zip.putNextEntry(new ZipEntry("engine-logs/" + latest.getName() + "-tail.txt"));
                zip.write(tail);
                zip.closeEntry();
                record("INFO", "Included bounded native engine log tail: " + latest.getName());
            } catch (IOException error) {
                record("WARN", "Could not read native engine log: " + error.getClass().getSimpleName());
            }
        }
    }

    static String latestLogs() throws IOException {
        flush();
        StringBuilder out = new StringBuilder();
        readInto(eventsFile, out, MAX_EVENT_BYTES);
        out.append("\n--- app UID logcat ---\n"); readInto(logcatFile, out, MAX_LOGCAT_BYTES);
        File[] engineLogs = nativeEngineLogs();
        if (engineLogs.length > 0) {
            try {
                out.append("\n--- native engine log tail: ").append(engineLogs[0].getName()).append(" ---\n");
                out.append(new String(readEngineLogTail(engineLogs[0]), StandardCharsets.UTF_8));
            } catch (IOException error) {
                out.append("\nNative engine log could not be read: ").append(error.getClass().getSimpleName()).append('\n');
            }
        }
        return out.toString();
    }

    static void clearAll() {
        synchronized (LOCK) {
            closePublic();
            if (logcat != null) logcat.destroy();
            logcat = null;
            logcatBytes = 0;
            deleteTree(root);
            deletePublicDocuments();
            beginSession();
            record("INFO", "Logs cleared by user; new session started");
            if (app != null) startLogcat();
        }
    }

    static void flush() { synchronized (LOCK) { sync(eventsFile); sync(logcatFile); } }

    private static void beginSession() {
        root = new File(app.getFilesDir(), "diagnostics");
        File sessions = new File(root, "sessions"); sessions.mkdirs();
        String id = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(new Date()) + "-" + Process.myPid();
        session = new File(sessions, id); session.mkdirs();
        eventsFile = new File(session, "events.log"); logcatFile = new File(session, "logcat.txt");
        try { new FileOutputStream(eventsFile, true).close(); new FileOutputStream(logcatFile, true).close(); }
        catch (IOException ignored) { }
        publicEventsBytes = 0;
        publicEvents = openDocuments("ta-" + id + "-events.log");
        publicLogcat = openDocuments("ta-" + id + "-logcat.txt");
        record("INFO", "Session " + id + " started; private fallback=" + session.getAbsolutePath());
    }

    private static OutputStream openDocuments(String name) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues(); values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/TotalAnnihilation/Diagnostics/");
                Uri uri = app.getContentResolver().insert(MediaStore.Files.getContentUri("external"), values);
                if (uri != null) { OutputStream out = app.getContentResolver().openOutputStream(uri, "wa"); if (out != null) return out; }
            }
        } catch (Exception error) { android.util.Log.w(TAG, "Documents export unavailable; using internal log", error); }
        File external = app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (external == null) return null;
        File dir = new File(external, "TotalAnnihilation/Diagnostics");
        if (!dir.isDirectory() && !dir.mkdirs()) return null;
        try { return new FileOutputStream(new File(dir, name), true); } catch (IOException error) { return null; }
    }

    private static void startLogcat() {
        if (logcat != null) {
            try { logcat.exitValue(); logcat = null; }
            catch (IllegalThreadStateException stillRunning) { return; }
        }
        try {
            logcat = new ProcessBuilder("/system/bin/logcat", "-v", "threadtime", "--uid=" + Process.myUid()).redirectErrorStream(true).start();
            final java.lang.Process process = logcat;
            Thread reader = new Thread(() -> {
                byte[] buffer = new byte[4096];
                try (InputStream input = process.getInputStream(); FileOutputStream output = new FileOutputStream(logcatFile, true)) {
                    for (int n; (n = input.read(buffer)) >= 0;) {
                    synchronized (LOCK) { int take = DiagnosticsLimits.bytesToAppend(logcatBytes,n); if (take == 0) break; output.write(buffer,0,take); if (publicLogcat != null) try { publicLogcat.write(buffer,0,take); if (logcatBytes % 32768 < take) publicLogcat.flush(); } catch (IOException ignored) { closePublicLogcat(); } logcatBytes += take; if (logcatBytes % 32768 < take) output.flush(); }
                    }
                } catch (IOException error) { record("WARN", "logcat capture stopped: " + error.getClass().getSimpleName()); }
            }, "ta-app-logcat"); reader.setDaemon(true); reader.start();
        } catch (IOException error) { record("WARN", "Cannot start app logcat capture: " + error.getMessage()); }
    }

    private static void recoverPreviousSessions() {
        File[] old = new File(root, "sessions").listFiles(File::isDirectory); if (old == null) return;
        for (File dir : old) if (!dir.equals(session) && !new File(dir, "recovered.txt").exists()) {
            try (FileWriter writer = new FileWriter(new File(dir, "recovered.txt"))) { writer.write("Session ended without a clean activity shutdown; may be a crash, ANR, or force-stop.\n"); }
            catch (IOException ignored) { }
            record("WARN", "Recovered prior incomplete session " + dir.getName());
        }
    }

    private static void collectPreviousExits(Context context) {
        if (Build.VERSION.SDK_INT < 30) return;
        Api30.collectPreviousExits(context);
    }

    /** Keeps API-30-only class references out of the base Android verifier path. */
    private static final class Api30 {
        static void collectPreviousExits(Context context) {
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            File crashes = new File(root, "crashes"); crashes.mkdirs();
            for (android.app.ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(context.getPackageName(), 0, MAX_SESSIONS)) {
                String name = "exit-" + exit.getTimestamp() + "-reason-" + exit.getReason() + ".txt"; File target = new File(crashes,name);
                if (target.exists()) continue;
                try (FileOutputStream out = new FileOutputStream(target)) {
                    out.write(("Reason=" + exit.getReason() + " status=" + exit.getStatus() + " description=" + exit.getDescription() + "\n").getBytes(StandardCharsets.UTF_8));
                    try (InputStream trace = exit.getTraceInputStream()) { if (trace != null) copyLimited(trace,out,1024 * 1024); }
                }
                record("WARN", "Recovered Android process exit: " + name);
            }
        } catch (Exception error) { record("WARN", "Previous process exit traces unavailable: " + error.getClass().getSimpleName()); }
        }
    }

    private static void pruneSessions() {
        File[] dirs = new File(root, "sessions").listFiles(File::isDirectory); if (dirs == null) return;
        java.util.Arrays.sort(dirs,(a,b)->b.getName().compareTo(a.getName()));
        for (int i=DiagnosticsLimits.sessionsToKeep(dirs.length);i<dirs.length;i++) deleteTree(dirs[i]);
        File[] crashes = new File(root,"crashes").listFiles(File::isFile);
        if(crashes!=null) {
            java.util.Arrays.sort(crashes,(a,b)->b.getName().compareTo(a.getName()));
            for(int i=MAX_SESSIONS;i<crashes.length;i++) crashes[i].delete();
        }
        prunePublicDocuments();
    }

    private static String identity(Context c) {
        String version="unknown"; try { version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName; } catch(Exception ignored){}
        return "Device/build: app="+c.getPackageName()+" version="+version+" Android="+Build.VERSION.RELEASE+" API="+Build.VERSION.SDK_INT+" device="+Build.MANUFACTURER+"/"+Build.MODEL+" ABI="+(Build.SUPPORTED_ABIS.length==0?"unknown":Build.SUPPORTED_ABIS[0]);
    }
    private static File[] nativeEngineLogs() {
        String home = System.getenv("HOME");
        if (home == null || home.isEmpty()) return new File[0];
        String xdg = System.getenv("XDG_DATA_HOME");
        File data = xdg != null && new File(xdg).isAbsolute() ? new File(xdg) : new File(home, ".local/share");
        File folder = new File(new File(data, "open-annihilation"), "logs");
        File[] files = folder.listFiles(file -> file.isFile()
            && file.getName().startsWith("open-annihilation-") && file.getName().endsWith(".log"));
        if (files == null) return new File[0];
        java.util.Arrays.sort(files, (left, right) -> Long.compare(right.lastModified(), left.lastModified()));
        return files;
    }
    private static byte[] readEngineLogTail(File file) throws IOException {
        long length = file.length();
        long toSkip = DiagnosticsLimits.engineLogStart(length);
        try (InputStream input = new java.io.FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream(DiagnosticsLimits.engineLogBytes(length))) {
            while (toSkip > 0) {
                long skipped = input.skip(toSkip);
                if (skipped == 0) {
                    if (input.read() < 0) break;
                    skipped = 1;
                }
                toSkip -= skipped;
            }
            copyLimited(input, output, DiagnosticsLimits.engineLogBytes(length));
            return output.toByteArray();
        }
    }
    private static void recordThrowable(String message, Throwable error) {
        StringBuilder text = new StringBuilder(message).append('\n');
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause != error) text.append("Caused by: ").append(cause).append('\n');
            for (StackTraceElement frame : cause.getStackTrace()) text.append(" at ").append(frame).append('\n');
        }
        record("FATAL", text.toString()); flush();
    }
    private static void append(File file,String text,boolean sync) { if(file==null)return; byte[] bytes=text.getBytes(StandardCharsets.UTF_8); if(file.equals(eventsFile)&&file.length()+bytes.length>MAX_EVENT_BYTES)return; try(FileOutputStream out=new FileOutputStream(file,true)){out.write(bytes);if(sync)out.getFD().sync();}catch(IOException ignored){} }
    private static void sync(File file) { if(file==null)return; try(FileOutputStream out=new FileOutputStream(file,true)){out.getFD().sync();}catch(IOException ignored){} }
    private static void closePublic(){if(publicEvents!=null){try{publicEvents.close();}catch(IOException ignored){} publicEvents=null;}closePublicLogcat();}
    private static void closePublicLogcat(){if(publicLogcat!=null){try{publicLogcat.close();}catch(IOException ignored){}publicLogcat=null;}}
    private static void prunePublicDocuments() {
        pruneDocuments(false);
    }
    private static void deletePublicDocuments() {
        pruneDocuments(true);
        File external = app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (external != null) deleteTree(new File(external, "TotalAnnihilation/Diagnostics"));
    }
    private static void pruneDocuments(boolean clear) {
        if (Build.VERSION.SDK_INT < 29 || app == null) return;
        android.database.Cursor cursor = null;
        try {
            String relative = Environment.DIRECTORY_DOCUMENTS + "/TotalAnnihilation/Diagnostics/";
            cursor = app.getContentResolver().query(MediaStore.Files.getContentUri("external"),
                new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?",
                new String[]{relative, "ta-%"}, MediaStore.MediaColumns.DATE_MODIFIED + " DESC");
            if (cursor == null) return;
            int kept = 0;
            while (cursor.moveToNext()) {
                if (!clear && kept++ < MAX_SESSIONS * 2) continue;
                Uri old = Uri.withAppendedPath(MediaStore.Files.getContentUri("external"), cursor.getString(0));
                app.getContentResolver().delete(old, null, null);
            }
        } catch (Exception error) { android.util.Log.w(TAG, "Could not prune Documents diagnostics", error); }
        finally { if (cursor != null) cursor.close(); }
    }
    private static String timestamp(){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.ROOT);f.setTimeZone(TimeZone.getTimeZone("UTC"));return f.format(new Date());}
    private static void copyLimited(InputStream in,OutputStream out,int limit)throws IOException{byte[]b=new byte[8192];for(int n;limit>0&&(n=in.read(b,0,Math.min(b.length,limit)))>0;limit-=n)out.write(b,0,n);}
    private static void addFile(ZipOutputStream zip,File file,String name)throws IOException{zip.putNextEntry(new ZipEntry(name));try(InputStream in=new java.io.FileInputStream(file)){copyLimited(in,zip,(int)Math.min(file.length(),MAX_LOGCAT_BYTES));}zip.closeEntry();}
    private static void readInto(File file,StringBuilder out,long max)throws IOException{if(file==null||!file.isFile())return;try(InputStream in=new java.io.FileInputStream(file)){byte[]b=new byte[8192];for(int n;max>0&&(n=in.read(b,0,(int)Math.min(b.length,max)))>0;max-=n)out.append(new String(b,0,n,StandardCharsets.UTF_8));}}
    private static void deleteTree(File file){if(file==null||!file.exists())return;File[]children=file.listFiles();if(children!=null)for(File child:children)deleteTree(child);file.delete();}
}
