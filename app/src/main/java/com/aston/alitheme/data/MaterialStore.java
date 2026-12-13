package com.aston.alitheme.data;


import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;

public final class MaterialStore
{
    private final Context context;
    private final ThemeStore.Theme theme;
    public MaterialStore(Context context,ThemeStore.Theme theme)
    {
        this.context=context.getApplicationContext();
        this.theme=theme;
    }

    static boolean validName(String name)
    {
        return name!=null && name.length()<=200 && !name.startsWith(".")
                && name.matches("[A-Za-z0-9_.#$-]+[.][pP][nN][gG]");
    }

    public static boolean isLayer(String name)
    {
        return "icon_pattern.png".equalsIgnoreCase(name)||"icon_mask.png".equalsIgnoreCase(name)
                ||"icon_border.png".equalsIgnoreCase(name);
    }

    public static boolean required(String name)
    {
        return "icon_pattern.png".equalsIgnoreCase(name)||"icon_mask.png".equalsIgnoreCase(name);
    }

    private File find(String name)throws IOException
    {
        if(!validName(name))throw new IOException("无效素材名称（仅支持字母、数字、点、下划线、#、$、-）");
        File[] files=theme.icons().listFiles();
        if(files==null)throw new IOException("无法读取素材目录");
        for(File file:files)if(file.isFile()&&file.getName().equalsIgnoreCase(name))return file;
        return new File(theme.icons(),name);
    }

    public void put(Uri uri,String name,boolean replace)throws IOException
    {
        File target=find(name);
        if(target.exists()&&!replace)throw new IOException("素材已存在："+name);
        File[] files=theme.icons().listFiles();
        if(files==null)throw new IOException("无法读取素材目录");
        long total=0;int count=0;
        for(File file:files)if(file.isFile()&&!file.equals(target)){total+=file.length();count++;}
        if(count>=3000)throw new IOException("素材数量超限");
        File tmp=File.createTempFile("material-",".tmp",theme.icons());
        try{
            try(InputStream in=context.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){
                if(in==null)throw new IOException("无法读取图片");
                byte[] buffer=new byte[8192];long size=0;int n;
                while((n=in.read(buffer))!=-1){
                    size+=n;
                    if(size>8L*1024*1024||size+total>128L*1024*1024)throw new IOException("素材大小超限");
                    out.write(buffer,0,n);
                }
            }
            ThemeStore.checkImage(tmp);
            Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            invalidatePack();
        }finally{Files.deleteIfExists(tmp.toPath());}
    }

    public int references(String name)
    {
        int count=0;
        for(Map.Entry<String,?> entry:preferences().getAll().entrySet())
            if(isReference(entry.getKey(),entry.getValue(),name))count++;
        return count;
    }

    private void invalidatePack(){context.getSharedPreferences("pack_"+theme.id,0).edit().remove("input_state").apply();}
    private SharedPreferences preferences(){return context.getSharedPreferences("icon_config_"+theme.id,0);}
    private boolean isReference(String key,Object value,String name)
    {
        return (key.startsWith("alias_")||key.endsWith("}_icon"))&&value instanceof String&&name.equalsIgnoreCase((String)value);
    }

    public void rename(String oldName,String newName)throws IOException
    {
        if(isLayer(oldName)||isLayer(newName))throw new IOException("图层文件名固定");
        File oldFile=find(oldName),newFile=find(newName);
        if(!oldFile.isFile())throw new IOException("素材不存在");
        if(newFile.exists())throw new IOException("目标名称已存在");
        Files.move(oldFile.toPath(),newFile.toPath(),StandardCopyOption.ATOMIC_MOVE);
        SharedPreferences prefs=preferences();
        SharedPreferences.Editor editor=prefs.edit();
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet())
            if(isReference(entry.getKey(),entry.getValue(),oldName))editor.putString(entry.getKey(),newName);
        if(!editor.commit()){
            Files.move(newFile.toPath(),oldFile.toPath(),StandardCopyOption.ATOMIC_MOVE);
            throw new IOException("配置更新失败");
        }
        invalidatePack();
    }

    public void remove(String name)throws IOException
    {
        if(required(name))throw new IOException("必需图层不可删除，可替换");
        File file=find(name);
        if(!file.isFile())throw new IOException("素材不存在");
        File trash=File.createTempFile("removed-",".tmp",theme.icons());
        Files.move(file.toPath(),trash.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        SharedPreferences prefs=preferences();
        SharedPreferences.Editor editor=prefs.edit();
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
            String key=entry.getKey();
            if(!isReference(key,entry.getValue(),name))continue;
            editor.remove(key);
            if(key.endsWith("}_icon")){
                String mode=key.substring(0,key.length()-4)+"mode";
                if(prefs.getInt(mode,IconConfig.AUTO)==IconConfig.THEME)editor.remove(mode);
            }
        }
        if(!editor.commit()){
            Files.move(trash.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE);
            throw new IOException("素材配置保存失败");
        }
        invalidatePack();
        Files.deleteIfExists(trash.toPath());
    }
}
