package com.aston.alitheme.icon;
import com.aston.alitheme.data.ThemeStore;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.data.IconConfig;
import com.aston.alitheme.pack.PackManager;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.*;

/** Disposable content-addressed cache. APKs are always rebuilt and signed. */
public final class RenderCache
{
    private static final long LIMIT=128L*1024*1024;
    private final Context context;
    private final File directory;
    private final ThemeResources resources;
    private final IconConfig config;
    private final Map<String,String> hashes=new HashMap<>();
    private final String environment;

    public RenderCache(Context context,ThemeStore.Theme theme)
    {
        this.context=context.getApplicationContext();
        directory=new File(new File(context.getCacheDir(),"RenderedIcons"),theme.id);
        resources=new ThemeResources(theme);
        config=new IconConfig(context,theme);
        android.content.res.Configuration c=context.getResources().getConfiguration();
        environment="render-v2:"+android.os.Build.FINGERPRINT+":"+c.toString();
        directory.mkdirs();
    }

    private static MessageDigest digest()
    {
        try{return MessageDigest.getInstance("SHA-256");}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static String hex(byte[] bytes)
    {
        StringBuilder b=new StringBuilder();
        for(byte value:bytes)b.append(String.format(Locale.ROOT,"%02x",value&255));
        return b.toString();
    }
    private static void add(MessageDigest d,String value)
    {
        byte[] bytes=String.valueOf(value).getBytes(StandardCharsets.UTF_8);
        d.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());d.update(bytes);
    }
    private String hash(File file)throws IOException
    {
        if(file==null||!file.isFile())return "missing";
        String path=file.getAbsolutePath();
        String value=hashes.get(path);if(value!=null)return value;
        MessageDigest d=digest();
        try(InputStream in=new FileInputStream(file)){
            byte[] buffer=new byte[8192];int n;
            while((n=in.read(buffer))!=-1)d.update(buffer,0,n);
        }
        value=hex(d.digest());hashes.put(path,value);return value;
    }
    public String key(AppScanner.AppEntry app,IconGenerator generator)throws IOException
    {
        MessageDigest d=digest();
        CompositionSettings s=config.getComposition(app);
        int mode=config.getMode(app);
        String source=generator.getSourceName(app);
        add(d,environment);add(d,app.getComponent());add(d,""+mode);add(d,""+s.size);
        add(d,source);
        if(mode==IconConfig.CUSTOM)add(d,hash(config.customFile(app)));
        else if(mode==IconConfig.THEME||(mode==IconConfig.AUTO&&generator.isMatched(app))){
            add(d,hash(resources.getFile(source)));
        }
        if(mode==IconConfig.AUTO||mode==IconConfig.GENERATED){
            add(d,config.getScale(app)+":"+s.x+":"+s.y+":"+s.rotation+":"+s.opacity+":"+s.adaptiveMode+":"+s.pattern+":"+s.mask+":"+s.border);
            if(s.pattern)add(d,hash(resources.getFile("icon_pattern.png")));
            if(s.mask)add(d,hash(resources.getFile("icon_mask.png")));
            if(s.border)add(d,hash(resources.getFile("icon_border.png")));
            add(d,app.resourcePackageName+":"+app.iconResId);
            // Include package updates (including resource owner) and installed APK paths.
            for(String pkg:new LinkedHashSet<>(Arrays.asList(app.packageName,app.resourcePackageName))){
                try{
                    PackageInfo info=context.getPackageManager().getPackageInfo(pkg,0);
                    add(d,pkg+":"+info.lastUpdateTime+":"+info.versionCode);
                    if(info.applicationInfo!=null){
                        add(d,info.applicationInfo.sourceDir);
                        add(d,Arrays.toString(info.applicationInfo.splitSourceDirs));
                    }
                }catch(PackageManager.NameNotFoundException e){throw new IOException("应用已变化",e);}
            }
        }
        return hex(d.digest());
    }

    public byte[] read(String key,int size)
    {
        File file=new File(directory,key+".png");
        try{
            if(!file.isFile()||file.length()>8L*1024*1024)return null;
            byte[] data=Files.readAllBytes(file.toPath());
            android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            android.graphics.BitmapFactory.decodeByteArray(data,0,data.length,options);
            if(options.outWidth!=size||options.outHeight!=size||!"image/png".equals(options.outMimeType)){file.delete();return null;}
            file.setLastModified(System.currentTimeMillis());return data;
        }catch(IOException|RuntimeException e){return null;}
    }

    public void write(String key,byte[] data)
    {
        File tmp=null;
        try{
            if(!directory.isDirectory()&&!directory.mkdirs())return;
            tmp=File.createTempFile("render-",".tmp",directory);
            Files.write(tmp.toPath(),data);
            Files.move(tmp.toPath(),new File(directory,key+".png").toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }catch(IOException|RuntimeException ignored){}
        finally{if(tmp!=null)tmp.delete();}
    }

    public void prune()
    {
        File[] files=directory.listFiles();if(files==null)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));
        long total=0;for(File file:files)total+=file.length();
        for(File file:files){if(total<=LIMIT)break;long size=file.length();if(file.delete())total-=size;}
    }

    public static String state(Context context,ThemeStore.Theme theme)throws IOException
    {
        MessageDigest d=digest();
        add(d,"state-v2");add(d,theme.name);add(d,android.os.Build.FINGERPRINT);add(d,context.getResources().getConfiguration().toString());
        Map<String,?> prefs=new TreeMap<>(context.getSharedPreferences("icon_config_"+theme.id,0).getAll());
        for(Map.Entry<String,?> e:prefs.entrySet()){add(d,e.getKey());add(d,String.valueOf(e.getValue()));}
        for(File dir:new File[]{theme.icons(),theme.custom()}){
            File[] files=dir.listFiles();if(files==null)continue;
            Arrays.sort(files,Comparator.comparing(File::getName));
            for(File file:files)if(file.isFile()&&file.getName().toLowerCase(Locale.ROOT).endsWith(".png")){
                add(d,dir.getName()+"/"+file.getName());add(d,file.length()+":"+file.lastModified());
                MessageDigest content=digest();try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)content.update(buffer,0,n);}add(d,hex(content.digest()));
            }
        }
        List<AppScanner.AppEntry> apps=new AppScanner(context).scan();
        apps.sort(Comparator.comparing(AppScanner.AppEntry::getComponent));
        for(AppScanner.AppEntry app:apps){
            if(PackManager.isManagedPackage(app.packageName))continue;
            add(d,app.getComponent()+":"+app.resourcePackageName+":"+app.iconResId);
            for(String pkg:new LinkedHashSet<>(Arrays.asList(app.packageName,app.resourcePackageName))){
                try{PackageInfo info=context.getPackageManager().getPackageInfo(pkg,0);add(d,pkg+":"+info.lastUpdateTime+":"+info.versionCode);}
                catch(PackageManager.NameNotFoundException e){add(d,pkg+":missing");}
            }
        }
        return hex(d.digest());
    }
}
