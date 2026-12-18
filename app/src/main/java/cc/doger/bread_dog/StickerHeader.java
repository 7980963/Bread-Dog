package cc.doger.bread_dog;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

import androidx.appcompat.content.res.AppCompatResources;

/** The mascot's paws overlap the paper below. Short windows use a compact signature. */
public final class StickerHeader extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path star = new Path();
    private final Drawable dog;
    private final String title;
    private final int ink;
    private final int accent;
    private final int grid;
    private final int mark;
    private final float density;
    private final Typeface bold = Typeface.create("sans-serif-black", Typeface.BOLD);

    public StickerHeader(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        title = context.getString(R.string.app_name);
        ink = context.getColor(R.color.header_ink);
        grid = context.getColor(R.color.banner_grid);
        accent = context.getColor(R.color.brand);
        mark = context.getColor(R.color.mark);
        dog = AppCompatResources.getDrawable(context, R.drawable.bread_dog);
        star.moveTo(0, -11);
        star.quadTo(2, -2, 11, 0);
        star.quadTo(2, 2, 0, 11);
        star.quadTo(-2, 2, -11, 0);
        star.quadTo(-2, -2, 0, -11);
        star.close();
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setTypeface(bold);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        boolean compact = height < 90 * density;
        canvas.save();
        canvas.clipRect(0, 0, width, getResources().getDimensionPixelSize(R.dimen.content_top));
        canvas.rotate(-8, width * .5f, height * .5f);
        paint.setColor(grid);
        paint.setStrokeWidth(density);
        float step = 25 * density;
        for (float x = -step; x < width + step; x += step) {
            canvas.drawLine(x, -width, x, width + height, paint);
        }
        for (float y = -width; y < height + width; y += step) {
            canvas.drawLine(-step, y, width + step, y, paint);
        }
        canvas.restore();

        canvas.save();
        float scale = Math.min(width / 384f, height / (compact ? 60f : 128f));
        canvas.translate((width - 384 * scale) / 2, height - scale * (compact ? 60 : 128));
        canvas.scale(scale, scale);
        canvas.save();
        canvas.rotate(compact ? 0 : -4, 106, 50);
        paint.setColor(ink);
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeWidth(1.2f);
        paint.setTextSize(compact ? 23 : 32);
        canvas.drawText(title, 106, compact ? 33 : 59, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(accent);
        paint.setTextSize(12);
        paint.setLetterSpacing(.16f);
        canvas.drawText("BREAD DOG", compact ? 227 : 106, compact ? 29 : 84, paint);
        paint.setLetterSpacing(0);
        if (!compact) {
            paint.setStrokeWidth(2);
            canvas.drawLine(36, 79, 50, 79, paint);
            canvas.drawLine(162, 79, 176, 79, paint);
        }
        canvas.restore();
        if (!compact) {
            sparkle(canvas, 222, 24, 1);
            sparkle(canvas, 359, 52, .79f);
            canvas.save();
            canvas.translate(204, 69);
            canvas.rotate(22);
            paint.setColor(ink);
            canvas.drawOval(-8, -1, 8, 9, paint);
            canvas.drawCircle(-9, -3, 3, paint);
            canvas.drawCircle(9, -3, 3, paint);
            canvas.drawCircle(-3.6f, -8, 3, paint);
            canvas.drawCircle(3.6f, -8, 3, paint);
            canvas.restore();
            paint.setColor(mark);
            paint.setStrokeWidth(3.5f);
            canvas.drawLine(226, 76, 233, 82, paint);
            canvas.drawLine(224, 88, 234, 89, paint);
            canvas.drawLine(351, 82, 360, 76, paint);
            canvas.drawLine(352, 89, 364, 88, paint);
            dog.setBounds(232, 6, 354, 128);
        } else {
            dog.setBounds(292, 2, 350, 60);
        }
        dog.draw(canvas);
        canvas.restore();
    }

    private void sparkle(Canvas canvas, int x, int y, float size) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(size, size);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xfffff9df);
        canvas.drawPath(star, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setColor(ink);
        canvas.drawPath(star, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.restore();
    }
}
