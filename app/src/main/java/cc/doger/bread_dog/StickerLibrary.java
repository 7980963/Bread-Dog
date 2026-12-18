package cc.doger.bread_dog;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

final class StickerLibrary {
    enum Page { PACK, FAVORITES, RECENT }
    private static final String FAVORITES = "favorites";
    private static final String RECENT = "recent";
    private final SharedPreferences preferences;
    private final StickerList favorites;
    private final StickerList recent;

    StickerLibrary(Context context) {
        preferences = context.getSharedPreferences("StickerLibrary", Context.MODE_PRIVATE);
        favorites = read(FAVORITES, Integer.MAX_VALUE);
        recent = read(RECENT, 32);
    }

    private StickerList read(String name, int limit) {
        List<String> keys = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(preferences.getString(name, "[]"));
            for (int i = 0; i < array.length(); i++) keys.add(array.optString(i));
        } catch (JSONException ignored) {
            // An unreadable list must not prevent opening a pack or the other list.
        }
        return new StickerList(limit, keys);
    }

    private void write(String name, StickerList list) {
        preferences.edit().putString(name, new JSONArray(list.oldestFirst()).toString()).apply();
    }

    boolean isFavorite(File file) {
        return favorites.contains(StickerList.key(file));
    }

    boolean toggle(File file) {
        boolean added = favorites.toggle(StickerList.key(file));
        write(FAVORITES, favorites);
        return added;
    }

    void viewed(File file) {
        recent.add(StickerList.key(file));
        write(RECENT, recent);
    }

    List<String> keys(Page page) {
        return (page == Page.FAVORITES ? favorites : recent).newestFirst();
    }
}
