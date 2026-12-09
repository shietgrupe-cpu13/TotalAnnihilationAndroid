// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Host-side tests for the frame-stat CSV in the diagnostics ZIP. */
public final class FrameStatsCsvTest {

    @Test
    public void oneRowASecondWithPairsSplitAndMissingFieldsEmpty() {
        String text = "open-annihilation log, 2026-12-09 07:36:54 UTC\r\n"
                + "open-annihilation: graphics: frame stats t_ms=0 fps=0.3"
                + " frame_ms=105.07/107.63 up_bands=35/35 rend=3\r\n"
                + "open-annihilation: graphics: frame stats t_ms=1000 fps=30.0"
                + " frame_ms=20.0/40.0 ssbatch=12\r\n";
        List<FrameStatsCsv.Source> sources = new ArrayList<>();
        sources.add(new FrameStatsCsv.Source("native-log.txt", text));
        String[] lines = FrameStatsCsv.frameStats(sources).split("\n");
        assertEquals(
                "log,session,line,t_ms,fps,frame_ms,frame_ms_max,"
                        + "up_bands_changed,up_bands_total,rend,ssbatch",
                lines[0]);
        // The second row has no up_bands or rend: those cells stay empty,
        // and its later ssbatch column does not shift left.
        assertEquals(
                "native-log.txt,2026-12-09 07:36:54 UTC,2,0,0.3,105.07,107.63,35,35,3,",
                lines[1]);
        assertEquals(
                "native-log.txt,2026-12-09 07:36:54 UTC,3,1000,30.0,20.0,40.0,,,,12",
                lines[2]);
    }

    @Test
    public void twoLogsKeepTheirOwnRowsAndSessions() {
        List<FrameStatsCsv.Source> sources = new ArrayList<>();
        sources.add(new FrameStatsCsv.Source(
                "native-log.txt",
                "open-annihilation log, 2026-12-09 09:32:15 UTC\n"
                        + "frame stats t_ms=0 fps=1.0\n"));
        sources.add(new FrameStatsCsv.Source(
                "native-log-prev.txt",
                "open-annihilation log, 2026-12-09 07:36:54 UTC\n"
                        + "frame stats t_ms=0 fps=2.0\n"));
        String[] lines = FrameStatsCsv.frameStats(sources).split("\n");
        assertEquals("log,session,line,t_ms,fps", lines[0]);
        assertEquals("native-log.txt,2026-12-09 09:32:15 UTC,2,0,1.0", lines[1]);
        assertEquals("native-log-prev.txt,2026-12-09 07:36:54 UTC,2,0,2.0", lines[2]);
    }

    @Test
    public void noFrameLinesStillWritesAHeader() {
        assertEquals("", FrameStatsCsv.frameStats(new ArrayList<>()));
    }

    @Test
    public void perfSamplesBecomeRows() {
        String text = "perf window t=1 span_ms=10000 pss_mb=249\n"
                + "perf stop t=2 span_ms=2506 pss_mb=215\n";
        assertEquals(
                "event,t,span_ms,pss_mb\nwindow,1,10000,249\nstop,2,2506,215\n",
                FrameStatsCsv.perfSamples(text));
    }
}
