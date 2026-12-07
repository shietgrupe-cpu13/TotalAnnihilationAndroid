// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serves the diagnostics ZIPs the launcher builds, so SHARE DIAGNOSTICS can
 * hand a {@code content://} URI to the system share sheet without any
 * engine library being loaded and without a third-party provider library.
 * Only files directly inside the app-private {@code diagnostics} folder are
 * served, read-only.
 */
public final class DiagnosticsProvider extends ContentProvider {

    public static final String AUTHORITY = "net.coreprime.totalannihilationandroid.diagnostics";

    private static final int DIAGNOSTIC_FILE = 1;
    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        MATCHER.addURI(AUTHORITY, "*", DIAGNOSTIC_FILE);
    }

    private static final String DIAGNOSTICS_DIR = "diagnostics";

    /** The content URI the share intent grants to the receiving app. */
    public static Uri uriFor(File file) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(file.getName())
                .build();
    }

    private File diagnosticsDir() {
        return new File(getContext().getFilesDir(), DIAGNOSTICS_DIR);
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        String name = uri == null ? null : uri.getLastPathSegment();
        if (name == null || name.isEmpty() || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("No diagnostics file named " + name);
        }
        File dir = diagnosticsDir();
        File file = new File(dir, name);
        try {
            String parent = file.getCanonicalFile().getParent();
            if (parent == null || !parent.equals(dir.getCanonicalPath())) {
                throw new FileNotFoundException("Diagnostics file escapes its folder");
            }
        } catch (java.io.IOException error) {
            throw new FileNotFoundException(error.getMessage());
        }
        if (!file.isFile()) {
            throw new FileNotFoundException("No diagnostics file named " + name);
        }
        return file;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File file;
        try {
            file = resolve(uri);
        } catch (FileNotFoundException error) {
            return new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        }
        MatrixCursor cursor = new MatrixCursor(
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{file.getName(), file.length()});
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "application/zip";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        // Diagnostics are write-once ZIPs built by the launcher itself; the
        // provider only ever reads them.
        return ParcelFileDescriptor.open(resolve(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Diagnostics are read-only");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Diagnostics are read-only");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Diagnostics are read-only");
    }
}
