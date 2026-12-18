package cc.doger.bread_dog;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Parcelable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import cc.doger.bread_dog.StickerLibrary.Page;

public class MainActivity extends AppCompatActivity {
    private final OnBackPressedCallback backToPack = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() {
            switchTo(Page.PACK);
        }
    };
    private Parcelable packPosition;
    private MainViewModel model;
    private StickerSettings settings;
    private PackPicker packs;
    private GridLayoutManager layout;
    private RecyclerView recyclerView;
    private View statusView;
    private View retryButton;
    private TextView statusText;
    private Adapter adapter;
    private StickerSheet sheet;

    private final ActivityResultLauncher<Intent> saveDocument = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                Uri destination = result.getResultCode() == RESULT_OK && data != null ? data.getData() : null;
                model.finishExport(destination);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        settings = new StickerSettings(this);
        getDelegate().setLocalNightMode(settings.mode());
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        model = new ViewModelProvider(this).get(MainViewModel.class);
        packs = new PackPicker(this);
        recyclerView = findViewById(R.id.recycler_view);
        statusView = findViewById(R.id.load_view);
        statusText = findViewById(R.id.status_text);
        retryButton = findViewById(R.id.retry_button);

        WindowCompat.getInsetsController(getWindow(), recyclerView)
                .setAppearanceLightNavigationBars(getResources().getBoolean(R.bool.light_bars));
        findViewById(R.id.settings).setOnClickListener(v -> showSettings());
        findViewById(R.id.shuffle).setOnClickListener(v -> shuffle());
        findViewById(R.id.brand).setOnClickListener(v -> shuffle());
        findViewById(R.id.toggle_gif).setOnClickListener(v -> setGridAnimation(!adapter.animatesGrid()));
        getOnBackPressedDispatcher().addCallback(this, backToPack);
        findViewById(R.id.tab_pack).setOnClickListener(v -> switchTo(Page.PACK));
        findViewById(R.id.tab_favorites).setOnClickListener(v -> switchTo(Page.FAVORITES));
        findViewById(R.id.tab_recent).setOnClickListener(v -> switchTo(Page.RECENT));
        adapter = new Adapter(this::openPreview, model.library, this::longPress);
        adapter.setLabels(settings.labels());
        applyGridAnimation(settings.animate());
        layout = new GridLayoutManager(this, settings.columns());
        recyclerView.setLayoutManager(layout);
        recyclerView.setAdapter(adapter);
        recyclerView.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> updateColumns());
        updateTabs();
        model.getLoadState().observe(this, state -> {
            if (model.page() == Page.PACK) render(state);
        });
        model.getSelection().observe(this, state -> {
            updateTabs();
            MainViewModel.LoadState current = model.displayed();
            if (current == null) loadCatalog();
            else render(current);
        });
        model.getSaveMessage().observe(this, message -> {
            if (message != null) {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                model.consumeSaveMessage();
            }
        });
        loadCatalog();
    }

    StickerSheet showSettings() {
        return settings.show(adapter);
    }

    void updateColumns() {
        int width = recyclerView.getWidth() - recyclerView.getPaddingLeft() - recyclerView.getPaddingRight();
        if (width <= 0) return;
        int minWidth = Math.round(56 * getResources().getDisplayMetrics().density);
        int count = Math.min(settings.columns(), Math.max(1, width / minWidth));
        if (layout.getSpanCount() != count) layout.setSpanCount(count);
    }

    void setGridAnimation(boolean enabled) {
        settings.animate(enabled);
        applyGridAnimation(enabled);
    }

    private void applyGridAnimation(boolean enabled) {
        adapter.setAnimateGrid(enabled);
        View toggle = findViewById(R.id.toggle_gif);
        toggle.setSelected(enabled);
        toggle.setContentDescription(getString(enabled ? R.string.stop_gif : R.string.toggle_gif_animation));
    }

    private void shuffle() {
        int count = adapter.getItemCount();
        if (count > 0) openPreview(ThreadLocalRandom.current().nextInt(count));
    }

    private void loadCatalog() {
        try {
            List<String> catalog = packs.load();
            MainViewModel.LoadState current = model.getLoadState().getValue();
            if (current != null) {
                if (model.page() == Page.PACK) render(current);
            } else if (catalog.isEmpty()) {
                showStatus(R.string.no_packs, false);
            } else {
                String selected = model.getSelectedPack();
                model.loadPack(catalog.contains(selected) ? selected : catalog.get(0));
            }
        } catch (IOException e) {
            showStatus(R.string.load_failed, true);
            retryButton.setOnClickListener(view -> loadCatalog());
        }
    }

    void onImageClick(String fileName) {
        model.loadPack(fileName);
    }

    private void switchTo(Page page) {
        if (page == model.page()) {
            recyclerView.scrollToPosition(0);
            return;
        }
        if (model.page() == Page.PACK) packPosition = layout.onSaveInstanceState();
        model.showPage(page);
        if (page == Page.PACK && packPosition != null) {
            layout.onRestoreInstanceState(packPosition);
            packPosition = null;
        }
    }

    private void updateTabs() {
        Page page = model.page();
        backToPack.setEnabled(page != Page.PACK);
        findViewById(R.id.pack_rail).setVisibility(page == Page.PACK ? View.VISIBLE : View.GONE);
        findViewById(R.id.tab_pack).setSelected(page == Page.PACK);
        findViewById(R.id.tab_favorites).setSelected(page == Page.FAVORITES);
        findViewById(R.id.tab_recent).setSelected(page == Page.RECENT);
    }

    private void render(MainViewModel.LoadState state) {
        Page page = model.page();
        boolean reset = !adapter.files().isEmpty() && !adapter.files().equals(state.files);
        adapter.updateList(state.files);
        if (reset) recyclerView.scrollToPosition(0);
        String title;
        int message = R.string.loading_text;
        if (page == Page.PACK) {
            packs.render(state.selectedPack, state.loading);
            title = state.selectedPack == null ? getString(R.string.app_name)
                    : PackFiles.packLabel(state.selectedPack);
        } else {
            title = getString(page == Page.FAVORITES ? R.string.favorites : R.string.recent);
            if (!state.loading) message = page == Page.FAVORITES ? R.string.no_favorites : R.string.no_recent;
        }
        showTitle(title, state.files.size());
        canPreview(!state.files.isEmpty() && !state.loading);
        findViewById(R.id.loading_indicator).setVisibility(state.loading ? View.VISIBLE : View.INVISIBLE);
        recyclerView.setVisibility(state.files.isEmpty() ? View.GONE : View.VISIBLE);
        statusView.setVisibility(state.files.isEmpty() || state.failed ? View.VISIBLE : View.GONE);
        statusText.setText(state.failed ? state.errorMessage : message);
        retryButton.setVisibility(state.failed ? View.VISIBLE : View.GONE);
        retryButton.setOnClickListener(view -> {
            if (page == Page.PACK) model.loadPack(state.requestedPack);
            else model.showPage(page);
        });
    }

    private void showTitle(String title, int count) {
        TextView heading = findViewById(R.id.pack_title);
        SpannableString text = new SpannableString(getString(R.string.pack_count, title, count));
        text.setSpan(new RelativeSizeSpan(.67f), title.length(), text.length(), 0);
        text.setSpan(new ForegroundColorSpan(getColor(R.color.subtle)), title.length(), text.length(), 0);
        heading.setText(text);
    }

    private void canPreview(boolean enabled) {
        findViewById(R.id.brand).setEnabled(enabled);
        findViewById(R.id.shuffle).setEnabled(enabled);
    }

    private void showStatus(int message, boolean retry) {
        canPreview(false);
        statusView.setVisibility(View.VISIBLE);
        statusText.setText(message);
        retryButton.setVisibility(retry ? View.VISIBLE : View.GONE);
        findViewById(R.id.loading_indicator).setVisibility(View.INVISIBLE);
    }

    void showSheet(StickerSheet next) {
        if (sheet != null) sheet.dismiss();
        sheet = next;
        sheet.show();
    }

    private void longPress(File file) {
        if (model.displayed() == null || model.displayed().loading) return;
        boolean saved = toggleFavorite(file);
        Toast.makeText(this, saved ? R.string.saved_to_favorites : R.string.removed_from_favorites,
                Toast.LENGTH_SHORT).show();
        if (model.page() == Page.FAVORITES) model.showPage(Page.FAVORITES);
    }

    boolean toggleFavorite(File file) {
        boolean saved = model.library.toggle(file);
        adapter.favoriteChanged(file);
        return saved;
    }

    void previewClosed(boolean changed) {
        if (isFinishing() || isDestroyed()) return;
        if (model.page() == Page.RECENT || (changed && model.page() == Page.FAVORITES)) {
            model.showPage(model.page());
        }
    }

    void openPreview(int position) {
        MainViewModel.LoadState state = model.displayed();
        if (state == null || state.loading || position < 0 || position >= adapter.getItemCount()) return;
        new StickerPreview(this, adapter.files(), model.library, position);
    }

    @Override protected void onDestroy() {
        if (sheet != null) sheet.dismiss();
        super.onDestroy();
    }

    void saveImage(File file) {
        try {
            Intent intent = Utils.createDocumentIntent(this, file);
            model.beginExport(file);
            saveDocument.launch(intent);
        } catch (RuntimeException e) {
            model.finishExport(null);
            Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show();
        }
    }
}
