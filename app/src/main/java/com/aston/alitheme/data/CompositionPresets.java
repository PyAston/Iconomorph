package com.aston.alitheme.data;
import com.aston.alitheme.icon.CompositionSettings;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

public final class CompositionPresets
{
    public static final class Snapshot
    {
        public final CompositionSettings settings;
        public final int scale;
        public Snapshot(CompositionSettings settings, int scale)
        {
            this.settings = settings;
            this.scale = Math.max(10, Math.min(200, scale));
        }
        public String encode()
        {
            CompositionSettings s=settings;
            return s.size+","+s.x+","+s.y+","+s.rotation+","+s.opacity+","+(s.pattern?1:0)+","+(s.mask?1:0)+","+(s.border?1:0)+","+s.adaptiveMode+","+scale;
        }
        static Snapshot decode(String encoded)
        {
            String[] fields=encoded.split(",",-1);
            if(fields.length!=10)throw new IllegalArgumentException("无效预设");
            int[] v=new int[10];for(int i=0;i<v.length;i++)v[i]=Integer.parseInt(fields[i]);
            return new Snapshot(new CompositionSettings(v[0],v[1],v[2],v[3],v[4],v[5]!=0,v[6]!=0,v[7]!=0,v[8]),v[9]);
        }
    }
    private final SharedPreferences prefs;
    public CompositionPresets(Context context)
    {
        prefs = context.getSharedPreferences("composition_presets", 0);
    }
    public List<String> names()
    {
        List<String> names;

        names = new ArrayList<>(prefs.getAll().keySet());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }
    public void save(String name,Snapshot value)
    {
        name=name.trim();if(name.isEmpty()||name.length()>60)throw new IllegalArgumentException("预设名称无效");
        if(!prefs.contains(name)&&prefs.getAll().size()>=100)throw new IllegalStateException("最多保存100个预设");
        if(!prefs.edit().putString(name,value.encode()).commit())throw new IllegalStateException("保存预设失败");
    }
    public Snapshot load(String name)
    {
        return Snapshot.decode(prefs.getString(name, ""));
    }
    public void remove(String name)
    {
        prefs.edit().remove(name).apply();
    }
}
