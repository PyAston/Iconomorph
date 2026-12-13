package com.aston.alitheme.ui;
import com.aston.alitheme.data.ThemeStore;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.data.IconConfig;
import com.aston.alitheme.data.IconPreferences;
import com.aston.alitheme.data.CompositionPresets;
import com.aston.alitheme.icon.AppScanner;
import com.aston.alitheme.icon.CompositionSettings;
import com.aston.alitheme.icon.IconExtractor;
import com.aston.alitheme.icon.IconRenderer;
import com.aston.alitheme.pack.PackManager;
import com.aston.alitheme.R;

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
    private LinearLayout content,layout,previewPanel,controlGroup;
    private TextView editState;
    private String savedState;
    private final java.util.List<LinearLayout> groups=new java.util.ArrayList<>();
    private final java.util.List<Button> groupButtons=new java.util.ArrayList<>();
    private ImageView image;
    private Spinner sizes,adaptive;
    private SeekBar scale,x,y,rotation,opacity;
    private CheckBox pattern,mask,border;
    private final java.util.concurrent.ThreadPoolExecutor renderExecutor=new java.util.concurrent.ThreadPoolExecutor(1,1,0,java.util.concurrent.TimeUnit.MILLISECONDS,new java.util.concurrent.LinkedBlockingQueue<>());
    private java.util.concurrent.Future<?> pendingRender;
    private volatile int renderGeneration;
    private PreviewResult displayed;
    private Bitmap coverBitmap;
    private ImageView coverImage;
    private boolean ready;
    private Bitmap original,rendered;
    private ImageView sourceImage;
    private AppScanner.AppEntry previewApp;
    private final java.util.List<AppScanner.AppEntry> samples=new java.util.ArrayList<>();
    private LinearLayout sampleRow;
    private boolean compareMany;
    private final Runnable renderTask=this::renderNow;
    private boolean closed,updating;
    private final java.util.ArrayList<CompositionPresets.Snapshot> history=new java.util.ArrayList<>();
    private int historyIndex=-1;
    private Button undoButton,redoButton;
    private final Runnable historyTask=this::recordHistory;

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
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        previewPanel.setBackground(panelBackground());
        ImageView cover=new ImageView(activity);cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ThemeResources resources=new ThemeResources(theme);
        coverImage=cover;coverBitmap=resources.getThumbnail(resources.coverName(),256);cover.setImageBitmap(coverBitmap);
        TextView coverLabel=new TextView(activity);coverLabel.setText("图标包封面 · "+resources.coverName());coverLabel.setGravity(Gravity.CENTER);
        previewPanel.addView(cover,new LinearLayout.LayoutParams(dp(88),dp(88)));
        previewPanel.addView(coverLabel);
        TextView sampleLabel=new TextView(activity);sampleLabel.setText("实时合成预览（原生图标）");previewPanel.addView(sampleLabel);
        LinearLayout comparison=new LinearLayout(activity);comparison.setGravity(Gravity.CENTER);
        sourceImage=new ImageView(activity);sourceImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        comparison.addView(previewTile(sourceImage,"原生"),new LinearLayout.LayoutParams(0,-2,1));
        comparison.addView(previewTile(image,"合成"),new LinearLayout.LayoutParams(0,-2,1));
        previewPanel.addView(comparison);
        TextView compareLabel=new TextView(activity);compareLabel.setText("同一应用 · 等比例对照");previewPanel.addView(compareLabel);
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
        editState=new TextView(activity);content.addView(editState);
        LinearLayout tabs=new LinearLayout(activity);content.addView(tabs);
        for(String name:new String[]{"几何","图层","输出","预设"}){
            final int index=groups.size();
            Button tab=actionButton(name);
            tab.setTextSize(13);tab.setMinWidth(0);tab.setMinimumWidth(0);tab.setPadding(0,0,0,0);
            tabs.addView(tab,new LinearLayout.LayoutParams(0,dp(48),1));
            groupButtons.add(tab);
            LinearLayout group=new LinearLayout(activity);group.setOrientation(LinearLayout.VERTICAL);
            group.setPadding(dp(12),dp(10),dp(12),dp(10));group.setBackground(panelBackground());groups.add(group);
            tab.setOnClickListener(v->selectGroup(index));
        }
        for(LinearLayout group:groups)content.addView(group,new LinearLayout.LayoutParams(-1,-2));
        controlGroup=groups.get(2);
        heading(controlGroup,"输出分辨率");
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
        controlGroup.addView(sizes);
        sizes.setSelection(selected);
        controlGroup=groups.get(0);heading(controlGroup,"几何变换");
        scale=slider(activity.getString(R.string.scale),10,200,Math.round(config.getDefaultScale()*100));
        x=slider(activity.getString(R.string.offset_x),-50,50,current.x);
        y=slider(activity.getString(R.string.offset_y),-50,50,current.y);
        rotation=slider(activity.getString(R.string.rotation),-180,180,current.rotation);
        opacity=slider(activity.getString(R.string.opacity),0,100,current.opacity);
        controlGroup=groups.get(1);heading(controlGroup,"图层开关");
        pattern=check(activity.getString(R.string.pattern),current.pattern);
        mask=check(activity.getString(R.string.mask),current.mask);
        border=check(activity.getString(R.string.border),current.border);
        heading(controlGroup,"自适应图标来源");
        adaptive=new Spinner(activity);
        ArrayAdapter<String> adaptiveAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,
                new String[]{activity.getString(R.string.adaptive_full),activity.getString(R.string.adaptive_front),activity.getString(R.string.adaptive_back)});
        adaptiveAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        adaptive.setAdapter(adaptiveAdapter);controlGroup.addView(adaptive);adaptive.setSelection(current.adaptiveMode);
        TextView note=new TextView(activity);note.setText(R.string.adaptive_hint);controlGroup.addView(note);
        ready=true;
        android.graphics.drawable.Drawable previewDrawable;
        try{previewDrawable=activity.getPackageManager().getApplicationIcon(new IconPreferences(activity).previewPackage());}
        catch(android.content.pm.PackageManager.NameNotFoundException e){previewDrawable=activity.getDrawable(R.drawable.iconomorph_launcher);}
        original=new IconExtractor(activity).toBitmap(previewDrawable,512);
        for(AppScanner.AppEntry app:new AppScanner(activity).scan()){
            if(PackManager.isManagedPackage(app.packageName))continue;
            if(app.packageName.equals(new IconPreferences(activity).previewPackage()))previewApp=app;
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
        save.setOnClickListener(v->saveChanges());
        actions.addView(reset,new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(save,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(actions);
        LinearLayout historyActions=new LinearLayout(activity);undoButton=new Button(activity);redoButton=new Button(activity);
        undoButton.setText("撤销");redoButton.setText("重做");
        historyActions.addView(undoButton,new LinearLayout.LayoutParams(0,-2,1));historyActions.addView(redoButton,new LinearLayout.LayoutParams(0,-2,1));content.addView(historyActions);
        undoButton.setOnClickListener(v->moveHistory(-1));redoButton.setOnClickListener(v->moveHistory(1));
        heading(groups.get(3),"合成参数预设");
        TextView presetHint=new TextView(activity);presetHint.setText("保存当前参数，或加载已有预设。加载后仍需保存才能用于 APK 构建。");groups.get(3).addView(presetHint);
        Button presets=actionButton("管理预设");groups.get(3).addView(presets);presets.setOnClickListener(v->presetMenu());
        savedState=snapshot().encode();selectGroup(0);updateEditState();
        recordHistory();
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
        if(layout!=null){layout.removeCallbacks(renderTask);layout.removeCallbacks(historyTask);}
        if(sourceImage!=null)sourceImage.setImageDrawable(null);
        if(image!=null)image.setImageDrawable(null);
        if(sampleRow!=null)sampleRow.removeAllViews();
        if(coverImage!=null)coverImage.setImageDrawable(null);
        displayed=null;coverBitmap=null;coverImage=null;
        rendered=null;
        original=null;
        renderGeneration++;
        if(pendingRender!=null)pendingRender.cancel(false);
        renderExecutor.shutdownNow();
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
        controlGroup.addView(label);controlGroup.addView(bar);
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
        box.setText(name);box.setChecked(checked);controlGroup.addView(box);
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
        if(closed||updating||!ready||original==null)return;
        renderGeneration++;
        if(pendingRender!=null)pendingRender.cancel(false);
        renderExecutor.purge();updateEditState();
        layout.removeCallbacks(renderTask);layout.postDelayed(renderTask,60);
        layout.removeCallbacks(historyTask);layout.postDelayed(historyTask,250);
    }

    private CompositionPresets.Snapshot snapshot(){return new CompositionPresets.Snapshot(value(),scale.getProgress()+10);}
    private void recordHistory()
    {
        if(closed||updating||undoButton==null)return;
        CompositionPresets.Snapshot state=snapshot();
        if(historyIndex>=0&&history.get(historyIndex).encode().equals(state.encode()))return;
        while(history.size()>historyIndex+1)history.remove(history.size()-1);
        history.add(state);if(history.size()>50)history.remove(0);
        historyIndex=history.size()-1;updateHistoryButtons();
    }
    private void updateHistoryButtons(){undoButton.setEnabled(historyIndex>0);redoButton.setEnabled(historyIndex+1<history.size());}
    private void applySnapshot(CompositionPresets.Snapshot state)
    {
        updating=true;
        try{
            CompositionSettings s=state.settings;
            for(int i=0;i<CompositionSettings.SIZES.length;i++)if(CompositionSettings.SIZES[i]==s.size)sizes.setSelection(i);
            adaptive.setSelection(s.adaptiveMode);scale.setProgress(state.scale-10);
            x.setProgress(s.x+50);y.setProgress(s.y+50);rotation.setProgress(s.rotation+180);opacity.setProgress(s.opacity);
            pattern.setChecked(s.pattern);mask.setChecked(s.mask);border.setChecked(s.border);
        }finally{updating=false;}
        renderGeneration++;if(pendingRender!=null)pendingRender.cancel(false);renderExecutor.purge();updateEditState();
        layout.removeCallbacks(historyTask);layout.removeCallbacks(renderTask);layout.post(renderTask);
    }
    private void moveHistory(int delta)
    {
        layout.removeCallbacks(historyTask);
        recordHistory();
        int next=historyIndex+delta;if(next<0||next>=history.size())return;
        historyIndex=next;applySnapshot(history.get(next));updateHistoryButtons();
    }
    private void presetMenu()
    {
        CompositionPresets presets=new CompositionPresets(activity);
        new AlertDialog.Builder(activity).setTitle("合成参数预设").setItems(new String[]{"保存当前参数","加载预设","删除预设"},(d,w)->{
            if(w==0){
                EditText name=new EditText(activity);name.setSingleLine(true);name.setHint("预设名称");
                new AlertDialog.Builder(activity).setTitle("保存预设").setView(name).setNegativeButton("取消",null).setPositiveButton("保存",(a,b)->{
                    String key=name.getText().toString().trim();
                    Runnable save=()->{try{presets.save(key,snapshot());Toast.makeText(activity,"已保存预设",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(activity,e.getMessage(),Toast.LENGTH_LONG).show();}};
                    if(presets.names().contains(key))new AlertDialog.Builder(activity).setMessage("覆盖同名预设？").setNegativeButton("取消",null).setPositiveButton("覆盖",(x,y)->save.run()).show();else save.run();
                }).show();
            }else{
                String[] names=presets.names().toArray(new String[0]);
                if(names.length==0){Toast.makeText(activity,"尚无预设",Toast.LENGTH_SHORT).show();return;}
                new AlertDialog.Builder(activity).setTitle(w==1?"加载预设":"删除预设").setItems(names,(a,b)->{
                    if(w==1){try{recordHistory();applySnapshot(presets.load(names[b]));recordHistory();}catch(Exception e){Toast.makeText(activity,e.getMessage(),Toast.LENGTH_LONG).show();}}
                    else new AlertDialog.Builder(activity).setMessage("删除 "+names[b]+"？").setNegativeButton("取消",null).setPositiveButton("删除",(x,y)->presets.remove(names[b])).show();
                }).setNegativeButton("取消",null).show();
            }
        }).setNegativeButton("关闭",null).show();
    }

    private static final class PreviewResult
    {
        Bitmap source,output;
        final java.util.List<Bitmap> samples=new java.util.ArrayList<>();
        final java.util.List<String> labels=new java.util.ArrayList<>();
        void discard()
        {
            if(source!=null)source.recycle();
            if(output!=null)output.recycle();
            for(Bitmap bitmap:samples)if(bitmap!=null)bitmap.recycle();
        }
    }

    private void renderNow()
    {
        if(closed||!ready||renderExecutor.isShutdown())return;
        if(pendingRender!=null)pendingRender.cancel(false);renderExecutor.purge();
        final int generation=renderGeneration;
        final CompositionSettings settings=value();
        final float factor=(scale.getProgress()+10)/100f;
        final AppScanner.AppEntry app=previewApp;
        final Bitmap fallback=original;
        final java.util.List<AppScanner.AppEntry> selected=compareMany
                ?new java.util.ArrayList<>(samples.subList(0,Math.min(4,samples.size()))):java.util.Collections.emptyList();
        pendingRender=renderExecutor.submit(()->{
            if(generation!=renderGeneration)return;
            PreviewResult result=new PreviewResult();
            IconRenderer worker=null;
            try{
                worker=new IconRenderer(new ThemeResources(theme));
                worker.setComposition(settings);worker.setScale(factor);
                IconExtractor extractor=new IconExtractor(activity.getApplicationContext());
                Bitmap raw=app==null?fallback:extractor.extract(app,settings.size,settings.adaptiveMode);
                try{
                    result.source=app==null?fallback.copy(Bitmap.Config.ARGB_8888,false):extractor.extract(app,settings.size);
                    result.output=raw==null?null:worker.render(raw);
                }finally{if(raw!=null&&raw!=fallback)raw.recycle();}
                for(AppScanner.AppEntry sample:selected){
                    if(generation!=renderGeneration||Thread.currentThread().isInterrupted())break;
                    Bitmap source=extractor.extract(sample,settings.size,settings.adaptiveMode);
                    if(source==null)continue;
                    try{result.samples.add(worker.render(source));result.labels.add(sample.name);}finally{source.recycle();}
                }
            }catch(RuntimeException e){
                result.discard();
                activity.runOnUiThread(()->{if(!closed&&generation==renderGeneration)Toast.makeText(activity,"预览失败："+e.getMessage(),Toast.LENGTH_SHORT).show();});
                return;
            }finally{if(worker!=null)worker.release();}
            activity.runOnUiThread(()->{
                if(closed||activity.isDestroyed()||generation!=renderGeneration){result.discard();return;}
                sourceImage.setImageBitmap(result.source);image.setImageBitmap(result.output);rendered=result.output;
                displayed=result;
                sampleRow.removeAllViews();
                for(int i=0;i<result.samples.size();i++){
                    ImageView tile=new ImageView(activity);tile.setImageBitmap(result.samples.get(i));tile.setContentDescription(result.labels.get(i));
                    sampleRow.addView(tile,new LinearLayout.LayoutParams(0,dp(64),1));
                }
            });
        });
    }

    private Button actionButton(String name)
    {
        com.google.android.material.button.MaterialButton button=new com.google.android.material.button.MaterialButton(activity,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(name);button.setAllCaps(false);button.setCornerRadius(dp(12));return button;
    }
    private int color(int attr)
    {
        android.util.TypedValue value=new android.util.TypedValue();
        activity.getTheme().resolveAttribute(attr,value,true);
        return value.resourceId==0?value.data:androidx.core.content.ContextCompat.getColor(activity,value.resourceId);
    }
    private android.graphics.drawable.GradientDrawable panelBackground()
    {
        android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();
        background.setColor(color(com.google.android.material.R.attr.colorSurfaceVariant));background.setCornerRadius(dp(16));return background;
    }
    private void heading(LinearLayout parent,String name)
    {
        TextView title=new TextView(activity);title.setText(name);title.setTextSize(16);title.setTypeface(null,android.graphics.Typeface.BOLD);parent.addView(title);
    }
    private LinearLayout previewTile(ImageView view,String name)
    {
        LinearLayout tile=new LinearLayout(activity);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);
        tile.addView(view,new LinearLayout.LayoutParams(-1,dp(112)));
        TextView label=new TextView(activity);label.setText(name);label.setGravity(Gravity.CENTER);tile.addView(label);return tile;
    }
    private void selectGroup(int index)
    {
        for(int i=0;i<groups.size();i++){
            boolean selected=i==index;groups.get(i).setVisibility(selected?android.view.View.VISIBLE:android.view.View.GONE);
            Button button=groupButtons.get(i);button.setSelected(selected);
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color(selected?com.google.android.material.R.attr.colorPrimaryContainer:com.google.android.material.R.attr.colorSurface)));
            button.setTextColor(color(selected?com.google.android.material.R.attr.colorOnPrimaryContainer:com.google.android.material.R.attr.colorOnSurface));
        }
    }
    boolean hasUnsavedChanges()
    {
        return !closed&&ready&&savedState!=null&&!savedState.equals(snapshot().encode());
    }
    void saveChanges()
    {
        if(closed||!ready)return;
        new IconConfig(activity,theme).saveComposition(value(),(scale.getProgress()+10)/100f);
        savedState=snapshot().encode();updateEditState();saved.run();
    }
    private void updateEditState()
    {
        if(editState==null||savedState==null||!ready)return;
        editState.setText(savedState.equals(snapshot().encode())?"参数已保存":"参数已修改 · 尚未保存");
    }
    private int dp(int n)
    {
        return Math.round(n*activity.getResources().getDisplayMetrics().density);
    }
}
