package com.aston.alitheme.ui;
import com.aston.alitheme.data.ThemeStore;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.data.IconConfig;
import com.aston.alitheme.icon.AppScanner;
import com.aston.alitheme.icon.CompositionSettings;
import com.aston.alitheme.icon.IconExtractor;
import com.aston.alitheme.icon.IconGenerator;
import com.aston.alitheme.pack.PackManager;
import com.aston.alitheme.R;

import android.os.Bundle;
import android.graphics.Bitmap;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import java.util.*;

public class IconManagerActivity extends AppCompatActivity {
    private ThemeResources theme;
    private IconConfig config;
    private IconGenerator generator;
    private final List<AppScanner.AppEntry> all=new ArrayList<>(),visible=new ArrayList<>();
    private final LruCache<String,Bitmap> previews=new LruCache<String,Bitmap>(12*1024*1024){@Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}};
    private EditText search;
    private Spinner filter;
    private TextView count;
    private BaseAdapter adapter;
    private GridView appGrid;
    private Button viewMode,selectAllButton,clearButton,editButton,mappingButton;
    private boolean listMode;
    private final LruCache<String,Bitmap> originals=new LruCache<String,Bitmap>(6*1024*1024){@Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}};
    private AppScanner.AppEntry pending;
    private boolean importing;
    private final Set<String> selectedApps=new HashSet<>();
    private final java.util.concurrent.ExecutorService importExecutor=java.util.concurrent.Executors.newSingleThreadExecutor();
    private ThemeStore.Theme selectedTheme;
    private final java.util.concurrent.ThreadPoolExecutor previewExecutor=new java.util.concurrent.ThreadPoolExecutor(1,1,0,java.util.concurrent.TimeUnit.MILLISECONDS,new java.util.concurrent.LinkedBlockingQueue<>(96));
    private final Set<String> loadingPreviews=new HashSet<>();
    private final Set<String> failedPreviews=new HashSet<>();
    private final Map<String,java.util.List<java.lang.ref.WeakReference<ImageView>>> previewTargets=new HashMap<>();
    private volatile int previewGeneration;
    private final Runnable retryVisible=this::retryPreviews;
    private void retryPreviews(){if(!isDestroyed()&&!isFinishing()&&adapter!=null)adapter.notifyDataSetChanged();}
    private final String[] modes={"自动匹配","手动指定素材","强制合成","保留原生（不加入映射）","自定义 PNG"};
    private final ActivityResultLauncher<String[]> picker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{AppScanner.AppEntry app=pending;pending=null;if(uri==null||app==null)return;importCustomAsync(app,uri);});
    @Override protected void onCreate(Bundle state){super.onCreate(state);ThemeStore.Theme selected=new ThemeStore(this).active();if(selected==null){finish();return;}selectedTheme=selected;theme=new ThemeResources(selected);config=new IconConfig(this,selected);generator=new IconGenerator(this,selected);
        LinearLayout root=column();root.setPadding(dp(16),dp(16),dp(16),dp(16));setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,i)->{androidx.core.graphics.Insets b=i.getInsets(WindowInsetsCompat.Type.systemBars());v.setPadding(b.left+dp(16),b.top+dp(16),b.right+dp(16),b.bottom+dp(16));return i;});
        LinearLayout headerRow=new LinearLayout(this);headerRow.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(headerRow);
        Button back=button("返回");headerRow.addView(back,new LinearLayout.LayoutParams(-2,dp(48)));back.setOnClickListener(v->onBackPressed());
        TextView header=label("应用图标管理 · "+selected.name,18);headerRow.addView(header,new LinearLayout.LayoutParams(0,-2,1));
        listMode=getSharedPreferences("ui_settings",0).getBoolean("mapping_list_mode",false);
        if(state!=null)listMode=state.getBoolean("list_mode",listMode);
        viewMode=button(listMode?"网格":"列表");headerRow.addView(viewMode,new LinearLayout.LayoutParams(-2,dp(48)));
        viewMode.setOnClickListener(v->{if(importing)return;listMode=!listMode;getSharedPreferences("ui_settings",0).edit().putBoolean("mapping_list_mode",listMode).apply();configureViewMode();});
        search=new EditText(this);search.setSingleLine(true);search.setHint("搜索名称 / 包名 / Activity");root.addView(search);
        LinearLayout filters=new LinearLayout(this);filters.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(filters);
        filter=new Spinner(this);setOptions(filter,new String[]{"全部应用","已自动匹配","待合成","手动指定 / 自定义","保留原生"});filters.addView(filter,new LinearLayout.LayoutParams(0,dp(48),1));
        count=label("",12);count.setGravity(android.view.Gravity.END);filters.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        GridView list=new GridView(this);appGrid=list;list.setNumColumns(GridView.AUTO_FIT);list.setColumnWidth(dp(136));list.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);list.setHorizontalSpacing(dp(8));list.setVerticalSpacing(dp(8));list.setGravity(android.view.Gravity.CENTER);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=new LinearLayout(this);root.addView(actions);
        Button selectAll=button("全选"),clearSelection=button("取消选择"),editOne=button("编辑"),batch=button("设置映射");
        selectAllButton=selectAll;clearButton=clearSelection;editButton=editOne;mappingButton=batch;
        for(Button button:new Button[]{selectAll,clearSelection,editOne,batch}){button.setMinWidth(0);button.setMinimumWidth(0);button.setTextSize(12);button.setPadding(0,0,0,0);actions.addView(button,new LinearLayout.LayoutParams(0,dp(48),1));}
        selectAll.setOnClickListener(v->{for(AppScanner.AppEntry app:visible)selectedApps.add(app.getComponent());applyFilter();});clearSelection.setOnClickListener(v->{selectedApps.clear();applyFilter();});
        editOne.setOnClickListener(v->{if(selectedApps.size()!=1){Toast.makeText(this,"请选择一个应用",Toast.LENGTH_SHORT).show();return;}for(AppScanner.AppEntry app:all)if(selectedApps.contains(app.getComponent())){edit(app);break;}});batch.setOnClickListener(v->batchEdit());
        all.addAll(new AppScanner(this).scan());all.removeIf(a->PackManager.isManagedPackage(a.packageName));
        if(state!=null){String key=state.getString("pending");ArrayList<String> saved=state.getStringArrayList("selected_apps");if(saved!=null)selectedApps.addAll(saved);for(AppScanner.AppEntry a:all)if(a.getComponent().equals(key))pending=a;search.setText(state.getString("query",""));filter.setSelection(Math.max(0,Math.min(4,state.getInt("filter",0))));}
        Set<String> available=new HashSet<>();for(AppScanner.AppEntry app:all)available.add(app.getComponent());selectedApps.retainAll(available);
        adapter=new BaseAdapter(){public int getCount(){return visible.size();}public Object getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}public View getView(int p,View convert,ViewGroup parent){AppScanner.AppEntry a=visible.get(p);return row(a,convert);}};list.setAdapter(adapter);configureViewMode();list.setOnItemClickListener((parent,v,p,id)->{if(!importing)toggleSelection(visible.get(p));});
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){applyFilter();}public void afterTextChanged(Editable e){}});
        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){applyFilter();}public void onNothingSelected(AdapterView<?> p){}});applyFilter();
    }
    private void importCustomAsync(AppScanner.AppEntry app,android.net.Uri uri)
    {
        if(importing || config==null || importExecutor.isShutdown())return;
        importing=true;updateActions();
        importExecutor.execute(()->{
            Exception failure=null;
            try{config.importCustom(app,uri);}catch(Exception e){failure=e;}
            Exception result=failure;
            runOnUiThread(()->{
                importing=false;
                if(isDestroyed()||isFinishing())return;
                updateActions();
                if(result!=null)error(result);
                else{changed();Toast.makeText(this,"自定义 PNG 已保存",Toast.LENGTH_SHORT).show();}
            });
        });
    }

    @Override public void onBackPressed()
    {
        if(importing){Toast.makeText(this,"正在导入图片",Toast.LENGTH_SHORT).show();return;}
        super.onBackPressed();
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);return t;}
    private Button button(String s){com.google.android.material.button.MaterialButton b=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(s);b.setAllCaps(false);b.setCornerRadius(dp(12));return b;}
    private void setOptions(Spinner s,String[] choices){ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,choices);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);}
    private void configureViewMode()
    {
        if(appGrid==null)return;
        int first=appGrid.getFirstVisiblePosition();
        appGrid.setNumColumns(listMode?1:GridView.AUTO_FIT);
        appGrid.setColumnWidth(dp(136));
        viewMode.setText(listMode?"网格":"列表");
        if(adapter!=null){adapter.notifyDataSetChanged();appGrid.setSelection(first);}
    }
    private void updateActions()
    {
        if(editButton==null)return;
        boolean enabled=!importing;
        editButton.setEnabled(enabled&&selectedApps.size()==1);
        mappingButton.setEnabled(enabled&&!selectedApps.isEmpty());
        clearButton.setEnabled(enabled&&!selectedApps.isEmpty());
        selectAllButton.setEnabled(enabled&&!visible.isEmpty()&&visible.stream().anyMatch(app->!selectedApps.contains(app.getComponent())));
        viewMode.setEnabled(enabled);
    }
    private void applyFilter()
    {
        if(adapter==null)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int f=filter.getSelectedItemPosition();
        visible.clear();
        for(AppScanner.AppEntry a:all){
            int mode=config.getMode(a);
            boolean match=generator.isMatched(a);
            if(!(a.name+" "+a.packageName+" "+a.activityName).toLowerCase(Locale.ROOT).contains(q))continue;
            if(f==1&&!(mode==IconConfig.AUTO&&match)||f==2&&!(mode==IconConfig.GENERATED||mode==IconConfig.AUTO&&!match)||f==3&&!(mode==IconConfig.THEME||mode==IconConfig.CUSTOM)||f==4&&mode!=IconConfig.ORIGINAL)continue;
            visible.add(a);
        }
        count.setText("显示 "+visible.size()+"/"+all.size()+" · 已选 "+selectedApps.size());
        adapter.notifyDataSetChanged();
        updateActions();
    }
    private static final class Tile
    {
        final ImageView image,original;
        final TextView name,mode,detail;
        final boolean list;
        Tile(ImageView image,ImageView original,TextView name,TextView mode,TextView detail,boolean list){this.image=image;this.original=original;this.name=name;this.mode=mode;this.detail=detail;this.list=list;}
    }
    private int themeColor(int attr)
    {
        android.util.TypedValue value=new android.util.TypedValue();
        getTheme().resolveAttribute(attr,value,true);
        return value.resourceId==0?value.data:androidx.core.content.ContextCompat.getColor(this,value.resourceId);
    }
    private ImageView previewImage()
    {
        ImageView view=new ImageView(this);view.setScaleType(ImageView.ScaleType.FIT_CENTER);return view;
    }
    private View row(AppScanner.AppEntry a,View recycled)
    {
        com.google.android.material.card.MaterialCardView card;
        Tile tile;
        if(recycled instanceof com.google.android.material.card.MaterialCardView&&recycled.getTag() instanceof Tile&&((Tile)recycled.getTag()).list==listMode){
            card=(com.google.android.material.card.MaterialCardView)recycled;tile=(Tile)card.getTag();
        }else{
            card=new com.google.android.material.card.MaterialCardView(this);
            card.setRadius(dp(16));card.setCardElevation(0);
            card.setLayoutParams(new AbsListView.LayoutParams(-1,dp(listMode?96:156)));
            LinearLayout content=new LinearLayout(this);content.setOrientation(listMode?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);content.setGravity(android.view.Gravity.CENTER);content.setPadding(dp(8),dp(8),dp(8),dp(8));
            ImageView image=previewImage(),original=previewImage();
            TextView name=label("",14),mode=label("",12),detail=label("",11);
            name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);detail.setSingleLine(true);detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(listMode){
                LinearLayout before=column();before.setGravity(android.view.Gravity.CENTER);before.addView(original,new LinearLayout.LayoutParams(dp(48),dp(48)));before.addView(label("原生",10));content.addView(before);
                LinearLayout info=column();info.setPadding(dp(12),0,dp(12),0);info.addView(name);info.addView(detail);info.addView(mode);content.addView(info,new LinearLayout.LayoutParams(0,-2,1));
                LinearLayout after=column();after.setGravity(android.view.Gravity.CENTER);after.addView(image,new LinearLayout.LayoutParams(dp(48),dp(48)));after.addView(label("生成",10));content.addView(after);
            }else{
                content.addView(image,new LinearLayout.LayoutParams(dp(66),dp(66)));
                name.setGravity(android.view.Gravity.CENTER);mode.setGravity(android.view.Gravity.CENTER);mode.setMaxLines(2);
                content.addView(name,new LinearLayout.LayoutParams(-1,-2));content.addView(mode,new LinearLayout.LayoutParams(-1,-2));
            }
            card.addView(content,new FrameLayout.LayoutParams(-1,-1));
            tile=new Tile(image,original,name,mode,detail,listMode);card.setTag(tile);
        }
        String key=a.getComponent();
        Bitmap bitmap=previews.get(key);
        tile.image.setTag(key);
        if(bitmap!=null)tile.image.setImageBitmap(bitmap);
        else{tile.image.setImageResource(R.drawable.iconomorph_launcher);loadPreview(a,tile.image,key);}
        if(listMode){
            String originalKey="original:"+key;tile.original.setTag(originalKey);
            Bitmap original=originals.get(originalKey);
            if(original!=null)tile.original.setImageBitmap(original);
            else{tile.original.setImageResource(R.drawable.iconomorph_launcher);loadPreview(a,tile.original,originalKey);}
        }
        boolean selected=selectedApps.contains(key);
        card.setStrokeWidth(dp(selected?2:1));
        card.setStrokeColor(themeColor(selected?com.google.android.material.R.attr.colorPrimary:com.google.android.material.R.attr.colorOutline));
        card.setCardBackgroundColor(themeColor(selected?com.google.android.material.R.attr.colorSecondaryContainer:com.google.android.material.R.attr.colorSurface));
        tile.name.setText((selected?"✓ ":"")+a.name);
        tile.detail.setText(a.packageName);
        tile.mode.setText(config.getModeName(a)+(config.getMode(a)==IconConfig.AUTO?(generator.isMatched(a)?" · 已匹配":" · 待合成"):""));
        card.setContentDescription((selected?"已选中，":"")+a.name+"，"+a.packageName+"，"+config.getModeName(a));
        return card;
    }
    private void loadPreview(AppScanner.AppEntry app,ImageView image,String key)
    {
        if (failedPreviews.contains(key) || previewExecutor.isShutdown()) return;
        java.util.List<java.lang.ref.WeakReference<ImageView>> targets=previewTargets.computeIfAbsent(key,k->new ArrayList<>());
        targets.removeIf(ref->ref.get()==null||ref.get()==image);
        targets.add(new java.lang.ref.WeakReference<>(image));
        if (!loadingPreviews.add(key)) return;
        int generation=previewGeneration;
        try{previewExecutor.execute(()->{
            if(generation!=previewGeneration)return;
            Bitmap result=null;
            IconGenerator worker=null;
            try
            {
                if(key.startsWith("original:"))result=new IconExtractor(getApplicationContext()).extract(app,96);
                else{worker=new IconGenerator(getApplicationContext(),selectedTheme);result=worker.generate(app);}
                if(result!=null && Math.max(result.getWidth(),result.getHeight())>192)
                {
                    float factor=192f/Math.max(result.getWidth(),result.getHeight());
                    Bitmap scaled=Bitmap.createScaledBitmap(result,Math.max(1,Math.round(result.getWidth()*factor)),Math.max(1,Math.round(result.getHeight()*factor)),true);
                    if(scaled!=result)result.recycle();
                    result=scaled;
                }
            }
            catch(RuntimeException ignored)
            {
                if(result!=null)result.recycle();
                result=null;
            }
            finally
            {
                if(worker!=null)worker.release();
            }
            Bitmap bitmap=result;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()||generation!=previewGeneration)
                {
                    if(bitmap!=null)bitmap.recycle();
                    return;
                }
                loadingPreviews.remove(key);
                java.util.List<java.lang.ref.WeakReference<ImageView>> targetsForKey=previewTargets.remove(key);
                if(bitmap==null)
                {
                    failedPreviews.add(key);
                    return;
                }
                if(key.startsWith("original:"))originals.put(key,bitmap);else previews.put(key,bitmap);
                if(targetsForKey!=null)
                {
                    for(java.lang.ref.WeakReference<ImageView> ref:targetsForKey)
                    {
                        ImageView target=ref.get();
                        if(target!=null && key.equals(target.getTag()))target.setImageBitmap(bitmap);
                    }
                }
            });
        });}catch(java.util.concurrent.RejectedExecutionException e){loadingPreviews.remove(key);previewTargets.remove(key);if(appGrid!=null){appGrid.removeCallbacks(retryVisible);appGrid.postDelayed(retryVisible,250);}}
    }
    private void changed(){if(appGrid!=null)appGrid.removeCallbacks(retryVisible);previewExecutor.getQueue().clear();previewGeneration++;loadingPreviews.clear();failedPreviews.clear();previewTargets.clear();previews.evictAll();applyFilter();}
    private void error(Exception e){Toast.makeText(this,"操作失败："+e.getMessage(),Toast.LENGTH_LONG).show();}
    private void toggleSelection(AppScanner.AppEntry app){String key=app.getComponent();if(!selectedApps.add(key))selectedApps.remove(key);applyFilter();}
    private void batchEdit(){
        if(importing)return;
        List<AppScanner.AppEntry> targets=new ArrayList<>();
        for(AppScanner.AppEntry app:all)if(selectedApps.contains(app.getComponent()))targets.add(app);
        if(targets.isEmpty()){Toast.makeText(this,"请先选择应用",Toast.LENGTH_SHORT).show();return;}
        String[] choices={"恢复默认配置","强制合成","保留原生","统一指定素材"};
        new AlertDialog.Builder(this).setTitle("批量设置 "+targets.size()+" 个启动入口").setItems(choices,(d,w)->{
            if(w==3){chooseMaterial(name->{
                new AlertDialog.Builder(this).setMessage("为 "+targets.size()+" 个应用指定 "+name+"？").setNegativeButton("取消",null).setPositiveButton("确认",(a,b)->{
                    for(AppScanner.AppEntry entry:targets)config.save(entry,IconConfig.THEME,name,config.getScale(entry),config.hasScaleOverride(entry));
                    selectedApps.clear();changed();
                }).show();
            });return;}
            new AlertDialog.Builder(this).setMessage("确认对 "+targets.size()+" 个应用执行："+choices[w]).setNegativeButton("取消",null).setPositiveButton("确认",(a,b)->{
                for(AppScanner.AppEntry entry:targets){
                    if(w==0)config.reset(entry);
                    else config.save(entry,w==1?IconConfig.GENERATED:IconConfig.ORIGINAL,null,config.getScale(entry),config.hasScaleOverride(entry));
                }
                selectedApps.clear();changed();
            }).show();
        }).setNegativeButton("取消",null).show();
    }
    private void edit(AppScanner.AppEntry app){
        if(importing)return;ScrollView scroll=new ScrollView(this);LinearLayout content=column();content.setPadding(dp(18),dp(8),dp(18),dp(8));scroll.addView(content);content.addView(label(app.packageName+"\n"+app.activityName,12));
        LinearLayout images=new LinearLayout(this);images.setGravity(android.view.Gravity.CENTER);ImageView orig=new ImageView(this),finalIcon=new ImageView(this);for(ImageView image:new ImageView[]{orig,finalIcon}){image.setScaleType(ImageView.ScaleType.FIT_CENTER);images.addView(image,new LinearLayout.LayoutParams(dp(112),dp(112)));}content.addView(label("原生图标  /  生成预览",14));content.addView(images);Bitmap original=new IconExtractor(this).extract(app,192);orig.setImageBitmap(original);
        Spinner mode=new Spinner(this);setOptions(mode,modes);content.addView(mode);mode.setSelection(config.getMode(app));final String[] chosen={config.getThemeIcon(app)};TextView selected=label(chosen[0]==null?"未指定素材":chosen[0],13);content.addView(selected);
        Button choose=button("从主题素材中选择");content.addView(choose);TextView scaleLabel=label("",14);content.addView(scaleLabel);SeekBar scale=new SeekBar(this);scale.setMax(190);scale.setProgress(Math.round(config.getScale(app)*100)-10);content.addView(scale);
        TextView note=label("缩放仅影响自动合成和强制合成。修改保存后，需要重新生成并应用图标包。",12);content.addView(note);
        final Bitmap[] rendered={null};
        final boolean[] dismissed={false};
        final boolean[] overrideScale={config.hasScaleOverride(app)};
        android.widget.CheckBox inherit=new android.widget.CheckBox(this);inherit.setText("使用主题默认缩放");inherit.setChecked(!overrideScale[0]);content.addView(inherit);
        CompositionSettings geometry=config.getComposition(app);
        CheckBox geometryInherit=new CheckBox(this);geometryInherit.setText("继承全局偏移、旋转与透明度");geometryInherit.setChecked(!config.hasGeometryOverride(app));content.addView(geometryInherit);
        int[] lower={-50,-50,-180,0},upper={50,50,180,100},initial={geometry.x,geometry.y,geometry.rotation,geometry.opacity};
        String[] names={"水平偏移 (%)","垂直偏移 (%)","旋转 (°)","透明度 (%)"};
        SeekBar[] geometryBars=new SeekBar[4];
        TextView[] geometryLabels=new TextView[4];
        for(int i=0;i<4;i++){geometryLabels[i]=label(names[i],13);content.addView(geometryLabels[i]);geometryBars[i]=new SeekBar(this);geometryBars[i].setMax(upper[i]-lower[i]);geometryBars[i].setProgress(initial[i]-lower[i]);content.addView(geometryBars[i]);}
        java.util.function.Supplier<CompositionSettings> currentGeometry=()->{
            if(geometryInherit.isChecked())return config.getComposition();
            CompositionSettings g=config.getComposition();
            return new CompositionSettings(g.size,geometryBars[0].getProgress()-50,geometryBars[1].getProgress()-50,geometryBars[2].getProgress()-180,geometryBars[3].getProgress(),g.pattern,g.mask,g.border,g.adaptiveMode);
        };
        Runnable renderPreview=()->{if(dismissed[0]||isDestroyed()||isFinishing())return;int m=mode.getSelectedItemPosition();float value=(scale.getProgress()+10)/100f;Bitmap next=null;try{next=generator.preview(app,m,chosen[0],value,currentGeometry.get());}catch(Exception ignored){}finalIcon.setImageBitmap(next);rendered[0]=next;};
        Runnable preview=()->{if(dismissed[0])return;for(int i=0;i<4;i++){geometryBars[i].setEnabled(!geometryInherit.isChecked());geometryLabels[i].setText(names[i]+"："+(geometryBars[i].getProgress()+lower[i]));}int m=mode.getSelectedItemPosition();float value=(scale.getProgress()+10)/100f;scaleLabel.setText("合成缩放："+Math.round(value*100)+"%");choose.setEnabled(m==IconConfig.THEME);scale.setEnabled(overrideScale[0]&&(m==IconConfig.AUTO||m==IconConfig.GENERATED));finalIcon.removeCallbacks(renderPreview);finalIcon.postDelayed(renderPreview,90);};
        geometryInherit.setOnCheckedChangeListener((v,checked)->preview.run());
        for(SeekBar bar:geometryBars)bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean user){preview.run();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        inherit.setOnCheckedChangeListener((v,checked)->{overrideScale[0]=!checked;if(checked)scale.setProgress(Math.round(config.getDefaultScale()*100)-10);preview.run();});
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){preview.run();}public void onNothingSelected(AdapterView<?> p){}});scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean from){preview.run();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        choose.setOnClickListener(v->chooseMaterial(name->{chosen[0]=name;selected.setText(name);preview.run();}));
        Button alias=button("设置该包名的自动匹配规则");content.addView(alias);
        alias.setOnClickListener(v->chooseMaterial(name->{config.setAlias(app.packageName,name);changed();preview.run();Toast.makeText(this,"自动匹配规则已保存",Toast.LENGTH_SHORT).show();}));
        Button clearAlias=button("删除该包名的自定义规则");content.addView(clearAlias);
        clearAlias.setOnClickListener(v->{config.setAlias(app.packageName,null);changed();preview.run();});
        Button custom=button("导入自定义 PNG（立即保存）");content.addView(custom);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(app.name).setView(scroll).setNegativeButton("取消",null).setNeutralButton("恢复默认",(d,w)->{config.reset(app);changed();}).setPositiveButton("保存",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{int m=mode.getSelectedItemPosition();if(m==IconConfig.THEME&&!theme.contains(chosen[0])){Toast.makeText(this,"请选择主题素材",Toast.LENGTH_SHORT).show();return;}if(m==IconConfig.CUSTOM&&(config.customFile(app)==null||!config.customFile(app).isFile())){Toast.makeText(this,"请先导入 PNG",Toast.LENGTH_SHORT).show();return;}config.save(app,m,chosen[0],(scale.getProgress()+10)/100f,overrideScale[0]);config.saveGeometry(app,currentGeometry.get(),!geometryInherit.isChecked());changed();dialog.dismiss();}));
        custom.setOnClickListener(v->{pending=app;dialog.dismiss();try{picker.launch(new String[]{"image/png"});}catch(Exception e){pending=null;error(e);}});dialog.setOnDismissListener(d->{dismissed[0]=true;finalIcon.removeCallbacks(renderPreview);orig.setImageDrawable(null);finalIcon.setImageDrawable(null);rendered[0]=null;});dialog.show();preview.run();
    }
    private interface Selection{void select(String name);}
    private void chooseMaterial(Selection callback){List<String> allNames=theme.getIconNames(),names=new ArrayList<>(allNames);LinearLayout content=column();content.setPadding(dp(12),dp(8),dp(12),dp(8));EditText query=new EditText(this);query.setSingleLine(true);query.setHint("搜索素材文件名");content.addView(query);ListView list=new ListView(this);content.addView(list,new LinearLayout.LayoutParams(-1,dp(380)));LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(8*1024*1024){@Override protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}};
        BaseAdapter a=new BaseAdapter(){public int getCount(){return names.size();}public Object getItem(int p){return names.get(p);}public long getItemId(int p){return p;}public View getView(int p,View old,ViewGroup parent){String name=names.get(p);LinearLayout row=new LinearLayout(IconManagerActivity.this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);ImageView icon=new ImageView(IconManagerActivity.this);row.addView(icon,new LinearLayout.LayoutParams(dp(52),dp(52)));Bitmap b=cache.get(name);if(b==null){b=theme.getThumbnail(name,128);if(b!=null)cache.put(name,b);}icon.setImageBitmap(b);TextView text=label(name,13);text.setPadding(dp(8),0,0,0);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));return row;}};list.setAdapter(a);AlertDialog dlg=new AlertDialog.Builder(this).setTitle("选择原版素材").setView(content).setNegativeButton("取消",null).create();list.setOnItemClickListener((p,v,pos,id)->{callback.select(names.get(pos));dlg.dismiss();});query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int after){}public void onTextChanged(CharSequence s,int st,int before,int c){names.clear();String q=s.toString().toLowerCase(Locale.ROOT);for(String n:allNames)if(n.toLowerCase(Locale.ROOT).contains(q))names.add(n);a.notifyDataSetChanged();}public void afterTextChanged(Editable e){}});dlg.setOnDismissListener(d->cache.evictAll());dlg.show();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);if(pending!=null)state.putString("pending",pending.getComponent());state.putBoolean("list_mode",listMode);state.putStringArrayList("selected_apps",new ArrayList<>(selectedApps));if(search!=null)state.putString("query",search.getText().toString());if(filter!=null)state.putInt("filter",filter.getSelectedItemPosition());}
    @Override protected void onDestroy(){if(appGrid!=null)appGrid.removeCallbacks(retryVisible);previewGeneration++;previewExecutor.shutdownNow();importExecutor.shutdown();loadingPreviews.clear();failedPreviews.clear();previewTargets.clear();if(generator!=null)generator.release();previews.evictAll();originals.evictAll();super.onDestroy();}
}
