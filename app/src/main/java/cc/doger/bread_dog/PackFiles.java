package cc.doger.bread_dog;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class PackFiles {
    private static final Pattern PACK_NAME = Pattern.compile("[0-9]{2}_.+\\.zip", Pattern.CASE_INSENSITIVE);
    private static final int BUFFER_SIZE = 32 * 1024;
    static final long MAX_BYTES = 384L * 1024 * 1024;
    static final int MAX_ENTRIES = 10000;

    private static final long RESERVED_BYTES = 8L * 1024 * 1024;

    private PackFiles() {}

    static final class StorageFullException extends IOException {
        StorageFullException() { super("Insufficient space for image cache"); }
    }

    static long extractionBudget(long available) throws StorageFullException {
        if (available <= RESERVED_BYTES) throw new StorageFullException();
        return Math.min(MAX_BYTES, available - RESERVED_BYTES);
    }

    private static void checkSize(long bytes, long budget) throws IOException {
        if (bytes > MAX_BYTES) throw new IOException("Archive exceeds extraction limit");
        if (bytes > budget) throw new StorageFullException();
    }

    static boolean isPack(String name) {
        return PACK_NAME.matcher(name).matches();
    }

    static List<String> packs(String[] assets) {
        List<String> result = new ArrayList<>();
        if (assets != null) {
            for (String asset : assets) {
                if (isPack(asset)) {
                    result.add(asset);
                }
            }
        }
        result.sort(String::compareTo);
        return result;
    }

    static String packLabel(String name) {
        return name.substring(name.indexOf('_') + 1, name.lastIndexOf('.'));
    }

    static String imageLabel(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    static List<File> images(File directory) throws IOException {
        List<File> result = new ArrayList<>();
        collectImages(directory, result);
        Collator collator = Collator.getInstance(Locale.CHINA);
        result.sort((left, right) -> collator.compare(left.getPath(), right.getPath()));
        return result;
    }

    private static void collectImages(File directory, List<File> result) throws IOException {
        File[] files = directory.listFiles();
        if (files == null) {
            throw new IOException("Cannot read image directory: " + directory);
        }
        for (File file : files) {
            checkInterrupted();
            if (file.getName().startsWith(".") || file.getName().equals("__MACOSX")) {
                continue;
            }
            if (file.isDirectory()) {
                collectImages(file, result);
            } else if (file.isFile() && isImage(file.getName())) {
                result.add(file);
            }
        }
    }

    static boolean isImage(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp");
    }

    // Unflagged legacy names are read as Latin-1 so their original bytes survive.
    // Info-ZIP stores the Unicode path in field 0x7075, tied to the name by a CRC.
    static String entryName(ZipEntry entry) throws IOException {
        String name = entry.getName();
        if (!StandardCharsets.ISO_8859_1.newEncoder().canEncode(name)) return name;
        byte[] raw = name.getBytes(StandardCharsets.ISO_8859_1);
        byte[] extra = entry.getExtra();
        if (extra != null) {
            ByteBuffer fields = ByteBuffer.wrap(extra).order(ByteOrder.LITTLE_ENDIAN);
            while (fields.remaining() >= 4) {
                int id = Short.toUnsignedInt(fields.getShort());
                int size = Short.toUnsignedInt(fields.getShort());
                if (size > fields.remaining()) throw new IOException("Truncated ZIP extra field");
                int end = fields.position() + size;
                if (id == 0x7075 && size > 5 && fields.get() == 1) {
                    CRC32 crc = new CRC32();
                    crc.update(raw);
                    if (fields.getInt() == (int) crc.getValue()) {
                        fields.limit(end);
                        return StandardCharsets.UTF_8.newDecoder().decode(fields).toString();
                    }
                }
                fields.position(end);
            }
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString();
        } catch (CharacterCodingException ignored) {
            return name;
        }
    }

    static void extract(InputStream input, File directory) throws IOException {
        extract(input, directory, MAX_BYTES);
    }

    static void extract(InputStream input, File directory, long byteLimit) throws IOException {
        extract(input, directory, byteLimit, null);
    }

    static void extract(InputStream input, File directory, long byteLimit, Set<String> wanted)
            throws IOException {
        // Even discarded entries must respect the archive limit; only written bytes use disk.
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input, BUFFER_SIZE),
                StandardCharsets.ISO_8859_1)) {
            ensureDirectory(directory);
            String root = directory.getCanonicalPath() + File.separator;
            byte[] buffer = new byte[BUFFER_SIZE];
            long total = 0;
            long written = 0;
            int remaining = wanted == null ? -1 : wanted.size();
            int entries = 0;
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                checkInterrupted();
                if (++entries > MAX_ENTRIES) {
                    throw new IOException("Too many archive entries");
                }
                String name = entryName(entry);
                File target = new File(directory, name);
                if (name.startsWith("/") || new File(name).isAbsolute()
                        || !target.getCanonicalPath().startsWith(root)
                        || name.contains("\\") || name.contains(":")) {
                    throw new IOException("Unsafe archive entry: " + name);
                }
                if (entry.getMethod() != ZipEntry.STORED && entry.getMethod() != ZipEntry.DEFLATED) {
                    throw new IOException("Unsupported archive entry: " + name);
                }
                if (entry.isDirectory()) {
                    if (zip.read() != -1) throw new IOException("Unexpected data in directory: " + name);
                    if (wanted == null) ensureDirectory(target);
                    continue;
                }
                boolean keep = wanted == null || wanted.contains(name);
                if (entry.getSize() > 0) {
                    checkSize(total + entry.getSize(), MAX_BYTES);
                    if (keep) checkSize(written + entry.getSize(), byteLimit);
                }
                if (keep) ensureDirectory(target.getParentFile());
                try (OutputStream output = keep ? new FileOutputStream(target) : null) {
                    int count;
                    while ((count = zip.read(buffer)) != -1) {
                        checkInterrupted();
                        total += count;
                        checkSize(total, MAX_BYTES);
                        if (output != null) {
                            written += count;
                            checkSize(written, byteLimit);
                            output.write(buffer, 0, count);
                        }
                    }
                }
                if (keep && wanted != null && --remaining == 0) break;
            }
            if (entries == 0) {
                throw new IOException("Empty or invalid archive");
            }
        }
    }

    static void copy(InputStream input, OutputStream output) throws IOException {
        if (output == null) {
            throw new IOException("Document provider did not open an output stream");
        }
        byte[] buffer = new byte[BUFFER_SIZE];
        int count;
        while ((count = input.read(buffer)) != -1) {
            checkInterrupted();
            output.write(buffer, 0, count);
        }
    }

    static void ensureDirectory(File directory) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Cannot create directory: " + directory);
        }
    }

    static void deleteTree(File file) throws IOException {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) {
                throw new IOException("Cannot read directory: " + file);
            }
            for (File child : children) {
                deleteTree(child);
            }
        }
        if (file.exists() && !file.delete()) {
            throw new IOException("Cannot delete: " + file);
        }
    }

    private static void checkInterrupted() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("File operation cancelled");
        }
    }
}
