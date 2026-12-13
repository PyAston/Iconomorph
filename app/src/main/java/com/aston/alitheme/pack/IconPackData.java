package com.aston.alitheme.pack;


import java.util.LinkedHashMap;
import java.util.Map;

public class IconPackData
{
    public final String packageName;
    public final String displayName;
    public final int versionCode;
    public final String versionName;

    // Drawable资源名称 -> PNG二进制数据
    public final Map<String, byte[]> drawables;

    // 应用组件名称 -> Drawable资源名称
    public final Map<String, String> mappings;

    public String coverName;
    public int reusedCount, renderedCount;
    public final java.util.Set<String> scannedComponents = new java.util.HashSet<>();
    public final java.util.Set<String> failedComponents = new java.util.HashSet<>();

    public IconPackData(String packageName, String displayName,
                        int versionCode, String versionName)
    {
        this.packageName = packageName;
        this.displayName = displayName;
        this.versionCode = versionCode;
        this.versionName = versionName;

        drawables = new LinkedHashMap<>();
        mappings = new LinkedHashMap<>();

    }

    public void addDrawable(String name, byte[] data)
    {
        if (name == null || data == null || data.length == 0)
        {
            return;
        }

        drawables.put(name, data);
    }

    public void addMapping(String component, String drawable)
    {
        if (component == null || drawable == null)
        {
            return;
        }

        mappings.put(component, drawable);
    }

    public int getDrawableCount()
    {
        return drawables.size();
    }

    public int getMappingCount()
    {
        return mappings.size();
    }
}
