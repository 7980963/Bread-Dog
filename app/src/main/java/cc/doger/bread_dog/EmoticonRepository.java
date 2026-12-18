package cc.doger.bread_dog;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.StatFs;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.List;

final class EmoticonRepository {
    private final Context context;

    EmoticonRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    private static File cacheRoot(Context context) throws IOException {
        long installedAt;
        try {
            installedAt = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("Cannot identify installed assets", e);
        }
        File root = new File(context.getCacheDir(), "img/" + BuildConfig.VERSION_CODE + "-" + installedAt);
        PackFiles.ensureDirectory(root);
        PackCache.clearObsolete(root);
        return root;
    }

    List<File> selection(List<String> keys) throws IOException {
        synchronized (EmoticonRepository.class) {
            File root = cacheRoot(context);
            List<String> packs = PackFiles.packs(context.getAssets().list(""));
            return StickerSelection.load(root, packs, keys, new StickerSelection.Archives() {
                @Override public InputStream open(String name) throws IOException {
                    return context.getAssets().open(name);
                }

                @Override public long budget() throws IOException {
                    return PackFiles.extractionBudget(new StatFs(root.getPath()).getAvailableBytes());
                }
            });
        }
    }

    // Publish only complete packs; existing files remain valid for shares and pending exports.
    private static synchronized List<File> load(Context context, String assetName) throws IOException {
        File root = cacheRoot(context);
        File destination = new File(root, assetName);
        if (!destination.getCanonicalPath().startsWith(root.getCanonicalPath() + File.separator)) {
            throw new IOException("Invalid pack name");
        }
        List<File> cached = PackIndex.read(destination);
        if (cached != null) {
            destination.setLastModified(System.currentTimeMillis());
            PackCache.trim(root, destination, PackCache.BUDGET);
            return cached;
        }

        File staging = Files.createTempDirectory(root.toPath(), "unpack-").toFile();
        try {
            // Only count free blocks. Reclaimable cache may include a pack still in use.
            long available = new StatFs(staging.getPath()).getAvailableBytes();
            long budget = PackFiles.extractionBudget(available);
            try (InputStream input = context.getAssets().open(assetName)) {
                PackFiles.extract(input, staging, budget);
            }
            List<File> published = PackIndex.write(staging, destination);
            PackFiles.deleteTree(destination);
            if (!staging.renameTo(destination)) {
                throw new IOException("Cannot publish extracted pack");
            }
            PackCache.trim(root, destination, PackCache.BUDGET);
            return published;
        } finally {
            PackFiles.deleteTree(staging);
        }
    }

    List<File> load(String assetName) throws IOException {
        return load(context, assetName);
    }
}
