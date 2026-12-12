package cc.doger.bread_dog;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class PackFilesTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void discoversOnlyNamedZipPacksInOrder() {
        assertEquals(Arrays.asList("01_first.zip", "02_name_with_underscores.ZIP"),
                PackFiles.packs(new String[]{"notes.txt", "02_name_with_underscores.ZIP",
                        "1_wrong.zip", "01_first.zip", "03_empty", "04_.zip"}));
        assertEquals(Collections.emptyList(), PackFiles.packs(null));
        assertEquals("name_with_underscores", PackFiles.packLabel("02_name_with_underscores.ZIP"));
    }

    @Test public void extractsNestedUnicodeImageAndClosesInput() throws Exception {
        String name = "nested/\u8868\u60c5.png";
        byte[] data = "image bytes".getBytes(StandardCharsets.UTF_8);
        TrackingInput input = new TrackingInput(zip(name, data));
        File folder = temporary.newFolder();
        PackFiles.extract(input, folder);
        assertTrue(input.closed);
        assertArrayEquals(data, Files.readAllBytes(new File(folder, name).toPath()));
        assertEquals(Collections.singletonList(new File(folder, name)), PackFiles.images(folder));
    }

    @Test public void restoresVerifiedUnicodePathsInLegacyArchives() throws Exception {
        File folder = temporary.newFolder();
        String name = "nested/表情😀.png";
        byte[] archive = legacyZip(name, true);
        PackFiles.extract(new ByteArrayInputStream(archive), folder);
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(new File(folder, name).toPath()));
    }

    @Test public void ignoresUnicodePathWhenNameChecksumDiffers() throws Exception {
        File folder = temporary.newFolder();
        PackFiles.extract(new ByteArrayInputStream(legacyZip("other.png", false)), folder);
        assertTrue(new File(folder, "old.png").isFile());
        assertFalse(new File(folder, "other.png").exists());
    }

    @Test public void validatesTheDecodedNameBeforeWriting() throws Exception {
        File folder = temporary.newFolder();
        assertThrows(IOException.class, () -> PackFiles.extract(
                new ByteArrayInputStream(legacyZip("../outside.png", true)), folder));
        assertFalse(new File(temporary.getRoot(), "outside.png").exists());
    }

    @Test public void rejectsCorruptStoredContentAndDirectoryPayloads() throws Exception {
        File folder = temporary.newFolder();
        byte[] archive = legacyZip("new.png", true);
        int offset = 30 + "old.png".length() + Short.toUnsignedInt(
                ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN).getShort(28));
        archive[offset] ^= 1;
        assertThrows(IOException.class, () -> PackFiles.extract(new ByteArrayInputStream(archive), folder));
        assertThrows(IOException.class, () -> PackFiles.extract(
                new ByteArrayInputStream(zip("folder/", new byte[]{1})), folder));
    }

    @Test public void rejectsTraversalAndClosesInputOnFailure() throws Exception {
        File folder = temporary.newFolder("pack");
        TrackingInput input = new TrackingInput(zip("../escaped.png", new byte[]{1}));
        assertThrows(IOException.class, () -> PackFiles.extract(input, folder));
        assertTrue(input.closed);
        assertFalse(new File(temporary.getRoot(), "escaped.png").exists());
    }

    @Test public void rejectsWindowsTraversalAndAbsolutePaths() throws Exception {
        for (String name : Arrays.asList("..\\escaped.png", "C:/escaped.png", "/escaped.png", "../pack-other/image.png")) {
            File folder = temporary.newFolder();
            assertThrows(name, IOException.class, () -> PackFiles.extract(
                    new ByteArrayInputStream(zip(name, new byte[]{1})), folder));
        }
    }

    @Test public void rejectsInvalidEmptyAndTruncatedArchives() throws Exception {
        byte[] valid = zip("image.png", new byte[1024]);
        for (byte[] bytes : Arrays.asList(new byte[0], new byte[]{1, 2, 3, 4}, Arrays.copyOf(valid, 20))) {
            File folder = temporary.newFolder();
            assertThrows(IOException.class, () -> PackFiles.extract(new ByteArrayInputStream(bytes), folder));
        }
    }

    @Test public void filtersMetadataDirectoriesAndUnsupportedFiles() throws Exception {
        File folder = temporary.newFolder();
        Files.write(new File(folder, "a.PNG").toPath(), new byte[]{1});
        Files.write(new File(folder, "b.gif").toPath(), new byte[]{2});
        Files.write(new File(folder, "README").toPath(), new byte[]{3});
        Files.write(new File(folder, ".hidden.png").toPath(), new byte[]{4});
        File metadata = new File(folder, "__MACOSX");
        PackFiles.ensureDirectory(metadata);
        Files.write(new File(metadata, "junk.png").toPath(), new byte[]{5});
        List<File> files = PackFiles.images(folder);
        assertEquals(Arrays.asList(new File(folder, "a.PNG"), new File(folder, "b.gif")), files);
        assertEquals("README", PackFiles.imageLabel(new File("README")));
        assertEquals("a", PackFiles.imageLabel(new File("a.PNG")));
    }

    @Test public void emptyDirectoryIsEmptyAndMissingDirectoryFails() throws Exception {
        assertTrue(PackFiles.images(temporary.newFolder()).isEmpty());
        assertThrows(IOException.class, () -> PackFiles.images(new File(temporary.getRoot(), "missing")));
    }

    @Test public void extractionBudgetFitsBundledPacksAndStopsBeforeAnExcessWrite() throws Exception {
        // Largest offline pack (EveOneCat) contains just over 335 MiB.
        assertTrue(PackFiles.MAX_BYTES >= 336L * 1024 * 1024);
        byte[] archive = zip("image.gif", new byte[4096]);
        File folder = temporary.newFolder();
        PackFiles.extract(new ByteArrayInputStream(archive), folder, 4096);
        assertEquals(4096, new File(folder, "image.gif").length());

        File tooSmall = temporary.newFolder();
        assertThrows(IOException.class, () ->
                PackFiles.extract(new ByteArrayInputStream(archive), tooSmall, 4095));
        assertTrue(new File(tooSmall, "image.gif").length() <= 4095);
    }

    @Test public void diskBudgetLeavesRoomAndDistinguishesLowSpace() throws Exception {
        assertThrows(PackFiles.StorageFullException.class, () -> PackFiles.extractionBudget(0));
        assertEquals(PackFiles.MAX_BYTES, PackFiles.extractionBudget(Long.MAX_VALUE));
        assertEquals(1024, PackFiles.extractionBudget(8 * 1024 * 1024 + 1024));
        File folder = temporary.newFolder();
        byte[] zip = zip("a.gif", new byte[2048]);
        assertThrows(PackFiles.StorageFullException.class, () ->
                PackFiles.extract(new ByteArrayInputStream(zip), folder, 1024));
    }

    @Test public void copyUsesBoundedBuffer() throws Exception {
        byte[] data = new byte[2 * 1024 * 1024];
        ByteArrayInputStream input = new ByteArrayInputStream(data) {
            @Override public synchronized int read(byte[] buffer, int offset, int length) {
                assertTrue("Copy buffer exceeds 32 KiB", length <= 32 * 1024);
                return super.read(buffer, offset, length);
            }
        };
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PackFiles.copy(input, output);
        assertArrayEquals(data, output.toByteArray());
    }

    @Test public void copyReportsMissingAndFailingOutput() {
        assertThrows(IOException.class, () -> PackFiles.copy(new ByteArrayInputStream(new byte[]{1}), null));
        OutputStream failing = new OutputStream() {
            @Override public void write(int value) throws IOException {
                throw new IOException("Disk full");
            }
        };
        assertThrows(IOException.class, () -> PackFiles.copy(new ByteArrayInputStream(new byte[]{1}), failing));
    }

    @Test public void copyHonorsCancellation() {
        try {
            Thread.currentThread().interrupt();
            assertThrows(IOException.class, () -> PackFiles.copy(
                    new ByteArrayInputStream(new byte[]{1}), new ByteArrayOutputStream()));
        } finally {
            Thread.interrupted();
        }
    }

    private static byte[] legacyZip(String unicodeName, boolean validCrc) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.ISO_8859_1)) {
            ZipEntry entry = new ZipEntry("old.png");
            byte[] path = unicodeName.getBytes(StandardCharsets.UTF_8);
            CRC32 crc = new CRC32();
            crc.update(entry.getName().getBytes(StandardCharsets.ISO_8859_1));
            entry.setExtra(ByteBuffer.allocate(13 + path.length).order(ByteOrder.LITTLE_ENDIAN)
                    .putShort((short) 0x1234).putShort((short) 0)
                    .putShort((short) 0x7075).putShort((short) (5 + path.length)).put((byte) 1)
                    .putInt(validCrc ? (int) crc.getValue() : 0).put(path).array());
            crc.reset();
            crc.update(42);
            entry.setMethod(ZipEntry.STORED);
            entry.setSize(1);
            entry.setCrc(crc.getValue());
            zip.putNextEntry(entry);
            zip.write(42);
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static byte[] zip(String name, byte[] data) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(data);
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private static final class TrackingInput extends ByteArrayInputStream {
        boolean closed;

        TrackingInput(byte[] bytes) {
            super(bytes);
        }

        @Override public void close() throws IOException {
            closed = true;
            super.close();
        }
    }
}
