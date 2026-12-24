package com.fileguard.app;

import com.fileguard.app.recyclebin.RecycleBinService;
import com.fileguard.app.recyclebin.RecycleBinService.RecycleCategory;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for Recycle Bin category classification and recursive permanent deletion.
 */
public class RecycleBinPermanentDeleteTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void testCategoryClassification() throws Exception {
        File folder = tempFolder.newFolder("recycled_album");
        assertEquals(RecycleCategory.FOLDERS, RecycleBinService.classifyItem("recycled_album", folder.getAbsolutePath()));
        assertEquals(RecycleCategory.IMAGES, RecycleBinService.classifyItem("photo.JPG", "/missing/photo.JPG"));
        assertEquals(RecycleCategory.IMAGES, RecycleBinService.classifyItem("shot.webp", "/missing/shot.webp"));
        assertEquals(RecycleCategory.VIDEOS, RecycleBinService.classifyItem("clip.mp4", "/missing/clip.mp4"));
        assertEquals(RecycleCategory.VIDEOS, RecycleBinService.classifyItem("movie.mkv", "/missing/movie.mkv"));
        assertEquals(RecycleCategory.DOCUMENTS, RecycleBinService.classifyItem("report.pdf", "/missing/report.pdf"));
        assertEquals(RecycleCategory.DOCUMENTS, RecycleBinService.classifyItem("notes.docx", "/missing/notes.docx"));
        assertEquals(RecycleCategory.AUDIO, RecycleBinService.classifyItem("song.mp3", "/missing/song.mp3"));
        assertEquals(RecycleCategory.AUDIO, RecycleBinService.classifyItem("voice.m4a", "/missing/voice.m4a"));
        assertEquals(RecycleCategory.OTHER, RecycleBinService.classifyItem("archive.zip", "/missing/archive.zip"));
    }

    @Test
    public void testMatchesCategoryFilter() throws Exception {
        File folder = tempFolder.newFolder("docs_folder");
        assertTrue(RecycleBinService.matchesCategory("archive.zip", "/missing/archive.zip", RecycleCategory.ALL));
        assertFalse(RecycleBinService.matchesCategory("archive.zip", "/missing/archive.zip", RecycleCategory.DOCUMENTS));
        assertTrue(RecycleBinService.matchesCategory("docs_folder", folder.getAbsolutePath(), RecycleCategory.FOLDERS));
        assertTrue(RecycleBinService.matchesCategory("docs_folder", folder.getAbsolutePath(), RecycleCategory.ALL));
        assertFalse(RecycleBinService.matchesCategory("docs_folder", folder.getAbsolutePath(), RecycleCategory.IMAGES));
    }

    @Test
    public void testDeletePathRecursivelyRemovesNestedFolderAndFiles() throws Exception {
        File root = tempFolder.newFolder("rec_folder");
        File sub = new File(root, "nested");
        assertTrue(sub.mkdirs());
        File f1 = new File(root, "a.txt");
        File f2 = new File(sub, "b.jpg");
        try (FileOutputStream o1 = new FileOutputStream(f1); FileOutputStream o2 = new FileOutputStream(f2)) {
            o1.write(new byte[]{1, 2, 3});
            o2.write(new byte[]{4, 5, 6, 7});
        }

        assertTrue(RecycleBinService.deletePathRecursively(root));
        assertFalse(root.exists());
        assertFalse(f1.exists());
        assertFalse(f2.exists());
    }

    @Test
    public void testDeletePathRecursivelyHandlesSingleAndMissingFile() throws Exception {
        File single = tempFolder.newFile("delete_me.mp3");
        assertTrue(single.exists());
        assertTrue(RecycleBinService.deletePathRecursively(single));
        assertFalse(single.exists());

        // Already deleted file returns true cleanly
        assertTrue(RecycleBinService.deletePathRecursively(single));
    }
}
