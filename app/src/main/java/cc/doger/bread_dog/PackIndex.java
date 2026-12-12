package cc.doger.bread_dog;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** A sorted list of the images published together. Never publish a partial list. */
final class PackIndex {
    private static final String NAME = ".complete";

    private PackIndex() {}

    static List<File> write(File staging, File destination) throws IOException {
        List<File> images = PackFiles.images(staging);
        if (images.isEmpty()) {
            throw new IOException("No supported images in pack");
        }
        List<File> published = new ArrayList<>(images.size());
        try (DataOutputStream output = new DataOutputStream(new BufferedOutputStream(
                new FileOutputStream(new File(staging, NAME))))) {
            long total = 0;
            long[] sizes = new long[images.size()];
            for (int i = 0; i < images.size(); i++) {
                sizes[i] = images.get(i).length();
                total += sizes[i];
            }
            output.writeLong(total);
            output.writeInt(images.size());
            for (File image : images) {
                String name = staging.toPath().relativize(image.toPath()).toString();
                long size = sizes[published.size()];
                if (size == 0) {
                    throw new IOException("Empty image: " + name);
                }
                output.writeUTF(name);
                output.writeLong(size);
                published.add(new File(destination, name));
            }
        }
        return published;
    }

    static long size(File directory) {
        try (DataInputStream in = new DataInputStream(new FileInputStream(new File(directory, NAME)))) {
            long bytes = in.readLong();
            if (bytes > 0 && bytes <= PackFiles.MAX_BYTES) return bytes;
        } catch (IOException ignored) {
            // A missing index should still count towards the eviction budget.
        }
        return PackFiles.MAX_BYTES;
    }

    // An unreadable or old zero-length marker means the pack must be rebuilt.
    static List<File> read(File directory) {
        File index = new File(directory, NAME);
        if (!index.isFile()) return null;
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(
                new FileInputStream(index)))) {
            long remaining = input.readLong();
            if (remaining <= 0 || remaining > PackFiles.MAX_BYTES) return null;
            int count = input.readInt();
            if (count < 1 || count > PackFiles.MAX_ENTRIES) return null;
            List<File> images = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                File image = new File(directory, input.readUTF());
                long size = input.readLong();
                if (size <= 0 || !image.isFile() || image.length() != size
                        || !image.toPath().normalize().startsWith(directory.toPath())) {
                    return null;
                }
                remaining -= size;
                images.add(image);
            }
            return remaining == 0 && input.read() == -1 ? images : null;
        } catch (IOException ignored) {
            return null;
        }
    }
}
