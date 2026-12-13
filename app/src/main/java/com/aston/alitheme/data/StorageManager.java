package com.aston.alitheme.data;
import com.aston.alitheme.pack.PackManager;
import com.aston.alitheme.pack.PackVerifier;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.JSONObject;
import org.json.JSONArray;

/** Explicitly separate user data, generated artifacts and disposable caches. */
public final class StorageManager
{
    private final Context context;
    public static final int RENDER=0,APK=1,TEMP=2;
    public StorageManager(Context context){this.context=context.getApplicationContext();}
    public static long size(File file)
    {
        if(file==null||java.nio.file.Files.isSymbolicLink(file.toPath())||!file.exists())return 0;
        if(file.isFile())return file.length();
        long total=0;File[] children=file.listFiles();
        if(children!=null)for(File child:children)total+=size(child);
        return total;
    }
    public static final class Report
    {
        public long materials,custom,otherSources,apk,render,temp,config,legacy,available;
        public int icons,projects,generated;
        public long total(){return materials+custom+otherSources+apk+render+temp+config+legacy;}
    }
    File renderDirectory(){return new File(context.getCacheDir(),"RenderedIcons");}
    File apkDirectory(){return new File(context.getFilesDir(),"GeneratedPacks");}
    private List<File> legacyDirectories()
    {
        List<File> paths=new ArrayList<>();File external=context.getExternalFilesDir(null);
        if(external!=null)for(String name:new String[]{"OriginalIcons","AliIcons","IconPackBuild","GeneratedPacks"})paths.add(new File(external,name));
        return paths;
    }
    private List<File> temporaryDirectories()
    {
        List<File> paths=new ArrayList<>();
        File[] children=context.getCacheDir().listFiles();
        if(children!=null)for(File child:children)if(!child.getName().equals("RenderedIcons"))paths.add(child);
        File external=context.getExternalCacheDir();if(external!=null)paths.add(external);
        return paths;
    }
    public Report inspect()
    {
        Report report=new Report();
        List<ThemeStore.Theme> icons=new ThemeStore(context).list();report.icons=icons.size();
        report.projects=new CompleteThemeStore(context).list().size();
        for(ThemeStore.Theme icon:icons){
            report.materials+=size(icon.icons());report.custom+=size(icon.custom());
            if(new File(new File(apkDirectory(),icon.id),"IconomorphPack.apk").isFile())report.generated++;
        }
        report.otherSources=Math.max(0,size(new File(context.getFilesDir(),"UserThemes"))-report.materials-report.custom);
        report.apk=size(apkDirectory());report.render=size(renderDirectory());
        for(File file:temporaryDirectories())report.temp+=size(file);
        for(File file:legacyDirectories())report.legacy+=size(file);
        report.config=size(new File(context.getApplicationInfo().dataDir,"shared_prefs"));
        report.available=context.getFilesDir().getUsableSpace();
        return report;
    }
    public long clear(int category)throws IOException
    {
        if(category==RENDER){File directory=renderDirectory();long before=size(directory);ThemeStore.deleteTree(directory);return Math.max(0,before-size(directory));}
        if(category==APK)return new PackManager(context).clearGeneratedApks();
        if(category!=TEMP)throw new IllegalArgumentException("未知清理类别");
        long released=0;
        for(File file:temporaryDirectories()){long before=size(file);ThemeStore.deleteTree(file);released+=Math.max(0,before-size(file));}
        return released;
    }

    /** Archive contains individual importable icon ZIPs, with an index. No private keys. */
    public int exportIconLibrary(Uri destination,boolean includeApks,PackManager.ProgressListener listener)throws Exception
    {
        return exportIconLibrary(destination,includeApks,new ThemeStore(context).list(),listener);
    }
    public int exportIconLibrary(Uri destination,boolean includeApks,List<ThemeStore.Theme> icons,PackManager.ProgressListener listener)throws Exception
    {
        if(icons.isEmpty())throw new IOException("没有可导出的图标资源");
        JSONArray index=new JSONArray();int count=0;
        try(OutputStream raw=context.getContentResolver().openOutputStream(destination,"wt")){
            if(raw==null)throw new IOException("无法打开导出文件");
            try(ZipOutputStream zip=new ZipOutputStream(raw)){
                ThemeArchive archive=new ThemeArchive(context);
                for(ThemeStore.Theme icon:icons){
                    String entry="icons/"+icon.id+".zip";
                    if(listener!=null)listener.onProgress("正在备份 "+(++count)+" / "+icons.size()+"："+icon.name);
                    zip.putNextEntry(new ZipEntry(entry));
                    archive.writeArchive(icon,new FilterOutputStream(zip){@Override public void close()throws IOException{flush();}});
                    zip.closeEntry();
                    JSONObject item=new JSONObject();item.put("name",icon.name);item.put("id",icon.id);item.put("archive",entry);
                    File apk=new File(new File(apkDirectory(),icon.id),"IconomorphPack.apk");
                    if(includeApks&&apk.isFile()&&PackVerifier.verify(apk)){
                        String path="apk/"+icon.id+".apk";zip.putNextEntry(new ZipEntry(path));
                        try(InputStream in=new FileInputStream(apk)){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)zip.write(buffer,0,n);}
                        zip.closeEntry();item.put("apk",path);
                        item.put("apkMayBeOutdated",new PackManager(context).needsBuild(icon));
                    }
                    index.put(item);
                }
                JSONObject manifest=new JSONObject();manifest.put("format",1);manifest.put("kind","iconomorph-icon-library");manifest.put("icons",index);
                zip.putNextEntry(new ZipEntry("library.json"));zip.write(manifest.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));zip.closeEntry();
            }
        }
        return count;
    }
}
