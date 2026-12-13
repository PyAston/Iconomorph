package com.aston.alitheme.icon;

import android.content.Context;
import android.graphics.Bitmap;

import com.aston.alitheme.data.IconConfig;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.data.ThemeStore;

public class IconGenerator
{
    private final ThemeResources theme;
    private final IconMatcher matcher;
    private final IconExtractor extractor;
    private final IconRenderer renderer;
    private final IconConfig config;

    public IconGenerator(Context context, ThemeStore.Theme selected)
    {
        theme = new ThemeResources(selected);
        matcher = new IconMatcher(theme);
        extractor = new IconExtractor(context);
        renderer = new IconRenderer(theme);
        config = new IconConfig(context, selected);
    }

    public Bitmap generate(AppScanner.AppEntry app)
    {
        return preview(app, config.getMode(app), config.getThemeIcon(app), config.getScale(app));
    }

    public Bitmap preview(AppScanner.AppEntry app, int mode, String name, float scale)
    {
        return preview(app, mode, name, scale, config.getComposition(app));
    }

    public Bitmap preview(AppScanner.AppEntry app, int mode, String name, float scale, CompositionSettings settings)
    {
        Bitmap bitmap;
        Bitmap original;
        String matchedName;

        if (mode == IconConfig.ORIGINAL)
        {
            return extractor.extract(app, settings.size);
        }
        if (mode == IconConfig.CUSTOM)
        {
            bitmap = ThemeResources.decode(config.customFile(app));
            if (bitmap == null)
            {
                throw new IllegalStateException("自定义图片不存在");
            }
            return bitmap;
        }
        if (mode == IconConfig.THEME)
        {
            bitmap = theme.getBitmap(name);
            if (bitmap == null)
            {
                throw new IllegalStateException("指定主题素材不存在");
            }
            return bitmap;
        }
        if (mode == IconConfig.AUTO)
        {
            matchedName = match(app);
            if (matchedName != null)
            {
                bitmap = theme.getBitmap(matchedName);
                if (bitmap != null)
                {
                    return bitmap;
                }
            }
        }
        original = extractor.extract(app, settings.size, settings.adaptiveMode);
        if (original == null)
        {
            return null;
        }
        try
        {
            renderer.setComposition(settings);
            renderer.setScale(scale);
            return renderer.render(original);
        }
        finally
        {
            original.recycle();
        }
    }

    public boolean isMatched(AppScanner.AppEntry app)
    {
        int mode;

        mode = config.getMode(app);
        return mode == IconConfig.THEME || (mode == IconConfig.AUTO && match(app) != null);
    }

    public String getSourceName(AppScanner.AppEntry app)
    {
        String matchedName;

        switch (config.getMode(app))
        {
            case IconConfig.ORIGINAL:
                return "原生图标（不加入映射）";
            case IconConfig.CUSTOM:
                return "自定义 PNG";
            case IconConfig.THEME:
                return config.getThemeIcon(app);
            case IconConfig.GENERATED:
                return "强制合成";
            default:
                matchedName = match(app);
                return matchedName == null ? "自动合成" : matchedName;
        }
    }

    private String match(AppScanner.AppEntry app)
    {
        String alias;

        alias = config.getAlias(app.packageName);
        return alias != null && theme.contains(alias) ? alias : matcher.match(app);
    }

    public void release()
    {
        renderer.release();
    }
}
