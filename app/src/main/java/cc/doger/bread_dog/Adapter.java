package cc.doger.bread_dog;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public class Adapter extends RecyclerView.Adapter<Adapter.ViewHolder> {
    private List<File> files = Collections.emptyList();
    private final IntConsumer open;
    private final StickerLibrary library;
    private final Consumer<File> toggle;
    private boolean animateGrid;
    private boolean labels = true;

    void setLabels(boolean show) {
        if (labels == show) return;
        labels = show;
        notifyItemRangeChanged(0, getItemCount());
    }

    boolean animatesGrid() {
        return animateGrid;
    }

    void setAnimateGrid(boolean enabled) {
        if (animateGrid == enabled) return;
        animateGrid = enabled;
        notifyItemRangeChanged(0, getItemCount());
    }

    Adapter(IntConsumer open, StickerLibrary library, Consumer<File> toggle) {
        this.open = open;
        this.library = library;
        this.toggle = toggle;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView label;

        ViewHolder(View view) {
            super(view);
            image = view.findViewById(R.id.item_img);
            label = view.findViewById(R.id.item_text);
        }
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.navigation_item, parent, false);
        ViewHolder holder = new ViewHolder(view);
        view.setOnClickListener(clicked -> {
            int position = holder.getBindingAdapterPosition();
            if (position != RecyclerView.NO_POSITION) {
                open.accept(position);
            }
        });
        view.setOnLongClickListener(clicked -> {
            int position = holder.getBindingAdapterPosition();
            if (position == RecyclerView.NO_POSITION) return false;
            toggle.accept(files.get(position));
            return true;
        });
        return holder;
    }

    List<File> files() { return files; }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        File file = files.get(position);
        String label = PackFiles.imageLabel(file);
        holder.label.setText(label);
        holder.label.setVisibility(labels ? View.VISIBLE : View.GONE);
        bindFavorite(holder, file);
        RequestManager glide = Glide.with(holder.image);
        (animateGrid ? glide.asDrawable() : glide.asBitmap()).load(file).fitCenter()
                .placeholder(R.mipmap.ic_launcher).error(R.mipmap.ic_launcher).into(holder.image);
    }

    private void bindFavorite(ViewHolder holder, File file) {
        boolean saved = library.isFavorite(file);
        String label = PackFiles.imageLabel(file);
        android.content.Context context = holder.itemView.getContext();
        holder.image.setForeground(saved ? AppCompatResources.getDrawable(context, R.drawable.favorite_badge) : null);
        holder.itemView.setContentDescription(context.getString(
                saved ? R.string.saved_label : R.string.unsaved_label, label));
    }

    void favoriteChanged(File file) {
        int position = files.indexOf(file);
        if (position >= 0) notifyItemChanged(position, R.id.favorite);
    }

    @Override public void onBindViewHolder(@NonNull ViewHolder holder, int position,
                                           @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) onBindViewHolder(holder, position);
        else bindFavorite(holder, files.get(position));
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        Glide.with(holder.image.getContext().getApplicationContext()).clear(holder.image);
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return files.size();
    }

    // The ViewModel publishes immutable snapshots. Different packs have disjoint paths.
    void updateList(List<File> newFiles) {
        if (files == newFiles || files.equals(newFiles)) return;
        int oldSize = files.size();
        files = newFiles;
        if (oldSize > 0) notifyItemRangeRemoved(0, oldSize);
        if (!files.isEmpty()) notifyItemRangeInserted(0, files.size());
    }
}
