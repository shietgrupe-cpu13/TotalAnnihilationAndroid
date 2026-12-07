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
     * Whether the game session log ends mid-session: a {@code start} line
     * with no later {@code destroyed} line. A native crash kills the game
     * process before it can write {@code destroyed}, which is how the
     * launcher recognises an unclean exit on the next visit.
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
}
