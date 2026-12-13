package com.aston.alitheme;
import android.content.Context;
import android.graphics.Bitmap;
import android.util.Xml;
import android.util.Log;
import org.xmlpull.v1.XmlSerializer;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

public class IconPackBuilder {
    private final Context context;
    public IconPackBuilder(Context context){this.context=context.getApplicationContext();}
    public IconPackData build(String packageName,String displayName,int versionCode,String versionName){
        ThemeStore.Theme theme=new ThemeStore(context).active();
        if(theme==null)throw new IllegalStateException("请先导入并选择主题");
        IconGenerator generator=new IconGenerator(context,theme);
        IconConfig config=new IconConfig(context,theme);
        IconPackData pack=new IconPackData(packageName,theme.name,versionCode,versionName);
        int index=1;
        try{
            Bitmap pattern=new ThemeResources(theme).getPattern();
            if(pattern==null)throw new IllegalStateException("缺少主题底板");
            try{
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                if(!pattern.compress(Bitmap.CompressFormat.PNG,100,bytes))throw new IllegalStateException("封面编码失败");
                pack.coverName="pack_cover";pack.addDrawable(pack.coverName,bytes.toByteArray());
            }finally{pattern.recycle();}
            for(AppScanner.AppEntry app:new AppScanner(context).scan()){
                if(packageName.equals(app.packageName))continue;
                pack.scannedComponents.add(app.getComponent());
                if(config.getMode(app)==IconConfig.ORIGINAL)continue;
                Bitmap bitmap=null,normalized=null;
                try{
                    bitmap=generator.generate(app);
                    if(bitmap==null)throw new IllegalStateException("无法生成："+app.name);
                    normalized=(bitmap.getWidth()==192&&bitmap.getHeight()==192)?bitmap:fit(bitmap);
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                    if(!normalized.compress(Bitmap.CompressFormat.PNG,100,bytes))throw new IllegalStateException("PNG 编码失败");
                    String resource=String.format(Locale.ROOT,"ic_%05d",index++);
                    pack.addDrawable(resource,bytes.toByteArray());pack.addMapping(app.getComponent(),resource);
                    Log.i("IconPackBuild",app.name+" | "+resource+" | "+generator.getSourceName(app));
                }finally{if(normalized!=null&&normalized!=bitmap)normalized.recycle();if(bitmap!=null)bitmap.recycle();}
            }
        }finally{generator.release();}
        // No iconback or scale in the generated pack: preserve native folders.
        pack.backgroundName=null;
        if(pack.mappings.isEmpty())throw new IllegalStateException("没有可生成的应用映射");
        return pack;
    }
    private Bitmap fit(Bitmap src){
        Bitmap out=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888);
        float scale=Math.min(192f/src.getWidth(),192f/src.getHeight());float w=src.getWidth()*scale,h=src.getHeight()*scale;
        new android.graphics.Canvas(out).drawBitmap(src,null,new android.graphics.RectF((192-w)/2,(192-h)/2,(192+w)/2,(192+h)/2),new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));return out;
    }
    public String buildAppFilter(IconPackData pack)throws IOException{return xml(pack,true);}
    public String buildDrawableXml(IconPackData pack)throws IOException{return xml(pack,false);}
    private String xml(IconPackData pack,boolean mapping)throws IOException{
        StringWriter writer=new StringWriter();XmlSerializer xml=Xml.newSerializer();xml.setOutput(writer);xml.startDocument("UTF-8",true);xml.startTag(null,"resources");
        if(mapping)for(Map.Entry<String,String> e:pack.mappings.entrySet()){xml.startTag(null,"item");xml.attribute(null,"component",e.getKey());xml.attribute(null,"drawable",e.getValue());xml.endTag(null,"item");}
        else for(String name:pack.drawables.keySet()){if(name.equals(pack.coverName))continue;xml.startTag(null,"item");xml.attribute(null,"drawable",name);xml.endTag(null,"item");}
        xml.endTag(null,"resources");xml.endDocument();return writer.toString();
    }
    public void export(IconPackData pack,File outputDir)throws IOException{
        for(Map.Entry<String,byte[]> e:pack.drawables.entrySet())write(new File(outputDir,"res/drawable-nodpi/"+e.getKey()+".png"),e.getValue());
        byte[] filter=buildAppFilter(pack).getBytes(StandardCharsets.UTF_8),drawable=buildDrawableXml(pack).getBytes(StandardCharsets.UTF_8);
        write(new File(outputDir,"res/xml/appfilter.xml"),filter);write(new File(outputDir,"assets/appfilter.xml"),filter);write(new File(outputDir,"res/xml/drawable.xml"),drawable);write(new File(outputDir,"assets/drawable.xml"),drawable);
    }
    private void write(File file,byte[] data)throws IOException{File parent=file.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create directory");try(OutputStream out=new FileOutputStream(file)){out.write(data);}}
}
