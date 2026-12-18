package cc.doger.bread_dog;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import java.io.File;
import java.util.List;

/** Keep a fixed browsing order even if opening an image updates the recent list. */
final class StickerPreview {
    private final MainActivity activity;
    private final List<File> files;
    private final StickerLibrary library;
    private final View favorite;
    private boolean changed;
    private final StickerSheet sheet;
    private final RecyclerView strip;
    private final ImageView image;
    private final LinearLayoutManager layout;
    private int position = RecyclerView.NO_POSITION;

    StickerPreview(MainActivity activity, List<File> files, StickerLibrary library, int initial) {
        this.activity = activity;
        this.files = files;
        sheet = new StickerSheet(activity, R.layout.navigation_dialog);
        this.library = library;
        favorite = sheet.findViewById(R.id.favorite);
        favorite.setOnClickListener(v -> {
            File file = files.get(position);
            changed = true;
            activity.toggleFavorite(file);
            showFavorite(file);
        });
        image = sheet.findViewById(R.id.dialog_img);
        sheet.onSwipe(image, offset -> select(position + offset));
        strip = sheet.findViewById(R.id.preview_strip);
        layout = new LinearLayoutManager(activity, RecyclerView.HORIZONTAL, false);
        strip.setLayoutManager(layout);
        strip.setItemAnimator(null);
        strip.setAdapter(new Thumbnails());
        View prev = sheet.findViewById(R.id.previous_sticker);
        View next = sheet.findViewById(R.id.next_sticker);
        if (files.size() == 1) {
            prev.setVisibility(View.GONE);
            next.setVisibility(View.GONE);
            strip.setVisibility(View.GONE);
        }
        prev.setOnClickListener(v -> select(position - 1));
        next.setOnClickListener(v -> select(position + 1));
        int[] ids = {R.id.dialog_share, R.id.dialog_qq, R.id.dialog_wechat, R.id.dialog_tim};
        for (int i = 0; i < ids.length; i++) {
            final int type = i;
            sheet.findViewById(ids[i]).setOnClickListener(v -> {
                sheet.dismiss();
                Utils.share(activity, files.get(position), type);
            });
        }
        sheet.findViewById(R.id.dialog_save).setOnClickListener(v -> {
            sheet.dismiss();
            activity.saveImage(files.get(position));
        });
        sheet.setOnDismissListener(ignored -> {
            Glide.with(activity.getApplicationContext()).clear(image);
            strip.setAdapter(null);
            activity.previewClosed(changed);
        });
        activity.showSheet(sheet);
        select(initial);
    }

    private void showFavorite(File file) {
        boolean saved = library.isFavorite(file);
        favorite.setSelected(saved);
        favorite.setContentDescription(activity.getString(saved ? R.string.remove_favorite : R.string.add_favorite));
    }

    private void select(int index) {
        int previous = position;
        position = Math.floorMod(index, files.size());
        File file = files.get(position);
        library.viewed(file);
        showFavorite(file);
        TextView title = sheet.findViewById(R.id.preview_pack);
        title.setText(PackFiles.packLabel(StickerList.pack(StickerList.key(file))));
        TextView count = sheet.findViewById(R.id.preview_position);
        count.setText(activity.getString(R.string.preview_position, position + 1, files.size()));
        TextView label = sheet.findViewById(R.id.dialog_text);
        label.setText(PackFiles.imageLabel(file));
        Glide.with(activity).load(file).fitCenter().error(R.mipmap.ic_launcher).into(image);
        if (previous != RecyclerView.NO_POSITION) strip.getAdapter().notifyItemChanged(previous);
        strip.getAdapter().notifyItemChanged(position);
        strip.post(() -> {
            if (!sheet.isShowing()) return;
            int width = Math.round(56 * strip.getResources().getDisplayMetrics().density);
            int offset = (strip.getWidth() - strip.getPaddingLeft() - strip.getPaddingRight() - width) / 2;
            layout.scrollToPositionWithOffset(position, offset);
        });
    }

    private final class Thumbnails extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View view = LayoutInflater.from(activity).inflate(R.layout.preview_thumb, parent, false);
            RecyclerView.ViewHolder holder = new RecyclerView.ViewHolder(view) {};
            view.setOnClickListener(v -> {
                int index = holder.getBindingAdapterPosition();
                if (index != RecyclerView.NO_POSITION) select(index);
            });
            return holder;
        }

        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int index) {
            ImageView thumb = (ImageView) holder.itemView;
            File file = files.get(index);
            thumb.setSelected(position == index);
            thumb.setContentDescription(PackFiles.imageLabel(file));
            Glide.with(activity).asBitmap().load(file).fitCenter().error(R.mipmap.ic_launcher).into(thumb);
        }

        @Override public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
            Glide.with(activity.getApplicationContext()).clear(holder.itemView);
        }

        @Override public int getItemCount() { return files.size(); }
    }
}
