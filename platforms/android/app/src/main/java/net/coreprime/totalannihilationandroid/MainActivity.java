// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.Build;
import android.provider.DocumentsContract;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.ArrayList;
import java.util.UUID;

public final class MainActivity extends SDLActivity {
    private static final int PICK_GAME_FOLDER = 7314;
    private static final String SAF_PREFS = "oa-saf-sources";
    private static final String SAF_PREFIX = "oa-saf://";
    private static final String[] COLUMNS = {
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED
    };

    @Override
    protected String[] getLibraries() {
        String[] libraries = new String[] {"SDL3", "main"};
        StartupDiagnostics.nativeLibrariesRequested(libraries);
        return libraries;
    }

    @Override
    protected void onCreate(Bundle state) {
        StartupDiagnostics.activityStarting();
        try {
            copyEngineAssets("");
        } catch (IOException error) {
            throw new IllegalStateException("Unable to prepare engine resources", error);
        }
        super.onCreate(state);
    }

    @Override protected void onResume() { super.onResume(); StartupDiagnostics.record("INFO", "MainActivity.onResume"); }
    @Override protected void onPause() { StartupDiagnostics.record("INFO", "MainActivity.onPause"); super.onPause(); }
    @Override protected void onDestroy() { StartupDiagnostics.record("INFO", "MainActivity.onDestroy"); super.onDestroy(); }

    public void oaRecordDiagnostic(String message) { StartupDiagnostics.record("INFO", message); }

    public void oaShowDiagnostics() {
        runOnUiThread(() -> new AlertDialog.Builder(this)
            .setTitle("Total Annihilation diagnostics")
            .setItems(new String[] {"Share Diagnostics ZIP", "Copy Logs", "Clear Logs"}, (dialog, which) -> {
                if (which == 0) shareDiagnostics();
                else if (which == 1) copyDiagnostics();
                else new AlertDialog.Builder(this).setTitle("Clear saved diagnostics?")
                    .setMessage("This removes saved diagnostic sessions from this app.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Clear", (d, v) -> clearDiagnostics()).show();
            }).setNegativeButton("Close", null).show());
    }

