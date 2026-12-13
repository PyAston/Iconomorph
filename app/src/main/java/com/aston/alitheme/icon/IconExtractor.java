package com.aston.alitheme.icon;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.Log;

public class IconExtractor
{
    private final PackageManager pm;

    public IconExtractor(Context context)
    {
        pm = context.getPackageManager();
    }

    public Drawable getOriginalIcon(AppScanner.AppEntry app)
    {
        Resources resources;
        Drawable drawable;

        try
        {
            if (app.iconResId != 0)
            {
                resources = pm.getResourcesForApplication(app.resourcePackageName);
                drawable = resources.getDrawable(app.iconResId, null);
                return drawable;
            }
        }
        catch (Exception e)
        {
            Log.w("Iconomorph", "Unable to load an icon resource");
        }

        try
        {
            return pm.getActivityIcon(new android.content.ComponentName(app.packageName, app.activityName));
        }
        catch (PackageManager.NameNotFoundException e)
        {
            return pm.getDefaultActivityIcon();
        }
    }

    public Bitmap toBitmap(Drawable drawable, int size)
    {
        Bitmap bitmap;
        Canvas canvas;
        Rect oldBounds;
        boolean success = false;

        if (drawable == null || size <= 0)
        {
            return null;
        }

        bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        canvas = new Canvas(bitmap);
        oldBounds = new Rect(drawable.getBounds());

        try
        {
            drawable.setBounds(0, 0, size, size);
            drawable.draw(canvas);
            success = true;
        }
        finally
        {
            drawable.setBounds(oldBounds);
            if (!success)
            {
                bitmap.recycle();
            }
        }

        return bitmap;
    }

    public Bitmap extract(AppScanner.AppEntry app, int size, int adaptiveMode)
    {
        Drawable drawable;
        Drawable layer;
        android.graphics.drawable.AdaptiveIconDrawable adaptive;

        drawable = getOriginalIcon(app);
        if (drawable instanceof android.graphics.drawable.AdaptiveIconDrawable && adaptiveMode != 0)
        {
            adaptive = (android.graphics.drawable.AdaptiveIconDrawable) drawable;
            layer = adaptiveMode == 1 ? adaptive.getForeground() : adaptive.getBackground();
            if (layer != null)
            {
                return toBitmap(layer, size);
            }
        }
        return toBitmap(drawable, size);
    }

    public Bitmap extract(AppScanner.AppEntry app, int size)
    {
        Drawable drawable;

        drawable = getOriginalIcon(app);
        return toBitmap(drawable, size);
    }

}
