package com.aston.alitheme.icon;
import com.aston.alitheme.data.ThemeResources;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;

public class IconRenderer
{
    private final Bitmap pattern, mask, border;
    private float scale = 0.5f;
    private CompositionSettings settings = CompositionSettings.defaults();

    public IconRenderer(ThemeResources theme)
    {
        pattern = theme.getPattern();
        mask = theme.getMask();
        border = theme.getBorder();
    }

    public void setScale(float scale)
    {
        if (Float.isFinite(scale) && scale >= 0.1f && scale <= 2f)
        {
            this.scale = scale;
        }
    }

    public void setComposition(CompositionSettings settings)
    {
        this.settings = settings;
    }

    public Bitmap render(Bitmap original)
    {
        if (original == null || (settings.pattern && pattern == null)
                || (settings.mask && mask == null))
        {
            return null;
        }

        int size = settings.size;
        float centerX = size * (0.5f + settings.x / 100f);
        float centerY = size * (0.5f + settings.y / 100f);
        float ratio = size * scale / Math.max(original.getWidth(), original.getHeight());
        float halfWidth = original.getWidth() * ratio / 2;
        float halfHeight = original.getHeight() * ratio / 2;
        RectF full = new RectF(0, 0, size, size);
        RectF icon = new RectF(centerX-halfWidth, centerY-halfHeight, centerX+halfWidth, centerY+halfHeight);
        Bitmap result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Bitmap foreground = null;
        boolean success = false;

        try
        {
            foreground = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            Canvas layer = new Canvas(foreground);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            if (settings.pattern) canvas.drawBitmap(pattern, null, full, paint);
            layer.save();
            layer.rotate(settings.rotation, centerX, centerY);
            paint.setAlpha(Math.round(settings.opacity * 255f / 100f));
            layer.drawBitmap(original, null, icon, paint);
            layer.restore();
            paint.setAlpha(255);

            if (settings.mask)
            {
                paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
                layer.drawBitmap(mask, null, full, paint);
                paint.setXfermode(null);
            }

            canvas.drawBitmap(foreground, 0, 0, paint);
            if (settings.border && border != null) canvas.drawBitmap(border, null, full, paint);
            success = true;
            return result;
        }
        finally
        {
            if (foreground != null) foreground.recycle();
            if (!success) result.recycle();
        }
    }

    public void release()
    {
        if (pattern != null) pattern.recycle();
        if (mask != null) mask.recycle();
        if (border != null) border.recycle();
    }
}
