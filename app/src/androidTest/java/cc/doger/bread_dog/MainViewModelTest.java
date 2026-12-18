package cc.doger.bread_dog;

import android.app.Application;
import android.net.Uri;
import android.view.View;

import androidx.core.content.FileProvider;
import androidx.lifecycle.SavedStateHandle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class MainViewModelTest {
    @Test public void restoredPendingExportDoesNotNeedAnImageList() throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        File directory = new File(app.getCacheDir(), "img/export-test");
        PackFiles.ensureDirectory(directory);
        File source = new File(directory, "original.png");
        File destination = new File(directory, "saved.png");
        byte[] data = {1, 2, 3, 4};
        Files.write(source.toPath(), data);
        Uri uri = FileProvider.getUriForFile(app, app.getPackageName() + ".FileProvider", destination);
        Map<String, Object> restored = new HashMap<>();
        restored.put("pendingExport", source.getAbsolutePath());
        restored.put("selectedPack", "02_another.zip");
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Integer> message = new AtomicReference<>();
        AtomicReference<MainViewModel> model = new AtomicReference<>();
        try {
            onMain(() -> {
                model.set(new MainViewModel(app, new SavedStateHandle(restored)));
                assertEquals("02_another.zip", model.get().getSelectedPack());
                assertNull(model.get().getLoadState().getValue());
                model.get().getSaveMessage().observeForever(value -> {
                    message.set(value);
                    finished.countDown();
                });
                model.get().finishExport(uri);
            });
            assertTrue(finished.await(10, TimeUnit.SECONDS));
            assertEquals(Integer.valueOf(R.string.save_success), message.get());
            assertArrayEquals(data, Files.readAllBytes(destination.toPath()));
        } finally {
            onMain(() -> model.get().onCleared());
            PackFiles.deleteTree(directory);
        }
    }

    @Test public void leavingScreenDoesNotAbandonAnAcceptedExport() throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        File dir = new File(app.getCacheDir(), "img/queued-export");
        PackFiles.ensureDirectory(dir);
        File original = new File(dir, "source.gif");
        File target = new File(dir, "saved.gif");
        byte[] data = {11, 22, 33};
        Files.write(original.toPath(), data);
        Uri uri = Uri.fromFile(target);
        ExecutorService exports = Executors.newSingleThreadExecutor();
        CountDownLatch release = new CountDownLatch(1);
        exports.execute(() -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            onMain(() -> {
                MainViewModel model = new MainViewModel(app, new SavedStateHandle(), exports);
                model.beginExport(original);
                model.finishExport(uri);
                model.onCleared();
            });
            release.countDown();
            assertTrue(exports.awaitTermination(10, TimeUnit.SECONDS));
            assertArrayEquals(data, Files.readAllBytes(target.toPath()));
        } finally {
            release.countDown();
            exports.shutdownNow();
            PackFiles.deleteTree(dir);
        }
    }

    @Test public void failedPackKeepsThePreviousImagesAndOffersRetry() throws Exception {
        AtomicReference<MainViewModel> model = new AtomicReference<>();
        CountDownLatch loaded = new CountDownLatch(1);
        CountDownLatch failed = new CountDownLatch(1);
        AtomicReference<MainViewModel.LoadState> success = new AtomicReference<>();
        AtomicReference<MainViewModel.LoadState> failure = new AtomicReference<>();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                model.set(new androidx.lifecycle.ViewModelProvider(activity).get(MainViewModel.class));
                model.get().getLoadState().observe(activity, state -> {
                    if (!state.loading && !state.failed) {
                        success.set(state);
                        loaded.countDown();
                    } else if (state.failed) {
                        failure.set(state);
                        failed.countDown();
                    }
                });
            });
            assertTrue(loaded.await(10, TimeUnit.SECONDS));
            scenario.onActivity(activity -> activity.onImageClick("99_missing.zip"));
            assertTrue(failed.await(10, TimeUnit.SECONDS));
            assertFalse(failure.get().loading);
            assertEquals(success.get().files, failure.get().files);
            assertEquals(success.get().selectedPack, failure.get().selectedPack);
            assertTrue(failure.get().files.get(0).isFile());
            scenario.onActivity(activity -> {
                assertEquals(View.VISIBLE, activity.findViewById(R.id.recycler_view).getVisibility());
                assertEquals(success.get().files.size(), gridAdapter(activity).getItemCount());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.load_view).getVisibility());
                View retry = activity.findViewById(R.id.retry_button);
                assertEquals(View.VISIBLE, retry.getVisibility());
                assertTrue(retry.performClick());
                MainViewModel.LoadState retrying = model.get().getLoadState().getValue();
                assertTrue(retrying.loading);
                assertEquals("99_missing.zip", retrying.requestedPack);
                assertEquals(View.GONE, activity.findViewById(R.id.load_view).getVisibility());
            });
        }
    }

    @Test public void activityRecreationRetainsLoadAndPendingExport() throws Exception {
        AtomicReference<MainViewModel> retained = new AtomicReference<>();
        CountDownLatch loaded = new CountDownLatch(1);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                MainViewModel model = new androidx.lifecycle.ViewModelProvider(activity).get(MainViewModel.class);
                StickerSheet settings = activity.showSettings();
                android.widget.TextView version = settings.findViewById(R.id.iv_version);
                settings.dismiss();
                assertEquals(BuildConfig.VERSION_NAME, version.getText().toString().split("\n")[0]);
                assertTrue(BuildConfig.VERSION_NAME.matches("V[0-9]+\\.[0-9]+\\.[0-9]+"));
                retained.set(model);
                model.getLoadState().observe(activity, state -> {
                    if (!state.loading && !state.files.isEmpty()) {
                        loaded.countDown();
                    }
                });
            });
            assertTrue(loaded.await(10, TimeUnit.SECONDS));
            scenario.onActivity(activity -> retained.get().beginExport(
                    retained.get().getLoadState().getValue().files.get(0)));
            scenario.recreate();
            scenario.onActivity(activity -> {
                MainViewModel model = new androidx.lifecycle.ViewModelProvider(activity).get(MainViewModel.class);
                assertSame(retained.get(), model);
                assertFalse(model.getLoadState().getValue().loading);
                model.finishExport(null);
            });
        }
    }

    @Test public void gridAnimationChoiceSurvivesRecreation() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            AtomicReference<Boolean> initial = new AtomicReference<>();
            scenario.onActivity(activity -> {
                Adapter adapter = gridAdapter(activity);
                initial.set(adapter.animatesGrid());
                activity.setGridAnimation(!initial.get());
                assertEquals(!initial.get(), adapter.animatesGrid());
            });
            try {
                scenario.recreate();
                scenario.onActivity(activity ->
                        assertEquals(!initial.get(), gridAdapter(activity).animatesGrid()));
            } finally {
                scenario.onActivity(activity -> activity.setGridAnimation(initial.get()));
            }
        }
    }

    @Test public void gridUsesRangeEventsOnlyWhenImagesChange() {
        onMain(() -> {
            Adapter adapter = new Adapter(index -> {},
                    new StickerLibrary(ApplicationProvider.getApplicationContext()), file -> {});
            StringBuilder updates = new StringBuilder();
            adapter.registerAdapterDataObserver(new androidx.recyclerview.widget.RecyclerView.AdapterDataObserver() {
                @Override public void onChanged() { fail("Unexpected full refresh"); }
                @Override public void onItemRangeInserted(int start, int count) { updates.append("+").append(count); }
                @Override public void onItemRangeRemoved(int start, int count) { updates.append("-").append(count); }
            });
            java.util.List<File> first = java.util.Collections.singletonList(new File("01/x.gif"));
            adapter.updateList(first);
            adapter.updateList(first);
            adapter.updateList(java.util.Arrays.asList(new File("02/x.gif"), new File("02/y.gif")));
            assertEquals("+1-1+2", updates.toString());
            assertEquals(2, adapter.getItemCount());
        });
    }

    private static Adapter gridAdapter(MainActivity activity) {
        androidx.recyclerview.widget.RecyclerView grid = activity.findViewById(R.id.recycler_view);
        return (Adapter) grid.getAdapter();
    }

    private static void onMain(Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }
}
