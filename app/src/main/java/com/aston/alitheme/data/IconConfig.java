package com.aston.alitheme.data;
import com.aston.alitheme.icon.AppScanner;
import com.aston.alitheme.icon.CompositionSettings;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

public class IconConfig
{
    public static final int AUTO=0,THEME=1,GENERATED=2,ORIGINAL=3,CUSTOM=4;
    private final SharedPreferences prefs;
    private final ThemeStore.Theme theme;
    private final Context context;
    public IconConfig(Context context,ThemeStore.Theme theme){this.context=context.getApplicationContext();this.theme=theme;prefs=context.getSharedPreferences("icon_config_"+(theme==null?"none":theme.id),Context.MODE_PRIVATE);}
    private String key(AppScanner.AppEntry a,String s)
    {
        return a.getComponent()+"_"+s;
    }
    public int getMode(AppScanner.AppEntry a)
    {
        return prefs.getInt(key(a,"mode"),AUTO);
    }
    public String getThemeIcon(AppScanner.AppEntry a)
    {
        return prefs.getString(key(a,"icon"),null);
    }
    public float getScale(AppScanner.AppEntry a)
    {
        return prefs.getFloat(key(a,"scale"),getDefaultScale());
    }
    public float getDefaultScale()
    {
        return prefs.getFloat("default_scale",0.5f);
    }
    public void setDefaultScale(float scale){if(!Float.isFinite(scale)||scale<0.1f||scale>2f)throw new IllegalArgumentException("Invalid scale");prefs.edit().putFloat("default_scale",scale).apply();}
    public CompositionSettings getComposition()
    {
        return new CompositionSettings(prefs.getInt("render_size",192),
                prefs.getInt("render_x",0),prefs.getInt("render_y",0),
                prefs.getInt("render_rotation",0),prefs.getInt("render_opacity",100),
                prefs.getBoolean("render_pattern",true),prefs.getBoolean("render_mask",true),
                prefs.getBoolean("render_border",true),prefs.getInt("render_adaptive",0));
    }

    public CompositionSettings getComposition(AppScanner.AppEntry app)
    {
        CompositionSettings global=getComposition();
        return new CompositionSettings(global.size,prefs.getInt(key(app,"x"),global.x),prefs.getInt(key(app,"y"),global.y),
                prefs.getInt(key(app,"rotation"),global.rotation),prefs.getInt(key(app,"opacity"),global.opacity),global.pattern,global.mask,global.border,global.adaptiveMode);
    }
    public boolean hasGeometryOverride(AppScanner.AppEntry app)
    {
        return prefs.contains(key(app,"x"))||prefs.contains(key(app,"y"))||prefs.contains(key(app,"rotation"))||prefs.contains(key(app,"opacity"));
    }
    public void saveGeometry(AppScanner.AppEntry app,CompositionSettings value,boolean override)
    {
        SharedPreferences.Editor editor=prefs.edit();
        if(override)editor.putInt(key(app,"x"),value.x).putInt(key(app,"y"),value.y).putInt(key(app,"rotation"),value.rotation).putInt(key(app,"opacity"),value.opacity);
        else for(String suffix:new String[]{"x","y","rotation","opacity"})editor.remove(key(app,suffix));
        editor.apply();
    }

    public void saveComposition(CompositionSettings value,float scale)
    {
        if(!Float.isFinite(scale)||scale<0.1f||scale>2f)throw new IllegalArgumentException("Invalid scale");
        prefs.edit().putInt("render_size",value.size).putInt("render_x",value.x)
                .putInt("render_y",value.y).putInt("render_rotation",value.rotation)
                .putInt("render_opacity",value.opacity).putBoolean("render_pattern",value.pattern)
                .putBoolean("render_mask",value.mask).putBoolean("render_border",value.border)
                .putInt("render_adaptive",value.adaptiveMode).putFloat("default_scale",scale).apply();
    }

    public void setAlias(String packageName,String material){
        SharedPreferences.Editor editor=prefs.edit();
        if(material==null||material.isEmpty())editor.remove("alias_"+packageName);
        else editor.putString("alias_"+packageName,material);
        editor.apply();
    }
    public String getAlias(String packageName)
    {
        return prefs.getString("alias_"+packageName,null);
    }
    public boolean hasScaleOverride(AppScanner.AppEntry a)
    {
        return prefs.contains(key(a,"scale"));
    }
    public void save(AppScanner.AppEntry a,int mode,String icon,float scale,boolean overrideScale){
        if(mode<AUTO||mode>CUSTOM||!Float.isFinite(scale)||scale<0.1f||scale>2f) throw new IllegalArgumentException("Invalid icon config");
        SharedPreferences.Editor editor=prefs.edit().putInt(key(a,"mode"),mode).putString(key(a,"icon"),icon);
        if(overrideScale)editor.putFloat(key(a,"scale"),scale);else editor.remove(key(a,"scale"));
        editor.apply();
    }
    public void reset(AppScanner.AppEntry a){prefs.edit().remove(key(a,"mode")).remove(key(a,"icon")).remove(key(a,"scale")).remove(key(a,"x")).remove(key(a,"y")).remove(key(a,"rotation")).remove(key(a,"opacity")).apply();}
    public String getModeName(AppScanner.AppEntry a){return new String[]{"自动匹配","手动指定","强制合成","保留原生","自定义 PNG"}[Math.max(0,Math.min(4,getMode(a)))];}
    private String digest(String key){try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte x:bytes)b.append(String.format(java.util.Locale.ROOT,"%02x",x&255));return b.toString();}catch(Exception e){throw new IllegalStateException(e);}}
    public File customFile(AppScanner.AppEntry a)
    {
        return theme==null?null:new File(theme.custom(),digest(a.getComponent())+".png");
    }
    public void importCustom(AppScanner.AppEntry a,Uri uri) throws IOException {
        File dest=customFile(a);if(dest==null)throw new IOException("请先导入主题");
        File dir=dest.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("无法创建自定义目录");
        long total=0;int count=0;
        for(File source:new File[]{theme.icons(),dir}){File[] files=source.listFiles();if(files!=null)for(File file:files)if(file.isFile()&&!file.equals(dest)&&file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".png")){total+=file.length();count++;}}
        if(count>=6000)throw new IOException("图标素材总数量超限");
        File tmp=File.createTempFile("import-",".tmp",dir);
        try {
            try(InputStream in=context.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){
                if(in==null)throw new IOException("无法读取图片");byte[] buf=new byte[8192];int n;long size=0;
                while((n=in.read(buf))!=-1){size+=n;if(size>8*1024*1024||size+total>127L*1024*1024)throw new IOException("PNG 或素材总容量超限");out.write(buf,0,n);}
            }
            ThemeStore.checkImage(tmp);
            java.nio.file.Files.move(tmp.toPath(), dest.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            save(a,CUSTOM,null,getScale(a),hasScaleOverride(a));
        }finally{tmp.delete();}
    }
}
