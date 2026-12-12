package cc.doger.bread_dog;

import android.content.ActivityNotFoundException;
import android.content.ContextWrapper;
import android.content.Intent;
import android.net.Uri;

import androidx.core.content.IntentCompat;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SharingTest {
    @Test public void missingAppFallsBackWithoutDroppingOriginalImage() {
        List<Intent> launches = new ArrayList<>();
        ContextWrapper context = new ContextWrapper(ApplicationProvider.getApplicationContext()) {
            @Override public void startActivity(Intent intent) {
                launches.add(intent);
                if (intent.getPackage() != null) throw new ActivityNotFoundException();
            }
        };
        Uri picture = Uri.parse("content://test/img/666.gif");
        Intent request = new Intent(Intent.ACTION_SEND)
                .setType("image/gif")
                .setPackage("com.tencent.mm")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(Intent.EXTRA_STREAM, picture);
        Utils.send(context, request);
        assertEquals(2, launches.size());
        assertEquals("com.tencent.mm", launches.get(0).getPackage());
        assertEquals(Intent.ACTION_CHOOSER, launches.get(1).getAction());
        Intent fallback = IntentCompat.getParcelableExtra(launches.get(1), Intent.EXTRA_INTENT, Intent.class);
        assertNotNull(fallback);
        assertNull(fallback.getPackage());
        assertEquals("image/gif", fallback.getType());
        assertEquals(picture, IntentCompat.getParcelableExtra(fallback, Intent.EXTRA_STREAM, Uri.class));
        assertTrue((fallback.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
    }
}
