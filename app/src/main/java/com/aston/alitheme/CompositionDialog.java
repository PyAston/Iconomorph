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
    private LinearLayout content,layout,previewPanel;
    private ImageView image;
    private Spinner sizes,adaptive;
    private SeekBar scale,x,y,rotation,opacity;
    private CheckBox pattern,mask,border;
    private IconRenderer renderer;
    private Bitmap original,rendered;
    private ImageView sourceImage;
    private AppScanner.AppEntry previewApp;
    private final java.util.List<AppScanner.AppEntry> samples=new java.util.ArrayList<>();
    private LinearLayout sampleRow;
    private boolean compareMany;
    private final Runnable renderTask=this::renderNow;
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
        layout=new LinearLayout(activity){@Override protected void onSizeChanged(int w,int h,int oldW,int oldH){super.onSizeChanged(w,h,oldW,oldH);if(w>0)post(()->arrange(w));}};
        previewPanel=new LinearLayout(activity);previewPanel.setOrientation(LinearLayout.VERTICAL);previewPanel.setGravity(Gravity.CENTER_HORIZONTAL);previewPanel.setPadding(dp(8),dp(12),dp(8),dp(12));
        TextView heading=new TextView(activity);heading.setText(R.string.preview);heading.setTextSize(18);previewPanel.addView(heading);
        content=new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20),dp(8),dp(20),dp(8));
        image=new ImageView(activity);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(176),dp(176));
        params.gravity=Gravity.CENTER_HORIZONTAL;
        ImageView cover=new ImageView(activity);cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ThemeResources resources=new ThemeResources(theme);
        cover.setImageBitmap(resources.getThumbnail(resources.coverName(),256));
        TextView coverLabel=new TextView(activity);coverLabel.setText("图标包封面 · "+resources.coverName());coverLabel.setGravity(Gravity.CENTER);
        previewPanel.addView(cover,new LinearLayout.LayoutParams(dp(88),dp(88)));
        previewPanel.addView(coverLabel);
        TextView sampleLabel=new TextView(activity);sampleLabel.setText("实时合成预览（原生图标）");previewPanel.addView(sampleLabel);
        LinearLayout comparison=new LinearLayout(activity);comparison.setGravity(Gravity.CENTER);
        sourceImage=new ImageView(activity);sourceImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        comparison.addView(sourceImage,new LinearLayout.LayoutParams(dp(88),dp(88)));
        comparison.addView(image,new LinearLayout.LayoutParams(dp(128),dp(128)));
        previewPanel.addView(comparison);
        TextView compareLabel=new TextView(activity);compareLabel.setText("原生图标 / 合成效果");previewPanel.addView(compareLabel);
        Button pick=new Button(activity);pick.setText("选择预览应用");previewPanel.addView(pick);
        pick.setOnClickListener(v->choosePreview());
        CheckBox many=new CheckBox(activity);many.setText("多应用同步预览");previewPanel.addView(many);
        sampleRow=new LinearLayout(activity);sampleRow.setGravity(Gravity.CENTER);previewPanel.addView(sampleRow,new LinearLayout.LayoutParams(-1,-2));
        many.setOnCheckedChangeListener((v,checked)->{compareMany=checked;preview();});
        Spinner background=new Spinner(activity);
        background.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"默认背景","白色背景","黑色背景","灰色背景"}));
        previewPanel.addView(background);
        background.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,android.view.View v,int pos,long id){int color=new int[]{0x00000000,0xffffffff,0xff000000,0xff808080}[pos];sourceImage.setBackgroundColor(color);image.setBackgroundColor(color);sampleRow.setBackgroundColor(color);}
            public void onNothingSelected(AdapterView<?> p){}
        });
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
        scale=slider(activity.getString(R.string.scale),10,200,Math.round(config.getDefaultScale()*100));
        x=slider(activity.getString(R.string.offset_x),-50,50,current.x);
        y=slider(activity.getString(R.string.offset_y),-50,50,current.y);
        rotation=slider(activity.getString(R.string.rotation),-180,180,current.rotation);
        opacity=slider(activity.getString(R.string.opacity),0,100,current.opacity);
        pattern=check(activity.getString(R.string.pattern),current.pattern);
        mask=check(activity.getString(R.string.mask),current.mask);
        border=check(activity.getString(R.string.border),current.border);
        adaptive=new Spinner(activity);
        ArrayAdapter<String> adaptiveAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,
                new String[]{activity.getString(R.string.adaptive_full),activity.getString(R.string.adaptive_front),activity.getString(R.string.adaptive_back)});
        adaptiveAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        adaptive.setAdapter(adaptiveAdapter);content.addView(adaptive);adaptive.setSelection(current.adaptiveMode);
        TextView note=new TextView(activity);note.setText(R.string.adaptive_hint);content.addView(note);
        renderer=new IconRenderer(new ThemeResources(theme));
        android.graphics.drawable.Drawable previewDrawable;
        try{previewDrawable=activity.getPackageManager().getApplicationIcon("com.android.contacts");}
        catch(android.content.pm.PackageManager.NameNotFoundException e){previewDrawable=activity.getDrawable(R.drawable.iconomorph_launcher);}
        original=new IconExtractor(activity).toBitmap(previewDrawable,512);
        for(AppScanner.AppEntry app:new AppScanner(activity).scan()){
            if(PackManager.isManagedPackage(app.packageName))continue;
            if(app.packageName.equals("com.android.contacts"))previewApp=app;
            if(samples.size()<6&&!samples.stream().anyMatch(a->a.packageName.equals(app.packageName)))samples.add(app);
        }
        adaptive.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,android.view.View v,int pos,long id){preview();}
            public void onNothingSelected(AdapterView<?> p){}
        });
        sizes.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View view,int position,long id){preview();}
            public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        LinearLayout actions=new LinearLayout(activity);
        com.google.android.material.button.MaterialButton reset=new com.google.android.material.button.MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        reset.setText(R.string.reset_defaults);
        reset.setOnClickListener(v->{
            updating=true;
            sizes.setSelection(2);adaptive.setSelection(0);scale.setProgress(40);x.setProgress(50);y.setProgress(50);
            rotation.setProgress(180);opacity.setProgress(100);
            pattern.setChecked(true);mask.setChecked(true);border.setChecked(true);
            updating=false;preview();
        });
        com.google.android.material.button.MaterialButton save=new com.google.android.material.button.MaterialButton(activity);
        save.setText(R.string.save_composition);
        save.setOnClickListener(v->{config.saveComposition(value(),(scale.getProgress()+10)/100f);saved.run();});
        actions.addView(reset,new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(save,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(actions);
        TextView hint=new TextView(activity);hint.setText(R.string.save_hint);content.addView(hint);
        preview();
        arrange(dp(activity.getResources().getConfiguration().screenWidthDp-240));
        return layout;
    }

    private void arrange(int width)
    {
        if(closed)return;
        boolean wide=width>=dp(640);
        if(layout.getChildCount()==2&&layout.getOrientation()==(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL))return;
        layout.removeAllViews();layout.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(wide){layout.addView(previewPanel,new LinearLayout.LayoutParams(0,-2,2));layout.addView(content,new LinearLayout.LayoutParams(0,-2,3));}
        else{layout.addView(previewPanel,new LinearLayout.LayoutParams(-1,-2));layout.addView(content,new LinearLayout.LayoutParams(-1,-2));}
    }

    void close()
    {
        if(closed)return;
        closed=true;
        if(layout!=null)layout.removeCallbacks(renderTask);
        if(sourceImage!=null)sourceImage.setImageDrawable(null);
        if(image!=null)image.setImageDrawable(null);
        rendered=null;
        original=null;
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

    private void choosePreview()
    {
        java.util.List<AppScanner.AppEntry> apps=new AppScanner(activity).scan();
        apps.removeIf(a->PackManager.isManagedPackage(a.packageName));
        String[] labels=new String[apps.size()];
        for(int i=0;i<labels.length;i++)labels[i]=apps.get(i).name+" · "+apps.get(i).packageName;
        new AlertDialog.Builder(activity).setTitle("选择预览应用").setItems(labels,(d,w)->{previewApp=apps.get(w);preview();}).setNegativeButton("取消",null).show();
    }

    private void preview()
    {
        if(closed||updating||renderer==null||original==null)return;
        layout.removeCallbacks(renderTask);layout.postDelayed(renderTask,60);
    }

    private void renderNow()
    {
        if(closed||renderer==null)return;
        CompositionSettings settings=value();
        renderer.setComposition(settings);renderer.setScale((scale.getProgress()+10)/100f);
        IconExtractor extractor=new IconExtractor(activity);
        Bitmap raw=previewApp==null?original:extractor.extract(previewApp,settings.size,settings.adaptiveMode);
        try{
            sourceImage.setImageBitmap(previewApp==null?original:extractor.extract(previewApp,settings.size));
            rendered=raw==null?null:renderer.render(raw);image.setImageBitmap(rendered);
        }finally{if(raw!=null&&raw!=original)raw.recycle();}
        sampleRow.removeAllViews();
        if(compareMany){
            for(AppScanner.AppEntry app:samples.subList(0,Math.min(4,samples.size()))){
                Bitmap source=extractor.extract(app,settings.size,settings.adaptiveMode);
                if(source==null)continue;
                Bitmap result;
                try{result=renderer.render(source);}finally{source.recycle();}
                ImageView tile=new ImageView(activity);tile.setImageBitmap(result);tile.setContentDescription(app.name);
                sampleRow.addView(tile,new LinearLayout.LayoutParams(0,dp(64),1));
            }
        }
    }

    private int dp(int n)
    {
        return Math.round(n*activity.getResources().getDisplayMetrics().density);
    }
}
