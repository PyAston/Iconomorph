package com.aston.alitheme.data;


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
        recoverInterruptedSync();
    }
    private static final Object SYNC_LOCK=new Object();
    private void recoverInterruptedSync()
    {
        synchronized(SYNC_LOCK){
            File[] dirs=root.listFiles();
            if(dirs==null)return;
            for(File dir:dirs){
                if(!dir.isDirectory()||!dir.getName().matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")||prefs.getString("name_"+dir.getName(),null)==null)continue;
                File previous=new File(dir,"icons-before-sync"),current=new File(dir,"icons");
                if(!previous.isDirectory())continue;
                if(!current.exists()){
                    if(!previous.renameTo(current))android.util.Log.e("Iconomorph","Unable to restore interrupted icon sync: "+dir.getName());
                }else if(current.isDirectory()){
                    // The incoming directory has already been published. Invalidate any old build baseline.
                    context.getSharedPreferences("pack_"+dir.getName(),0).edit().remove("input_state").apply();
                    try{deleteTree(previous);}catch(IOException e){android.util.Log.w("Iconomorph","Unable to clean previous icon directory",e);}
                }
            }
        }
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
            if (!dir.isDirectory() || !dir.getName().matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}") || !new File(dir,"icons").isDirectory()) continue;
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
    /** Prefer the selected resource when older versions have created duplicate names. */
    private Theme findByName(String name)
    {
        Theme active=active();
        if(active!=null&&active.name.equalsIgnoreCase(name.trim()))return active;
        List<Theme> candidates=list();
        candidates.sort(Comparator.comparing(t->t.id));
        for(Theme theme:candidates)if(theme.name.equalsIgnoreCase(name.trim()))return theme;
        return null;
    }

    private static boolean sameFile(File a,File b)throws IOException
    {
        if(!a.isFile()||!b.isFile()||a.length()!=b.length())return false;
        try(InputStream left=new BufferedInputStream(new FileInputStream(a));InputStream right=new BufferedInputStream(new FileInputStream(b))){
            byte[] x=new byte[8192],y=new byte[8192];
            int n;
            while((n=left.read(x))!=-1){
                int offset=0;
                while(offset<n){int read=right.read(y,offset,n-offset);if(read<0)return false;offset+=read;}
                for(int i=0;i<n;i++)if(x[i]!=y[i])return false;
            }
            return right.read()==-1;
        }
    }

    /** Replace only the validated source PNG directory; custom images and configuration stay in place. */
    private Theme synchronizeIcons(Theme existing,File incoming)throws IOException
    {
        synchronized(SYNC_LOCK){return synchronizeIconsLocked(existing,incoming);}
    }
    private Theme synchronizeIconsLocked(Theme existing,File incoming)throws IOException
    {
        File current=existing.icons(),previous=new File(existing.directory,"icons-before-sync");
        if(previous.exists())throw new IOException("存在未完成的素材同步，请保留数据并检查目录");
        File[] oldFiles=current.listFiles(),newFiles=incoming.listFiles();
        if(oldFiles==null||newFiles==null)throw new IOException("无法读取素材目录");
        Map<String,File> old=new HashMap<>();
        for(File file:oldFiles)if(file.isFile())old.put(file.getName().toLowerCase(Locale.ROOT),file);
        boolean changed=oldFiles.length!=newFiles.length;
        for(File file:newFiles){
            File prior=old.get(file.getName().toLowerCase(Locale.ROOT));
            if(prior!=null&&sameFile(prior,file)){
                file.setLastModified(prior.lastModified());
                if(!prior.getName().equals(file.getName()))changed=true;
            }else changed=true;
        }
        if(!changed)return existing;
        if(!current.renameTo(previous))throw new IOException("无法暂存原素材");
        if(!incoming.renameTo(current)){
            if(!previous.renameTo(current))throw new IOException("同步失败，原素材保留于 icons-before-sync");
            throw new IOException("素材同步失败，已恢复原目录");
        }
        // The new source is committed. Keep the existing UUID, custom directory, and pack version.
        // Invalidate the APK baseline even when modified files have identical size/timestamps.
        context.getSharedPreferences("pack_"+existing.id,0).edit().remove("input_state").apply();
        try{deleteTree(previous);}catch(IOException e){android.util.Log.w("Iconomorph","Old source cleanup failed",e);}
        return existing;
    }

    public Theme importZip(Uri uri,String name)throws IOException {
        try(InputStream input=context.getContentResolver().openInputStream(uri)){if(input==null)throw new IOException("无法读取 ZIP");return importZip(input,name,false);}
    }
    public Theme importZip(InputStream input,String name,boolean defaults)throws IOException {
        if (name == null || name.trim().isEmpty() || name.trim().length()>100) throw new IOException("请输入主题名称");
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("无法创建主题目录");
        Theme existing=findByName(name);
        String id = UUID.randomUUID().toString();
        File staging = new File(root,"tmp-"+id), icons = new File(staging,"icons"), dest = new File(root,id);
        boolean published=false;
        if (!icons.mkdirs()) throw new IOException("无法创建导入目录");
        long total=0; int entries=0, count=0;
        Set<String> names = new HashSet<>();
        try {
            {
                try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
                    ZipEntry entry;
                    byte[] buffer = new byte[8192];
                    while ((entry=zip.getNextEntry())!=null) {
                        if (++entries>6000) throw new IOException("ZIP 文件条目过多");
                        String path=entry.getName().replace('\\','/');
                        String base=path.substring(path.lastIndexOf('/')+1);
                        boolean png=!entry.isDirectory() && base.toLowerCase(Locale.ROOT).endsWith(".png") && !path.startsWith("__MACOSX/") && !base.startsWith(".");
                        File target=null;
                        if (png) {
                            if (!base.matches("[A-Za-z0-9_.#\\-$]+\\.[pP][nN][gG]") || base.length()>200) throw new IOException("不支持的素材文件名："+base);
                            if (!names.add(base.toLowerCase(Locale.ROOT))) throw new IOException("重复素材："+base+"。请只压缩一层图标目录");
                            target=new File(icons,base);
                        }
                        long size=0; int n;
                        try (OutputStream out = target==null ? null : new FileOutputStream(target)) {
                            while ((n=zip.read(buffer))!=-1) {
                                size+=n; total+=n;
                                if (size>MAX_FILE || total>MAX_TOTAL) throw new IOException("ZIP 解压大小超限");
                                if (out!=null) out.write(buffer,0,n);
                            }
                        }
                        if (target!=null) {
                            checkImage(target); count++;
                            if (count>3000) throw new IOException("PNG 数量超限");
                        }
                        zip.closeEntry();
                    }
                }
            }
            if (count==0) throw new IOException("ZIP 中没有 PNG 素材");
            if (!names.contains("icon_pattern.png") || !names.contains("icon_mask.png")){
                if(!defaults)throw new IOException("缺少 icon_pattern.png 或 icon_mask.png");
                if(count+(names.contains("icon_pattern.png")?0:1)+(names.contains("icon_mask.png")?0:1)>3000)throw new IOException("素材数量超限");
                if(!names.contains("icon_pattern.png"))writeDefaultLayer(new File(icons,"icon_pattern.png"),0xffdce3ed);
                if(!names.contains("icon_mask.png"))writeDefaultLayer(new File(icons,"icon_mask.png"),0xffffffff);
            }
            if(existing!=null){Theme updated=synchronizeIcons(existing,icons);select(updated);return updated;}
            if (!staging.renameTo(dest)) throw new IOException("主题保存失败");
            publish(id,name.trim());published=true;
            return new Theme(id,name.trim(),dest);
        } finally { deleteTree(staging);if(!published)deleteTree(dest); }
    }
    private void publish(String id,String name)throws IOException
    {
        String previous=prefs.getString("active","");
        if(!prefs.edit().putString("name_"+id,name).putString("active",id).commit()){
            prefs.edit().remove("name_"+id).putString("active",previous).commit();
            throw new IOException("图标资源配置保存失败");
        }
    }
    private static void writeDefaultLayer(File file,int color)throws IOException
    {
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(192,192,android.graphics.Bitmap.Config.ARGB_8888);
        try{
            android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);paint.setColor(color);
            new android.graphics.Canvas(bitmap).drawRoundRect(0,0,192,192,42,42,paint);
            try(OutputStream out=new FileOutputStream(file)){if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))throw new IOException("默认图层编码失败");}
        }finally{bitmap.recycle();}
    }
    public static final class BatchImportResult {
        public int imported,updated,failed;
    }

    private static final class FolderEntry {
        final String id,name;
        FolderEntry(String id,String name){this.id=id;this.name=name;}
    }

    public BatchImportResult importFolders(Uri tree,java.util.function.Consumer<String> log)throws IOException {
        String parent=android.provider.DocumentsContract.getTreeDocumentId(tree);
        Uri children=android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);
        String[] columns={"document_id","_display_name","mime_type"};
        List<FolderEntry> folders=new ArrayList<>();
        int entries=0;
        boolean hasDirectPng=false;
        try(android.database.Cursor cursor=context.getContentResolver().query(children,columns,null,null,null)){
            if(cursor==null)throw new IOException("无法读取父目录");
            while(cursor.moveToNext()){
                if(++entries>6000)throw new IOException("父目录条目过多");
                String name=cursor.getString(1);
                if(name==null||name.startsWith(".")||name.equals("__MACOSX"))continue;
                if("vnd.android.document/directory".equals(cursor.getString(2)))folders.add(new FolderEntry(cursor.getString(0),name));
                else if(name.toLowerCase(Locale.ROOT).endsWith(".png"))hasDirectPng=true;
                if(folders.size()>200)throw new IOException("一次最多导入200个主题目录");
            }
        }
        if(hasDirectPng&&folders.isEmpty()){
            Uri document=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,parent);
            String name=null;
            try(android.database.Cursor cursor=context.getContentResolver().query(document,new String[]{"_display_name"},null,null,null)){
                if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);
            }
            if(name==null||name.trim().isEmpty())throw new IOException("无法读取所选文件夹名称");
            folders.add(new FolderEntry(parent,name));
        }
        if(folders.isEmpty())throw new IOException("所选目录没有 PNG 或直接子文件夹");
        if(hasDirectPng&&!(folders.size()==1&&folders.get(0).id.equals(parent))&&log!=null)log.accept("父目录中的散落 PNG 已忽略，仅导入直接子文件夹");
        folders.sort(Comparator.comparing(e->e.name,String.CASE_INSENSITIVE_ORDER));
        Set<String> processed=new HashSet<>();
        Theme first=null;
        BatchImportResult result=new BatchImportResult();
        for(FolderEntry folder:folders){
            if(!processed.add(folder.name.trim().toLowerCase(Locale.ROOT))){
                result.failed++;if(log!=null)log.accept("来源中有重复目录名称："+folder.name);continue;
            }
            try{
                Theme existing=findByName(folder.name);
                Theme imported=importFolderEntry(tree,folder,existing);
                if(first==null)first=imported;
                if(existing==null)result.imported++;else result.updated++;
                if(log!=null)log.accept((existing==null?"导入成功：":"同步成功：")+folder.name);
            }catch(IOException|RuntimeException e){
                result.failed++;
                if(log!=null)log.accept("导入失败："+folder.name+"；"+e.getMessage());
            }
        }
        if(first!=null)select(first);
        return result;
    }

    private Theme importFolderEntry(Uri tree,FolderEntry folder,Theme existing)throws IOException {
        String name=folder.name;
        if(name.trim().isEmpty()||name.length()>100)throw new IOException("主题名称为空或超过100字符");
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("无法创建主题目录");
        String id=UUID.randomUUID().toString();
        File staging=new File(root,"tmp-"+id),icons=new File(staging,"icons"),dest=new File(root,id);
        if(!icons.mkdirs())throw new IOException("无法创建导入目录");
        boolean success=false;
        try{
            Set<String> names=new HashSet<>();
            copyDirectIcons(tree,folder.id,icons,names);
            if(!names.contains("icon_pattern.png")||!names.contains("icon_mask.png"))throw new IOException("缺少 icon_pattern.png 或 icon_mask.png");
            if(existing!=null)return synchronizeIcons(existing,icons);
            if(!staging.renameTo(dest))throw new IOException("主题保存失败");
            if(!prefs.edit().putString("name_"+id,name).commit())throw new IOException("主题配置保存失败");
            success=true;
            return new Theme(id,name,dest);
        }finally{
            deleteTree(staging);
            if(!success){deleteTree(dest);prefs.edit().remove("name_"+id).apply();}
        }
    }

    private void copyDirectIcons(Uri tree,String parent,File icons,Set<String> names)throws IOException {
        Uri children=android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);
        String[] columns={"document_id","_display_name","mime_type"};
        long total=0;int entries=0;
        try(android.database.Cursor cursor=context.getContentResolver().query(children,columns,null,null,null)){
            if(cursor==null)throw new IOException("无法读取主题文件夹");
            while(cursor.moveToNext()){
                if(++entries>6000)throw new IOException("文件条目过多");
                String id=cursor.getString(0),name=cursor.getString(1),mime=cursor.getString(2);
                if(name==null||name.startsWith("."))continue;
                if("vnd.android.document/directory".equals(mime))throw new IOException("主题文件夹不能包含下一级目录："+name);
                if(!name.toLowerCase(Locale.ROOT).endsWith(".png"))continue;
                if(!MaterialStore.validName(name))throw new IOException("不支持的文件名："+name);
                if(!names.add(name.toLowerCase(Locale.ROOT))||names.size()>3000)throw new IOException("重复素材或数量超限："+name);
                Uri source=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,id);
                File dest=new File(icons,name);
                try(InputStream in=context.getContentResolver().openInputStream(source);OutputStream out=new FileOutputStream(dest)){
                    if(in==null)throw new IOException("无法读取素材："+name);
                    byte[] buffer=new byte[8192];int n;long size=0;
                    while((n=in.read(buffer))!=-1){
                        size+=n;total+=n;
                        if(size>MAX_FILE||total>MAX_TOTAL)throw new IOException("素材大小超限");
                        out.write(buffer,0,n);
                    }
                }
                checkImage(dest);
            }
        }
    }

    public Theme createTemplate(String name)throws IOException {
        if(name==null||name.trim().isEmpty()||name.trim().length()>100)throw new IOException("请输入有效图标名称");
        name=name.trim();boolean published=false;
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("无法创建主题目录");
        String id=UUID.randomUUID().toString();
        File staging=new File(root,"tmp-"+id),icons=new File(staging,"icons"),dest=new File(root,id);
        if(!icons.mkdirs())throw new IOException("无法创建模板");
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(192,192,android.graphics.Bitmap.Config.ARGB_8888);
        try{
            android.graphics.Canvas canvas=new android.graphics.Canvas(bitmap);
            android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            paint.setColor(0xffdce3ed);canvas.drawRoundRect(0,0,192,192,42,42,paint);
            try(OutputStream out=new FileOutputStream(new File(icons,"icon_pattern.png"))){if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG 编码失败");}
            bitmap.eraseColor(0);paint.setColor(0xffffffff);canvas.drawRoundRect(0,0,192,192,42,42,paint);
            try(OutputStream out=new FileOutputStream(new File(icons,"icon_mask.png"))){if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG 编码失败");}
            if(!staging.renameTo(dest))throw new IOException("保存模板失败");
            publish(id,name);published=true;
            return new Theme(id,name,dest);
        }finally{bitmap.recycle();deleteTree(staging);if(!published)deleteTree(dest);}
    }
    public void rename(Theme theme,String name)throws IOException {
        if(name==null||name.trim().isEmpty()||name.trim().length()>100)throw new IOException("请输入有效主题名称");
        String previous=prefs.getString("name_"+theme.id,theme.name);
        if(!prefs.edit().putString("name_"+theme.id,name.trim()).commit()){prefs.edit().putString("name_"+theme.id,previous).commit();throw new IOException("重命名保存失败");}
    }

    public Theme duplicate(Theme theme,String name)throws IOException {
        if(name==null||name.trim().isEmpty()||name.trim().length()>100)throw new IOException("请输入有效主题名称");
        String id=UUID.randomUUID().toString();
        File staging=new File(root,"tmp-"+id),dest=new File(root,id);
        try{
            copyLocal(theme.directory,staging);
            if(!staging.renameTo(dest))throw new IOException("复制主题失败");
            SharedPreferences.Editor editor=context.getSharedPreferences("icon_config_"+id,Context.MODE_PRIVATE).edit();
            for(Map.Entry<String,?> entry:context.getSharedPreferences("icon_config_"+theme.id,Context.MODE_PRIVATE).getAll().entrySet()){
                Object value=entry.getValue();String key=entry.getKey();
                if(value instanceof String)editor.putString(key,(String)value);
                else if(value instanceof Integer)editor.putInt(key,(Integer)value);
                else if(value instanceof Float)editor.putFloat(key,(Float)value);
                else if(value instanceof Boolean)editor.putBoolean(key,(Boolean)value);
                else if(value instanceof Long)editor.putLong(key,(Long)value);
            }
            if(!editor.commit())throw new IOException("复制配置失败");
            publish(id,name.trim());
            return new Theme(id,name.trim(),dest);
        }finally{deleteTree(staging);if(!prefs.contains("name_"+id)){deleteTree(dest);context.deleteSharedPreferences("icon_config_"+id);}}
    }
    private void copyLocal(File source,File dest)throws IOException {
        if(java.nio.file.Files.isSymbolicLink(source.toPath()))throw new IOException("不支持符号链接");
        if(source.isDirectory()){
            if(!dest.mkdirs())throw new IOException("无法创建目录");
            File[] children=source.listFiles();if(children==null)throw new IOException("无法读取目录");
            for(File child:children)copyLocal(child,new File(dest,child.getName()));
        }else java.nio.file.Files.copy(source.toPath(),dest.toPath());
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
        File trash=new File(root,"deleted-"+theme.id);
        if(trash.exists())throw new IOException("存在未清理的删除目录");
        if(!theme.directory.renameTo(trash))throw new IOException("无法移动图标资源到删除暂存区");
        String previous=prefs.getString("active","");SharedPreferences.Editor editor=prefs.edit().remove("name_"+theme.id);
        if(theme.id.equals(previous))editor.remove("active");
        if(!editor.commit()){
            trash.renameTo(theme.directory);prefs.edit().putString("name_"+theme.id,theme.name).putString("active",previous).commit();throw new IOException("删除配置失败");
        }
        try{deleteTree(trash);}catch(IOException e){android.util.Log.w("Iconomorph","Deleted source cleanup failed",e);}
        context.deleteSharedPreferences("icon_config_"+theme.id);
        try{deleteTree(new File(new File(context.getFilesDir(),"GeneratedPacks"),theme.id));}catch(IOException e){android.util.Log.w("Iconomorph","Deleted APK cleanup failed",e);}
        context.deleteSharedPreferences("pack_"+theme.id);
        try{deleteTree(new File(new File(context.getCacheDir(),"RenderedIcons"),theme.id));}catch(IOException e){android.util.Log.w("Iconomorph","Deleted render cleanup failed",e);}
    }
    public static void deleteTree(File file) throws IOException {
        if (java.nio.file.Files.isSymbolicLink(file.toPath())) { java.nio.file.Files.deleteIfExists(file.toPath()); return; }
        if (!file.exists()) return;
        if (file.isDirectory()) { File[] children=file.listFiles(); if(children==null) throw new IOException("无法读取目录"); for(File child:children) deleteTree(child); }
        if (!file.delete()) throw new IOException("无法删除："+file.getName());
    }
}