    private void shareDiagnostics() {
        new Thread(() -> {
            try {
                File archive = new File(getCacheDir(), "total-annihilation-diagnostics.zip");
                try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
                    android.content.pm.PackageInfo packageInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
                    zipText(zip, "device-and-build.txt", "Total Annihilation Android diagnostics\nPackage: " + getPackageName()
                        + "\nVersion: " + packageInfo.versionName + " (" + packageInfo.versionCode + ")"
                        + "\nAndroid: " + Build.VERSION.RELEASE + " API " + Build.VERSION.SDK_INT
                        + "\nDevice: " + Build.MANUFACTURER + " " + Build.MODEL
                        + "\nABI: " + (Build.SUPPORTED_ABIS.length == 0 ? "unknown" : Build.SUPPORTED_ABIS[0])
                        + "\nGame data is excluded.\n");
                    zipText(zip, "latest-session.txt", StartupDiagnostics.latestLogs());
                    StartupDiagnostics.writeArchive(zip);
                }
                runOnUiThread(() -> {
                    Uri uri = Uri.parse("content://" + getPackageName() + ".diagnostics/diagnostics.zip");
                    Intent send = new Intent(Intent.ACTION_SEND).setType("application/zip");
                    send.putExtra(Intent.EXTRA_STREAM, uri);
                    send.putExtra(Intent.EXTRA_SUBJECT, "Total Annihilation Android diagnostics");
                    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(send, "Share diagnostics"));
                });
            } catch (Exception error) {
                StartupDiagnostics.record("ERROR", "Preparing diagnostics ZIP failed: " + error.getClass().getSimpleName());
                runOnUiThread(() -> android.widget.Toast.makeText(this, "Could not prepare diagnostics ZIP", android.widget.Toast.LENGTH_LONG).show());
            }
        }, "ta-diagnostics-zip").start();
    }

    private void copyDiagnostics() {
        new Thread(() -> {
            try {
                String logs = StartupDiagnostics.latestLogs();
                runOnUiThread(() -> {
                    ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Total Annihilation logs", logs));
                    android.widget.Toast.makeText(this, "Diagnostics copied", android.widget.Toast.LENGTH_SHORT).show();
                });
            } catch (IOException error) {
                StartupDiagnostics.record("ERROR", "Copying diagnostics failed: " + error.getClass().getSimpleName());
            }
        }, "ta-diagnostics-copy").start();
    }

    private void clearDiagnostics() {
        new Thread(() -> {
            StartupDiagnostics.clearAll();
            runOnUiThread(() -> android.widget.Toast.makeText(this, "Saved diagnostics cleared", android.widget.Toast.LENGTH_SHORT).show());
        }, "ta-diagnostics-clear").start();
    }

    private static void zipText(ZipOutputStream zip, String name, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(name)); zip.write(text.getBytes(StandardCharsets.UTF_8)); zip.closeEntry();
    }

    public void oaShowGameFolderPicker() {
        StartupDiagnostics.gameImport("document picker requested");
        runOnUiThread(() -> {
            try {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(intent, PICK_GAME_FOLDER);
            } catch (RuntimeException failure) {
                nativePickerResult(new String[0], failure.getMessage() == null
                    ? "Android could not open its folder picker" : failure.getMessage());
            }
        });
    }

    public String oaGameFolderPath() {
        return new File(getFilesDir(), "Total Annihilation").getAbsolutePath();
    }

    public String[] oaListSafSource(String source, int maxDepth) {
        ArrayList<String> fields = new ArrayList<>();
        try {
            Source root = resolveSource(source);
            if (root == null) return new String[0];
            listChildren(root.tree, root.documentId, "", Math.max(0, maxDepth), fields);
        } catch (Exception error) {
            return new String[] {"!error", error.getMessage() == null ? "folder could not be read" : error.getMessage()};
        }
        return fields.toArray(new String[0]);
    }

    public ParcelFileDescriptor oaOpenSafSource(String source) {
        try {
            Source resolved = resolveSource(source);
            if (resolved == null) return null;
            Uri document = DocumentsContract.buildDocumentUriUsingTree(resolved.tree, resolved.documentId);
            return getContentResolver().openFileDescriptor(document, "r");
        } catch (Exception error) {
            return null;
        }
    }

    private void listChildren(Uri tree, String parentId, String prefix, int depth, ArrayList<String> out) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        try (Cursor cursor = getContentResolver().query(children, COLUMNS, null, null, null)) {
            if (cursor == null) throw new IllegalStateException("the selected folder could not be listed");
            while (cursor.moveToNext()) {
                String id = cursor.getString(0);
                String name = cursor.getString(1);
                String mime = cursor.getString(2);
                String relative = prefix.isEmpty() ? name : prefix + "/" + name;
                boolean folder = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                long size = cursor.isNull(3) ? -1 : cursor.getLong(3);
                long modified = cursor.isNull(4) ? 0 : cursor.getLong(4) / 1000;
                out.add(relative);
                out.add(Long.toString(size));
                out.add(Long.toString(modified));
                out.add(folder ? "1" : "0");
                out.add("0"); // SAF never follows symbolic links.
                out.add("0"); // Cloud documents are downloaded by openFileDescriptor.
                if (folder && depth > 0) listChildren(tree, id, relative, depth - 1, out);
            }
        }
    }

    private static final class Source {
        final Uri tree;
        final String documentId;
        Source(Uri tree, String documentId) { this.tree = tree; this.documentId = documentId; }
    }

    private Source resolveSource(String source) {
        if (source == null || !source.startsWith(SAF_PREFIX)) return null;
        String tail = source.substring(SAF_PREFIX.length());
        int slash = tail.indexOf('/');
        String token = slash < 0 ? tail : tail.substring(0, slash);
        String treeText = getSharedPreferences(SAF_PREFS, MODE_PRIVATE).getString(token, null);
        if (treeText == null) return null;
        Uri tree = Uri.parse(treeText);
        String id = DocumentsContract.getTreeDocumentId(tree);
        if (slash >= 0) {
            String relative = tail.substring(slash + 1);
            for (String part : relative.split("/")) {
                id = findChild(tree, id, part);
                if (id == null) return null;
            }
        }
        return new Source(tree, id);
    }

    private String findChild(Uri tree, String parentId, String wanted) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        try (Cursor cursor = getContentResolver().query(children, COLUMNS, null, null, null)) {
            if (cursor == null) return null;
            while (cursor.moveToNext()) if (wanted.equals(cursor.getString(1))) return cursor.getString(0);
        }
        return null;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_GAME_FOLDER) return;
        String[] paths = new String[0];
        String error = null;
        try {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri tree = data.getData();
                int grants = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                getContentResolver().takePersistableUriPermission(tree, grants);
                String token = UUID.randomUUID().toString();
                if (!getSharedPreferences(SAF_PREFS, MODE_PRIVATE).edit()
                    .putString(token, tree.toString()).commit()) {
                    throw new IOException("Android could not remember access to that folder");
                }
                paths = new String[] {SAF_PREFIX + token};
                StartupDiagnostics.gameImport("folder access granted by system document picker");
            }
        } catch (Exception failure) {
            error = failure.getMessage() == null ? "Android could not keep access to that folder" : failure.getMessage();
        }
        nativePickerResult(paths, error);
    }

    private static native void nativePickerResult(String[] paths, String error);

    private void copyEngineAssets(String relative) throws IOException {
        String[] children = getAssets().list(relative);
        if (children == null || children.length == 0) {
            if (!relative.isEmpty()) {
                File target = new File(new File(getFilesDir(), "engine"), relative);
                if (target.isFile()) return;
                File parent = target.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create " + parent);
                try (InputStream input = getAssets().open(relative); FileOutputStream output = new FileOutputStream(target)) {
                    byte[] buffer = new byte[16 * 1024];
                    int read;
                    while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                }
            }
            return;
        }
        File directory = relative.isEmpty() ? new File(getFilesDir(), "engine") : new File(new File(getFilesDir(), "engine"), relative);
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create " + directory);
        for (String child : children) copyEngineAssets(relative.isEmpty() ? child : relative + "/" + child);
    }
}
