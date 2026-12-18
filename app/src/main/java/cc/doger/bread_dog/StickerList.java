package cc.doger.bread_dog;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/** Persist paths inside the original archive, independent of the installation and cache. */
final class StickerList {
    private final LinkedHashSet<String> entries = new LinkedHashSet<>();
    private final int limit;

    StickerList(int limit, Collection<String> oldestFirst) {
        this.limit = limit;
        for (String key : oldestFirst) {
            if (valid(key)) add(key);
        }
    }

    static String key(File image) {
        File pack = null;
        for (File dir = image.getParentFile(); dir != null; dir = dir.getParentFile()) {
            if (PackFiles.isPack(dir.getName())) pack = dir;
        }
        if (pack == null) throw new IllegalArgumentException("Missing pack");
        String relative = pack.toPath().relativize(image.toPath()).toString().replace(File.separatorChar, '/');
        return pack.getName() + "/" + relative;
    }

    static String pack(String key) {
        return key.substring(0, key.indexOf('/'));
    }

    static boolean valid(String key) {
        if (key == null || key.indexOf('/') < 1 || key.contains("\\") || key.contains(":")
                || key.indexOf('\0') >= 0 || !PackFiles.isPack(pack(key)) || !PackFiles.isImage(key)) {
            return false;
        }
        for (String part : key.split("/")) {
            if (part.isEmpty() || part.startsWith(".") || part.equals("__MACOSX")) return false;
        }
        return true;
    }

    boolean contains(String key) {
        return entries.contains(key);
    }

    boolean toggle(String key) {
        if (entries.remove(key)) return false;
        add(key);
        return true;
    }

    void add(String key) {
        entries.remove(key);
        entries.add(key);
        if (entries.size() > limit) entries.remove(entries.iterator().next());
    }

    List<String> oldestFirst() {
        return new ArrayList<>(entries);
    }

    List<String> newestFirst() {
        List<String> keys = oldestFirst();
        java.util.Collections.reverse(keys);
        return keys;
    }
}
