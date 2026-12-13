package com.aston.alitheme.icon;
import com.aston.alitheme.data.ThemeStore;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.data.IconConfig;
import com.aston.alitheme.pack.PackManager;

import android.content.Context;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** Inspect effective mappings without rendering every installed app. */
public final class IconAudit
{
    public final List<String> missing=new ArrayList<>(),unused=new ArrayList<>(),duplicates=new ArrayList<>();
    final Map<String,List<String>> references=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    int total,matched,generated,manual,original,failed;
    public static IconAudit inspect(Context context,ThemeStore.Theme theme)throws Exception
    {
        IconAudit result=new IconAudit();
        ThemeResources resources=new ThemeResources(theme);
        IconConfig config=new IconConfig(context,theme);
        IconGenerator generator=new IconGenerator(context,theme);
        Set<String> seen=new HashSet<>();
        try{
            for(AppScanner.AppEntry app:new AppScanner(context).scan()){
                if(PackManager.isManagedPackage(app.packageName)||!seen.add(app.getComponent()))continue;
                result.total++;
                int mode=config.getMode(app);
                String source=generator.getSourceName(app);
                String label=app.name+" ("+app.packageName+")";
                if(mode==IconConfig.ORIGINAL){result.original++;continue;}
                if(mode==IconConfig.CUSTOM){
                    if(!config.customFile(app).isFile()){result.failed++;result.missing.add(label+"：自定义 PNG 缺失");}
                    else result.manual++;
                    continue;
                }
                if(mode==IconConfig.THEME&&!resources.contains(source)){result.failed++;result.missing.add(label+"："+source);continue;}
                String alias=config.getAlias(app.packageName);
                if(alias!=null&&!resources.contains(alias))result.missing.add(label+"：自动匹配规则失效 "+alias);
                if(mode==IconConfig.THEME||(mode==IconConfig.AUTO&&generator.isMatched(app))){
                    result.references.computeIfAbsent(source,k->new ArrayList<>()).add(label);
                    if(mode==IconConfig.THEME)result.manual++;else result.matched++;
                }else result.generated++;
            }
        }finally{generator.release();}
        // Also protect configured references for apps that are not installed now.
        Set<String> explicit=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(Map.Entry<String,?> entry:context.getSharedPreferences("icon_config_"+theme.id,0).getAll().entrySet())
            if((entry.getKey().startsWith("alias_")||entry.getKey().endsWith("}_icon"))&&entry.getValue() instanceof String)explicit.add((String)entry.getValue());
        Map<String,List<String>> hashes=new LinkedHashMap<>();
        for(String name:resources.getIconNames()){
            if(!result.references.containsKey(name)&&!explicit.contains(name))result.unused.add(name);
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            try(InputStream in=new FileInputStream(resources.getFile(name))){
                byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)md.update(buffer,0,n);
            }
            StringBuilder key=new StringBuilder();for(byte value:md.digest())key.append(String.format(Locale.ROOT,"%02x",value&255));
            hashes.computeIfAbsent(key.toString(),k->new ArrayList<>()).add(name);
        }
        for(List<String> group:hashes.values())if(group.size()>1)result.duplicates.add(String.join(" = ",group));
        return result;
    }
    public String summary(){
        return "启动入口："+total+"\n专属自动匹配："+matched+"\n自动 / 强制合成："+generated+"\n手动 / 自定义："+manual+"\n保留原生："+original+"\n缺失配置："+failed+"\n预计覆盖率："+(total==0?"—":String.format(Locale.ROOT,"%.1f%%",100.0*(matched+generated+manual)/total))+"\n未使用候选素材："+unused.size()+"\n重复素材组："+duplicates.size()+"\n失效引用提示："+missing.size();
    }
}
