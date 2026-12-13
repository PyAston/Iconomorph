package com.aston.alitheme.data;
import com.aston.alitheme.icon.CompositionSettings;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.JSONObject;

/** Portable theme data only: never includes signing keys or generated APKs. */
public final class ThemeArchive
{
    private final Context context;
    public ThemeArchive(Context context){this.context=context.getApplicationContext();}

    public void backup(ThemeStore.Theme theme,Uri uri)throws Exception
    {
        try(OutputStream raw=context.getContentResolver().openOutputStream(uri,"wt")){if(raw==null)throw new IOException("无法写入备份");writeArchive(theme,raw);}
    }

    void writeArchive(ThemeStore.Theme theme,OutputStream raw)throws Exception
    {
        JSONObject metadata=new JSONObject();
        metadata.put("format",1);metadata.put("name",theme.name);
        JSONObject settings=new JSONObject();
        for(Map.Entry<String,?> e:context.getSharedPreferences("icon_config_"+theme.id,0).getAll().entrySet())
            settings.put(e.getKey(),e.getValue());
        metadata.put("settings",settings);
        byte[] meta=metadata.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        validateArchiveSize(theme,meta.length);
        {
            try(ZipOutputStream zip=new ZipOutputStream(raw)){
                zip.putNextEntry(new ZipEntry("theme.json"));
                zip.write(meta);zip.closeEntry();
                writeFiles(zip,theme.icons(),"icons/");
                writeFiles(zip,theme.custom(),"custom/");
            }
        }
    }

    private void validateArchiveSize(ThemeStore.Theme theme,int metadataSize)throws IOException
    {
        long total=metadataSize;int count=1;
        if(metadataSize>8*1024*1024)throw new IOException("配置文件超出备份限制");
        for(File dir:new File[]{theme.icons(),theme.custom()}){
            File[] files=dir.listFiles();if(files==null)continue;
            for(File file:files){
                if(!file.isFile()||java.nio.file.Files.isSymbolicLink(file.toPath())||!file.getName().toLowerCase(Locale.ROOT).endsWith(".png"))continue;
                total+=file.length();count++;
                if(file.length()>8L*1024*1024||total>128L*1024*1024||count>6001)throw new IOException("素材与自定义图片总量超出可恢复备份限制");
            }
        }
    }

