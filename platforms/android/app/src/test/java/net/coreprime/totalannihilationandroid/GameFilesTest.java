// SPDX-License-Identifier: GPL-3.0-only
package net.coreprime.totalannihilationandroid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Host-side regression tests for the launcher's file logic. These cover the
 * failure modes the launcher exists for: a missing or moved game folder, a
 * folder that holds no archives, the picker result mapping, and telling a
 * clean game exit from a native crash.
 */
public final class GameFilesTest {

    private static File tempDir() throws Exception {
        return Files.createTempDirectory("ta-launcher-test").toFile();
    }

    private static File touch(File dir, String name) throws Exception {
        File file = new File(dir, name);
        Files.write(file.toPath(), new byte[]{1});
        return file;
    }

    private static File mkdir(File parent, String name) {
        File dir = new File(parent, name);
        dir.mkdirs();
        return dir;
    }

    @Test
    public void archiveNamesAreRecognisedWithoutCase() {
        assertTrue(GameFiles.isArchiveName("totala1.hpi"));
        assertTrue(GameFiles.isArchiveName("TOTALA2.HPI"));
        assertTrue(GameFiles.isArchiveName("rev31.gp3"));
        assertTrue(GameFiles.isArchiveName("ccdata.ccx"));
        assertTrue(GameFiles.isArchiveName("demo.ufo"));
        assertFalse(GameFiles.isArchiveName("readme.txt"));
        assertFalse(GameFiles.isArchiveName("totala1.hpi.bak"));
        assertFalse(GameFiles.isArchiveName(null));
    }

    @Test
    public void missingFolderIsInvalid() {
        GameFiles.Validation validation = GameFiles.validate(new File("/nonexistent/ta-folder"));
        assertFalse(validation.valid);
    }

    @Test
    public void nullFolderIsInvalid() {
        GameFiles.Validation validation = GameFiles.validate(null);
        assertFalse(validation.valid);
        assertEquals(0, validation.archiveCount);
    }

    @Test
    public void emptyFolderIsInvalid() throws Exception {
        GameFiles.Validation validation = GameFiles.validate(tempDir());
        assertFalse(validation.valid);
        assertTrue(validation.readable);
    }

    @Test
    public void folderWithOnlyPrimaryArchiveIsValid() throws Exception {
        File dir = tempDir();
        touch(dir, "totala1.hpi");
        touch(dir, "notes.txt");
        GameFiles.Validation validation = GameFiles.validate(dir);
        assertTrue(validation.valid);
        assertTrue(validation.hasPrimaryArchive);
        assertEquals(1, validation.archiveCount);
    }

    @Test
    public void folderWithArchiveButNoPrimaryIsValidWithWarning() throws Exception {
        File dir = tempDir();
        touch(dir, "rev31.gp3");
        GameFiles.Validation validation = GameFiles.validate(dir);
        assertTrue(validation.valid);
        assertFalse(validation.hasPrimaryArchive);
        assertTrue(validation.message.contains("totala1.hpi is missing"));
    }

    @Test
    public void discoveryPrefersPrimaryArchiveFolder() throws Exception {
        File rootArchiveOnly = tempDir();
        touch(rootArchiveOnly, "someother.hpi");
        File rootNested = tempDir();
        File nested = mkdir(mkdir(rootNested, "Games"), "Total Annihilation");
        touch(nested, "totala1.hpi");

        File found = GameFiles.findGameDirectory(
                Arrays.asList(rootArchiveOnly, rootNested));

        assertEquals(nested.getCanonicalPath(), found.getCanonicalPath());
    }

    @Test
    public void discoveryFindsNothingWithoutArchives() throws Exception {
        File root = tempDir();
        mkdir(root, "Games");
        assertNull(GameFiles.findGameDirectory(Collections.singletonList(root)));
        assertNull(GameFiles.findGameDirectory(new java.util.ArrayList<File>()));
        assertNull(GameFiles.findGameDirectory(null));
    }

    @Test
    public void discoverySkipsHiddenAndAndroidFolders() throws Exception {
        File root = tempDir();
        touch(mkdir(root, ".hidden"), "totala1.hpi");
        touch(mkdir(root, "Android"), "totala1.hpi");
        assertNull(GameFiles.findGameDirectory(Collections.singletonList(root)));
    }

    @Test
    public void discoveryIsDepthBounded() throws Exception {
        File root = tempDir();
        File deep = mkdir(mkdir(mkdir(mkdir(root, "a"), "b"), "c"), "d");
        touch(deep, "totala1.hpi");
        assertNull(GameFiles.findGameDirectory(Collections.singletonList(root)));
    }

    @Test
    public void treeDocumentIdsMapToDevicePaths() {
        String external = "/storage/emulated/0";
        assertEquals("/storage/emulated/0/Download/TA",
                GameFiles.treeDocumentIdToPath("primary:Download/TA", external));
        assertEquals(external,
                GameFiles.treeDocumentIdToPath("primary:", external));
        assertEquals("/storage/1234-ABCD/TA",
                GameFiles.treeDocumentIdToPath("1234-ABCD:TA", external));
        assertEquals("/storage/emulated/0/TA",
                GameFiles.treeDocumentIdToPath("raw:/storage/emulated/0/TA", external));
    }

    @Test
    public void unmappableTreeDocumentIdsYieldNoPath() {
        String external = "/storage/emulated/0";
        assertNull(GameFiles.treeDocumentIdToPath(null, external));
        assertNull(GameFiles.treeDocumentIdToPath("", external));
        assertNull(GameFiles.treeDocumentIdToPath("msf:12345", external));
        assertNull(GameFiles.treeDocumentIdToPath("home:", external));
        assertNull(GameFiles.treeDocumentIdToPath("nodseparator", external));
    }

    @Test
    public void pathsAreRedactedForDiagnostics() {
        assertEquals("~/Download/TA",
                GameFiles.redactPath("/storage/emulated/0/Download/TA", "/storage/emulated/0"));
        assertEquals(".../b/c",
                GameFiles.redactPath("/storage/1234-ABCD/a/b/c", "/storage/emulated/0"));
        assertEquals("(none)", GameFiles.redactPath(null, "/storage/emulated/0"));
    }

    @Test
    public void incompleteSessionDetection() {
        assertFalse(GameFiles.hasIncompleteSession(null));
        assertFalse(GameFiles.hasIncompleteSession(Collections.<String>emptyList()));
        assertFalse(GameFiles.hasIncompleteSession(
                Arrays.asList("start 100 pid=1", "destroyed 200 pid=1")));
        assertTrue(GameFiles.hasIncompleteSession(
                Collections.singletonList("start 100 pid=1")));
        assertTrue(GameFiles.hasIncompleteSession(
                Arrays.asList("start 1 pid=1", "destroyed 2 pid=1", "start 3 pid=1")));
        List<String> noisy = Arrays.asList("noise", "start 5 pid=9", "unrelated");
        assertTrue(GameFiles.hasIncompleteSession(noisy));
    }
}
