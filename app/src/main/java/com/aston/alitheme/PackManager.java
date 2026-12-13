package com.aston.alitheme;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.*;

public class PackManager {
    public static final String PACKAGE_NAME="com.aston.alitheme.iconpack";
    public static final String DISPLAY_NAME="Iconomorph";
    private static final Object LOCK=new Object();
    private final Context context;
    private final PackageManager pm;
    private final SharedPreferences prefs;
    private final File outputDir,signedApk;
    public interface ProgressListener{void onProgress(String message);}
    public PackManager(Context context){this.context=context.getApplicationContext();pm=context.getPackageManager();prefs=context.getSharedPreferences("pack_manager",Context.MODE_PRIVATE);outputDir=new File(context.getFilesDir(),"GeneratedPacks");signedApk=new File(outputDir,"AliIconPack.apk");}
    public PackageInfo getInstalledInfo(){try{return pm.getPackageInfo(PACKAGE_NAME,0);}catch(PackageManager.NameNotFoundException e){return null;}}
    public boolean isInstalled(){return getInstalledInfo()!=null;}
    public long getInstalledVersionCode(){PackageInfo i=getInstalledInfo();return i==null?0:Build.VERSION.SDK_INT>=28?i.getLongVersionCode():i.versionCode;}
    public String getInstalledVersionName(){PackageInfo i=getInstalledInfo();return i==null?"-":i.versionName;}
    public File getGeneratedApk(){return signedApk;}
    public boolean hasGeneratedApk(){return signedApk.isFile()&&signedApk.length()>0;}
    public long getGeneratedApkSize(){return hasGeneratedApk()?signedApk.length():0;}
    public int getDrawableCount(){return prefs.getInt("drawable_count",0);}
    public int getMappingCount(){return prefs.getInt("mapping_count",0);}
    public int getGeneratedVersionCode(){return prefs.getInt("version_code",0);}
    public String getGeneratedThemeName(){return prefs.getString("theme_name","此前生成的主题");}
    public String getAppChangeStatus(){
        if(!prefs.contains("scanned_components"))return "尚未建立检测基线，请生成一次图标包";
        java.util.Set<String> previous=prefs.getStringSet("scanned_components",java.util.Collections.emptySet());
        java.util.Set<String> now=new java.util.HashSet<>();
        for(AppScanner.AppEntry app:new AppScanner(context).scan())if(!PACKAGE_NAME.equals(app.packageName))now.add(app.getComponent());
        java.util.Set<String> added=new java.util.HashSet<>(now),removed=new java.util.HashSet<>(previous);
        added.removeAll(previous);removed.removeAll(now);
        ThemeStore.Theme active=new ThemeStore(context).active();
        if(active!=null&&!active.id.equals(prefs.getString("theme_id","")))return "主题已切换，请重新生成";
        return added.isEmpty()&&removed.isEmpty()?"未发现启动入口变更":"新增 "+added.size()+" / 移除 "+removed.size()+" 个启动入口，建议重新生成";
    }
    public File build(ProgressListener listener)throws Exception{synchronized(LOCK){
        ThemeStore.Theme theme=new ThemeStore(context).active();if(theme==null)throw new IOException("请先导入主题");
        if(!outputDir.isDirectory()&&!outputDir.mkdirs())throw new IOException("Cannot create pack directory");
        long next=Math.max(getInstalledVersionCode(),getGeneratedVersionCode())+1;if(next>Integer.MAX_VALUE)throw new IOException("Version code overflow");
        File unsigned=new File(outputDir,"IconomorphPack-unsigned.apk"),tmp=new File(outputDir,"IconomorphPack.tmp.apk");
        try{
            report(listener,"扫描及生成图标…");IconPackData pack=new IconPackBuilder(context).build(PACKAGE_NAME,theme.name,(int)next,"1.0");
            report(listener,"生成映射："+pack.getMappingCount());new ApkBuilder(context).build(pack,unsigned);
            report(listener,"签名及验证 APK…");PackSigner.sign(unsigned,tmp);if(!PackVerifier.verify(tmp))throw new IOException("APK 验签失败");
            if(!tmp.renameTo(signedApk))throw new IOException("无法保存 APK");
            prefs.edit().putInt("version_code",(int)next).putInt("drawable_count",pack.getDrawableCount()).putInt("mapping_count",pack.getMappingCount()).putString("theme_name",theme.name).putString("theme_id",theme.id).putStringSet("scanned_components",new java.util.HashSet<>(pack.scannedComponents)).putLong("build_time",System.currentTimeMillis()).apply();
            report(listener,"构建完成，版本号："+next);return signedApk;
        }finally{unsigned.delete();tmp.delete();}
    }}
    private void report(ProgressListener l,String s){if(l!=null)l.onProgress(s);}
    private File[] dirs(){File ext=context.getExternalFilesDir(null);return new File[]{outputDir,context.getCacheDir(),context.getExternalCacheDir(),ext==null?null:new File(ext,"OriginalIcons"),ext==null?null:new File(ext,"AliIcons"),ext==null?null:new File(ext,"IconPackBuild"),ext==null?null:new File(ext,"GeneratedPacks")};}
    private long size(File f){if(f==null||!f.exists())return 0;if(f.isFile())return f.length();long n=0;File[] children=f.listFiles();if(children!=null)for(File child:children)n+=size(child);return n;}
    public long getCacheSize(){long n=0;for(File f:dirs())n+=size(f);return n;}
    public long clearCache()throws IOException{synchronized(LOCK){long before=getCacheSize();for(File f:dirs())if(f!=null)ThemeStore.deleteTree(f);prefs.edit().remove("drawable_count").remove("mapping_count").remove("build_time").remove("theme_name").remove("theme_id").remove("scanned_components").apply();return Math.max(0,before-getCacheSize());}}
}
