package com.aston.alitheme;

import android.os.Bundle;
import android.net.Uri;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import androidx.core.content.ContextCompat;
import android.content.pm.PackageInfo;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import java.util.*;

public class MainActivity extends AppCompatActivity {
    private ThemeStore themes;
    private PackManager packs;
    private ApkInstaller installer;
    private ApkExporter exporter;
    private TextView status,log;
    private LinearLayout panel;
    private ProgressBar progress;
    private Button importButton,selectButton,deleteButton,iconsButton,scaleButton,buildButton,installButton,exportButton,clearButton,uninstallButton,parkButton,refreshButton;
    private boolean busy,picking,monitorRegistered,resumed,pendingInstall;
    private final BroadcastReceiver appChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){if(!busy&&!picking)refresh();}
    };
    private final ActivityResultLauncher<String[]> importPicker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{picking=false;refresh();if(uri!=null)askThemeName(uri);});
    private final ActivityResultLauncher<Intent> exportPicker=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{picking=false;refresh();if(result.getResultCode()==RESULT_OK&&result.getData()!=null&&result.getData().getData()!=null){Uri uri=result.getData().getData();runTask(()->{long bytes=exporter.export(packs.getGeneratedApk(),uri);return "已导出："+format(bytes);},false);}});
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);themes=new ThemeStore(this);packs=new PackManager(this);installer=new ApkInstaller(this);exporter=new ApkExporter(this);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(24),dp(24),dp(24),dp(24));scroll.addView(panel);setContentView(scroll);
        ViewCompat.setOnApplyWindowInsetsListener(scroll,(v,insets)->{androidx.core.graphics.Insets b=insets.getInsets(WindowInsetsCompat.Type.systemBars());v.setPadding(b.left,b.top,b.right,b.bottom);return insets;});
        TextView title=text("Iconomorph",30);title.setTypeface(null,android.graphics.Typeface.BOLD);text("用户主题与图标包管理器",16);status=text("",16);status.setTextIsSelectable(true);
        importButton=button("导入主题 ZIP",()->{try{picking=true;refresh();importPicker.launch(new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});}catch(Exception e){picking=false;refresh();append(e.getMessage());}});
        selectButton=button("切换已导入主题",this::selectTheme);
        deleteButton=button("删除当前主题",this::deleteTheme);
        iconsButton=button("应用图标管理",()->startActivity(new Intent(this,IconManagerActivity.class)));
        scaleButton=button("主题默认缩放设置",this::showDefaultScale);
        buildButton=button("生成并安装图标包",()->runTask(()->{packs.build(this::postLog);return packs.getFailedCount()==0?"图标包生成成功":"图标包已生成，有 "+packs.getFailedCount()+" 个图标失败，请检查后重新生成";},true));
        installButton=button("安装 / 更新已生成 APK",this::install);
        parkButton=button("打开主题公园",()->{try{if(!installer.openThemePark())append("未找到主题公园");}catch(Exception e){append(e.getMessage());}});
        exportButton=button("导出图标包 APK",this::export);
        clearButton=button("清理生成数据",()->new AlertDialog.Builder(this).setTitle("清理生成数据").setMessage("删除生成的 APK、预览测试文件及缓存。保留导入主题、自定义图片、签名密钥及已安装图标包。").setNegativeButton("取消",null).setPositiveButton("清理",(d,w)->runTask(()->"已释放："+format(packs.clearCache()),false)).show());
        uninstallButton=button("卸载图标包",()->{try{installer.uninstall(PackManager.PACKAGE_NAME);}catch(Exception e){append(e.getMessage());}});
        refreshButton=button("刷新状态",this::refresh);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);panel.addView(progress);text("运行日志",18);log=text("",14);log.setTextIsSelectable(true);refresh();
    }
    private void showDefaultScale(){
        if(busy||picking)return;
        ThemeStore.Theme theme=themes.active();
        if(theme==null){append("请先导入主题");return;}
        IconConfig config=new IconConfig(this,theme);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(24),dp(8),dp(24),dp(8));
        TextView value=new TextView(this);SeekBar bar=new SeekBar(this);bar.setMax(190);bar.setProgress(Math.round(config.getDefaultScale()*100)-10);
        value.setText("默认合成缩放："+(bar.getProgress()+10)+"%");content.addView(value);content.addView(bar);
        TextView tip=new TextView(this);tip.setText("仅影响未设置独立缩放的自动合成图标，专属及自定义图片不变。保存后重新生成。");content.addView(tip);
        ImageView image=new ImageView(this);
        LinearLayout.LayoutParams previewParams=new LinearLayout.LayoutParams(dp(112),dp(112));previewParams.gravity=android.view.Gravity.CENTER_HORIZONTAL;content.addView(image,0,previewParams);
        IconRenderer previewRenderer=new IconRenderer(new ThemeResources(theme));
        android.graphics.Bitmap original=new IconExtractor(this).toBitmap(getDrawable(R.drawable.iconomorph_launcher),192);
        final android.graphics.Bitmap[] rendered={null};
        Runnable preview=()->{
            previewRenderer.setScale((bar.getProgress()+10)/100f);
            android.graphics.Bitmap next=previewRenderer.render(original);
            image.setImageBitmap(next);
            if(rendered[0]!=null)rendered[0].recycle();
            rendered[0]=next;
        };
        preview.run();
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean fromUser){value.setText("默认合成缩放："+(progress+10)+"%");preview.run();}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        AlertDialog scaleDialog=new AlertDialog.Builder(this).setTitle("当前主题默认缩放").setView(content).setNegativeButton("取消",null).setNeutralButton("恢复50%",(d,w)->{config.setDefaultScale(0.5f);append("默认缩放已恢复，请重新生成");}).setPositiveButton("保存",(d,w)->{config.setDefaultScale((bar.getProgress()+10)/100f);append("默认缩放已保存，请重新生成");}).create();
        scaleDialog.setOnDismissListener(d->{image.setImageDrawable(null);if(rendered[0]!=null)rendered[0].recycle();if(original!=null)original.recycle();previewRenderer.release();});
        scaleDialog.show();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setPadding(0,dp(8),0,dp(8));panel.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);panel.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->r.run());return b;}
    private void askThemeName(Uri uri){EditText input=new EditText(this);input.setSingleLine(true);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});input.setHint("例如：我的图标主题");AlertDialog dialog=new AlertDialog.Builder(this).setTitle("主题名称").setView(input).setNegativeButton("取消",null).setPositiveButton("导入",null).create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String name=input.getText().toString().trim();if(name.isEmpty()){input.setError("请输入名称");return;}dialog.dismiss();runTask(()->{ThemeStore.Theme theme=themes.importZip(uri,name);return "已导入并启用："+theme.name+"，PNG 数量："+new ThemeResources(theme).getCount();},false);}));dialog.show();}
    private void selectTheme(){List<ThemeStore.Theme> list=themes.list();if(list.isEmpty())return;String[] names=new String[list.size()];for(int i=0;i<names.length;i++)names[i]=list.get(i).name;new AlertDialog.Builder(this).setTitle("选择主题").setItems(names,(d,w)->{themes.select(list.get(w));append("当前主题："+list.get(w).name+"；请重新生成图标包");refresh();}).show();}
    private void deleteTheme(){ThemeStore.Theme theme=themes.active();if(theme==null)return;new AlertDialog.Builder(this).setTitle("删除主题").setMessage("将删除「"+theme.name+"」及其自定义 PNG，不会卸载已安装的图标包。此操作不可撤销。").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->runTask(()->{themes.remove(theme);return "主题已删除";},false)).show();}
    private void install(){try{if(!packs.hasGeneratedApk()){append("请先生成图标包");return;}if(installer.install(packs.getGeneratedApk()))append("已启动系统安装器");else append("授权后请点击安装 / 更新已生成 APK");}catch(Exception e){append("安装失败："+e.getMessage());}}
    private void export(){try{picking=true;refresh();exportPicker.launch(exporter.createExportIntent("IconomorphPack-"+packs.getGeneratedVersionCode()+".apk"));}catch(Exception e){picking=false;refresh();append("导出失败："+e.getMessage());}}
    private interface Job{String run()throws Exception;}
    private void runTask(Job job,boolean installAfter){if(busy||picking)return;busy=true;refresh();new Thread(()->{String result;boolean ok=false;try{result=job.run();ok=true;}catch(Exception e){android.util.Log.e("Iconomorph","Operation failed: "+e.getClass().getSimpleName());result="操作失败："+e.getMessage();}final String message=result;final boolean success=ok;runOnUiThread(()->{if(isDestroyed()||isFinishing())return;busy=false;append(message);refresh();if(success&&installAfter){pendingInstall=true;maybeInstall();}});},"Iconomorph-worker").start();}
    private void maybeInstall()
    {
        if(!resumed||!pendingInstall||isFinishing()||isDestroyed())return;
        pendingInstall=false;
        if(packs.getFailedCount()==0){install();return;}
        new AlertDialog.Builder(this).setTitle("部分图标未生成")
                .setMessage("未生成的图标将保留原生表现（取决于启动器）。是否安装当前图标包？")
                .setNegativeButton("取消",null).setPositiveButton("安装",(d,w)->install()).show();
    }
    private void postLog(String s){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())append(s);});}
    private void append(String s){if(log!=null){log.append(String.valueOf(s)+"\n");if(log.length()>16000)log.setText(log.getText().subSequence(log.length()-12000,log.length()));}}
    private String format(long bytes){return bytes>=1048576?String.format(Locale.ROOT,"%.2f MB",bytes/1048576.0):bytes>=1024?String.format(Locale.ROOT,"%.2f KB",bytes/1024.0):bytes+" B";}
    private void refresh(){if(status==null||progress==null)return;ThemeStore.Theme active=themes.active();boolean enabled=!busy&&!picking;boolean generated=packs.hasGeneratedApk();PackageInfo installed=packs.getInstalledInfo();String installedLabel=installed==null?"未安装":String.valueOf(installed.applicationInfo==null?PackManager.PACKAGE_NAME:installed.applicationInfo.loadLabel(getPackageManager()))+" / "+packs.getInstalledVersionCode();status.setText("当前素材："+(active==null?"未导入":active.name+"（"+new ThemeResources(active).getCount()+" PNG）")+"\n已安装图标包："+installedLabel+"\n本地生成："+(generated?packs.getGeneratedThemeName()+" / "+packs.getMappingCount()+" 个映射 / "+packs.getFailedCount()+" 个失败 / "+format(packs.getGeneratedApkSize()):"无")+"\n应用变更："+(busy?"处理中…":packs.getAppChangeStatus())+"\n生成数据占用："+(busy?"处理中…":format(packs.getCacheSize())));importButton.setEnabled(enabled);selectButton.setEnabled(enabled&&!themes.list().isEmpty());deleteButton.setEnabled(enabled&&active!=null);iconsButton.setEnabled(enabled&&active!=null);scaleButton.setEnabled(enabled&&active!=null);buildButton.setEnabled(enabled&&active!=null);installButton.setEnabled(enabled&&generated);exportButton.setEnabled(enabled&&generated);clearButton.setEnabled(enabled);uninstallButton.setEnabled(enabled&&installed!=null);parkButton.setEnabled(enabled);refreshButton.setEnabled(enabled);progress.setVisibility(busy?View.VISIBLE:View.GONE);}
    @Override protected void onStart(){
        super.onStart();
        IntentFilter filter=new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addDataScheme("package");
        ContextCompat.registerReceiver(this,appChanges,filter,ContextCompat.RECEIVER_NOT_EXPORTED);
        monitorRegistered=true;
    }
    @Override protected void onStop(){
        if(monitorRegistered){unregisterReceiver(appChanges);monitorRegistered=false;}
        super.onStop();
    }
    @Override protected void onResume(){super.onResume();resumed=true;refresh();maybeInstall();}
    @Override protected void onPause(){resumed=false;super.onPause();}
    @Override public void onBackPressed(){if(busy){Toast.makeText(this,"请等待当前文件操作结束",Toast.LENGTH_SHORT).show();return;}super.onBackPressed();}
}
