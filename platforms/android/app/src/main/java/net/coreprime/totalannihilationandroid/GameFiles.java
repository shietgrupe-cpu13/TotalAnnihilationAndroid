// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Game-file discovery and validation for the launcher. Pure {@code java.io}
 * logic with no Android and no native-engine dependency, so it can be unit
 * tested on the host and so the launcher never needs the engine library to
 * validate files.
 *
 * <p>The engine's own rules (see {@code src/app/game_directory.cpp}): a
 * playable folder holds Total Annihilation archives ({@code .hpi}, {@code
 * .ufo}, {@code .ccx} or {@code rev31.gp3}); its required resources
 * (mainmenu.gui, sidedata.tdf, ...) live inside {@code totala1.hpi}. The
 * launcher mirrors that with a cheap presence check; the engine still
 * inspects the folder itself when the game starts.
 */
public final class GameFiles {

    public static final String PRIMARY_ARCHIVE = "totala1.hpi";

    private static final String[] ARCHIVE_SUFFIXES = {".hpi", ".ufo", ".ccx", ".gp3"};

    /** Folder levels below a storage root the automatic search descends. */
    static final int MAX_SEARCH_DEPTH = 3;
    /** Folder cap so a search on a full device stays bounded. */
    static final int MAX_SEARCHED_FOLDERS = 20000;

    private GameFiles() {
    }

    /** The outcome of validating one candidate folder. */
    public static final class Validation {
        public final File dir;
        public final boolean valid;
        public final boolean readable;
        public final boolean hasPrimaryArchive;
        public final int archiveCount;
        public final List<String> archives;
        public final String message;

        Validation(File dir, boolean valid, boolean readable, boolean hasPrimaryArchive,
                   List<String> archives, String message) {
            this.dir = dir;
            this.valid = valid;
            this.readable = readable;
            this.hasPrimaryArchive = hasPrimaryArchive;
            this.archives = archives;
            this.archiveCount = archives.size();
            this.message = message;
        }
    }

