package com.aston.alitheme.data;


import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.JSONObject;

/** Full theme projects are independent of reusable icon sets. */
public final class CompleteThemeStore
{
    public static final class Project
    {
        public final String id,name,iconId,description,author,version;
        Project(String id,String name,String iconId,String description,String author,String version)
        {this.id=id;this.name=name;this.iconId=iconId;this.description=description;this.author=author;this.version=version;}
    }
    private final Context context;
    private final SharedPreferences prefs;
    public CompleteThemeStore(Context context)
    {
        this.context=context.getApplicationContext();
        prefs=context.getSharedPreferences("complete_themes",0);
    }
    public List<Project> list()
    {
        List<Project> projects=new ArrayList<>();
        for(String key:prefs.getAll().keySet()){
            if(!key.startsWith("name_"))continue;
            String id=key.substring(5);
            if(!id.matches("[a-f0-9-]{36}"))continue;
            projects.add(new Project(id,prefs.getString(key,""),prefs.getString("icons_"+id,""),prefs.getString("description_"+id,""),prefs.getString("author_"+id,""),prefs.getString("version_"+id,"1.0.0")));
        }
        projects.sort(Comparator.comparing(a->a.name,String.CASE_INSENSITIVE_ORDER));
        return projects;
    }
    public Project active(){String id=prefs.getString("active","");for(Project project:list())if(project.id.equals(id))return project;return null;}
    public void select(Project project){prefs.edit().putString("active",project.id).apply();}
    private void validate(String name)throws IOException{if(name==null||name.trim().isEmpty()||name.trim().length()>100)throw new IOException("主题名称无效");}
    public Project create(String name,String iconId,String description)throws IOException
    {
        return create(name,iconId,description,"","1.0.0");
    }
    public Project create(String name,String iconId,String description,String author,String version)throws IOException
    {
        validate(name);validateMetadata(description,author,version);String id=UUID.randomUUID().toString();
        if(!prefs.edit().putString("name_"+id,name.trim()).putString("icons_"+id,iconId).putString("description_"+id,description).putString("author_"+id,author).putString("version_"+id,version).putString("active",id).commit())throw new IOException("保存主题失败");
        return new Project(id,name.trim(),iconId,description,author,version);
    }
    public void rename(Project project,String name)throws IOException{validate(name);if(!prefs.edit().putString("name_"+project.id,name.trim()).commit())throw new IOException("保存失败");}
    public void duplicate(Project project,String name)throws IOException{create(name,project.iconId,project.description,project.author,project.version);}
    public void remove(Project project)throws IOException
    {
        SharedPreferences.Editor editor=prefs.edit().remove("name_"+project.id).remove("icons_"+project.id).remove("description_"+project.id).remove("author_"+project.id).remove("version_"+project.id);
        if(project.id.equals(prefs.getString("active","")))editor.remove("active");
        if(!editor.commit())throw new IOException("删除主题失败");
    }
    public void unlinkIcon(String iconId)throws IOException
    {
        SharedPreferences.Editor editor=prefs.edit();
        for(Project project:list())if(iconId.equals(project.iconId))editor.putString("icons_"+project.id,"");
        if(!editor.commit())throw new IOException("解除关联失败");
    }
    private void validateMetadata(String description,String author,String version)throws IOException
    {
        if(description.length()>1000||author.length()>100||version.length()>40||version.trim().isEmpty())throw new IOException("主题元数据无效");
    }
    public void configure(Project project,String iconId,String description,String author,String version)throws IOException
    {
        validateMetadata(description,author,version);
        if(!prefs.edit().putString("icons_"+project.id,iconId).putString("description_"+project.id,description).putString("author_"+project.id,author).putString("version_"+project.id,version).commit())throw new IOException("保存设置失败");
    }
    public void backup(Project project,Uri uri)throws Exception
    {
        JSONObject json=new JSONObject();json.put("kind","iconomorph-theme-project");json.put("format",2);json.put("name",project.name);
        json.put("description",project.description);json.put("author",project.author);json.put("version",project.version);
        ThemeStore.Theme linked=null;for(ThemeStore.Theme icon:new ThemeStore(context).list())if(icon.id.equals(project.iconId))linked=icon;
        if(!project.iconId.isEmpty()&&linked==null)throw new IOException("关联图标资源不存在，请先修复主题关联");
        json.put("iconId",project.iconId);json.put("hasIcons",linked!=null);
        try(OutputStream raw=context.getContentResolver().openOutputStream(uri,"wt")){
            if(raw==null)throw new IOException("无法写入文件");
            try(ZipOutputStream zip=new ZipOutputStream(raw)){
                zip.putNextEntry(new ZipEntry("theme-project.json"));zip.write(json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));zip.closeEntry();
                if(linked!=null){
                    zip.putNextEntry(new ZipEntry("icons.zip"));
                    OutputStream shield=new FilterOutputStream(zip){@Override public void close()throws IOException{flush();}};
                    new ThemeArchive(context).writeArchive(linked,shield);
                    zip.closeEntry();
                }
            }
        }
    }
    public Project restore(Uri uri)throws Exception
    {
        JSONObject json;
        ThemeStore.Theme restored=null;
        ThemeStore store=new ThemeStore(context);ThemeStore.Theme previous=store.active();
        try(InputStream raw=context.getContentResolver().openInputStream(uri)){
            if(raw==null)throw new IOException("无法读取文件");
            try(ZipInputStream zip=new ZipInputStream(raw)){
                ZipEntry entry=zip.getNextEntry();
                if(entry==null||entry.isDirectory()||!entry.getName().equals("theme-project.json"))throw new IOException("不是完整主题项目备份；图标 ZIP 请在图标管理导入");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
                while((n=zip.read(buffer))!=-1){if(bytes.size()+n>65536)throw new IOException("备份超限");bytes.write(buffer,0,n);}
                json=new JSONObject(new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
                if(!"iconomorph-theme-project".equals(json.optString("kind"))||(json.optInt("format")!=1&&json.optInt("format")!=2))throw new IOException("不支持的项目格式");
                validate(json.getString("name"));validateMetadata(json.optString("description",""),json.optString("author",""),json.optString("version","1.0.0"));
                if(json.optBoolean("hasIcons",false)){
                    ZipEntry nested=zip.getNextEntry();if(nested==null||nested.isDirectory()||!nested.getName().equals("icons.zip"))throw new IOException("缺少图标资源");
                    File tmp=File.createTempFile("project-icons-",".zip",context.getCacheDir());
                    try{
                        long total=0;try(OutputStream out=new FileOutputStream(tmp)){while((n=zip.read(buffer))!=-1){total+=n;if(total>160L*1024*1024)throw new IOException("图标归档超限");out.write(buffer,0,n);}}
                        if(zip.getNextEntry()!=null)throw new IOException("不支持的项目备份条目");
                        try(InputStream in=new FileInputStream(tmp)){restored=new ThemeArchive(context).readArchive(in);}
                    }finally{tmp.delete();}
                }else if(zip.getNextEntry()!=null)throw new IOException("不支持的项目备份条目");
            }
        }
        if(restored!=null){try{return create(json.getString("name"),restored.id,json.optString("description",""),json.optString("author",""),json.optString("version","1.0.0"));}catch(Exception e){try{store.remove(restored);}catch(Exception cleanup){e.addSuppressed(cleanup);}if(previous!=null)store.select(previous);throw e;}}
        String description=json.optString("description","");if(description.length()>1000)throw new IOException("描述超限");
        String iconId=json.optString("iconId","");
        boolean exists=false;if(json.optInt("format")==1)for(ThemeStore.Theme icon:store.list())if(icon.id.equals(iconId))exists=true;
        return create(json.getString("name"),exists?iconId:"",description,json.optString("author",""),json.optString("version","1.0.0"));
    }
}
