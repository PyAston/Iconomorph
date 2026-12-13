
package com.aston.alitheme;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;

public class IconRenderer
{
    private static final int SIZE = 192;
    private static final float DEFAULT_SCALE = 0.5f;

    private final Bitmap pattern;
    private final Bitmap mask;
    private final Bitmap border;

    private float scale;

    public IconRenderer(ThemeResources theme)
    {
        pattern = theme.getPattern();
        mask = theme.getMask();
        border = theme.getBorder();
        scale = DEFAULT_SCALE;
    }

    public void setScale(float scale)
    {
        if (scale > 0.0f && scale <= 2.0f)
        {
            this.scale = scale;
        }
    }

    public float getScale()
    {
        return scale;
    }

    public Bitmap render(Bitmap original)
    {
        Bitmap result;
        Bitmap foreground;
        Canvas canvas;
        Canvas foregroundCanvas;
        Paint paint;
        RectF fullRect;
        RectF iconRect;
        float iconSize;
        float offset;

        if (original == null || pattern == null)
        {
            return null;
        }

        result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        foreground = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);

        canvas = new Canvas(result);
        foregroundCanvas = new Canvas(foreground);
        paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        fullRect = new RectF(0, 0, SIZE, SIZE);
        iconSize = SIZE * scale;
        offset = (SIZE - iconSize) / 2.0f;

        iconRect = new RectF(offset, offset,
                offset + iconSize, offset + iconSize);

        // 1. 绘制用户主题底板
        canvas.drawBitmap(pattern, null, fullRect, paint);

        // 2. 缩放并绘制原生应用图标
        foregroundCanvas.drawBitmap(original, null, iconRect, paint);

        // 3. 使用 Alpha 蒙版进行裁切
        if (mask != null)
        {
            paint.setXfermode(
                    new PorterDuffXfermode(PorterDuff.Mode.DST_IN));

            foregroundCanvas.drawBitmap(mask, null, fullRect, paint);

            paint.setXfermode(null);
        }

        // 4. 将裁切后的图标叠加至底板
        canvas.drawBitmap(foreground, 0, 0, paint);

        // 5. 绘制原版覆盖层
        if (border != null)
        {
            canvas.drawBitmap(border, null, fullRect, paint);
        }

        foreground.recycle();

        return result;
    }

    public void release()
    {
        if (pattern != null)
        {
            pattern.recycle();
        }

        if (mask != null)
        {
            mask.recycle();
        }

        if (border != null)
        {
            border.recycle();
        }
    }
}
