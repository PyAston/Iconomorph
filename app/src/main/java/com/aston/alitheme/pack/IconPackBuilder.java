package com.aston.alitheme.pack;
import com.aston.alitheme.data.ThemeStore;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.data.IconConfig;
import com.aston.alitheme.icon.AppScanner;
import com.aston.alitheme.icon.IconGenerator;
import com.aston.alitheme.icon.RenderCache;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Xml;

import org.xmlpull.v1.XmlSerializer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.util.Locale;
import java.util.Map;

public final class IconPackBuilder
{
    private static final String COVER_NAME = "pack_cover";
    private final Context context;

    public IconPackBuilder(Context context)
    {
        this.context = context.getApplicationContext();
    }

    public IconPackData build(ThemeStore.Theme theme, String packageName,
                              int versionCode, String versionName)
    {
        IconPackData pack;
        IconConfig config;
        IconGenerator generator;
        int index = 1;

        if (theme == null)
        {
            throw new IllegalStateException("请先导入并选择主题");
        }

        pack = new IconPackData(packageName, theme.name, versionCode, versionName);
        config = new IconConfig(context, theme);
        generator = new IconGenerator(context, theme);
        int outputSize = config.getComposition().size;
        RenderCache cache = new RenderCache(context,theme);

        try
        {
            addCover(pack, theme);

            for (AppScanner.AppEntry app : new AppScanner(context).scan())
            {
                String component = app.getComponent();
                if (PackManager.isManagedPackage(app.packageName) || !pack.scannedComponents.add(component))
                {
                    continue;
                }
                if (config.getMode(app) == IconConfig.ORIGINAL)
                {
                    continue;
                }

                try
                {
                    addAppIcon(pack, generator, app, index, outputSize, cache);
                    index++;
                }
                catch (RuntimeException e)
                {
                    // Keep successful mappings. Failed icons are left to the launcher.
                    pack.failedComponents.add(component);
                }
            }
        }
        finally
        {
            generator.release();
            cache.prune();
        }

        if (pack.mappings.isEmpty() && !pack.failedComponents.isEmpty())
        {
            throw new IllegalStateException("所有待生成图标均失败，已保留此前生成的 APK");
        }

        return pack;
    }

    private void addCover(IconPackData pack, ThemeStore.Theme theme)
    {
        Bitmap pattern = new ThemeResources(theme).getCover();
        if (pattern == null)
        {
            throw new IllegalStateException("缺少主题底板");
        }
        try
        {
            pack.coverName = COVER_NAME;
            pack.addDrawable(COVER_NAME, encodePng(pattern));
        }
        finally
        {
            pattern.recycle();
        }
    }

    private void addAppIcon(IconPackData pack, IconGenerator generator,
                            AppScanner.AppEntry app, int index, int outputSize, RenderCache cache)
    {
        Bitmap bitmap = null;
        Bitmap normalized = null;
        String key=null;
        try{key=cache.key(app,generator);}catch(java.io.IOException ignored){}
        String resource=String.format(Locale.ROOT,"ic_%05d",index);
        byte[] cached=key==null?null:cache.read(key,outputSize);
        if(cached!=null){pack.addDrawable(resource,cached);pack.addMapping(app.getComponent(),resource);pack.reusedCount++;return;}

        try
        {
            bitmap = generator.generate(app);
            if (bitmap == null)
            {
                throw new IllegalStateException("无法生成图标");
            }

            normalized = bitmap.getWidth() == outputSize && bitmap.getHeight() == outputSize
                    ? bitmap : fit(bitmap, outputSize);
            byte[] encoded=encodePng(normalized);
            pack.addDrawable(resource,encoded);
            if(key!=null)cache.write(key,encoded);
            pack.renderedCount++;
            pack.addMapping(app.getComponent(), resource);
        }
        finally
        {
            if (normalized != null && normalized != bitmap)
            {
                normalized.recycle();
            }
            if (bitmap != null)
            {
                bitmap.recycle();
            }
        }
    }

    private static byte[] encodePng(Bitmap bitmap)
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        {
            throw new IllegalStateException("PNG 编码失败");
        }
        return output.toByteArray();
    }

    private static Bitmap fit(Bitmap source, int outputSize)
    {
        Bitmap output;
        float ratio, width, height;
        RectF bounds;

        output = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888);
        ratio = Math.min((float) outputSize / source.getWidth(), (float) outputSize / source.getHeight());
        width = source.getWidth() * ratio;
        height = source.getHeight() * ratio;
        bounds = new RectF((outputSize - width) / 2, (outputSize - height) / 2,
                (outputSize + width) / 2, (outputSize + height) / 2);
        new Canvas(output).drawBitmap(source, null, bounds, new Paint(Paint.FILTER_BITMAP_FLAG));
        return output;
    }

    public String buildAppFilter(IconPackData pack) throws IOException
    {
        return buildXml(pack, true);
    }

    public String buildDrawableXml(IconPackData pack) throws IOException
    {
        return buildXml(pack, false);
    }

    private String buildXml(IconPackData pack, boolean mapping) throws IOException
    {
        StringWriter writer = new StringWriter();
        XmlSerializer xml = Xml.newSerializer();
        xml.setOutput(writer);
        xml.startDocument("UTF-8", true);
        xml.startTag(null, "resources");

        if (mapping)
        {
            for (Map.Entry<String, String> entry : pack.mappings.entrySet())
            {
                xml.startTag(null, "item");
                xml.attribute(null, "component", entry.getKey());
                xml.attribute(null, "drawable", entry.getValue());
                xml.endTag(null, "item");
            }
        }
        else
        {
            for (String name : pack.drawables.keySet())
            {
                if (name.equals(pack.coverName))
                {
                    continue;
                }
                xml.startTag(null, "item");
                xml.attribute(null, "drawable", name);
                xml.endTag(null, "item");
            }
        }

        xml.endTag(null, "resources");
        xml.endDocument();
        return writer.toString();
    }
}
