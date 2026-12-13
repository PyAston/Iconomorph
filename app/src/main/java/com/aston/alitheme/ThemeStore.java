package com.aston.alitheme;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** User-owned theme sources, separate from disposable build data. */
public final class ThemeStore {
    private static final long MAX_TOTAL = 128L * 1024 * 1024;
    private static final int MAX_FILE = 8 * 1024 * 1024;
    private final File root;
    private final SharedPreferences prefs;
    private final Context context;
    public ThemeStore(Context context) {
        this.context = context.getApplicationContext();
        root = new File(context.getFilesDir(), "UserThemes");
        prefs = context.getSharedPreferences("user_themes", Context.MODE_PRIVATE);
    }
    public static final class Theme {
        public final String id, name;
        public final File directory;
        Theme(String id, String name, File directory) { this.id=id; this.name=name; this.directory=directory; }
        public File icons() { return new File(directory, "icons"); }
        public File custom() { return new File(directory, "custom"); }
    }
    public List<Theme> list() {
        List<Theme> result = new ArrayList<>();
        File[] dirs = root.listFiles();
        if (dirs != null) for (File dir : dirs) {
            if (!dir.isDirectory() || !dir.getName().matches("[a-f0-9-]{36}") || !new File(dir,"icons").isDirectory()) continue;
            String name = prefs.getString("name_" + dir.getName(), null);
            if (name != null) result.add(new Theme(dir.getName(),name,dir));
        }
        result.sort((a,b)->a.name.compareToIgnoreCase(b.name));
        return result;
    }
    public Theme active() {
        String id = prefs.getString("active", "");
        for (Theme theme : list()) if (theme.id.equals(id)) return theme;
        return null;
    }
    public void select(Theme theme) { prefs.edit().putString("active",theme.id).apply(); }
    public Theme importZip(Uri uri, String name) throws IOException {
        if (name == null || name.trim().isEmpty() || name.trim().length()>100) throw new IOException("请输入主题名称");
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("无法创建主题目录");
        String id = UUID.randomUUID().toString();
        File staging = new File(root,"tmp-"+id), icons = new File(staging,"icons");
        if (!icons.mkdirs()) throw new IOException("无法创建导入目录");
        long total=0; int entries=0, count=0;
        Set<String> names = new HashSet<>();
        try {
            try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("无法读取 ZIP");
                try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
                    ZipEntry entry;
                    byte[] buffer = new byte[8192];
                    while ((entry=zip.getNextEntry())!=null) {
                        if (++entries>6000) throw new IOException("ZIP 文件条目过多");
                        String path=entry.getName().replace('\\','/');
                        String base=path.substring(path.lastIndexOf('/')+1);
                        boolean png=!entry.isDirectory() && base.toLowerCase(Locale.ROOT).endsWith(".png") && !path.startsWith("__MACOSX/") && !base.startsWith(".");
                        File dest=null;
                        if (png) {
                            if (!base.matches("[A-Za-z0-9_.#\\-$]+\\.[pP][nN][gG]") || base.length()>200) throw new IOException("不支持的素材文件名："+base);
                            if (!names.add(base.toLowerCase(Locale.ROOT))) throw new IOException("重复素材："+base+"。请只压缩一层图标目录");
                            dest=new File(icons,base);
                        }
                        long size=0; int n;
                        try (OutputStream out = dest==null ? null : new FileOutputStream(dest)) {
                            while ((n=zip.read(buffer))!=-1) {
                                size+=n; total+=n;
                                if (size>MAX_FILE || total>MAX_TOTAL) throw new IOException("ZIP 解压大小超限");
                                if (out!=null) out.write(buffer,0,n);
                            }
                        }
                        if (dest!=null) {
                            checkImage(dest); count++;
                            if (count>3000) throw new IOException("PNG 数量超限");
                        }
                        zip.closeEntry();
                    }
                }
            }
            if (count==0) throw new IOException("ZIP 中没有 PNG 素材");
            if (!names.contains("icon_pattern.png") || !names.contains("icon_mask.png")) throw new IOException("缺少 icon_pattern.png 或 icon_mask.png，无法生成通用图标");
            File dest=new File(root,id);
            if (!staging.renameTo(dest)) throw new IOException("主题保存失败");
            prefs.edit().putString("name_"+id,name.trim()).putString("active",id).apply();
            return new Theme(id,name.trim(),dest);
        } finally { deleteTree(staging); }
    }
    static void checkImage(File file) throws IOException {
        BitmapFactory.Options opts=new BitmapFactory.Options(); opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
        if (!"image/png".equals(opts.outMimeType) || opts.outWidth<=0 || opts.outHeight<=0 || opts.outWidth>2048 || opts.outHeight>2048 || (long)opts.outWidth*opts.outHeight>4194304) throw new IOException("无效或过大的 PNG："+file.getName());
        opts=new BitmapFactory.Options(); // actual decode validation
        android.graphics.Bitmap bitmap=BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
        if(bitmap==null) throw new IOException("PNG 解码失败："+file.getName());
        bitmap.recycle();
    }
    public void remove(Theme theme) throws IOException {
        deleteTree(theme.directory);
        prefs.edit().remove("name_"+theme.id).apply();
        if (theme.id.equals(prefs.getString("active",""))) prefs.edit().remove("active").apply();
        context.deleteSharedPreferences("icon_config_"+theme.id);
    }
    static void deleteTree(File file) throws IOException {
        if (java.nio.file.Files.isSymbolicLink(file.toPath())) { java.nio.file.Files.deleteIfExists(file.toPath()); return; }
        if (!file.exists()) return;
        if (file.isDirectory()) { File[] children=file.listFiles(); if(children==null) throw new IOException("无法读取目录"); for(File child:children) deleteTree(child); }
        if (!file.delete()) throw new IOException("无法删除："+file.getName());
    }
}
