package cc.doger.bread_dog;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatTextView;

public final class StickerTab extends AppCompatTextView {
    private final Paint highlight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final Drawable icon;

    public StickerTab(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        highlight.setColor(context.getColor(R.color.sun));
        icon = getCompoundDrawables()[1].mutate();
        int size = Math.round(22 * density);
        icon.setBounds(0, 0, size, size);
        setCompoundDrawables(null, icon, null, null);
        setSelected(false);
    }

    @Override public void setSelected(boolean selected) {
        super.setSelected(selected);
        if (icon == null) return;
        icon.setTint(getContext().getColor(selected ? R.color.sun_ink : R.color.subtle));
        setTextColor(getContext().getColor(selected ? R.color.ink : R.color.subtle));
        getPaint().setFakeBoldText(selected);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (isSelected()) {
            float center = getWidth() * .5f;
            float y = getPaddingTop() + icon.getBounds().height() * .5f;
            float half = Math.min(24 * density, center);
            float radius = 14 * density;
            canvas.drawRoundRect(center - half, y - radius, center + half, y + radius, radius, radius, highlight);
        }
        super.onDraw(canvas);
    }
}
