package com.aston.alitheme.icon;


/** Immutable, theme-specific render settings. Offsets are percentages of the canvas. */
public final class CompositionSettings
{
    public static final int[] SIZES = {96, 128, 192, 256, 384, 512};
    public final int size, x, y, rotation, opacity, adaptiveMode;
    public final boolean pattern, mask, border;

    public CompositionSettings(int size, int x, int y, int rotation, int opacity,
                               boolean pattern, boolean mask, boolean border)
    {
        this(size,x,y,rotation,opacity,pattern,mask,border,0);
    }

    public CompositionSettings(int size,int x,int y,int rotation,int opacity,boolean pattern,boolean mask,boolean border,int adaptiveMode)
    {
        this.adaptiveMode=clamp(adaptiveMode,0,2);
        boolean supported = false;
        for (int candidate : SIZES) if (candidate == size) supported = true;
        this.size = supported ? size : 192;
        this.x = clamp(x, -50, 50);
        this.y = clamp(y, -50, 50);
        this.rotation = clamp(rotation, -180, 180);
        this.opacity = clamp(opacity, 0, 100);
        this.pattern = pattern;
        this.mask = mask;
        this.border = border;
    }

    public static CompositionSettings defaults()
    {
        return new CompositionSettings(192, 0, 0, 0, 100, true, true, true);
    }

    private static int clamp(int value, int min, int max)
    {
        return Math.max(min, Math.min(max, value));
    }
}
