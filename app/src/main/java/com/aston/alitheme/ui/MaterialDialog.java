package com.aston.alitheme.ui;
import com.aston.alitheme.data.ThemeStore;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.data.MaterialStore;
import com.aston.alitheme.icon.AppScanner;
import com.aston.alitheme.icon.IconGenerator;
import com.aston.alitheme.pack.PackManager;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;
import java.util.*;

final class MaterialDialog
{
    interface Picker{void pick(String target);}
    interface Job{void run()throws Exception;}
    private final AppCompatActivity activity;
    private final ThemeStore.Theme theme;
    private final Runnable changed;
    private final Picker picker;
    MaterialDialog(AppCompatActivity activity,ThemeStore.Theme theme,Runnable changed,Picker picker)
    {this.activity=activity;this.theme=theme;this.changed=changed;this.picker=picker;}

    void show(){
        List<String> names=new ArrayList<>();
        names.add("icon_pattern.png");names.add("icon_mask.png");names.add("icon_border.png");
        names.addAll(new ThemeResources(theme).getIconNames());
        String[] items=names.toArray(new String[0]);
        new AlertDialog.Builder(activity).setTitle("素材管理")
            .setItems(items,(d,w)->detail(items[w]))
            .setPositiveButton("新增 PNG",(d,w)->picker.pick(null))
            .setNegativeButton("关闭",null).show();
    }

    void detail(String name){
        ThemeResources resources=new ThemeResources(theme);
        Bitmap bitmap=resources.getThumbnail(name,256);
        File file=resources.getFile(name);
        MaterialStore store=new MaterialStore(activity,theme);
        LinearLayout content=new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24),dp(12),dp(24),dp(12));
        ImageView image=new ImageView(activity);
        image.setImageBitmap(bitmap);image.setAdjustViewBounds(true);
        content.addView(image,new LinearLayout.LayoutParams(-1,dp(240)));
        TextView info=new TextView(activity);
        if(file!=null){
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(file.getAbsolutePath(),options);
            info.setText(options.outWidth+" × "+options.outHeight+" px / "+file.length()+" bytes / 显式引用 "+store.references(name));
        }else info.setText("尚未设置");
        content.addView(info);
        Button refs=new Button(activity);refs.setText("查看引用应用");content.addView(refs);
        refs.setOnClickListener(v->showReferences(name));
        AlertDialog.Builder builder=new AlertDialog.Builder(activity).setTitle(name).setView(content)
            .setPositiveButton("替换 / 设置",(d,w)->picker.pick(name)).setNegativeButton("关闭",null);
        if(file!=null&&!MaterialStore.required(name))builder.setNeutralButton("更多",(d,w)->more(name));
        AlertDialog dialog=builder.create();
        dialog.setOnDismissListener(d->{image.setImageDrawable(null);});
        dialog.show();
    }

    private void showReferences(String name)
    {
        List<String> references=new ArrayList<>();
        IconGenerator generator=new IconGenerator(activity,theme);
        try{
            for(AppScanner.AppEntry app:new AppScanner(activity).scan()){
                if(PackManager.isManagedPackage(app.packageName))continue;
                if(generator.isMatched(app)&&name.equalsIgnoreCase(generator.getSourceName(app)))references.add(app.name+" · "+app.packageName);
            }
        }finally{generator.release();}
        new AlertDialog.Builder(activity).setTitle("当前设备引用："+references.size()).setItems(references.toArray(new String[0]),null)
            .setMessage(references.isEmpty()?"当前设备没有有效应用映射":String.join("\n",references)).setPositiveButton("关闭",null).show();
    }

    private void more(String name){
        String[] actions=MaterialStore.isLayer(name)?new String[]{"删除"}:new String[]{"重命名","删除"};
        new AlertDialog.Builder(activity).setTitle(name).setItems(actions,(d,w)->{
            if(actions[w].equals("删除")){
                new AlertDialog.Builder(activity).setMessage("删除后显式引用将恢复为自动匹配。确认删除？")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(a,b)->execute(()->new MaterialStore(activity,theme).remove(name))).show();
            }else{
                EditText input=new EditText(activity);input.setSingleLine(true);input.setText(name);
                new AlertDialog.Builder(activity).setTitle("重命名素材").setView(input).setNegativeButton("取消",null)
                    .setPositiveButton("保存",(a,b)->execute(()->new MaterialStore(activity,theme).rename(name,input.getText().toString().trim()))).show();
            }
        }).setNegativeButton("取消",null).show();
    }

    private int dp(int value){return Math.round(value*activity.getResources().getDisplayMetrics().density);}
    private void execute(Job job){
        try{job.run();changed.run();}
        catch(Exception e){Toast.makeText(activity,"操作失败："+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
}
