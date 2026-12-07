// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class DiagnosticsLimitsTest {
    @Test public void logcatNeverExceedsSessionCap() {
        long cap = DiagnosticsLimits.MAX_LOGCAT_BYTES;
        assertEquals(4096, DiagnosticsLimits.bytesToAppend(cap - 4096, 8192));
        assertEquals(0, DiagnosticsLimits.bytesToAppend(cap, 1));
    }

    @Test public void retentionKeepsNewestConfiguredSessionCount() {
        assertEquals(8, DiagnosticsLimits.sessionsToKeep(12));
        assertEquals(3, DiagnosticsLimits.sessionsToKeep(3));
        assertEquals(0, DiagnosticsLimits.sessionsToKeep(-1));
    }

    @Test public void archiveReadSizeIsBounded() {
        assertEquals((int)DiagnosticsLimits.MAX_LOGCAT_BYTES,
            DiagnosticsLimits.archiveBytes(Long.MAX_VALUE));
        assertEquals(0, DiagnosticsLimits.archiveBytes(-5));
    }
}
