package com.aston.alitheme;
import android.content.Context;
import android.graphics.Bitmap;

public class IconGenerator {
    private static final int ICON_SIZE=192;
    private final ThemeResources theme;
    private final IconMatcher matcher;
    private final IconExtractor extractor;
    private final IconRenderer renderer;
    private final IconConfig config;
    public IconGenerator(Context context){this(context,new ThemeStore(context).active());}
    public IconGenerator(Context context,ThemeStore.Theme selected){
        theme=new ThemeResources(selected);matcher=new IconMatcher(theme);extractor=new IconExtractor(context);renderer=new IconRenderer(theme);config=new IconConfig(context,selected);
    }
    public Bitmap generate(AppScanner.AppEntry app){return preview(app,config.getMode(app),config.getThemeIcon(app),config.getScale(app));}
    public Bitmap preview(AppScanner.AppEntry app,int mode,String name,float scale){
        if(mode==IconConfig.ORIGINAL)return extractor.extract(app,ICON_SIZE);
        if(mode==IconConfig.CUSTOM){Bitmap b=ThemeResources.decode(config.customFile(app));if(b==null)throw new IllegalStateException("自定义图片不存在");return b;}
        if(mode==IconConfig.THEME){Bitmap b=theme.getBitmap(name);if(b==null)throw new IllegalStateException("指定主题素材不存在");return b;}
        if(mode==IconConfig.AUTO){String match=matcher.match(app);if(match!=null){Bitmap b=theme.getBitmap(match);if(b!=null)return b;}}
        Bitmap original=extractor.extract(app,ICON_SIZE);if(original==null)return null;
        try{renderer.setScale(scale);return renderer.render(original);}finally{original.recycle();}
    }
    public boolean isMatched(AppScanner.AppEntry a){int mode=config.getMode(a);return mode==IconConfig.THEME||(mode==IconConfig.AUTO&&matcher.hasMatch(a));}
    public String getSourceName(AppScanner.AppEntry a){switch(config.getMode(a)){case IconConfig.ORIGINAL:return "原生图标（不加入映射）";case IconConfig.CUSTOM:return "自定义 PNG";case IconConfig.THEME:return config.getThemeIcon(a);case IconConfig.GENERATED:return "强制合成";default:String n=matcher.match(a);return n==null?"自动合成":n;}}
    public void setScale(float scale){renderer.setScale(scale);}
    public void release(){renderer.release();}
}
