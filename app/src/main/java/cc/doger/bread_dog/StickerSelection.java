package cc.doger.bread_dog;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Recover just the missing images, reading each required archive at most once. */
final class StickerSelection {
    static final String DIRECTORY = ".picked";

    interface Archives {
        InputStream open(String name) throws IOException;
        long budget() throws IOException;
    }

    private StickerSelection() {}

    static List<File> load(File root, List<String> packs, List<String> keys, Archives archives)
            throws IOException {
        File picked = new File(root, DIRECTORY);
        Map<String, File> found = new HashMap<>();
        Map<String, Set<String>> missing = new LinkedHashMap<>();
        for (String key : keys) {
            if (!StickerList.valid(key)) continue;
            String pack = StickerList.pack(key);
            if (!packs.contains(pack)) continue;
            File file = new File(root, key);
            if (!file.isFile() || file.length() == 0) file = new File(picked, key);
            if (usable(file, root)) {
                found.put(key, file);
            } else {
                missing.computeIfAbsent(pack, unused -> new HashSet<>()).add(key.substring(pack.length() + 1));
            }
        }
        for (Map.Entry<String, Set<String>> request : missing.entrySet()) {
            String pack = request.getKey();
            File temp = Files.createTempDirectory(root.toPath(), "unpack-").toFile();
            try {
                try (InputStream input = archives.open(pack)) {
                    PackFiles.extract(input, temp, archives.budget(), request.getValue());
                }
                for (String path : request.getValue()) {
                    File source = new File(temp, path);
                    if (!source.isFile() || source.length() == 0) continue;
                    String key = pack + "/" + path;
                    File target = new File(picked, key);
                    if (!target.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator)) {
                        throw new IOException("Invalid selection path");
                    }
                    PackFiles.ensureDirectory(target.getParentFile());
                    Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
                    found.put(key, target);
                }
            } finally {
                PackFiles.deleteTree(temp);
            }
        }
        List<File> result = new ArrayList<>(found.size());
        for (String key : keys) {
            File file = found.get(key);
            if (file != null) result.add(file);
        }
        return result;
    }

    private static boolean usable(File file, File root) throws IOException {
        return file.isFile() && file.length() > 0
                && file.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator);
    }
}
