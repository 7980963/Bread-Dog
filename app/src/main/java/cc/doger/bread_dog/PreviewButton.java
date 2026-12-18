package cc.doger.bread_dog;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatButton;

public final class PreviewButton extends AppCompatButton {
    public PreviewButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        Drawable icon = getCompoundDrawables()[1].mutate();
        int id = getId();
        int color = R.color.surface;
        if (id == R.id.dialog_share) color = R.color.cream;
        if (id == R.id.dialog_qq) color = R.color.soft_gray;
        if (id == R.id.dialog_tim) color = R.color.soft_blue;
        if (id == R.id.dialog_wechat) {
            color = R.color.soft_green;
            icon.setTint(0xff0aa75b);
        }
        if (id == R.id.dialog_save || id == R.id.dialog_share) icon.setTint(context.getColor(R.color.ink));
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(context.getColor(color));
        int size = getResources().getDimensionPixelSize(R.dimen.preview_icon_size);
        int inset = Math.round(9 * getResources().getDisplayMetrics().density);
        LayerDrawable symbol = new LayerDrawable(new Drawable[]{circle, icon});
        symbol.setLayerInset(1, inset, inset, inset, inset);
        symbol.setBounds(0, 0, size + inset * 2, size + inset * 2);
        setCompoundDrawables(null, symbol, null, null);
    }
}
