package com.aston.alitheme;

import android.content.Intent;
import android.net.Uri;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.*;
import java.util.*;

/** List and remove imported source materials; required layers are protected. */
final class MaterialDialog
{
    private final AppCompatActivity activity;
    private final ThemeStore.Theme theme;
    private final Runnable changed;
    MaterialDialog(AppCompatActivity activity,ThemeStore.Theme theme,Runnable changed){this.activity=activity;this.theme=theme;this.changed=changed;}
    void show(){
        List<String> names=new ThemeResources(theme).getIconNames();
        String[] items=names.toArray(new String[0]);
        new AlertDialog.Builder(activity).setTitle("素材管理（"+items.length+"）")
            .setItems(items,(d,w)->{
                String name=items[w];
                new AlertDialog.Builder(activity).setTitle(name).setMessage("删除后引用此素材的应用将需要重新配置。")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(a,b)->{
                        File file=new File(theme.icons(),name);
                        if(file.delete()){changed.run();Toast.makeText(activity,"已删除素材",Toast.LENGTH_SHORT).show();}
                        else Toast.makeText(activity,"删除失败",Toast.LENGTH_SHORT).show();
                    }).show();
            }).setNegativeButton("关闭",null).show();
    }
}
