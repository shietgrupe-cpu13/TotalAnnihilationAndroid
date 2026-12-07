// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

/** Bounds for persistent logs and support archives. */
final class DiagnosticsLimits {
    static final long MAX_LOGCAT_BYTES = 4L * 1024 * 1024;
    static final int MAX_SESSIONS = 8;
    private DiagnosticsLimits() {}
    static int bytesToAppend(long written, int requested) {
        if (written < 0 || requested <= 0 || written >= MAX_LOGCAT_BYTES) return 0;
        return (int)Math.min((long)requested, MAX_LOGCAT_BYTES - written);
    }
    static int sessionsToKeep(int found) { return Math.max(0, Math.min(found, MAX_SESSIONS)); }
    static int archiveBytes(long fileBytes) { return (int)Math.max(0, Math.min(fileBytes, MAX_LOGCAT_BYTES)); }
}
