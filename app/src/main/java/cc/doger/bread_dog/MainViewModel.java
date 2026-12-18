package cc.doger.bread_dog;

import android.app.Application;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import cc.doger.bread_dog.StickerLibrary.Page;

public class MainViewModel extends AndroidViewModel {
    private static final String SELECTED_PACK = "selectedPack";
    private static final String PENDING_EXPORT = "pendingExport";
    private final SavedStateHandle savedState;
    private final EmoticonRepository repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService exports;
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private final MutableLiveData<LoadState> loadState = new MutableLiveData<>();
    private final MutableLiveData<Integer> saveMessage = new MutableLiveData<>();
    private volatile boolean cleared;
    final StickerLibrary library;
    private final MutableLiveData<LoadState> selection = new MutableLiveData<>();
    private Future<?> readingSelection;
    private Page page = Page.PACK;
    private final Object pendingOwner = new Object();

    public MainViewModel(@NonNull Application application, SavedStateHandle savedState) {
        this(application, savedState, Executors.newSingleThreadExecutor());
    }

    MainViewModel(Application application, SavedStateHandle savedState, ExecutorService exports) {
        super(application);
        this.exports = exports;
        this.savedState = savedState;
        repository = new EmoticonRepository(application);
        library = new StickerLibrary(application);
        String pending = savedState.get(PENDING_EXPORT);
        if (pending != null) PackCache.hold(pendingOwner, new File(pending));
    }

    LiveData<LoadState> getLoadState() {
        return loadState;
    }

    LiveData<Integer> getSaveMessage() {
        return saveMessage;
    }

    void consumeSaveMessage() {
        saveMessage.setValue(null);
    }

    String getSelectedPack() {
        return savedState.get(SELECTED_PACK);
    }

    void loadPack(String pack) {
        LoadState previous = loadState.getValue();
        if (previous != null && previous.loading) {
            return;
        }
        List<File> previousFiles = previous == null ? Collections.emptyList() : previous.files;
        String previousPack = previous == null ? null : previous.selectedPack;
        loadState.setValue(new LoadState(previousFiles, previousPack, pack, true, 0));
        executor.execute(() -> {
            try {
                List<File> files = Collections.unmodifiableList(repository.load(pack));
                mainThread.post(() -> {
                    if (!cleared) {
                        PackCache.hold(this, files.get(0));
                        savedState.set(SELECTED_PACK, pack);
                        loadState.setValue(new LoadState(files, pack, pack, false, 0));
                    }
                });
            } catch (IOException | RuntimeException e) {
                Log.e("BreadDog", "Cannot load pack: " + pack, e);
                mainThread.post(() -> {
                    if (!cleared) {
                        int message = e instanceof PackFiles.StorageFullException
                                ? R.string.storage_full : R.string.load_failed;
                        loadState.setValue(new LoadState(previousFiles, previousPack, pack, false, message));
                    }
                });
            }
        });
    }

    Page page() {
        return page;
    }

    LiveData<LoadState> getSelection() {
        return selection;
    }

    LoadState displayed() {
        return page == Page.PACK ? loadState.getValue() : selection.getValue();
    }

    void showPage(Page requested) {
        if (readingSelection != null) readingSelection.cancel(true);
        boolean refresh = page == requested;
        page = requested;
        if (!refresh) PackCache.hold(selection, null);
        if (page == Page.PACK) {
            selection.setValue(null);
            return;
        }

        List<String> keys = library.keys(page);
        if (keys.isEmpty()) {
            PackCache.hold(selection, null);
            selection.setValue(new LoadState(Collections.emptyList(), null, null, false, 0));
            return;
        }
        List<File> old = refresh && selection.getValue() != null
                ? selection.getValue().files : Collections.emptyList();
        LoadState request = new LoadState(old, null, null, true, 0);
        selection.setValue(request);
        readingSelection = executor.submit(() -> {
            try {
                List<File> files = Collections.unmodifiableList(repository.selection(keys));
                mainThread.post(() -> {
                    // Another tab or refresh may supersede a completed read before delivery.
                    if (cleared || selection.getValue() != request) return;
                    PackCache.holdSelection(selection, files);
                    selection.setValue(new LoadState(files, null, null, false, 0));
                });
            } catch (IOException | RuntimeException e) {
                if (Thread.currentThread().isInterrupted()) return;
                Log.e("BreadDog", "Cannot load selection", e);
                mainThread.post(() -> {
                    if (cleared || selection.getValue() != request) return;
                    int message = e instanceof PackFiles.StorageFullException
                            ? R.string.storage_full : R.string.load_failed;
                    selection.setValue(new LoadState(old, null, null, false, message));
                });
            }
        });
    }

    void beginExport(File source) {
        PackCache.hold(pendingOwner, source);
        savedState.set(PENDING_EXPORT, source.getAbsolutePath());
    }

    void finishExport(Uri destination) {
        String path = savedState.get(PENDING_EXPORT);
        savedState.remove(PENDING_EXPORT);
        if (destination == null) {
            PackCache.hold(pendingOwner, null);
            return;
        }
        if (path == null) {
            saveMessage.setValue(R.string.save_failed);
            return;
        }
        Object job = new Object();
        PackCache.hold(job, new File(path));
        PackCache.hold(pendingOwner, null);
        exports.execute(() -> {
            int message;
            try {
                Utils.saveToUri(getApplication(), new File(path), destination);
                message = R.string.save_success;
            } catch (IOException | RuntimeException e) {
                Log.e("BreadDog", "Cannot export image", e);
                message = R.string.save_failed;
            } finally {
                PackCache.hold(job, null);
            }
            if (!cleared) {
                saveMessage.postValue(message);
            }
        });
    }

    @Override
    protected void onCleared() {
        cleared = true;
        PackCache.hold(this, null);
        PackCache.hold(selection, null);
        PackCache.hold(pendingOwner, null);
        executor.shutdownNow();
        // An accepted save owns its destination even when the Activity finishes.
        exports.shutdown();
        mainThread.removeCallbacksAndMessages(null);
    }

    static final class LoadState {
        final List<File> files;
        final String selectedPack;
        final String requestedPack;
        final boolean loading;
        final boolean failed;
        final int errorMessage;

        LoadState(List<File> files, String selectedPack, String requestedPack, boolean loading, int errorMessage) {
            this.files = files;
            this.selectedPack = selectedPack;
            this.requestedPack = requestedPack;
            this.loading = loading;
            this.errorMessage = errorMessage;
            this.failed = errorMessage != 0;
        }
    }
}
