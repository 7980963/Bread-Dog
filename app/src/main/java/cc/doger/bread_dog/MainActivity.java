package cc.doger.bread_dog;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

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

public class MainActivity extends AppCompatActivity {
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
        adapter = new Adapter(this::openPreview);
        adapter.setLabels(settings.labels());
        applyGridAnimation(settings.animate());
        layout = new GridLayoutManager(this, settings.columns());
        recyclerView.setLayoutManager(layout);
        recyclerView.setAdapter(adapter);
        recyclerView.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> updateColumns());
        model.getLoadState().observe(this, this::render);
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
                render(current);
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

    private void render(MainViewModel.LoadState state) {
        boolean changed = !adapter.files().equals(state.files);
        adapter.updateList(state.files);
        if (changed) recyclerView.scrollToPosition(0);
        packs.render(state.selectedPack, state.loading);
        showTitle(state.selectedPack == null ? getString(R.string.app_name)
                : PackFiles.packLabel(state.selectedPack), state.files.size());
        canPreview(!state.files.isEmpty() && !state.loading);
        findViewById(R.id.loading_indicator).setVisibility(state.loading ? View.VISIBLE : View.INVISIBLE);
        recyclerView.setVisibility(state.files.isEmpty() ? View.GONE : View.VISIBLE);
        statusView.setVisibility(state.files.isEmpty() || state.failed ? View.VISIBLE : View.GONE);
        statusText.setText(state.failed ? state.errorMessage : R.string.loading_text);
        retryButton.setVisibility(state.failed ? View.VISIBLE : View.GONE);
        retryButton.setOnClickListener(view -> model.loadPack(state.requestedPack));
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

    void openPreview(int position) {
        MainViewModel.LoadState state = model.getLoadState().getValue();
        if (state == null || state.loading || position < 0 || position >= adapter.getItemCount()) return;
        new StickerPreview(this, adapter.files(), state.selectedPack, position);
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
