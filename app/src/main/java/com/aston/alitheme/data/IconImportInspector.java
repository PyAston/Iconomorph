package com.aston.alitheme.data;


import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class IconImportInspector
{
    static final long LIMIT=128L*1024*1024;
    public static final class Result implements Closeable
    {
        public final File archive;
        public final String name;
        public final boolean portable,mtz;
        public final Set<String> names;
        Result(File archive,String name,boolean portable,boolean mtz,Set<String> names){this.archive=archive;this.name=name;this.portable=portable;this.mtz=mtz;this.names=names;}
        public boolean pattern(){return names.contains("icon_pattern.png");}
        public boolean mask(){return names.contains("icon_mask.png");}
        public String summary(){return (portable?"Iconomorph 图标备份":mtz?"MTZ 图标资源":"普通图标 ZIP")+"\nPNG 数量："+names.size()+"\nPattern："+(pattern()?"存在":"缺失")+"\nMask："+(mask()?"存在":"缺失")+"\n通讯录封面："+(names.contains(ThemeResources.CONTACTS_COVER)?"存在":"缺失");}
        public void close(){archive.delete();}
    }
    public static Result inspect(Context context,Uri uri)throws IOException
    {
        String name="导入图标";
        try(android.database.Cursor cursor=context.getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()&&cursor.getString(0)!=null)name=cursor.getString(0);
        }
        name=name.replaceFirst("(?i)[.](zip|mtz)$","");
        if(name.length()>100)name=name.substring(0,100);
        File outer=File.createTempFile("import-source-",".zip",context.getCacheDir()),nested=null;
        boolean keep=false;
        try{
            try(InputStream in=context.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(outer)){
                if(in==null)throw new IOException("无法读取文件");copy(in,out,LIMIT);
            }
            boolean mtz=false;
            try(ZipFile zip=new ZipFile(outer)){
                ZipEntry icons=zip.getEntry("icons");
                if(icons!=null&&!icons.isDirectory()){
                    nested=File.createTempFile("import-icons-",".zip",context.getCacheDir());
                    try(InputStream in=zip.getInputStream(icons);OutputStream out=new FileOutputStream(nested)){copy(in,out,LIMIT);}
                    mtz=true;
                }
            }
            File source=mtz?nested:outer;
            Set<String> names=new HashSet<>();
            boolean portable=false;long total=0;int entries=0;
            try(ZipInputStream zip=new ZipInputStream(new FileInputStream(source))){
                ZipEntry entry;byte[] buffer=new byte[8192];
                while((entry=zip.getNextEntry())!=null){
                    if(++entries>6001)throw new IOException("归档条目过多");
                    String path=entry.getName().replace('\\','/');
                    if(entries==1&&path.equals("theme.json")&&!entry.isDirectory())portable=true;
                    String base=path.substring(path.lastIndexOf('/')+1);
                    boolean png=!entry.isDirectory()&&base.toLowerCase(Locale.ROOT).endsWith(".png")&&!base.startsWith(".")&&!path.startsWith("__MACOSX/")&&(!portable||path.startsWith("icons/"));
                    if(png){
                        if(!MaterialStore.validName(base))throw new IOException("无效素材名："+base);
                        if(!names.add(base.toLowerCase(Locale.ROOT)))throw new IOException("重复素材："+base);
                        if(names.size()>3000)throw new IOException("素材数量超限");
                    }
                    long size=0;int n;
                    while((n=zip.read(buffer))!=-1){size+=n;total+=n;if(size>8L*1024*1024||total>LIMIT)throw new IOException("解压大小超限");}
                }
            }
            if(names.isEmpty())throw new IOException("未找到 PNG 图标素材");
            if(mtz)outer.delete();
            keep=true;return new Result(source,name,portable,mtz,names);
        }finally{if(!keep){outer.delete();if(nested!=null)nested.delete();}}
    }
    private static void copy(InputStream in,OutputStream out,long max)throws IOException
    {
        byte[] buffer=new byte[8192];long total=0;int n;
        while((n=in.read(buffer))!=-1){total+=n;if(total>max)throw new IOException("归档大小超限");out.write(buffer,0,n);}
    }
}
