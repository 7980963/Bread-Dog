package cc.doger.bread_dog;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;

/** Cleanup runs inside the repository's serialized load, never on the UI thread. */
final class PackCache {
    static final long BUDGET = 512L * 1024 * 1024;
    private static final Map<Object, File> active = new WeakHashMap<>();
    private static final Map<File, Long> shared = new HashMap<>();

    private PackCache() {}

    static synchronized void hold(Object owner, File image) {
        if (image == null) active.remove(owner);
        else active.put(owner, image);
    }

    static synchronized void shared(File image) {
        shared.put(image, System.currentTimeMillis() + TimeUnit.HOURS.toMillis(1));
    }

    private static synchronized boolean inUse(File folder) {
        long now = System.currentTimeMillis();
        shared.values().removeIf(expiry -> expiry <= now);
        for (File image : active.values()) {
            if (image.toPath().startsWith(folder.toPath())) return true;
        }
        for (File image : shared.keySet()) {
            if (image.toPath().startsWith(folder.toPath())) return true;
        }
        return false;
    }

    static void clearObsolete(File root) {
        File[] versions = root.getParentFile().listFiles();
        if (versions != null) {
            for (File version : versions) {
                if (!version.equals(root) && version.isDirectory()
                        && version.getName().matches("[0-9]+-[0-9]+")) {
                    evict(version);
                }
            }
        }
        File[] staging = root.listFiles(file -> file.getName().startsWith("unpack-"));
        if (staging != null) {
            for (File folder : staging) evict(folder);
        }
    }

    static void trim(File root, File current, long maxBytes) {
        File[] packs = root.listFiles(file -> file.isDirectory() && PackFiles.isPack(file.getName()));
        if (packs == null) return;
        List<File> candidates = new ArrayList<>();
        long total = 0;
        for (File pack : packs) {
            total += PackIndex.size(pack);
            if (!current.equals(pack)) candidates.add(pack);
        }
        if (total <= maxBytes) return;
        candidates.sort(Comparator.comparingLong(File::lastModified));
        for (File pack : candidates) {
            long size = PackIndex.size(pack);
            if (evict(pack)) total -= size;
            if (total <= maxBytes) break;
        }
    }

    private static boolean evict(File folder) {
        if (inUse(folder)) return false;
        try {
            PackFiles.deleteTree(folder);
            return true;
        } catch (IOException ignored) {
            // Retry on a future load. Unrelated cache cleanup must not hide valid images.
            return false;
        }
    }
}
