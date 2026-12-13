package com.aston.alitheme;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

/** Temporary functional editor; shared settings also drive APK generation. */
final class CompositionDialog
{
    private final AppCompatActivity activity;
    private final ThemeStore.Theme theme;
    private final Runnable saved;
    private LinearLayout content;
    private ImageView image;
    private Spinner sizes,adaptive;
    private SeekBar scale,x,y,rotation,opacity;
    private CheckBox pattern,mask,border;
    private IconRenderer renderer;
    private Bitmap original,rendered;
    private boolean closed,updating;

    CompositionDialog(AppCompatActivity activity,ThemeStore.Theme theme,Runnable saved)
    {
        this.activity=activity;
        this.theme=theme;
        this.saved=saved;
    }

    LinearLayout create()
    {
        IconConfig config=new IconConfig(activity,theme);
        CompositionSettings current=config.getComposition();
        content=new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20),dp(8),dp(20),dp(8));
        image=new ImageView(activity);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(176),dp(176));
        params.gravity=Gravity.CENTER_HORIZONTAL;
        content.addView(image,params);
        sizes=new Spinner(activity);
        String[] labels=new String[CompositionSettings.SIZES.length];
        int selected=2;
        for(int i=0;i<labels.length;i++)
        {
            labels[i]=CompositionSettings.SIZES[i]+" px";
            if(CompositionSettings.SIZES[i]==current.size)selected=i;
        }
        ArrayAdapter<String> adapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sizes.setAdapter(adapter);
        content.addView(sizes);
        sizes.setSelection(selected);
        scale=slider("缩放 (%)",10,200,Math.round(config.getDefaultScale()*100));
        x=slider("水平偏移 (%)",-50,50,current.x);
        y=slider("垂直偏移 (%)",-50,50,current.y);
        rotation=slider("旋转 (°)",-180,180,current.rotation);
        opacity=slider("原生图标不透明度 (%)",0,100,current.opacity);
        pattern=check("启用 Pattern 底板",current.pattern);
        mask=check("启用 Mask 蒙版",current.mask);
        border=check("启用 Border 覆盖层",current.border);
        adaptive=new Spinner(activity);
        ArrayAdapter<String> adaptiveAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,
                new String[]{"自适应图标：完整图标","自适应图标：仅前景层","自适应图标：仅背景层"});
        adaptiveAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        adaptive.setAdapter(adaptiveAdapter);content.addView(adaptive);adaptive.setSelection(current.adaptiveMode);
        TextView note=new TextView(activity);note.setText("下方图层提取方式只影响支持 AdaptiveIconDrawable 的应用，普通图标不变。");content.addView(note);
        renderer=new IconRenderer(new ThemeResources(theme));
        original=new IconExtractor(activity).toBitmap(activity.getDrawable(R.drawable.iconomorph_launcher),512);
        sizes.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View view,int position,long id){preview();}
            public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        LinearLayout actions=new LinearLayout(activity);
        com.google.android.material.button.MaterialButton reset=new com.google.android.material.button.MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        reset.setText("恢复默认");
        reset.setOnClickListener(v->{
            updating=true;
            sizes.setSelection(2);adaptive.setSelection(0);scale.setProgress(40);x.setProgress(50);y.setProgress(50);
            rotation.setProgress(180);opacity.setProgress(100);
            pattern.setChecked(true);mask.setChecked(true);border.setChecked(true);
            updating=false;preview();
        });
        com.google.android.material.button.MaterialButton save=new com.google.android.material.button.MaterialButton(activity);
        save.setText("保存合成设置");
        save.setOnClickListener(v->{config.saveComposition(value(),(scale.getProgress()+10)/100f);saved.run();});
        actions.addView(reset,new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(save,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(actions);
        TextView hint=new TextView(activity);hint.setText("修改后请保存；离开页面将放弃未保存的调整。");content.addView(hint);
        preview();
        return content;
    }

    void close()
    {
        if(closed)return;
        closed=true;
        if(image!=null)image.setImageDrawable(null);
        rendered=null;
        if(original!=null)original.recycle();
        if(renderer!=null)renderer.release();
    }

    void show()
    {
        ScrollView scroll=new ScrollView(activity);scroll.addView(create());
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("主题合成设置").setView(scroll)
                .setNegativeButton("关闭",null).create();
        dialog.setOnDismissListener(d->close());
        dialog.show();
    }

    private SeekBar slider(String name,int min,int max,int initial)
    {
        TextView label=new TextView(activity);
        SeekBar bar=new SeekBar(activity);
        bar.setMax(max-min);bar.setProgress(initial-min);
        label.setText(name+"："+initial);
        content.addView(label);content.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean fromUser){label.setText(name+"："+(progress+min));preview();}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        return bar;
    }

    private CheckBox check(String name,boolean checked)
    {
        CheckBox box=new CheckBox(activity);
        box.setText(name);box.setChecked(checked);content.addView(box);
        box.setOnCheckedChangeListener((v,value)->preview());
        return box;
    }

    private CompositionSettings value()
    {
        int position=sizes.getSelectedItemPosition();
        if(position<0)position=2;
        return new CompositionSettings(CompositionSettings.SIZES[position],x.getProgress()-50,
                y.getProgress()-50,rotation.getProgress()-180,opacity.getProgress(),
                pattern.isChecked(),mask.isChecked(),border.isChecked(),Math.max(0,adaptive.getSelectedItemPosition()));
    }

    private void preview()
    {
        if(closed||updating||renderer==null||original==null)return;
        renderer.setComposition(value());
        renderer.setScale((scale.getProgress()+10)/100f);
        Bitmap next=renderer.render(original);
        image.setImageBitmap(next);
        rendered=next;
    }

    private int dp(int n)
    {
        return Math.round(n*activity.getResources().getDisplayMetrics().density);
    }
}
