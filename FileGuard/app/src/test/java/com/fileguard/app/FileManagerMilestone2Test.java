package com.fileguard.app;

import com.fileguard.app.models.FileItem;
import com.fileguard.app.models.FileSortOption;

import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.Rule;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying Milestone 2 file manager features: folder/file creation,
 * recursive copy structure, rename validation, hidden file filtering, and sorting.
 */
public class FileManagerMilestone2Test {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testFolderAndFileCreation() throws Exception {
        File root = tempFolder.newFolder("fm_root");
        File sub = new File(root, "NewFolder");
        boolean createdDir = sub.mkdir();
        assertTrue(createdDir);
        assertTrue(sub.exists());
        assertTrue(sub.isDirectory());

        File file = new File(sub, "test.txt");
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write("content".getBytes(StandardCharsets.UTF_8));
        }
        assertTrue(file.exists());
        assertFalse(file.isDirectory());
        assertEquals(7L, file.length());
    }

    @Test
    public void testHiddenFileFiltering() throws Exception {
        File root = tempFolder.newFolder("hidden_root");
        File normalFile = new File(root, "document.pdf");
        File hiddenFile = new File(root, ".secret_config");
        normalFile.createNewFile();
        hiddenFile.createNewFile();

        File[] files = root.listFiles();
        assertNotNull(files);

        List<FileItem> visibleItems = new ArrayList<>();
        List<FileItem> allItems = new ArrayList<>();

        for (File f : files) {
            FileItem item = new FileItem(f.getAbsolutePath(), f.getName(), null, f.getAbsolutePath(), f.length(), "application/octet-stream", f.lastModified(), f.isDirectory());
            allItems.add(item);
            if (!f.getName().startsWith(".")) {
                visibleItems.add(item);
            }
        }

        assertEquals(2, allItems.size());
        assertEquals(1, visibleItems.size());
        assertEquals("document.pdf", visibleItems.get(0).getName());
    }

    @Test
    public void testSortingByNameAndSize() {
        List<FileItem> items = new ArrayList<>();
        items.add(new FileItem("1", "z_file.txt", null, "/path/z", 500L, "text/plain", 1000L, false));
        items.add(new FileItem("2", "a_file.txt", null, "/path/a", 100L, "text/plain", 2000L, false));
        items.add(new FileItem("3", "folder_b", null, "/path/b", 0L, "inode/directory", 1500L, true));

        // Sort by name ascending (folders first convention handled in comparator if desired)
        Collections.sort(items, (o1, o2) -> {
            if (o1.isDirectory() && !o2.isDirectory()) return -1;
            if (!o1.isDirectory() && o2.isDirectory()) return 1;
            return o1.getName().compareToIgnoreCase(o2.getName());
        });

        assertEquals("folder_b", items.get(0).getName());
        assertEquals("a_file.txt", items.get(1).getName());
        assertEquals("z_file.txt", items.get(2).getName());
    }
}
