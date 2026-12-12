package cc.doger.bread_dog;

import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ScrollView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class PreviewTest {
    @Test public void actionsFitBelowThreeHundredDpAndShortWindowsCanScroll() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                ScrollView view = (ScrollView) LayoutInflater.from(activity)
                        .inflate(R.layout.navigation_dialog, null);
                float density = activity.getResources().getDisplayMetrics().density;
                int width = Math.round(260 * density);
                int height = Math.round(180 * density);
                view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
                view.layout(0, 0, width, height);
                int[] actions = {R.id.dialog_save, R.id.dialog_share, R.id.dialog_tim,
                        R.id.dialog_wechat, R.id.dialog_qq};
                for (int id : actions) {
                    PreviewButton action = view.findViewById(id);
                    assertTrue(action.getText().length() > 0);
                    Drawable icon = action.getCompoundDrawables()[1];
                    assertNotNull(icon);
                    assertEquals(Math.round(24 * density), icon.getBounds().width());
                    assertEquals(Math.round(24 * density), icon.getBounds().height());
                    assertTrue(action.getWidth() >= Math.round(48 * density));
                    assertTrue(action.getLeft() >= 0 && action.getRight() <= width);
                }
                assertTrue(view.getChildAt(0).getHeight() > height);
            });
        }
    }
}
