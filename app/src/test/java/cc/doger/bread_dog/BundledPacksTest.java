package cc.doger.bread_dog;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.Assert.*;

/** Opt in with -PverifyPacks. Only temporary copies are written or deleted. */
public class BundledPacksTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void everyLocalPackCanBePublishedAndReopened() throws Exception {
        File dir = new File(System.getProperty("breadDog.assets"));
        List<String> packs = PackFiles.packs(dir.list());
        assertFalse("No named ZIPs found in " + dir, packs.isEmpty());
        for (String name : packs) {
            File archive = new File(dir, name);
            File staging = temp.newFolder();
            File destination = new File(temp.getRoot(), name);
            try {
                PackFiles.extract(new FileInputStream(archive), staging);
                List<File> images = PackIndex.write(staging, destination);
                assertTrue(name, staging.renameTo(destination));
                assertEquals(name, images, PackIndex.read(destination));
                compareEntries(archive, destination);
                System.out.println(name + " OK (" + images.size() + " images)");
            } catch (Exception failure) {
                throw new AssertionError("Cannot load " + name, failure);
            } finally {
                PackFiles.deleteTree(staging);
                PackFiles.deleteTree(destination);
            }
        }
    }

    private static void compareEntries(File archive, File directory) throws Exception {
        byte[] buffer = new byte[32 * 1024];
        byte[] actual = new byte[buffer.length];
        try (ZipFile zip = new ZipFile(archive, StandardCharsets.ISO_8859_1)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = PackFiles.entryName(entry);
                File file = new File(directory, name);
                CRC32 checksum = new CRC32();
                try (InputStream original = zip.getInputStream(entry);
                     InputStream extracted = new FileInputStream(file)) {
                    int count;
                    while ((count = original.read(buffer)) != -1) {
                        checksum.update(buffer, 0, count);
                        int offset = 0;
                        while (offset < count) {
                            int n = extracted.read(actual, offset, count - offset);
                            if (n < 0) fail("Short output: " + name);
                            offset += n;
                        }
                        for (int i = 0; i < count; i++) {
                            if (buffer[i] != actual[i]) fail("Different content: " + name);
                        }
                    }
                    assertEquals(name, -1, extracted.read());
                    if (entry.getCrc() >= 0) assertEquals(name, entry.getCrc(), checksum.getValue());
                }
            }
        }
    }
}
