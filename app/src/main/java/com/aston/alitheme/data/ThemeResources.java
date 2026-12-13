package com.aston.alitheme.data;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ThemeResources
{
    public static final String CONTACTS_COVER = "com.android.contacts.png";
    private final Map<String, File> files = new HashMap<>();

    public ThemeResources(ThemeStore.Theme theme)
    {
        File[] entries;

        entries = theme == null ? null : theme.icons().listFiles();
        if (entries == null)
        {
            return;
        }
        for (File file : entries)
        {
            if (file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".png"))
            {
                files.put(file.getName().toLowerCase(Locale.ROOT), file);
            }
        }
    }

    public File getFile(String name)
    {
        return name == null ? null : files.get(name.toLowerCase(Locale.ROOT));
    }

    public boolean contains(String name)
    {
        return name != null && files.containsKey(name.toLowerCase(Locale.ROOT));
    }

    public Bitmap getBitmap(String name)
    {
        return decode(getFile(name));
    }

    public Bitmap getThumbnail(String name, int size)
    {
        File file;
        BitmapFactory.Options options;

        file = getFile(name);
        if (file == null || !file.isFile() || size <= 0)
        {
            return null;
        }
        options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0)
        {
            return null;
        }
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > size * 2L)
        {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        options.inScaled = false;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }

    public static Bitmap decode(File file)
    {
        BitmapFactory.Options options;

        if (file == null || !file.isFile())
        {
            return null;
        }
        options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inScaled = false;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }

    public String coverName()
    {
        return contains(CONTACTS_COVER) ? CONTACTS_COVER : "icon_pattern.png";
    }

    public Bitmap getCover()
    {
        return getBitmap(coverName());
    }

    public Bitmap getPattern()
    {
        return getBitmap("icon_pattern.png");
    }

    public Bitmap getMask()
    {
        return getBitmap("icon_mask.png");
    }

    public Bitmap getBorder()
    {
        return getBitmap("icon_border.png");
    }

    public int getCount()
    {
        return files.size();
    }

    public List<String> getIconNames()
    {
        List<String> result;
        String name;

        result = new ArrayList<>();
        for (Map.Entry<String, File> entry : files.entrySet())
        {
            name = entry.getKey();
            if (name.startsWith("status_bar_") || name.equals("icon_pattern.png") || name.equals("icon_mask.png") || name.equals("icon_border.png") || name.equals("com.miui.home.clear_bg.png"))
            {
                continue;
            }
            result.add(entry.getValue().getName());
        }
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
    }
}
