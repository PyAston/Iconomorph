package com.aston.alitheme;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.AdaptiveIconDrawable;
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

    public boolean isAdaptive(Drawable drawable)
    {
        return drawable instanceof AdaptiveIconDrawable;
    }

    public Bitmap toBitmap(Drawable drawable, int size)
    {
        Bitmap bitmap;
        Canvas canvas;
        Rect oldBounds;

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
        }
        finally
        {
            drawable.setBounds(oldBounds);
        }

        return bitmap;
    }

    public Bitmap extract(AppScanner.AppEntry app, int size)
    {
        Drawable drawable;

        drawable = getOriginalIcon(app);
        return toBitmap(drawable, size);
    }

    public Bitmap getForeground(Drawable drawable, int size)
    {
        AdaptiveIconDrawable adaptive;

        if (!(drawable instanceof AdaptiveIconDrawable))
        {
            return null;
        }

        adaptive = (AdaptiveIconDrawable) drawable;
        return toBitmap(adaptive.getForeground(), size);
    }

    public Bitmap getBackground(Drawable drawable, int size)
    {
        AdaptiveIconDrawable adaptive;

        if (!(drawable instanceof AdaptiveIconDrawable))
        {
            return null;
        }

        adaptive = (AdaptiveIconDrawable) drawable;
        return toBitmap(adaptive.getBackground(), size);
    }
}