    public static boolean isArchiveName(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (String suffix : ARCHIVE_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    /** Validates {@code dir} without modifying anything in it. */
    public static Validation validate(File dir) {
        List<String> archives = new ArrayList<>();
        if (dir == null) {
            return new Validation(null, false, false, false, archives,
                    "No game folder selected yet.");
        }
        if (!dir.exists()) {
            return new Validation(dir, false, false, false, archives,
                    "The selected folder no longer exists: " + dir.getAbsolutePath());
        }
        if (!dir.isDirectory()) {
            return new Validation(dir, false, false, false, archives,
                    "The selected path is not a folder: " + dir.getAbsolutePath());
        }
        File[] entries = dir.listFiles();
        if (entries == null) {
            return new Validation(dir, false, false, false, archives,
                    "The selected folder cannot be read. Grant All files access, then tap LOCATE GAME FILES.");
        }
        boolean primary = false;
        for (File entry : entries) {
            if (entry.isFile() && isArchiveName(entry.getName())) {
                archives.add(entry.getName());
                if (entry.getName().equalsIgnoreCase(PRIMARY_ARCHIVE)) {
                    primary = true;
                }
            }
        }
        if (archives.isEmpty()) {
            return new Validation(dir, false, true, false, archives,
                    "No Total Annihilation archives (.hpi, .ufo, .ccx, rev31.gp3) in this folder. "
                            + "Choose the folder that holds totala1.hpi.");
        }
        if (primary) {
            return new Validation(dir, true, true, true, archives,
                    "Game files confirmed: " + archives.size() + " archive(s), including totala1.hpi.");
        }
        return new Validation(dir, true, true, false, archives,
                "Archives found (" + archives.size() + ") but totala1.hpi is missing; the folder may be incomplete.");
    }

    /**
     * Breadth-first search for a game folder under the given storage roots,
     * in the spirit of the RA3-Native launcher's auto-discovery: internal
     * storage first, then removable volumes. A folder holding {@code
     * totala1.hpi} wins immediately; otherwise the first folder holding any
     * archive is the fallback. Folders whose names start with a dot, and the
     * {@code Android} folder, are not descended into.
     *
     * @return the folder, or {@code null} when nothing playable was found
     */
    public static File findGameDirectory(List<File> roots) {
        if (roots == null || roots.isEmpty()) {
            return null;
        }
        ArrayDeque<File> queue = new ArrayDeque<>();
        ArrayDeque<Integer> depths = new ArrayDeque<>();
        for (File root : roots) {
            if (root != null && root.isDirectory()) {
                queue.add(root);
                depths.add(0);
            }
        }
        Set<String> seen = new HashSet<>();
        File firstArchiveFolder = null;
        int visited = 0;
        while (!queue.isEmpty() && visited++ < MAX_SEARCHED_FOLDERS) {
            File dir = queue.poll();
            int depth = depths.poll();
            String key;
            try {
                key = dir.getCanonicalPath();
            } catch (Exception ignored) {
                key = dir.getAbsolutePath();
            }
            if (!seen.add(key)) {
                continue;
            }
            File[] entries = dir.listFiles();
            if (entries == null) {
                continue;
            }
            for (File entry : entries) {
                if (entry.isFile()) {
                    if (entry.getName().equalsIgnoreCase(PRIMARY_ARCHIVE)) {
                        return dir;
                    }
                    if (firstArchiveFolder == null && isArchiveName(entry.getName())) {
                        firstArchiveFolder = dir;
                    }
                } else if (entry.isDirectory() && depth < MAX_SEARCH_DEPTH) {
                    String name = entry.getName();
                    if (!name.startsWith(".") && !name.equalsIgnoreCase("android")) {
                        queue.add(entry);
                        depths.add(depth + 1);
                    }
                }
            }
        }
        return firstArchiveFolder;
    }

    /**
     * Maps a Storage Access Framework tree document id to the real device
     * path the native engine (which reads plain files) needs.
     *
     * <ul>
     *   <li>{@code primary:<rel>} → {@code externalRoot/<rel>}</li>
     *   <li>{@code <volume>:<rel>} → {@code /storage/<volume>/<rel>}</li>
     *   <li>{@code raw:<path>} → {@code <path>}</li>
     * </ul>
     *
     * Provider ids that name no device path (for example the downloads
     * provider's {@code msf:<n>}) yield {@code null}.
     *
     * @param externalRootPath absolute path of the primary external storage
     *                         directory, for example {@code /storage/emulated/0}
     * @return the real path, or {@code null} when it cannot be mapped
     */
    public static String treeDocumentIdToPath(String documentId, String externalRootPath) {
        if (documentId == null || documentId.isEmpty()) {
            return null;
        }
        if (documentId.startsWith("raw:")) {
            String rest = documentId.substring(4);
            return rest.isEmpty() ? null : rest;
        }
        int colon = documentId.indexOf(':');
        if (colon <= 0) {
            return null;
        }
        String volume = documentId.substring(0, colon);
        String rest = documentId.substring(colon + 1);
        if (volume.equals("primary")) {
            if (externalRootPath == null || externalRootPath.isEmpty()) {
                return null;
            }
            return rest.isEmpty() ? externalRootPath : externalRootPath + "/" + rest;
        }
        if (!isDeviceVolume(volume)) {
            return null;
        }
        return rest.isEmpty() ? "/storage/" + volume : "/storage/" + volume + "/" + rest;
    }

    private static boolean isDeviceVolume(String volume) {
        // Volume ids look like "1234-ABCD" or a UUID; provider pseudo-volumes
        // ("msf", "home", ...) do not name a device path.
        if (volume.length() < 4 || volume.equals("msf") || volume.equals("home")
                || volume.equals("downloads")) {
            return false;
        }
        for (int i = 0; i < volume.length(); i++) {
            char c = volume.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '-' && c != '_') {
                return false;
            }
        }
        return true;
    }

    /**
     * Redacts a path for diagnostics: a known prefix becomes {@code ~};
     * an unknown one keeps only the last two segments.
     */
    public static String redactPath(String path, String stripPrefix) {
        if (path == null) {
            return "(none)";
        }
        String result = path;
        if (stripPrefix != null && !stripPrefix.isEmpty() && result.startsWith(stripPrefix)) {
            result = "~" + result.substring(stripPrefix.length());
            return result;
        }
        String[] parts = result.split("/");
        if (parts.length <= 2) {
            return result;
        }
        return ".../" + parts[parts.length - 2] + "/" + parts[parts.length - 1];
    }

    /**
     * Whether {@code lines} end mid-session: a {@code start} line with no
     * later {@code destroyed} line. A native crash kills the game process
     * before it can write {@code destroyed}, which is how the launcher
     * recognises an unclean exit on the next visit.
     */
    public static boolean hasIncompleteSession(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return false;
        }
        boolean started = false;
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            if (line.startsWith("start ")) {
                started = true;
            } else if (line.startsWith("destroyed ")) {
                started = false;
            }
        }
        return started;
    }

    // ------------------------------------------------------- native logs

    /** The engine's own log file names: {@code open-annihilation-<stamp>.log}. */
    private static final String NATIVE_LOG_PREFIX = "open-annihilation-";
    private static final String NATIVE_LOG_SUFFIX = ".log";

    public static boolean isNativeLogName(String name) {
        return name != null
                && name.startsWith(NATIVE_LOG_PREFIX)
                && name.endsWith(NATIVE_LOG_SUFFIX)
                && name.length() > NATIVE_LOG_PREFIX.length() + NATIVE_LOG_SUFFIX.length();
    }

    /**
     * The newest native engine logs in {@code logsDir} (the folder the
     * engine writes under SDL's pref path), newest first.
     */
    public static List<File> newestNativeLogs(File logsDir, int count) {
        List<File> result = new ArrayList<>();
        if (logsDir == null || count <= 0) {
            return result;
        }
        File[] entries = logsDir.listFiles();
        if (entries == null) {
            return result;
        }
        List<File> matched = new ArrayList<>();
        for (File entry : entries) {
            if (entry.isFile() && isNativeLogName(entry.getName())) {
                matched.add(entry);
            }
        }
        matched.sort((a, b) -> {
            int byTime = Long.compare(b.lastModified(), a.lastModified());
            return byTime != 0 ? byTime : b.getName().compareTo(a.getName());
        });
        for (int i = 0; i < Math.min(count, matched.size()); i++) {
            result.add(matched.get(i));
        }
        return result;
    }

    /**
     * Reads the last {@code maxBytes} of {@code file} (the whole file when it
     * fits), so a multi-megabyte engine log is shared tail-first and bounded.
     */
    public static byte[] readTail(File file, int maxBytes) throws java.io.IOException {
        if (file == null || maxBytes <= 0) {
            return new byte[0];
        }
        long length = file.length();
        long start = Math.max(0L, length - maxBytes);
        int wanted = (int) Math.min(length - start, (long) maxBytes);
        byte[] data = new byte[wanted];
        java.io.RandomAccessFile input = new java.io.RandomAccessFile(file, "r");
        try {
            input.seek(start);
            int offset = 0;
            while (offset < wanted) {
                int read = input.read(data, offset, wanted - offset);
                if (read < 0) {
                    break;
                }
                offset += read;
            }
            if (offset < wanted) {
                byte[] trimmed = new byte[offset];
                System.arraycopy(data, 0, trimmed, 0, offset);
                return trimmed;
            }
            return data;
        } finally {
            input.close();
        }
    }

    /** Whether {@code file} contains {@code needle} in its first 256 KiB. */
    public static boolean containsText(File file, String needle) {
        if (file == null || needle == null || !file.isFile()) {
            return false;
        }
        try (java.io.FileInputStream input = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            byte[] tail = new byte[0];
            int read;
            long budget = 256L * 1024L;
            while (budget > 0 && (read = input.read(buffer)) != -1) {
                budget -= read;
                byte[] haystack = new byte[tail.length + read];
                System.arraycopy(tail, 0, haystack, 0, tail.length);
                System.arraycopy(buffer, 0, haystack, tail.length, read);
                if (new String(haystack, "UTF-8").contains(needle)) {
                    return true;
                }
                int keep = Math.min(haystack.length, Math.max(0, needle.length() - 1));
                tail = new byte[keep];
                if (keep > 0) {
                    System.arraycopy(haystack, haystack.length - keep, tail, 0, keep);
                }
            }
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * A bounded digest of the engine's own log: counts and samples of the
     * lines that answer "did it load the archives, which renderer/GPU and
     * audio backend came up, did the first frame/menu happen, how did any
     * benchmark run". Every section is capped; the full log travels as its
     * own entry when the player shares diagnostics.
     */
    public static String nativeLogDigest(List<String> lines) {
        StringBuilder out = new StringBuilder();
        if (lines == null || lines.isEmpty()) {
            return "(no native log lines)\n";
        }
        int timing = 0;
        List<String> timingTail = new ArrayList<>();
        int frameStats = 0;
        List<String> frameStatsTail = new ArrayList<>();
        List<String> bench = new ArrayList<>();
        List<String> archives = new ArrayList<>();
        int archiveMentions = 0;
        List<String> renderer = new ArrayList<>();
        int rendererMentions = 0;
        List<String> audio = new ArrayList<>();
        int audioMentions = 0;
        List<String> errors = new ArrayList<>();
        int errorMentions = 0;
        String firstFrame = null;
        for (String raw : lines) {
            if (raw == null) {
                continue;
            }
            String lower = raw.toLowerCase(Locale.ROOT);
            if (lower.contains("timing:")) {
                timing++;
                timingTail.add(raw.trim());
                if (timingTail.size() > 5) {
                    timingTail.remove(0);
                }
            }
            if (lower.contains("frame stats")) {
                frameStats++;
                frameStatsTail.add(raw.trim());
                if (frameStatsTail.size() > 12) {
                    frameStatsTail.remove(0);
                }
            }
            if ((lower.contains("bench: result") || lower.contains("bench: segment"))
                    && bench.size() < 20) {
                bench.add(raw.trim());
            }
            if (lower.contains(".hpi") || lower.contains(".ufo")
                    || lower.contains(".ccx") || lower.contains(".gp3")) {
                archiveMentions++;
                if (archives.size() < 40) {
                    archives.add(raw.trim());
                }
            }
            if (lower.contains("vulkan") || lower.contains("renderer")
                    || lower.contains("opengl") || lower.contains("gpu")) {
                rendererMentions++;
                if (renderer.size() < 15) {
                    renderer.add(raw.trim());
                }
            }
            if (lower.contains("audio")) {
                audioMentions++;
                if (audio.size() < 10) {
                    audio.add(raw.trim());
                }
            }
            if (lower.contains("fatal") || lower.contains("error:")) {
                errorMentions++;
                if (errors.size() < 10) {
                    errors.add(raw.trim());
                }
            }
            if (firstFrame == null && (lower.contains("first frame")
                    || lower.contains("screen main menu begin")
                    || lower.contains("main menu begin"))) {
                firstFrame = raw.trim();
            }
        }
        out.append("lines: ").append(lines.size()).append("\n");
        out.append("timing marks: ").append(timing).append("\n");
        for (String line : timingTail) {
            out.append("  ").append(line).append("\n");
        }
        out.append("frame stats lines: ").append(frameStats).append("\n");
        for (String line : frameStatsTail) {
            out.append("  ").append(line).append("\n");
        }
        out.append("first-frame evidence: ")
                .append(firstFrame == null ? "(none found)" : firstFrame).append("\n");
        out.append("archive mentions: ").append(archiveMentions).append("\n");
        for (String line : archives) {
            out.append("  ").append(line).append("\n");
        }
        out.append("renderer/GPU mentions: ").append(rendererMentions).append("\n");
        for (String line : renderer) {
            out.append("  ").append(line).append("\n");
        }
        out.append("audio mentions: ").append(audioMentions).append("\n");
        for (String line : audio) {
            out.append("  ").append(line).append("\n");
        }
        out.append("error/fatal mentions: ").append(errorMentions).append("\n");
        for (String line : errors) {
            out.append("  ").append(line).append("\n");
        }
        out.append("benchmark lines: ").append(bench.size()).append("\n");
        for (String line : bench) {
            out.append("  ").append(line).append("\n");
        }
        return out.toString();
    }
}
