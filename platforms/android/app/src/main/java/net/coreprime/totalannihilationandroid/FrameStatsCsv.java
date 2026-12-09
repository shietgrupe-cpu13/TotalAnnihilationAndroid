// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the engine's frame-stat and memory lines into CSV for diagnostics.
 * The engine log is the source of truth: a row a second, a column a field,
 * and a field an older build did not write stays empty rather than shifting
 * the columns of the rows around it.
 */
public final class FrameStatsCsv {

    private FrameStatsCsv() {
    }

    /** One log travelling in the diagnostics ZIP, under the name it takes there. */
    public static final class Source {

        public final String name;
        public final String text;

        public Source(String name, String text) {
            this.name = name;
            this.text = text == null ? "" : text;
        }
    }

    private static final String FRAME_MARKER = "frame stats";
    private static final String SESSION_MARKER = "open-annihilation log,";

    /**
     * One row for every frame-stat line of the sources, with the mean/max
     * pairs split into two columns and the session each row ran in.
     */
    public static String frameStats(List<Source> sources) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        List<Map<String, String>> rows = new ArrayList<>();
        for (Source source : sources) {
            if (source == null) {
                continue;
            }
            String session = "";
            int number = 0;
            for (String raw : source.text.split("\n", -1)) {
                ++number;
                String line = raw.trim();
                int sessionAt = line.indexOf(SESSION_MARKER);
                if (sessionAt >= 0) {
                    session = line.substring(sessionAt + SESSION_MARKER.length()).trim();
                    continue;
                }
                int at = line.indexOf(FRAME_MARKER);
                if (at < 0) {
                    continue;
                }
                Map<String, String> row = new LinkedHashMap<>();
                row.put("log", source.name);
                row.put("session", session);
                row.put("line", Integer.toString(number));
                for (String token : line.substring(at + FRAME_MARKER.length()).trim().split("\\s+")) {
                    int equals = token.indexOf('=');
                    if (equals <= 0) {
                        continue;
                    }
                    String key = token.substring(0, equals);
                    String value = token.substring(equals + 1);
                    if (key.equals("up_bands")) {
                        String[] parts = value.split("/", 2);
                        row.put("up_bands_changed", parts[0]);
                        row.put("up_bands_total", parts.length > 1 ? parts[1] : "");
                        continue;
                    }
                    int slash = value.indexOf('/');
                    if (slash >= 0) {
                        row.put(key, value.substring(0, slash));
                        row.put(key + "_max", value.substring(slash + 1));
                    } else {
                        row.put(key, value);
                    }
                }
                for (String key : row.keySet()) {
                    columns.putIfAbsent(key, columns.size());
                }
                rows.add(row);
            }
        }
        List<String> header = new ArrayList<>(columns.keySet());
        if (header.isEmpty()) {
            // No frame line: an empty file rather than a lone newline.
            return "";
        }
        StringBuilder out = new StringBuilder();
        out.append(String.join(",", header)).append('\n');
        for (Map<String, String> row : rows) {
            for (int i = 0; i < header.size(); ++i) {
                if (i > 0) {
                    out.append(',');
                }
                out.append(escape(row.getOrDefault(header.get(i), "")));
            }
            out.append('\n');
        }
        return out.toString();
    }

    /** One row for every {@code perf window}/{@code perf stop} memory sample. */
    public static String perfSamples(String text) {
        StringBuilder out = new StringBuilder("event,t,span_ms,pss_mb\n");
        if (text == null) {
            return out.toString();
        }
        for (String raw : text.split("\n", -1)) {
            String line = raw.trim();
            if (!line.startsWith("perf ")) {
                continue;
            }
            String event = "";
            Map<String, String> values = new LinkedHashMap<>();
            for (String token : line.split("\\s+")) {
                int equals = token.indexOf('=');
                if (equals > 0) {
                    values.put(token.substring(0, equals), token.substring(equals + 1));
                } else if (event.isEmpty() && !token.equals("perf")) {
                    event = token;
                }
            }
            out.append(escape(event)).append(',')
                    .append(escape(values.getOrDefault("t", ""))).append(',')
                    .append(escape(values.getOrDefault("span_ms", ""))).append(',')
                    .append(escape(values.getOrDefault("pss_mb", ""))).append('\n');
        }
        return out.toString();
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        boolean quote = false;
        for (int i = 0; i < value.length(); ++i) {
            char c = value.charAt(i);
            if (c == ',' || c == '"' || c == '\n' || c == '\r') {
                quote = true;
                break;
            }
        }
        if (!quote) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
