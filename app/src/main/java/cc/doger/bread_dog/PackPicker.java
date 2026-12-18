package cc.doger.bread_dog;

import android.annotation.SuppressLint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import com.bumptech.glide.Glide;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class PackPicker {
    private final MainActivity activity;
    private final HorizontalScrollView scroll;
    private final ViewGroup rail;
    private final View all;
    private final Map<String, View> covers = new LinkedHashMap<>();
    private String selected;

    PackPicker(MainActivity activity) {
        this.activity = activity;
        scroll = activity.findViewById(R.id.pack_scroll);
        rail = activity.findViewById(R.id.pack_strip);
        all = activity.findViewById(R.id.all_packs);
        all.setOnClickListener(v -> showAll());
    }

    List<String> load() throws IOException {
        List<String> names = PackFiles.packs(activity.getAssets().list(""));
        rail.removeAllViews();
        covers.clear();
        all.setEnabled(!names.isEmpty());
        int[] backgrounds = {R.color.cream, R.color.soft_blue, R.color.soft_green, R.color.surface};
        for (String name : names) {
            View cover = inflate(name, rail, R.layout.pack_cover);
            int color = activity.getColor(backgrounds[covers.size() % backgrounds.length]);
            cover.setTag(color);
            cover.setOnClickListener(v -> activity.onImageClick(name));
            covers.put(name, cover);
        }
        return names;
    }

    @SuppressLint("DiscouragedApi") // Optional cover resources use the pack's two-digit prefix.
    private View inflate(String name, ViewGroup parent, int layout) {
        View view = activity.getLayoutInflater().inflate(layout, parent, false);
        int id = activity.getResources().getIdentifier("image" + name.substring(0, 2),
                "mipmap", activity.getPackageName());
        Glide.with(activity).asBitmap().load(id == 0 ? R.mipmap.ic_launcher : id)
                .fitCenter().into((android.widget.ImageView) view.findViewById(R.id.cover_image));
        view.setContentDescription(PackFiles.packLabel(name));
        parent.addView(view);
        return view;
    }

    void render(String name, boolean loading) {
        all.setEnabled(!loading && !covers.isEmpty());
        for (Map.Entry<String, View> entry : covers.entrySet()) {
            View view = entry.getValue();
            boolean active = entry.getKey().equals(name);
            view.setEnabled(!loading);
            view.setSelected(active);
            view.setBackgroundTintList(active ? null :
                    android.content.res.ColorStateList.valueOf((int) view.getTag()));
            view.findViewById(R.id.check_mark).setVisibility(active ? View.VISIBLE : View.GONE);
            if (active && !name.equals(selected)) {
                view.post(() -> {
                    if (view.getLeft() < scroll.getScrollX() ||
                            view.getRight() > scroll.getScrollX() + scroll.getWidth()) {
                        scroll.smoothScrollTo(view.getLeft() - (scroll.getWidth() - view.getWidth()) / 2, 0);
                    }
                });
            }
        }
        selected = name;
    }

    private void showAll() {
        StickerSheet sheet = new StickerSheet(activity, R.layout.all_packs);
        GridLayout list = sheet.findViewById(R.id.pack_list);
        if (activity.getResources().getConfiguration().screenWidthDp < 330) list.setColumnCount(1);
        for (String name : covers.keySet()) {
            View item = inflate(name, list, R.layout.pack_entry);
            TextView label = item.findViewById(R.id.cover_name);
            label.setText(PackFiles.packLabel(name));
            item.setSelected(name.equals(selected));
            item.setOnClickListener(v -> {
                sheet.dismiss();
                activity.onImageClick(name);
            });
        }
        activity.showSheet(sheet);
    }
}
