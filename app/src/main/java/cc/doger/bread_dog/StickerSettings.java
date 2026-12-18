package cc.doger.bread_dog;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.CompoundButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatDelegate;

final class StickerSettings {
    private static final String ANIMATE = "animateGrid";
    private static final String LABELS = "showNames";
    private static final String COLUMNS = "columns";
    private static final String MODE = "nightMode";
    private final SharedPreferences preferences;
    private final MainActivity activity;

    StickerSettings(MainActivity activity) {
        this.activity = activity;
        preferences = activity.getSharedPreferences("AppSetting", MainActivity.MODE_PRIVATE);
    }

    int mode() {
        return preferences.getInt(MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    int columns() {
        return Math.min(5, Math.max(3, preferences.getInt(COLUMNS, 4)));
    }

    boolean labels() {
        return preferences.getBoolean(LABELS, true);
    }

    boolean animate() {
        return preferences.getBoolean(ANIMATE, false);
    }

    void animate(boolean enabled) {
        preferences.edit().putBoolean(ANIMATE, enabled).apply();
    }

    StickerSheet show(Adapter adapter) {
        StickerSheet sheet = new StickerSheet(activity, R.layout.settings);
        RadioGroup count = sheet.findViewById(R.id.columns);
        int[] ids = {R.id.three_columns, R.id.four_columns, R.id.five_columns};
        count.check(ids[columns() - 3]);
        count.setOnCheckedChangeListener((group, id) -> {
            int columns = id == ids[0] ? 3 : id == ids[1] ? 4 : 5;
            preferences.edit().putInt(COLUMNS, columns).apply();
            activity.updateColumns();
        });

        CompoundButton labels = sheet.findViewById(R.id.show_names);
        labels.setChecked(labels());
        labels.setOnCheckedChangeListener((button, checked) -> {
            preferences.edit().putBoolean(LABELS, checked).apply();
            adapter.setLabels(checked);
        });
        CompoundButton gif = sheet.findViewById(R.id.play_animations);
        gif.setChecked(adapter.animatesGrid());
        gif.setOnCheckedChangeListener((button, checked) -> activity.setGridAnimation(checked));

        RadioGroup theme = sheet.findViewById(R.id.appearance);
        theme.check(mode() == AppCompatDelegate.MODE_NIGHT_NO ? R.id.light_mode
                : mode() == AppCompatDelegate.MODE_NIGHT_YES ? R.id.dark_mode : R.id.follow_system);
        theme.setOnCheckedChangeListener((group, id) -> {
            int choice = id == R.id.light_mode ? AppCompatDelegate.MODE_NIGHT_NO
                    : id == R.id.dark_mode ? AppCompatDelegate.MODE_NIGHT_YES
                    : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            preferences.edit().putInt(MODE, choice).apply();
            sheet.dismiss();
            activity.getDelegate().setLocalNightMode(choice);
        });

        TextView version = sheet.findViewById(R.id.iv_version);
        version.setText(activity.getString(R.string.app_version, BuildConfig.VERSION_NAME,
                activity.getString(BuildConfig.DEBUG ? R.string.app_version_debug : R.string.app_version_release)));
        sheet.findViewById(R.id.footer_item_github).setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/7980963/Bread-Dog")));
            } catch (RuntimeException e) {
                Toast.makeText(activity, R.string.browser_unavailable, Toast.LENGTH_SHORT).show();
            }
        });
        activity.showSheet(sheet);
        return sheet;
    }
}
