// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import android.app.Application;
import android.content.Context;

/** Starts durable logging before SDL's Activity or native library can load. */
public final class RecompApplication extends Application {
    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        StartupDiagnostics.install(this);
    }

    @Override public void onCreate() {
        super.onCreate();
        StartupDiagnostics.start(this);
    }
}
