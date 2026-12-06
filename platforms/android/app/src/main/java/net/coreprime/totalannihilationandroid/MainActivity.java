// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.os.Bundle;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class MainActivity extends SDLActivity {
    @Override
    protected void onCreate(Bundle state) {
        try {
            copyEngineAssets("");
        } catch (IOException error) {
            throw new IllegalStateException("Unable to prepare engine resources", error);
        }
        super.onCreate(state);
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
