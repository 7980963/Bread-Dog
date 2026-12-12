package cc.doger.bread_dog;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatButton;

/** Keep the original full-color icon above the button's accessible text. */
public final class PreviewButton extends AppCompatButton {
    public PreviewButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        Drawable icon = getCompoundDrawables()[1];
        if (icon != null) {
            int size = getResources().getDimensionPixelSize(R.dimen.preview_icon_size);
            icon.setBounds(0, 0, size, size);
            setCompoundDrawables(null, icon, null, null);
        }
    }
}
