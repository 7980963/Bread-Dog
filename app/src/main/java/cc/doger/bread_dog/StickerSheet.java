package cc.doger.bread_dog;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.appcompat.app.AppCompatDialog;

import java.util.function.IntConsumer;

/** A bottom-aligned, scrollable dialog that also fits short and tablet windows. */
final class StickerSheet extends AppCompatDialog {
    private final Rect area = new Rect();
    private View swipeArea;
    private IntConsumer page;
    private float startX;
    private float startY;
    private boolean browsing;
    private boolean dragging;
    private final float threshold;

    StickerSheet(Activity activity, int layout) {
        super(activity);
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(layout);
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        window.setWindowAnimations(android.R.style.Animation_InputMethod);
        window.setDimAmount(0.36f);
        float density = activity.getResources().getDisplayMetrics().density;
        threshold = 36 * density;
        int cap = Math.round(540 * density);
        int width = activity.getWindow().getDecorView().getWidth();
        window.setLayout(width > cap ? cap : ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        setCanceledOnTouchOutside(true);
        View close = findViewById(R.id.sheet_close);
        close.setOnClickListener(v -> dismiss());
    }

    void onSwipe(View view, IntConsumer changePage) {
        swipeArea = view;
        page = changePage;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            startX = event.getX();
            startY = event.getY();
            dragging = startY >= 0 && startY < threshold;
            browsing = swipeArea != null && swipeArea.getGlobalVisibleRect(area)
                    && area.contains((int) startX, (int) startY);
        }
        boolean handled = super.dispatchTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float dx = event.getX() - startX;
            float dy = event.getY() - startY;
            if (dragging && dy > Math.max(threshold, Math.abs(dx))) dismiss();
            else if (browsing && Math.abs(dx) > Math.max(threshold, Math.abs(dy))) {
                page.accept(dx > 0 ? -1 : 1);
            }
        }
        return handled;
    }
}
