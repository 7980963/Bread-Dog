package cc.doger.bread_dog;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class StickerSelectionTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private static final String DOG = "01_小二柴.zip";
    private static final String CAT = "02_猫.zip";
    private static final String A = DOG + "/开心/比心.gif";
    private static final String B = CAT + "/开心/比心.gif";
    private static final String C = DOG + "/鼓掌.png";
    private final List<String> packs = Arrays.asList(DOG, CAT);

    @Test public void favoritesUsePackAndNestedPathAcrossInstalls() {
        assertEquals(A, StickerList.key(new File("img/1-100/" + A)));
        assertEquals(A, StickerList.key(new File("img/2-200/.picked/" + A)));
        StickerList saved = new StickerList(Integer.MAX_VALUE, Collections.emptyList());
        assertTrue(saved.toggle(A));
        assertTrue(saved.toggle(B));
        assertFalse(saved.toggle(A));
        assertTrue(saved.contains(B));
        assertFalse(saved.contains(A));
        assertEquals(Collections.singletonList(B), saved.newestFirst());
    }

    @Test public void recentIsOrderedBoundedAndDeduplicatedAfterRestore() {
        StickerList recent = new StickerList(32, Arrays.asList(A, C, A, B));
        assertEquals(Arrays.asList(B, A, C), recent.newestFirst());
        for (int i = 0; i < 32; i++) recent.add(DOG + "/" + i + ".gif");
        recent.add(DOG + "/5.gif");
        StickerList restored = new StickerList(32, recent.oldestFirst());
        assertEquals(32, restored.newestFirst().size());
        assertEquals(DOG + "/5.gif", restored.newestFirst().get(0));
        assertFalse(restored.contains(B));
    }

    @Test public void invalidKeysAndMissingPacksNeverOpenAnArchive() throws IOException {
        List<String> keys = Arrays.asList("../" + A, DOG + "/../x.gif", DOG + "/.hidden/x.gif",
                DOG + "//x.gif", DOG + "/x.txt", DOG + "/C:\\x.gif", "not-a-pack", "99_gone.zip/x.png");
        Source source = new Source();
        assertTrue(StickerSelection.load(temp.getRoot(), packs, keys, source).isEmpty());
        assertEquals(0, source.opens);
    }

    @Test public void restoresOnlyMissingImagesInOrderAndKeepsDisplayedFilesDuringEviction() throws Exception {
        File root = temp.getRoot();
        File cached = new File(root, B);
        PackFiles.ensureDirectory(cached.getParentFile());
        Files.write(cached.toPath(), new byte[]{9});
        Source source = new Source();
        List<String> keys = Arrays.asList(C, B, A, DOG + "/removed.gif");
        List<File> files = StickerSelection.load(root, packs, keys, source);
        assertEquals(1, source.opens);
        assertEquals(3, files.size());
        assertEquals(C, StickerList.key(files.get(0)));
        assertEquals(cached, files.get(1));
        assertArrayEquals(new byte[]{3}, Files.readAllBytes(files.get(2).toPath()));
        assertFalse(new File(root, ".picked/" + DOG + "/skip.png").exists());
        assertFalse(new File(root, DOG).exists());
        assertEquals(files, StickerSelection.load(root, packs, Arrays.asList(C, B, A), source));
        assertEquals(1, source.opens);
        Object owner = new Object();
        PackCache.holdSelection(owner, files);
        PackCache.trim(root, cached.getParentFile().getParentFile(), 0);
        assertTrue(files.get(0).isFile());
        PackCache.hold(owner, null);
        PackCache.trim(root, cached.getParentFile().getParentFile(), 0);
        assertFalse(files.get(0).exists());
        assertTrue(cached.isFile());
    }

    @Test public void storageFailureDoesNotPublishPartialSelection() {
        File root = temp.getRoot();
        Source source = new Source();
        source.budget = 1;
        assertThrows(PackFiles.StorageFullException.class,
                () -> StickerSelection.load(root, packs, Arrays.asList(A, C), source));
        assertArrayEquals(new String[0], root.list());
    }

    private static final class Source implements StickerSelection.Archives {
        int opens;
        long budget = 2;
        @Override public long budget() { return budget; }
        @Override public InputStream open(String name) throws IOException {
            assertEquals(DOG, name);
            opens++;
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
                zip.putNextEntry(new ZipEntry("skip.png"));
                zip.write(new byte[128]);
                zip.putNextEntry(new ZipEntry("开心/比心.gif"));
                zip.write(3);
                zip.putNextEntry(new ZipEntry("鼓掌.png"));
                zip.write(4);
            }
            return new ByteArrayInputStream(buffer.toByteArray());
        }
    }
}
