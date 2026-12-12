package cc.doger.bread_dog;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.nio.file.Files;
import static org.junit.Assert.*;

public class PackCacheTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private File pack(String name, long used) throws Exception {
        File dir = temp.newFolder(name);
        Files.write(new File(dir, "x.gif").toPath(), new byte[10]);
        PackIndex.write(dir, dir);
        assertEquals(10, PackIndex.size(dir));
        assertTrue(dir.setLastModified(used));
        return dir;
    }

    @Test public void evictsLeastRecentlyUsedPackButNeverCurrentOrPinnedImages() throws Exception {
        File current = pack("01_current.zip", 1000);
        File held = pack("02_held.zip", 2000);
        File shared = pack("03_shared.zip", 3000);
        File oldest = pack("04_old.zip", 4000);
        File newer = pack("05_new.zip", 5000);
        Object owner = new Object();
        PackCache.hold(owner, new File(held, "x.gif"));
        PackCache.shared(new File(shared, "x.gif"));
        PackCache.trim(temp.getRoot(), current, 40);
        assertFalse(oldest.exists());
        assertTrue(newer.exists());
        assertTrue(held.exists());
        PackCache.hold(owner, null);
        PackCache.trim(temp.getRoot(), current, 30);
        assertFalse(held.exists());
        assertTrue(current.exists());
        assertTrue(shared.exists());
        assertTrue(newer.exists());
    }

    @Test public void onlyRemovesObsoleteVersionsAndOrphanStagingFolders() throws Exception {
        File old = temp.newFolder("1-123");
        File root = temp.newFolder("2-456");
        File unrelated = temp.newFolder("exports");
        File staged = temp.newFolder("2-456", "unpack-123");
        PackCache.clearObsolete(root);
        assertFalse(old.exists());
        assertFalse(staged.exists());
        assertTrue(root.exists());
        assertTrue(unrelated.exists());
    }
}
