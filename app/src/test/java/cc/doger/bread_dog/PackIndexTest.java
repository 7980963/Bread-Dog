package cc.doger.bread_dog;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.*;

public class PackIndexTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void publishedPathsSurviveRenameButPartialPacksRequireRebuild() throws Exception {
        File staging = temp.newFolder("staging");
        File nested = new File(staging, "nested");
        assertTrue(nested.mkdir());
        Files.write(new File(nested, "中文.gif").toPath(), new byte[]{1, 2});
        Files.write(new File(staging, "a.png").toPath(), new byte[]{3});
        File pack = new File(temp.getRoot(), "pack");
        List<File> published = PackIndex.write(staging, pack);
        assertTrue(staging.renameTo(pack));
        assertEquals(PackFiles.images(pack), published);
        assertEquals(published, PackIndex.read(pack));

        File image = new File(pack, "nested/中文.gif");
        Files.write(image.toPath(), new byte[]{1});
        assertNull(PackIndex.read(pack));
        Files.delete(image.toPath());
        assertNull(PackIndex.read(pack));
    }

    @Test public void missingEmptyAndTruncatedIndexesAreCacheMisses() throws Exception {
        File pack = temp.newFolder();
        assertNull(PackIndex.read(pack));
        File index = new File(pack, ".complete");
        Files.write(index.toPath(), new byte[0]);
        assertNull(PackIndex.read(pack));
        Files.write(index.toPath(), new byte[]{0, 0, 0, 1});
        assertNull(PackIndex.read(pack));
    }

    @Test public void doNotPublishAnEmptyImage() throws Exception {
        File pack = temp.newFolder();
        Files.createFile(new File(pack, "empty.png").toPath());
        assertThrows(IOException.class, () -> PackIndex.write(pack, pack));
        assertNull(PackIndex.read(pack));
    }
}
