package com.aston.alitheme.data;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.util.*;

public class ThemeResources {
    private final Map<String,File> files=new HashMap<>();
    public ThemeResources(ThemeStore.Theme theme) {
        File[] list=theme==null?null:theme.icons().listFiles();
        if(list!=null) for(File f:list) if(f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".png")) files.put(f.getName().toLowerCase(Locale.ROOT),f);
    }
    public File getFile(String name){return name==null?null:files.get(name.toLowerCase(Locale.ROOT));}
    public boolean contains(String name){return name!=null && files.containsKey(name.toLowerCase(Locale.ROOT));}
    public Bitmap getBitmap(String name){File f=name==null?null:files.get(name.toLowerCase(Locale.ROOT));return decode(f);}
    public Bitmap getThumbnail(String name,int size){
        File file=name==null?null:files.get(name.toLowerCase(Locale.ROOT));
        if(file==null||!file.isFile()||size<=0)return null;
        BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),options);
        options.inSampleSize=1;
        while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>size*2)options.inSampleSize*=2;
        options.inJustDecodeBounds=false;options.inScaled=false;
        return BitmapFactory.decodeFile(file.getAbsolutePath(),options);
    }
    public static Bitmap decode(File f){
        if(f==null || !f.isFile()) return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inPreferredConfig=Bitmap.Config.ARGB_8888;opts.inScaled=false;
        return BitmapFactory.decodeFile(f.getAbsolutePath(),opts);
    }
    public static final String CONTACTS_COVER="com.android.contacts.png";
    public String coverName(){return contains(CONTACTS_COVER)?CONTACTS_COVER:"icon_pattern.png";}
    public Bitmap getCover(){return getBitmap(coverName());}
    public Bitmap getPattern(){return getBitmap("icon_pattern.png");}
    public Bitmap getMask(){return getBitmap("icon_mask.png");}
    public Bitmap getBorder(){return getBitmap("icon_border.png");}
    public int getCount(){return files.size();}
    public List<String> getIconNames(){
        List<String> result=new ArrayList<>();
        for(Map.Entry<String,File> e:files.entrySet()){
            String n=e.getKey();
            if(n.startsWith("status_bar_") || n.equals("icon_pattern.png") || n.equals("icon_mask.png") || n.equals("icon_border.png") || n.equals("com.miui.home.clear_bg.png")) continue;
            result.add(e.getValue().getName());
        }
        result.sort(String.CASE_INSENSITIVE_ORDER);return result;
    }
}
