package com.aston.alitheme.pack;
import com.aston.alitheme.data.ThemeStore;
import com.aston.alitheme.data.IconPreferences;
import com.aston.alitheme.data.StorageManager;
import com.aston.alitheme.icon.AppScanner;
import com.aston.alitheme.icon.RenderCache;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.*;

public class PackManager {
    public static final String PACKAGE_NAME="com.aston.alitheme.iconpack";
    private static final Object LOCK=new Object();
    private final Context context;
    private final PackageManager pm;
    private final File outputDir;
    private final ThemeStore themes;
    private SharedPreferences prefs(){ThemeStore.Theme t=themes.active();return context.getSharedPreferences(t==null?"pack_none":"pack_"+t.id,Context.MODE_PRIVATE);}
    public String getPackageName(){ThemeStore.Theme t=themes.active();return t==null?PACKAGE_NAME:packageFor(t);}
    public static String packageFor(ThemeStore.Theme t){return PACKAGE_NAME+".t"+t.id.replace("-","");}
    public static boolean isManagedPackage(String name){return name!=null&&(name.equals(PACKAGE_NAME)||name.matches("com[.]aston[.]alitheme[.]iconpack[.]t[a-f0-9]{32}"));}
    private File themeOutput(){ThemeStore.Theme t=themes.active();return new File(outputDir,t==null?"none":t.id);}
    public interface ProgressListener{void onProgress(String message);}
    public PackManager(Context context){this.context=context.getApplicationContext();pm=context.getPackageManager();themes=new ThemeStore(context);outputDir=new File(context.getFilesDir(),"GeneratedPacks");}
    public PackageInfo getInstalledInfo(){try{return pm.getPackageInfo(getPackageName(),0);}catch(PackageManager.NameNotFoundException e){return null;}}
    public long getInstalledVersionCode(){PackageInfo i=getInstalledInfo();return i==null?0:Build.VERSION.SDK_INT>=28?i.getLongVersionCode():i.versionCode;}
    public File getGeneratedApk(){return new File(themeOutput(),"IconomorphPack.apk");}
    public boolean hasGeneratedApk(){return getGeneratedApk().isFile()&&getGeneratedApk().length()>0;}
    public long getGeneratedApkSize(){return hasGeneratedApk()?getGeneratedApk().length():0;}
    public int getFailedCount(){return prefs().getInt("failed_count",0);}
    public int getMappingCount(){return prefs().getInt("mapping_count",0);}
    public int getGeneratedVersionCode(){return prefs().getInt("version_code",0);}
    public String getGeneratedThemeName(){return prefs().getString("theme_name","此前生成的主题");}
    public String getAppChangeStatus(){
        if(!hasGeneratedApk()||!prefs().contains("scanned_components"))return "尚未建立检测基线，请生成一次图标包";
        java.util.Set<String> previous=prefs().getStringSet("scanned_components",java.util.Collections.emptySet());
        java.util.Set<String> now=new java.util.HashSet<>();
        for(AppScanner.AppEntry app:new AppScanner(context).scan())if(!isManagedPackage(app.packageName))now.add(app.getComponent());
        java.util.Set<String> added=new java.util.HashSet<>(now),removed=new java.util.HashSet<>(previous);
        added.removeAll(previous);removed.removeAll(now);
        ThemeStore.Theme active=new ThemeStore(context).active();
        if(active==null||!active.id.equals(prefs().getString("theme_id","")))return "主题已切换，请重新生成";
        if(added.isEmpty()&&removed.isEmpty())try{if(!buildState(active).equals(prefs().getString("input_state","")))return "素材、配置或应用版本有变更，请重新生成";}catch(IOException e){return "无法检查生成状态，请重新生成";}
        return added.isEmpty()&&removed.isEmpty()?(getFailedCount()>0?"上次生成存在 "+getFailedCount()+" 个失败入口，建议检查配置":"未发现启动入口变更"):"新增 "+added.size()+" / 移除 "+removed.size()+" 个启动入口，建议重新生成";
    }
    private String buildState(ThemeStore.Theme theme)throws IOException{return "contacts-cover-v2:"+RenderCache.state(context,theme);}
    public boolean needsBuild(ThemeStore.Theme theme)
    {
        if(theme==null)return true;
        File apk=new File(new File(outputDir,theme.id),"IconomorphPack.apk");
        SharedPreferences saved=context.getSharedPreferences("pack_"+theme.id,0);
        if(!apk.isFile()||apk.length()==0||saved.getInt("failed_count",0)>0)return true;
        if(!matchesArchive(theme,apk,saved.getInt("version_code",0)))return true;
        try{return !buildState(theme).equals(saved.getString("input_state",""));}catch(IOException|RuntimeException e){return true;}
    }
    private boolean matchesArchive(ThemeStore.Theme theme,File apk,long version)
    {
        if(version<=0||!apk.isFile())return false;
        try{PackageInfo info=pm.getPackageArchiveInfo(apk.getAbsolutePath(),0);return info!=null&&packageFor(theme).equals(info.packageName)&&(Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode)==version;}catch(RuntimeException e){return false;}
    }
    public File ensureBuilt(ProgressListener listener)throws Exception
    {
        return ensureBuilt(themes.active(),listener);
    }
    public File ensureBuilt(ThemeStore.Theme theme,ProgressListener listener)throws Exception
    {
        synchronized(LOCK){
            if(theme==null)throw new IOException("请先选择图标");
            File apk=generatedApk(theme);
            if(new IconPreferences(context).reuse()&&!needsBuild(theme)){try{if(PackVerifier.verify(apk))return apk;}catch(Exception e){report(listener,"已有 APK 校验失败，重新构建");}}
            return build(theme,listener);
        }
    }
    public File generatedApk(ThemeStore.Theme theme){return new File(new File(outputDir,theme.id),"IconomorphPack.apk");}
    public int failedCount(ThemeStore.Theme theme){return context.getSharedPreferences("pack_"+theme.id,0).getInt("failed_count",0);}
    public File build(ProgressListener listener)throws Exception{return build(themes.active(),listener);}
    public File build(ThemeStore.Theme theme,ProgressListener listener)throws Exception{synchronized(LOCK){
        if(theme==null)throw new IOException("请先导入主题");
        File directory=new File(outputDir,theme.id);
        File destination=new File(directory,"IconomorphPack.apk");
        SharedPreferences buildPrefs=context.getSharedPreferences("pack_"+theme.id,Context.MODE_PRIVATE);
        String state=buildState(theme);
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Cannot create pack directory");
        long installedVersion=0;
        try{PackageInfo info=pm.getPackageInfo(packageFor(theme),0);installedVersion=Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}catch(PackageManager.NameNotFoundException ignored){}
        long previousVersion=0;
        if(destination.isFile()){try{PackageInfo info=pm.getPackageArchiveInfo(destination.getAbsolutePath(),0);if(info!=null&&packageFor(theme).equals(info.packageName))previousVersion=Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}catch(RuntimeException ignored){}}
        long next=Math.max(previousVersion,Math.max(installedVersion,buildPrefs.getInt("version_code",0)))+1;if(next>Integer.MAX_VALUE)throw new IOException("Version code overflow");
        File unsigned=new File(directory,"IconomorphPack-unsigned.apk"),tmp=new File(directory,"IconomorphPack.tmp.apk");
        try{
            report(listener,"扫描及生成图标…");IconPackData pack=new IconPackBuilder(context).build(theme,packageFor(theme),(int)next,"1.0");
            report(listener,"生成映射："+pack.getMappingCount()+"，失败："+pack.failedComponents.size()+"，重新渲染："+pack.renderedCount+"，缓存复用："+pack.reusedCount);new ApkBuilder(context).build(pack,unsigned);
            report(listener,"签名及验证 APK…");PackSigner.sign(unsigned,tmp);if(!PackVerifier.verify(tmp))throw new IOException("APK 验签失败");
            if(!matchesArchive(theme,tmp,next))throw new IOException("APK 包名或版本校验失败");
            if(!state.equals(buildState(theme)))throw new IOException("构建期间输入发生变化，请重新构建");
            if(!buildPrefs.edit().remove("input_state").commit())throw new IOException("无法保存构建状态");
            java.nio.file.Files.move(tmp.toPath(),destination.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            if(!buildPrefs.edit().putString("input_state",state).putInt("version_code",(int)next).putInt("drawable_count",pack.getDrawableCount()).putInt("mapping_count",pack.getMappingCount()).putInt("failed_count",pack.failedComponents.size()).putString("theme_name",theme.name).putString("theme_id",theme.id).putStringSet("scanned_components",new java.util.HashSet<>(pack.scannedComponents)).putLong("build_time",System.currentTimeMillis()).commit()){buildPrefs.edit().remove("input_state").apply();throw new IOException("APK 已生成，但构建记录保存失败，请重新构建");}
            report(listener,"构建完成，版本号："+next);return destination;
        }finally{unsigned.delete();tmp.delete();}
    }}
    private void report(ProgressListener l,String s){if(l!=null)l.onProgress(s);}
    private File[] dirs(){File ext=context.getExternalFilesDir(null);return new File[]{outputDir,context.getCacheDir(),context.getExternalCacheDir(),ext==null?null:new File(ext,"OriginalIcons"),ext==null?null:new File(ext,"AliIcons"),ext==null?null:new File(ext,"IconPackBuild"),ext==null?null:new File(ext,"GeneratedPacks")};}
    private long size(File f){if(f==null||!f.exists())return 0;if(f.isFile())return f.length();long n=0;File[] children=f.listFiles();if(children!=null)for(File child:children)n+=size(child);return n;}
    public long getCacheSize(){long n=0;for(File f:dirs())n+=size(f);return n;}
    public long clearGeneratedApks()throws IOException
    {
        synchronized(LOCK){
            long before=StorageManager.size(outputDir);
            ThemeStore.deleteTree(outputDir);
            for(ThemeStore.Theme theme:themes.list())context.getSharedPreferences("pack_"+theme.id,Context.MODE_PRIVATE).edit()
                .remove("drawable_count").remove("mapping_count").remove("failed_count").remove("build_time")
                .remove("theme_name").remove("theme_id").remove("scanned_components").remove("input_state").apply();
            return Math.max(0,before-StorageManager.size(outputDir));
        }
    }
    public long clearCache()throws IOException{synchronized(LOCK){long before=getCacheSize();for(File f:dirs())if(f!=null)ThemeStore.deleteTree(f);for(ThemeStore.Theme theme:themes.list())context.getSharedPreferences("pack_"+theme.id,Context.MODE_PRIVATE).edit().remove("drawable_count").remove("mapping_count").remove("failed_count").remove("build_time").remove("theme_name").remove("theme_id").remove("scanned_components").remove("input_state").apply();return Math.max(0,before-getCacheSize());}}
}
