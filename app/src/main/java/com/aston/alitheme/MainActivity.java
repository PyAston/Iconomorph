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
    private WorkspaceLayout workspace;
    private TextView themeSummary,iconSummary,compositionSummary,materialSummary,packSummary;
    private Button dashboardBuild;
    private CatalogView themeCatalog,editorCatalog,materialCatalog,packCatalog;
    private Button editorBuild,editorInstall,editorExport,editorPark;
    private TextView editorStatus;
    private LinearLayout compositionHost;
    private CompositionDialog compositionEditor;
    private String editorThemeId;
    private ProgressBar progress;
    private Button assetsButton,backupButton,restoreButton,templateButton,folderButton,renameButton,copyButton,importButton,deleteButton,iconsButton,scaleButton,buildButton,installButton,exportButton,clearButton,uninstallButton,parkButton,refreshButton;
    private boolean busy,picking,monitorRegistered,resumed,pendingInstall;
    private final BroadcastReceiver appChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){if(!busy&&!picking)refresh();}
    };
    private final ActivityResultLauncher<String[]> importPicker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{picking=false;refresh();if(uri!=null)askThemeName(uri);});
    private final ActivityResultLauncher<Uri> folderPicker=registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(),uri->{picking=false;refresh();if(uri!=null)confirmFolderImport(uri);});
    private final ActivityResultLauncher<String> backupPicker=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"),uri->{picking=false;refresh();if(uri!=null){ThemeStore.Theme theme=themes.active();if(theme!=null)runTask(()->{new ThemeArchive(this).backup(theme,uri);return "主题备份完成";},false);}});
    private final ActivityResultLauncher<String[]> restorePicker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{picking=false;refresh();if(uri!=null)runTask(()->{ThemeStore.Theme theme=new ThemeArchive(this).restore(uri);return "已恢复为新主题："+theme.name;},false);});
    private String materialTarget,materialThemeId;
    private final ActivityResultLauncher<String[]> materialPicker=registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(),uris->{
        picking=false;refresh();
        ThemeStore.Theme theme=themes.active();
        String target=materialTarget,id=materialThemeId;materialTarget=null;materialThemeId=null;
        if(theme==null||!theme.id.equals(id)||uris==null||uris.isEmpty())return;
        if(target!=null&&uris.size()!=1){append("替换素材时请选择一张 PNG");return;}
        runTask(()->{
            MaterialStore store=new MaterialStore(this,theme);
            int success=0,failed=0;
            for(Uri uri:uris){
                try{
                    String name=target;
                    if(name==null){
                        try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
                            if(cursor==null||!cursor.moveToFirst())throw new java.io.IOException("无法读取文件名");
                            name=cursor.getString(0);
                        }
                    }
                    store.put(uri,name,target!=null);success++;
                }catch(Exception e){failed++;}
            }
            return "素材保存："+success+"，失败："+failed+"；请重新生成图标包";
        },false);
    });
    private final ActivityResultLauncher<Intent> exportPicker=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{picking=false;refresh();if(result.getResultCode()==RESULT_OK&&result.getData()!=null&&result.getData().getData()!=null){Uri uri=result.getData().getData();runTask(()->{long bytes=exporter.export(packs.getGeneratedApk(),uri);return "已导出："+format(bytes);},false);}});
    @Override protected void onCreate(Bundle state){
        SettingsDialog.applyAppearance(this);
        super.onCreate(state);if(state!=null){materialTarget=state.getString("material_target");materialThemeId=state.getString("material_theme_id");}themes=new ThemeStore(this);packs=new PackManager(this);installer=new ApkInstaller(this);exporter=new ApkExporter(this);
        workspace=new WorkspaceLayout(this);
        workspace.onSettings(()->{if(!busy&&!picking)new SettingsDialog(this).show();});
        setContentView(workspace);
        ViewCompat.setOnApplyWindowInsetsListener(workspace,(v,insets)->{
            androidx.core.graphics.Insets bars=insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        panel=workspace.page(0);
        section(getString(R.string.current_state));
        status=text("",16);status.setTextIsSelectable(true);
        dashboardBuild=button(getString(R.string.build_install),()->buildButton.performClick());
        button(getString(R.string.go_themes),()->workspace.select(1));
        button(getString(R.string.go_apps),()->workspace.select(2));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);panel.addView(progress);
        section(getString(R.string.logs));log=text("",14);log.setTextIsSelectable(true);

        panel=workspace.page(1);
        section(getString(R.string.active_theme));themeSummary=text("",16);
        themeCatalog=new CatalogView(this,true);panel.addView(themeCatalog);
        section(getString(R.string.create_theme));
        templateButton=button(getString(R.string.template),()->runTask(()->{themes.createTemplate("自定义主题");return "模板已创建";},false));
        panel=workspace.page(1);section(getString(R.string.edit_theme));
        renameButton=button(getString(R.string.rename_theme),()->editThemeName(false));
        copyButton=button(getString(R.string.copy_theme),()->editThemeName(true));
        panel=workspace.page(4);section(getString(R.string.materials));materialSummary=text("",16);
        assetsButton=button(getString(R.string.add_materials),()->{ThemeStore.Theme theme=themes.active();if(theme!=null)pickMaterials(theme,null);});
        materialCatalog=new CatalogView(this);panel.addView(materialCatalog);
        panel=workspace.page(1);section(getString(R.string.backup_restore));
        backupButton=button(getString(R.string.backup),()->{picking=true;refresh();try{backupPicker.launch("Iconomorph-Theme.zip");}catch(Exception e){picking=false;refresh();append(e.getMessage());}});
        restoreButton=button(getString(R.string.restore),()->{picking=true;refresh();try{restorePicker.launch(new String[]{"application/zip","application/octet-stream"});}catch(Exception e){picking=false;refresh();append(e.getMessage());}});
        panel=workspace.page(5);section(getString(R.string.installed_packs));packSummary=text("",16);
        packCatalog=new CatalogView(this);panel.addView(packCatalog);
        panel=workspace.page(1);section(getString(R.string.delete_theme));
        deleteButton=button(getString(R.string.delete_theme),this::deleteTheme);
        panel=workspace.page(2);
        section(getString(R.string.import_icons));
        importButton=button(getString(R.string.import_zip),()->{try{picking=true;refresh();importPicker.launch(new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});}catch(Exception e){picking=false;refresh();append(e.getMessage());}});
        folderButton=button(getString(R.string.import_folder),()->{try{picking=true;refresh();folderPicker.launch(null);}catch(Exception e){picking=false;refresh();append(e.getMessage());}});
        section(getString(R.string.local_icon_sets));
        editorCatalog=new CatalogView(this,true);panel.addView(editorCatalog);
        iconSummary=text("",14);
        section(getString(R.string.edit_icons));
        iconsButton=button(getString(R.string.manage_icons),()->startActivity(new Intent(this,IconManagerActivity.class)));
        section(getString(R.string.build_section));
        editorBuild=button(getString(R.string.build_install),()->buildButton.performClick());
        editorInstall=button(getString(R.string.install),this::install);
        editorExport=button(getString(R.string.export_apk),this::export);
        editorPark=button(getString(R.string.theme_park),()->parkButton.performClick());
        editorStatus=text("",14);
        panel=workspace.page(3);section(getString(R.string.render_config));compositionSummary=text("",16);
        scaleButton=button(getString(R.string.reload),()->{closeComposition();loadComposition();});
        compositionHost=new LinearLayout(this);compositionHost.setOrientation(LinearLayout.VERTICAL);panel.addView(compositionHost);
        panel=workspace.page(5);section(getString(R.string.build_section));
        buildButton=button(getString(R.string.build_install),()->runTask(()->{packs.build(this::postLog);return packs.getFailedCount()==0?"图标包生成成功":"图标包已生成，有 "+packs.getFailedCount()+" 个图标失败，请检查后重新生成";},true));
        installButton=button(getString(R.string.install),this::install);
        parkButton=button(getString(R.string.theme_park),()->{try{if(!installer.openThemePark())append("未找到主题公园");}catch(Exception e){append(e.getMessage());}});
        exportButton=button(getString(R.string.export_apk),this::export);
        clearButton=button(getString(R.string.clear_cache),()->new AlertDialog.Builder(this).setTitle("清理生成数据").setMessage("删除生成的 APK、预览测试文件及缓存。保留导入主题、自定义图片、签名密钥及已安装图标包。").setNegativeButton("取消",null).setPositiveButton("清理",(d,w)->runTask(()->"已释放："+format(packs.clearCache()),false)).show());
        uninstallButton=button(getString(R.string.uninstall),()->{try{installer.uninstall(packs.getPackageName());}catch(Exception e){append(e.getMessage());}});
        panel=workspace.page(0);refreshButton=button(getString(R.string.refresh),this::refresh);
        workspace.onPageChanged(index->{if(index==3)loadComposition();else closeComposition();refreshCatalogs();});
        workspace.onEditorBuild(()->{if(editorBuild.isEnabled())editorBuild.performClick();});
        workspace.select(state==null?0:state.getInt("workspace_page",0));refresh();
    }
    private void confirmFolderImport(Uri uri)
    {
        new AlertDialog.Builder(this).setTitle(R.string.import_folder)
            .setMessage(R.string.batch_folder_help)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.import_folder,(d,w)->runTask(()->{
                ThemeStore.BatchImportResult result=themes.importFolders(uri,this::postLog);
                return getString(R.string.batch_folder_result,result.imported,result.skipped,result.failed);
            },false)).show();
    }
    private void pickMaterials(ThemeStore.Theme theme,String target){
        if(busy||picking)return;
        materialTarget=target;materialThemeId=theme.id;picking=true;refresh();
        try{materialPicker.launch(new String[]{"image/png"});}
        catch(Exception e){picking=false;materialTarget=null;materialThemeId=null;refresh();append(e.getMessage());}
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putString("material_target",materialTarget);state.putString("material_theme_id",materialThemeId);if(workspace!=null)state.putInt("workspace_page",workspace.selected());
    }
    private void showDefaultScale()
    {
        if(busy||picking)return;
        ThemeStore.Theme theme=themes.active();
        if(theme==null){append("请先导入主题");return;}
        new CompositionDialog(this,theme,()->{append("合成设置已保存，请重新生成");refresh();}).show();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setPadding(0,dp(8),0,dp(8));panel.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private void section(String title){TextView heading=text(title,18);heading.setTypeface(null,android.graphics.Typeface.BOLD);heading.setPadding(0,dp(18),0,dp(6));}
    private Button button(String s,Runnable r){com.google.android.material.button.MaterialButton b=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(s);b.setAllCaps(false);b.setCornerRadius(dp(16));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(6);panel.addView(b,lp);b.setOnClickListener(v->r.run());return b;}
    private void askThemeName(Uri uri){EditText input=new EditText(this);input.setSingleLine(true);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});input.setHint("例如：我的图标主题");AlertDialog dialog=new AlertDialog.Builder(this).setTitle("主题名称").setView(input).setNegativeButton("取消",null).setPositiveButton("导入",null).create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String name=input.getText().toString().trim();if(name.isEmpty()){input.setError("请输入名称");return;}dialog.dismiss();runTask(()->{ThemeStore.Theme theme=themes.importZip(uri,name);return "已导入并启用："+theme.name+"，PNG 数量："+new ThemeResources(theme).getCount();},false);}));dialog.show();}
    private void editThemeName(boolean copy){
        ThemeStore.Theme theme=themes.active();if(theme==null)return;
        EditText input=new EditText(this);input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        input.setText(theme.name+(copy?" 副本":""));
        new AlertDialog.Builder(this).setTitle(copy?"复制主题":"重命名主题").setView(input)
            .setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{
                String name=input.getText().toString().trim();
                runTask(()->{if(copy)themes.duplicate(theme,name);else themes.rename(theme,name);return copy?"主题已复制":"主题已重命名";},false);
            }).show();
    }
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
    private void append(String s){if(editorStatus!=null)editorStatus.setText(String.valueOf(s));if(log!=null){log.append(String.valueOf(s)+"\n");if(log.length()>16000)log.setText(log.getText().subSequence(log.length()-12000,log.length()));}}
    private String format(long bytes){return bytes>=1048576?String.format(Locale.ROOT,"%.2f MB",bytes/1048576.0):bytes>=1024?String.format(Locale.ROOT,"%.2f KB",bytes/1024.0):bytes+" B";}
    private void refresh(){if(status==null||progress==null)return;ThemeStore.Theme active=themes.active();boolean enabled=!busy&&!picking;boolean generated=packs.hasGeneratedApk();PackageInfo installed=packs.getInstalledInfo();String installedLabel=installed==null?"未安装":String.valueOf(installed.applicationInfo==null?PackManager.PACKAGE_NAME:installed.applicationInfo.loadLabel(getPackageManager()))+" / "+packs.getInstalledVersionCode();status.setText("当前素材："+(active==null?"未导入":active.name+"（"+new ThemeResources(active).getCount()+" PNG）")+"\n已安装图标包："+installedLabel+"\n本地生成："+(generated?packs.getGeneratedThemeName()+" / "+packs.getMappingCount()+" 个映射 / "+packs.getFailedCount()+" 个失败 / "+format(packs.getGeneratedApkSize()):"无")+"\n应用变更："+(busy?"处理中…":packs.getAppChangeStatus())+"\n生成数据占用："+(busy?"处理中…":format(packs.getCacheSize())));updatePageSummaries(active,installedLabel,generated);refreshCatalogs();if(workspace.selected()==3){if(busy||picking)closeComposition();else loadComposition();}dashboardBuild.setEnabled(enabled&&active!=null);editorBuild.setEnabled(enabled&&active!=null);editorInstall.setEnabled(enabled&&generated);editorExport.setEnabled(enabled&&generated);editorPark.setEnabled(enabled);workspace.setEditorBuildEnabled(enabled&&active!=null);if(busy)editorStatus.setText("处理中…");importButton.setEnabled(enabled);folderButton.setEnabled(enabled);templateButton.setEnabled(enabled);assetsButton.setEnabled(enabled&&active!=null);backupButton.setEnabled(enabled&&active!=null);restoreButton.setEnabled(enabled);renameButton.setEnabled(enabled&&active!=null);copyButton.setEnabled(enabled&&active!=null);deleteButton.setEnabled(enabled&&active!=null);iconsButton.setEnabled(enabled&&active!=null);scaleButton.setEnabled(enabled&&active!=null);buildButton.setEnabled(enabled&&active!=null);installButton.setEnabled(enabled&&generated);exportButton.setEnabled(enabled&&generated);clearButton.setEnabled(enabled);uninstallButton.setEnabled(enabled&&installed!=null);parkButton.setEnabled(enabled);refreshButton.setEnabled(enabled);progress.setVisibility(busy?View.VISIBLE:View.GONE);}
    private void closeComposition()
    {
        if(compositionEditor!=null)compositionEditor.close();
        compositionEditor=null;editorThemeId=null;
        if(compositionHost!=null)compositionHost.removeAllViews();
    }

    private void loadComposition()
    {
        if(compositionHost==null||busy||picking)return;
        ThemeStore.Theme theme=themes.active();
        if(theme==null){closeComposition();return;}
        if(theme.id.equals(editorThemeId))return;
        closeComposition();
        compositionEditor=new CompositionDialog(this,theme,()->{append("合成设置已保存，请重新生成");refresh();});
        compositionHost.addView(compositionEditor.create());
        editorThemeId=theme.id;
    }

    private void refreshCatalogs()
    {
        if(workspace==null||themeCatalog==null||editorCatalog==null||materialCatalog==null||packCatalog==null)return;
        int page=workspace.selected();
        ThemeStore.Theme active=themes.active();
        List<CatalogView.Item> items=new ArrayList<>();
        if(page==1||page==2){
            for(ThemeStore.Theme theme:themes.list()){
                ThemeResources resources=new ThemeResources(theme);
                boolean selected=active!=null&&active.id.equals(theme.id);
                items.add(new CatalogView.Item(theme.id,theme.name,(selected?"当前主题 · ":"")+resources.getCount()+" PNG",resources,"icon_pattern.png",()->{
                    if(busy||picking)return;
                    themes.select(theme);append("当前主题："+theme.name);refresh();
                }));
            }
            if(page==1)themeCatalog.submit(items);else editorCatalog.submit(items);
        }else if(page==4){
            if(active!=null){
                ThemeResources resources=new ThemeResources(active);
                List<String> names=new ArrayList<>(Arrays.asList("icon_pattern.png","icon_mask.png","icon_border.png"));
                names.addAll(resources.getIconNames());
                for(String name:names){
                    String subtitle=resources.contains(name)?(MaterialStore.isLayer(name)?"图层素材":"PNG 素材"):"尚未设置";
                    items.add(new CatalogView.Item(name,name,subtitle,resources,name,()->{
                        if(busy||picking)return;
                        new MaterialDialog(this,active,this::refresh,target->pickMaterials(active,target)).detail(name);
                    }));
                }
            }
            materialCatalog.submit(items);
        }else if(page==5){
            for(PackageInfo info:getPackageManager().getInstalledPackages(0)){
                if(!PackManager.isManagedPackage(info.packageName))continue;
                String name=info.applicationInfo==null?info.packageName:String.valueOf(info.applicationInfo.loadLabel(getPackageManager()));
                items.add(new CatalogView.Item(info.packageName,name,"已安装 · "+info.versionName,null,null,()->{
                    if(busy||picking)return;
                    new AlertDialog.Builder(this).setTitle(name).setMessage(info.packageName+"\n版本："+info.versionName)
                            .setNegativeButton("关闭",null).setPositiveButton("卸载",(d,w)->{try{installer.uninstall(info.packageName);}catch(Exception e){append(e.getMessage());}}).show();
                }));
            }
            packCatalog.submit(items);
        }
    }

    @Override protected void onDestroy(){closeComposition();super.onDestroy();}

    private void updatePageSummaries(ThemeStore.Theme active,String installed,boolean generated)
    {
        String name=active==null?"尚未选择主题":active.name;
        int count=active==null?0:new ThemeResources(active).getCount();
        themeSummary.setText(name+"\n已保存主题："+themes.list().size());
        iconSummary.setText(name+"\n搜索应用、编辑图标模式及执行批量操作。");
        materialSummary.setText(name+"\nPNG 素材："+count+"\n支持新增、替换、重命名及图层编辑。");
        packSummary.setText("当前主题："+name+"\n已安装："+installed+"\n本地 APK："+(generated?format(packs.getGeneratedApkSize()):"尚未生成"));
        if(active==null)compositionSummary.setText("请先创建或导入主题");
        else{
            IconConfig config=new IconConfig(this,active);
            CompositionSettings s=config.getComposition();
            compositionSummary.setText(s.size+" × "+s.size+" px\n默认缩放："+Math.round(config.getDefaultScale()*100)+"%\nPattern "+(s.pattern?"开启":"关闭")+" · Mask "+(s.mask?"开启":"关闭")+" · Border "+(s.border?"开启":"关闭"));
        }
    }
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
    @Override public void onBackPressed(){if(busy){Toast.makeText(this,"请等待当前文件操作结束",Toast.LENGTH_SHORT).show();return;}if(workspace!=null&&workspace.selected()!=0){if(workspace.selected()==3||workspace.selected()==4)workspace.select(2);else workspace.select(0);return;}super.onBackPressed();}
}