    private void writeFiles(ZipOutputStream zip,File dir,String prefix)throws IOException
    {
        File[] files=dir.listFiles();if(files==null)return;
        for(File file:files){
            if(!file.isFile()||java.nio.file.Files.isSymbolicLink(file.toPath())||!file.getName().toLowerCase(Locale.ROOT).endsWith(".png"))continue;
            zip.putNextEntry(new ZipEntry(prefix+file.getName()));
            try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)zip.write(buffer,0,n);}
            zip.closeEntry();
        }
    }

    boolean isIconArchive(Uri uri)throws IOException
    {
        try(InputStream raw=context.getContentResolver().openInputStream(uri)){
            if(raw==null)throw new IOException("无法读取 ZIP");
            try(ZipInputStream zip=new ZipInputStream(raw)){
                ZipEntry first=zip.getNextEntry();
                return first!=null&&!first.isDirectory()&&"theme.json".equals(first.getName());
            }
        }
    }

    ThemeStore.Theme restore(Uri uri)throws Exception
    {
        try(InputStream raw=context.getContentResolver().openInputStream(uri)){if(raw==null)throw new IOException("无法读取备份");return readArchive(raw);}
    }

    public ThemeStore.Theme readArchive(InputStream input)throws Exception
    {
        File root=new File(context.getFilesDir(),"UserThemes");
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("无法创建主题目录");
        String id=UUID.randomUUID().toString();
        File stage=new File(root,"tmp-"+id),dest=new File(root,id);
        File icons=new File(stage,"icons"),custom=new File(stage,"custom");
        if(!icons.mkdirs()||!custom.mkdirs())throw new IOException("无法创建恢复目录");
        boolean done=false;
        SharedPreferences registry=context.getSharedPreferences("user_themes",0);
        String previousActive=registry.getString("active","");
        JSONObject metadata=null;
        Set<String> seen=new HashSet<>();
        long total=0;int count=0;
        try{
            {
                try(ZipInputStream zip=new ZipInputStream(input)){
                    ZipEntry entry;byte[] buffer=new byte[8192];
                    while((entry=zip.getNextEntry())!=null){
                        String path=entry.getName();
                        if(++count>6001||!seen.add(path.toLowerCase(Locale.ROOT)))throw new IOException("重复条目或数量超限");
                        if(entry.isDirectory())throw new IOException("不支持目录条目");
                        boolean meta=path.equals("theme.json");
                        if(!meta&&!path.matches("(icons|custom)/[A-Za-z0-9_.#$-]+[.][pP][nN][gG]"))throw new IOException("无效备份条目");
                        if(path.length()>210||(!meta&&!MaterialStore.validName(path.substring(path.lastIndexOf('/')+1))))throw new IOException("无效素材文件名");
                        if(path.startsWith("custom/")&&!path.matches("custom/[a-f0-9]{64}[.]png"))throw new IOException("无效自定义素材");
                        File target=meta?new File(stage,"theme.json"):new File(stage,path);
                        long size=0;int n;
                        try(OutputStream out=new FileOutputStream(target)){
                            while((n=zip.read(buffer))!=-1){size+=n;total+=n;if(size>8L*1024*1024||total>128L*1024*1024)throw new IOException("备份大小超限");out.write(buffer,0,n);}
                        }
                        if(meta)metadata=new JSONObject(new String(java.nio.file.Files.readAllBytes(target.toPath()),java.nio.charset.StandardCharsets.UTF_8));
                        else ThemeStore.checkImage(target);
                    }
                }
            }
            if(metadata==null||metadata.getInt("format")!=1||!seen.contains("icons/icon_pattern.png")||!seen.contains("icons/icon_mask.png"))throw new IOException("不完整或不支持的备份");
            String name=metadata.getString("name").trim();if(name.isEmpty()||name.length()>100)throw new IOException("无效主题名称");
            JSONObject settings=metadata.getJSONObject("settings");
            SharedPreferences.Editor editor=context.getSharedPreferences("icon_config_"+id,0).edit();
            Iterator<String> keys=settings.keys();
            while(keys.hasNext()){
                String key=keys.next();Object value=settings.get(key);
                if(key.equals("default_scale")||key.endsWith("}_scale")){
                    if(!(value instanceof Number))throw new IOException("无效缩放配置");
                    float scale=((Number)value).floatValue();if(!Float.isFinite(scale)||scale<0.1f||scale>2f)throw new IOException("缩放超限");editor.putFloat(key,scale);
                }else if(key.endsWith("}_mode")||key.matches(".*}_(x|y|rotation|opacity)")||key.matches("render_(size|x|y|rotation|opacity|adaptive)")){
                    if(!(value instanceof Number))throw new IOException("无效数值配置");
                    double number=((Number)value).doubleValue();
                    if(!Double.isFinite(number)||number!=Math.rint(number)||number<Integer.MIN_VALUE||number>Integer.MAX_VALUE)throw new IOException("无效整数配置");
                    int v=(int)number;
                    if(key.endsWith("}_mode")&&(v<0||v>4))throw new IOException("无效模式");
                    if((key.endsWith("_x")||key.endsWith("_y"))&&(v< -50||v>50))throw new IOException("偏移超限");
                    if(key.endsWith("_rotation")&&(v< -180||v>180))throw new IOException("旋转超限");
                    if(key.endsWith("_opacity")&&(v<0||v>100))throw new IOException("透明度超限");
                    if(key.equals("render_adaptive")&&(v<0||v>2))throw new IOException("无效图层模式");
                    if(key.equals("render_size")){boolean supported=false;for(int s:CompositionSettings.SIZES)if(s==v)supported=true;if(!supported)throw new IOException("无效分辨率");}
                    editor.putInt(key,v);
                }else if(key.matches("render_(pattern|mask|border)")){
                    if(!(value instanceof Boolean))throw new IOException("无效图层配置");editor.putBoolean(key,(Boolean)value);
                }else if(key.endsWith("}_icon")||key.startsWith("alias_")){
                    if(!(value instanceof String)||!MaterialStore.validName((String)value))throw new IOException("无效匹配配置");editor.putString(key,(String)value);
                }
            }
            new File(stage,"theme.json").delete();
            if(!stage.renameTo(dest)||!editor.commit())throw new IOException("恢复失败");
            if(!context.getSharedPreferences("user_themes",0).edit().putString("name_"+id,name).putString("active",id).commit())throw new IOException("保存主题失败");
            done=true;
            return new ThemeStore.Theme(id,name,dest);
        }finally{
            ThemeStore.deleteTree(stage);
            if(!done){registry.edit().remove("name_"+id).putString("active",previousActive).commit();ThemeStore.deleteTree(dest);context.deleteSharedPreferences("icon_config_"+id);}
        }
    }
}
