package com.fileguard.app;

import com.fileguard.app.models.FileItem;

import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.Rule;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying real directory enumeration, empty directory handling,
 * unknown file extensions, mixed file types, and nested folder navigation.
 */
public class FileBrowserDirectoryTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testEmptyDirectoryEnumeration() throws Exception {
        File emptyDir = tempFolder.newFolder("empty_dir");
        assertTrue(emptyDir.exists());

        File[] children = emptyDir.listFiles();
        assertNotNull(children);
        assertEquals(0, children.length);
    }

    @Test
    public void testMixedFileTypesAndUnknownExtensionsEnumeration() throws Exception {
        File rootDir = tempFolder.newFolder("browser_root");

        // 1. Regular text file
        File txtFile = new File(rootDir, "notes.txt");
        try (FileOutputStream fos = new FileOutputStream(txtFile)) {
            fos.write("Hello FileGuard".getBytes(StandardCharsets.UTF_8));
        }

        // 2. Unknown extension file
        File unknownFile = new File(rootDir, "data.xyz123");
        try (FileOutputStream fos = new FileOutputStream(unknownFile)) {
            fos.write(new byte[]{0x01, 0x02, 0x03});
        }

        // 3. Nested directory
        File subDir = new File(rootDir, "sub_folder");
        boolean madeDir = subDir.mkdirs();
        assertTrue(madeDir);
        File subFile = new File(subDir, "image.png");
        try (FileOutputStream fos = new FileOutputStream(subFile)) {
            fos.write(new byte[]{(byte) 0x89, 'P', 'N', 'G'});
        }

        File[] children = rootDir.listFiles();
        assertNotNull(children);
        assertEquals(3, children.length);

        List<FileItem> fileItems = new ArrayList<>();
        for (File child : children) {
            fileItems.add(new FileItem(
                    child.getAbsolutePath(),
                    child.getName(),
                    null,
                    child.getAbsolutePath(),
                    child.length(),
                    child.isDirectory() ? "inode/directory" : "application/octet-stream",
                    child.lastModified(),
                    child.isDirectory()
            ));
        }

        assertEquals(3, fileItems.size());
        int foundCount = 0;
        for (FileItem item : fileItems) {
            if ("notes.txt".equals(item.getName())) {
                foundCount++;
                assertEquals("txt", item.getExtension());
                assertFalse(item.isDirectory());
            } else if ("data.xyz123".equals(item.getName())) {
                foundCount++;
                assertEquals("xyz123", item.getExtension());
                assertFalse(item.isDirectory());
            } else if ("sub_folder".equals(item.getName())) {
                foundCount++;
                assertTrue(item.isDirectory());
            }
        }

        assertEquals(3, foundCount);
    }

    @Test
    public void testHiddenDotfilesAndExtensionlessFilesAreEnumeratedAsIs() throws Exception {
        File rootDir = tempFolder.newFolder("browser_all_entries");
        File dotFile = new File(rootDir, ".nomedia");
        assertTrue(dotFile.createNewFile());
        File dotDir = new File(rootDir, ".hidden_folder");
        assertTrue(dotDir.mkdir());
        File noExt = new File(rootDir, "README");
        assertTrue(noExt.createNewFile());

        File[] children = rootDir.listFiles();
        assertNotNull(children);
        assertEquals(3, children.length);
    }

    @Test
    public void testFormatTreeDocIdLabel() {
        assertEquals("Internal Storage", com.fileguard.app.viewmodels.FileBrowserViewModel.formatTreeDocIdLabel("primary:"));
        assertEquals("SD Card (ABCD-1234)", com.fileguard.app.viewmodels.FileBrowserViewModel.formatTreeDocIdLabel("ABCD-1234:"));
        assertEquals("Photos", com.fileguard.app.viewmodels.FileBrowserViewModel.formatTreeDocIdLabel("ABCD-1234:DCIM/Photos"));
    }
}
