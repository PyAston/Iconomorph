package com.aston.alitheme.data;

import android.content.Context;
import android.content.SharedPreferences;

public final class IconPreferences
{
    private final SharedPreferences prefs;

    public IconPreferences(Context context)
    {
        prefs = context.getSharedPreferences("icon_preferences", 0);
    }

    public boolean reuse()
    {
        return prefs.getBoolean("reuse_apk", true);
    }

    public void setReuse(boolean value)
    {
        prefs.edit().putBoolean("reuse_apk", value).apply();
    }

    public boolean allowPartial()
    {
        return prefs.getBoolean("allow_partial", false);
    }

    public void setAllowPartial(boolean value)
    {
        prefs.edit().putBoolean("allow_partial", value).apply();
    }

    public String previewPackage()
    {
        return prefs.getString("preview_package", "com.android.contacts");
    }

    public void setPreviewPackage(String packageName)
    {
        prefs.edit().putString("preview_package", packageName).apply();
    }
}
