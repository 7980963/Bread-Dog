package cc.doger.bread_dog;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Arrays;
import java.util.UUID;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class StickerLibraryTest {
    @Test public void remembersBothListsAcrossCacheRebuildsWithoutMixingPacks() {
        Context app = ApplicationProvider.getApplicationContext();
        String scratch = "library-test-" + UUID.randomUUID();
        Context context = new ContextWrapper(app) {
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return app.getSharedPreferences(scratch, mode);
            }
        };
        try {
            File first = new File("img/1-100/01_dog.zip/比心.gif");
            File second = new File("img/1-100/02_cat.zip/比心.gif");
            File rebuilt = new File("img/2-200/.picked/01_dog.zip/比心.gif");
            StickerLibrary library = new StickerLibrary(context);
            assertTrue(library.toggle(first));
            library.viewed(first);
            library.viewed(second);
            library.viewed(rebuilt);
            StickerLibrary restored = new StickerLibrary(context);
            assertTrue(restored.isFavorite(rebuilt));
            assertFalse(restored.isFavorite(second));
            assertEquals(Arrays.asList("01_dog.zip/比心.gif", "02_cat.zip/比心.gif"),
                    restored.keys(StickerLibrary.Page.RECENT));
            assertFalse(restored.toggle(rebuilt));
            assertFalse(new StickerLibrary(context).isFavorite(first));
        } finally {
            app.deleteSharedPreferences(scratch);
        }
    }
}
