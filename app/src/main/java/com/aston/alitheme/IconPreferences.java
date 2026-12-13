package com.aston.alitheme;

import android.content.Context;
import android.content.SharedPreferences;

final class IconPreferences
{
    private final SharedPreferences prefs;
    IconPreferences(Context context){prefs=context.getSharedPreferences("icon_preferences",0);}
    boolean reuse(){return prefs.getBoolean("reuse_apk",true);}
    void setReuse(boolean value){prefs.edit().putBoolean("reuse_apk",value).apply();}
    boolean allowPartial(){return prefs.getBoolean("allow_partial",false);}
    void setAllowPartial(boolean value){prefs.edit().putBoolean("allow_partial",value).apply();}
    String previewPackage(){return prefs.getString("preview_package","com.android.contacts");}
    void setPreviewPackage(String pkg){prefs.edit().putString("preview_package",pkg).apply();}
}
