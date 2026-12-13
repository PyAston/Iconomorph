package com.aston.alitheme.ui;
import com.aston.alitheme.data.ThemeStore;
import com.aston.alitheme.data.CompleteThemeStore;
import com.aston.alitheme.data.ThemeArchive;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.data.MaterialStore;
import com.aston.alitheme.data.IconConfig;
import com.aston.alitheme.data.IconPreferences;
import com.aston.alitheme.data.StorageManager;
import com.aston.alitheme.data.IconImportInspector;
import com.aston.alitheme.icon.CompositionSettings;
import com.aston.alitheme.icon.IconAudit;
import com.aston.alitheme.pack.ApkExporter;
import com.aston.alitheme.pack.ApkInstaller;
import com.aston.alitheme.pack.PackManager;
import com.aston.alitheme.R;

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
    private ThemeStore themes; // reusable icon sets (legacy storage retained)
    private CompleteThemeStore projects;
    private LinearLayout projectList,themeSettings,iconSettings;
    private Button projectSettingsButton;
    private TextView projectSettingsSummary;
    private boolean iconSettingsSelected;
    private boolean exportLibraryApks;
    private ArrayList<String> batchExportIds;
    private final ArrayDeque<String> packageQueue=new ArrayDeque<>();
    private boolean queueInstall;
    private String pendingPackage;
    private long pendingVersion;
    private int queueSuccess,queueFailed;
    private final ActivityResultLauncher<Intent> packageAction=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{finishPackageStep(result.getResultCode());});
    private Button storageButton;
    private PackManager packs;
    private ApkInstaller installer;
    private ApkExporter exporter;
    private TextView status,log;
    private DashboardView dashboard;
    private LinearLayout panel;
    private WorkspaceLayout workspace;
    private TextView iconSummary,compositionSummary,materialSummary,packSummary,iconSelectionSummary,projectSelectionSummary,materialSelectionSummary;
    private Button dashboardBuild;
    private CatalogView editorCatalog,materialCatalog,projectCatalog;
    private final Set<String> chosenIcons=new LinkedHashSet<>(),chosenProjects=new LinkedHashSet<>(),chosenMaterials=new LinkedHashSet<>();
    private String materialSelectionId="";
    private final List<Button> iconSingle=new ArrayList<>(),iconMulti=new ArrayList<>(),projectSingle=new ArrayList<>(),projectMulti=new ArrayList<>(),materialSingle=new ArrayList<>(),materialMulti=new ArrayList<>();
    private Button editorPark;
    private TextView editorStatus;
    private LinearLayout compositionHost;
    private CompositionDialog compositionEditor;
    private String editorThemeId;
    private ProgressBar progress;
    private Button assetsButton,restoreButton,templateButton,folderButton,importButton,iconsButton,scaleButton,refreshButton;
    private boolean busy,picking,monitorRegistered,resumed,pendingInstall;
    private String taskMessage="";
    private boolean bypassNavigationGuard,leavePromptOpen;
    private static final java.util.concurrent.ExecutorService WORKER=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicBoolean MUTATION=new java.util.concurrent.atomic.AtomicBoolean(false);
    private final android.os.Handler lifecycleHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable waitForMutation=new Runnable(){public void run(){if(isDestroyed()||isFinishing())return;if(MUTATION.get()){lifecycleHandler.postDelayed(this,250);return;}busy=false;append("上一界面的操作已结束，请检查结果");refresh();}};
    private final java.util.concurrent.ThreadPoolExecutor statusWorker=new java.util.concurrent.ThreadPoolExecutor(1,1,0,java.util.concurrent.TimeUnit.MILLISECONDS,new java.util.concurrent.LinkedBlockingQueue<>());
    private int statusGeneration;
    private java.util.concurrent.Future<?> statusFuture;
    private String changeStatus="尚未检查",cacheStatus="尚未统计",statusThemeId="";
    private boolean selectedStale=true;
    private Runnable deferredAction;
    private final BroadcastReceiver appChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){if(!busy&&!picking)refresh();}
    };
    private final ActivityResultLauncher<String[]> importPicker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{picking=false;refresh();if(uri!=null)inspectIconImport(uri);});
    private final ActivityResultLauncher<String[]> batchImportPicker=registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(),uris->{
        picking=false;refresh();if(uris==null||uris.isEmpty())return;
        if(uris.size()==1)inspectIconImport(uris.get(0));else runTask(()->batchImport(uris,false),false);
    });
    private final ActivityResultLauncher<String[]> batchRestorePicker=registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(),uris->{
        picking=false;refresh();if(uris==null||uris.isEmpty())return;
        runTask(()->batchImport(uris,true),false);
    });
    private final ActivityResultLauncher<Uri> batchBackupFolder=registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(),uri->{
        picking=false;refresh();
        ArrayList<String> ids=batchExportIds;batchExportIds=null;
        if(uri!=null&&ids!=null)runTask(()->backupProjects(uri,ids),false);
    });
    private final ActivityResultLauncher<Uri> folderPicker=registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(),uri->{picking=false;refresh();if(uri!=null)confirmFolderImport(uri);});
    private final ActivityResultLauncher<String> backupPicker=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"),uri->{picking=false;refresh();if(uri!=null){CompleteThemeStore.Project project=projects.active();if(project!=null)runTask(()->{projects.backup(project,uri);return "主题备份完成";},false);}});
    private final ActivityResultLauncher<String[]> restorePicker=registerForActivityResult(new ActivityResultContracts.OpenDocument(),uri->{picking=false;refresh();if(uri!=null)runTask(()->{CompleteThemeStore.Project project=projects.restore(uri);return "已恢复为新主题："+project.name;},false);});
    private final ActivityResultLauncher<String> iconZipPicker=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"),uri->{
        picking=false;refresh();
        ThemeStore.Theme icon=themes.active();
        if(uri!=null&&icon!=null)runTask(()->{new ThemeArchive(this).backup(icon,uri);return "图标 ZIP 已导出";},false);
    });
    private final ActivityResultLauncher<String> libraryPicker=registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"),uri->{
        picking=false;refresh();
        boolean includeApks=exportLibraryApks;
        ArrayList<String> ids=batchExportIds;batchExportIds=null;
        if(uri!=null)runTask(()->{
            List<ThemeStore.Theme> selected=new ArrayList<>();
            for(ThemeStore.Theme icon:themes.list())if(ids==null||ids.contains(icon.id))selected.add(icon);
            return "批量导出完成："+new StorageManager(this).exportIconLibrary(uri,includeApks,selected,this::postLog)+" 套图标";
        },false);
    });
    private String materialTarget,materialThemeId;
    private final ActivityResultLauncher<String[]> materialPicker=registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(),uris->{
        picking=false;refresh();
        String target=materialTarget,id=materialThemeId;materialTarget=null;materialThemeId=null;
        if(uris==null||uris.isEmpty())return;
        ThemeStore.Theme theme=iconById(id);
        if(theme==null){showTaskError("导入失败","原选中的图标资源已不存在");return;}
        if(target!=null&&uris.size()!=1){append("替换素材时请选择一张 PNG");return;}
        runTask(()->{
            MaterialStore store=new MaterialStore(this,theme);
            int success=0,failed=0;
            for(Uri uri:uris){
                String name=target;
                try{
                    if(name==null){
                        try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
                            if(cursor==null||!cursor.moveToFirst())throw new java.io.IOException("无法读取文件名");
                            name=cursor.getString(0);
                        }
                    }
                    store.put(uri,name,true);success++;
                }catch(Exception e){failed++;postLog("素材导入失败："+(name==null?uri.getLastPathSegment():name)+"；"+e.getMessage());}
            }
            return "素材保存："+success+"，失败："+failed+"；请重新生成图标包";
        },false);
    });
    private final ActivityResultLauncher<Intent> exportPicker=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{picking=false;refresh();if(result.getResultCode()==RESULT_OK&&result.getData()!=null&&result.getData().getData()!=null){Uri uri=result.getData().getData();runTask(()->{long bytes=exporter.export(packs.getGeneratedApk(),uri);return "已导出："+format(bytes);},false);}});
    @Override protected void onCreate(Bundle state){
        SettingsDialog.applyAppearance(this);
        super.onCreate(state);if(state!=null){materialTarget=state.getString("material_target");materialThemeId=state.getString("material_theme_id");exportLibraryApks=state.getBoolean("export_library_apks");restoreSelection(state,"chosen_icons",chosenIcons);restoreSelection(state,"chosen_projects",chosenProjects);restoreSelection(state,"chosen_materials",chosenMaterials);materialSelectionId=state.getString("material_selection_id","");batchExportIds=state.getStringArrayList("batch_export_ids");ArrayList<String> queue=state.getStringArrayList("package_queue");if(queue!=null)packageQueue.addAll(queue);queueInstall=state.getBoolean("queue_install");pendingPackage=state.getString("pending_package");pendingVersion=state.getLong("pending_version");queueSuccess=state.getInt("queue_success");queueFailed=state.getInt("queue_failed");}themes=new ThemeStore(this);projects=new CompleteThemeStore(this);packs=new PackManager(this);installer=new ApkInstaller(this);exporter=new ApkExporter(this);
        workspace=new WorkspaceLayout(this);
        workspace.onSettings(()->{if(!busy&&!picking)confirmEditorExit(()->new SettingsDialog(this).show());});
        setContentView(workspace);
        ViewCompat.setOnApplyWindowInsetsListener(workspace,(v,insets)->{
            androidx.core.graphics.Insets bars=insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        panel=workspace.page(0);
        dashboard=new DashboardView(this);
        panel.addView(dashboard,new LinearLayout.LayoutParams(-1,-2));
        dashboardBuild=dashboard.action("图标资源",R.drawable.nav_apps,()->workspace.select(2));
        dashboard.action("主题管理",R.drawable.nav_themes,()->workspace.select(1));
        dashboard.action("导入文件",R.drawable.action_import,()->openMultiple(batchImportPicker));
        dashboard.action("存储管理",R.drawable.nav_settings,this::showStorage);
        status=dashboard.status;
        progress=dashboard.progress;
        log=dashboard.log;

        panel=workspace.page(1);
        ResourceWorkspace projectWorkspace=new ResourceWorkspace(this);panel.addView(projectWorkspace,new LinearLayout.LayoutParams(-1,-2));panel=projectWorkspace.library;
        projectList=new LinearLayout(this);projectList.setOrientation(LinearLayout.VERTICAL);panel.addView(projectList);projectCatalog=new CatalogView(this,true);projectList.addView(projectCatalog);
        selectionControls(projectCatalog,chosenProjects);
        panel=projectWorkspace.inspector;section("主题操作");projectSelectionSummary=text("请选择主题",14);
        templateButton=button("创建空白主题",()->editProject(false,true));
        actionRow(new String[]{"设为当前","重命名"},new Runnable[]{this::activateProject,this::renameProject},new boolean[]{true,true},projectSingle,projectMulti);
        actionRow(new String[]{"复制","删除"},new Runnable[]{()->projectAction(1),()->projectAction(2)},new boolean[]{false,false},projectSingle,projectMulti);
        actionRow(new String[]{"备份"},new Runnable[]{()->projectAction(0)},new boolean[]{false},projectSingle,projectMulti);
        restoreButton=button("恢复主题",()->openMultiple(batchRestorePicker));

        panel=workspace.page(2);
        ResourceWorkspace iconWorkspace=new ResourceWorkspace(this);panel.addView(iconWorkspace,new LinearLayout.LayoutParams(-1,-2));panel=iconWorkspace.library;
        section("图标资源库");
        editorCatalog=new CatalogView(this,true);panel.addView(editorCatalog);
        selectionControls(editorCatalog,chosenIcons);
        panel=iconWorkspace.inspector;section("资源操作");iconSelectionSummary=text("请选择图标资源",14);iconSummary=text("",12);
        actionRow(new String[]{"设为当前","详情","重命名"},new Runnable[]{this::activateIcon,this::iconDetails,this::renameIcon},new boolean[]{true,true,true},iconSingle,iconMulti);
        actionRow(new String[]{"构建","安装"},new Runnable[]{()->iconAction(0),()->iconAction(1)},new boolean[]{false,false},iconSingle,iconMulti);
        actionRow(new String[]{"复制","卸载"},new Runnable[]{()->iconAction(5),()->iconAction(2)},new boolean[]{false,false},iconSingle,iconMulti);
        actionRow(new String[]{"导出","编辑图标","删除"},new Runnable[]{this::selectedExport,()->{activateIcon();workspace.select(3);},()->iconAction(6)},new boolean[]{false,true,false},iconSingle,iconMulti);
        section("导入图标");
        LinearLayout importRow=new LinearLayout(this);panel.addView(importRow);
        importButton=compactButton(importRow,"导入文件",()->openMultiple(batchImportPicker));
        folderButton=compactButton(importRow,"导入目录",()->{try{picking=true;refresh();folderPicker.launch(null);}catch(Exception e){picking=false;refresh();append(e.getMessage());}});
        button("新建图标资源",this::createBlankIcon);
        editorPark=button("打开主题公园",()->{try{if(!installer.openThemePark())append("未找到主题公园");}catch(Exception e){append(e.getMessage());}});
        button("管理残留图标包",this::showOrphanPacks);
        editorStatus=text("",14);

        panel=workspace.page(3);section("合成参数");compositionSummary=text("",16);
        scaleButton=button(getString(R.string.reload),()->confirmEditorExit(()->{closeComposition();loadComposition();}));
        compositionHost=new LinearLayout(this);compositionHost.setOrientation(LinearLayout.VERTICAL);panel.addView(compositionHost);

        panel=workspace.page(4);section("应用映射");materialSummary=text("",14);
        iconsButton=button("编辑应用图标与批量设置",()->startActivity(new Intent(this,IconManagerActivity.class)));
        button("图标适配统计与素材检查",this::showIconAudit);
        ResourceWorkspace materialWorkspace=new ResourceWorkspace(this);panel.addView(materialWorkspace,new LinearLayout.LayoutParams(-1,-2));panel=materialWorkspace.library;
        section("图片素材");
        assetsButton=button("新增 PNG 素材",()->{ThemeStore.Theme icon=themes.active();if(icon!=null)pickMaterials(icon,null);});
        materialCatalog=new CatalogView(this);panel.addView(materialCatalog);
        selectionControls(materialCatalog,chosenMaterials);
        panel=materialWorkspace.inspector;section("素材操作");materialSelectionSummary=text("请选择素材",14);
        actionRow(new String[]{"详情 / 编辑","删除"},new Runnable[]{this::materialDetails,this::batchMaterials},new boolean[]{true,false},materialSingle,materialMulti);

        panel=workspace.page(5);
        LinearLayout settingsTabs=new LinearLayout(this);panel.addView(settingsTabs);
        Button themeTab=new Button(this),iconTab=new Button(this);themeTab.setText("主题");iconTab.setText("图标");
        settingsTabs.addView(themeTab,new LinearLayout.LayoutParams(0,-2,1));settingsTabs.addView(iconTab,new LinearLayout.LayoutParams(0,-2,1));
        themeSettings=new LinearLayout(this);themeSettings.setOrientation(LinearLayout.VERTICAL);panel.addView(themeSettings);
        iconSettings=new LinearLayout(this);iconSettings.setOrientation(LinearLayout.VERTICAL);panel.addView(iconSettings);
        themeTab.setOnClickListener(v->showSettingsTab(false));iconTab.setOnClickListener(v->showSettingsTab(true));
        panel=themeSettings;section("当前主题设置");projectSettingsSummary=text("",14);
        projectSettingsButton=button("主题描述与关联图标",this::configureProject);
        panel=iconSettings;section("当前图标设置");packSummary=text("",14);
        button("图标构建与预览偏好",this::configureIconPreferences);
        button("编辑合成参数",()->workspace.select(3));
        button("管理应用映射与素材",()->workspace.select(4));
        section("存储与备份");
        storageButton=button("存储管理",this::showStorage);
        showSettingsTab(false);
        panel=workspace.page(0);refreshButton=dashboard.refresh;refreshButton.setOnClickListener(v->{if(!busy&&!picking)refresh();});
        workspace.setNavigationGuard(index->{if(bypassNavigationGuard)return true;if(workspace.selected()==3&&index!=3&&compositionEditor!=null&&compositionEditor.hasUnsavedChanges()){confirmEditorExit(()->{bypassNavigationGuard=true;try{workspace.select(index);}finally{bypassNavigationGuard=false;}});return false;}return true;});
        workspace.onPageChanged(index->{if(index==3)loadComposition();else closeComposition();refreshCatalogs();});
        busy=MUTATION.get();picking=state!=null&&state.getBoolean("picker_pending")||pendingPackage!=null;workspace.select(state==null?0:state.getInt("workspace_page",0));refresh();if(busy)lifecycleHandler.postDelayed(waitForMutation,250);
    }
    private Button compactButton(LinearLayout row,String title,Runnable action)
    {
        com.google.android.material.button.MaterialButton button=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(title);button.setAllCaps(false);button.setTextSize(13);int icon=ActionIcons.forLabel(title);if(icon!=0){button.setIconResource(icon);button.setIconSize(dp(16));button.setIconPadding(dp(4));button.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);}button.setMinWidth(0);button.setMinimumWidth(0);button.setPadding(dp(4),0,dp(4),0);button.setCornerRadius(dp(12));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(48),1);params.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(button,params);
        button.setOnClickListener(v->{if(!busy&&!picking)action.run();});
        return button;
    }
    private void actionRow(String[] labels,Runnable[] actions,boolean[] single,List<Button> singles,List<Button> multiples)
    {
        LinearLayout row=new LinearLayout(this);panel.addView(row);
        for(int i=0;i<labels.length;i++){
            final Runnable action=actions[i];
            Button button=compactButton(row,labels[i],action);
            (single[i]?singles:multiples).add(button);
        }
    }
    private void selectionControls(CatalogView catalog,Set<String> selected)
    {
        LinearLayout row=new LinearLayout(this);panel.addView(row);
        Button all=new Button(this),clear=new Button(this);all.setText("全选");clear.setText("取消选择");
        row.addView(all,new LinearLayout.LayoutParams(0,-2,1));row.addView(clear,new LinearLayout.LayoutParams(0,-2,1));
        all.setOnClickListener(v->{if(!busy&&!picking){selected.addAll(catalog.visibleKeys());refreshCatalogs();}});
        clear.setOnClickListener(v->{if(!busy&&!picking){selected.clear();refreshCatalogs();}});
    }
    private List<ThemeStore.Theme> selectedIcons()
    {
        List<ThemeStore.Theme> result=new ArrayList<>();for(ThemeStore.Theme icon:themes.list())if(chosenIcons.contains(icon.id))result.add(icon);return result;
    }
    private List<CompleteThemeStore.Project> selectedProjects()
    {
        List<CompleteThemeStore.Project> result=new ArrayList<>();for(CompleteThemeStore.Project project:projects.list())if(chosenProjects.contains(project.id))result.add(project);return result;
    }
    private void toggle(Set<String> selected,String key)
    {
        if(busy||picking)return;if(!selected.add(key))selected.remove(key);refreshCatalogs();
    }
    private void activateIcon(){List<ThemeStore.Theme> selected=selectedIcons();if(selected.size()==1){themes.select(selected.get(0));refresh();}}
    private void activateProject(){List<CompleteThemeStore.Project> selected=selectedProjects();if(selected.size()==1){projects.select(selected.get(0));refresh();}}
    private void renameProject(){if(selectedProjects().size()==1){activateProject();editProject(false,false);}}
    private void iconDetails(){List<ThemeStore.Theme> selected=selectedIcons();if(selected.size()==1){ThemeStore.Theme icon=selected.get(0);new AlertDialog.Builder(this).setTitle(icon.name).setMessage("PNG 数量："+new ThemeResources(icon).getCount()+"\n包名："+PackManager.packageFor(icon)).setPositiveButton("关闭",null).show();}}
    private void renameIcon()
    {
        List<ThemeStore.Theme> selected=selectedIcons();if(selected.size()!=1)return;
        ThemeStore.Theme icon=selected.get(0);EditText name=new EditText(this);name.setSingleLine(true);name.setText(icon.name);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        new AlertDialog.Builder(this).setTitle("重命名").setView(name).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{String value=name.getText().toString().trim();runTask(()->{themes.rename(icon,value);return "已重命名";},false);}).show();
    }
    private void selectedExport()
    {
        if(selectedIcons().size()==1){activateIcon();chooseIconExport();return;}
        new AlertDialog.Builder(this).setTitle("导出选中图标").setItems(new String[]{"ZIP（素材与配置）","ZIP + 最新 APK"},(d,w)->iconAction(w==0?3:4)).setNegativeButton("取消",null).show();
    }
    private void materialDetails()
    {
        ThemeStore.Theme icon=themes.active();if(icon==null||chosenMaterials.size()!=1)return;
        new MaterialDialog(this,icon,this::refresh,target->pickMaterials(icon,target)).detail(chosenMaterials.iterator().next());
    }
    private void restoreSelection(Bundle state,String key,Set<String> target){ArrayList<String> values=state.getStringArrayList(key);if(values!=null)target.addAll(values);}
    private void selectionButtons()
    {
        boolean enabled=!busy&&!picking;
        if(iconSelectionSummary!=null){List<ThemeStore.Theme> selected=selectedIcons();iconSelectionSummary.setText(selected.isEmpty()?"点击卡片选择资源":selected.size()==1?selected.get(0).name+" · "+new ThemeResources(selected.get(0)).getCount()+" PNG":"已选 "+selected.size()+" 套图标资源");}
        if(projectSelectionSummary!=null){List<CompleteThemeStore.Project> selected=selectedProjects();projectSelectionSummary.setText(selected.isEmpty()?"点击卡片选择主题":selected.size()==1?selected.get(0).name:"已选 "+selected.size()+" 个主题");}
        if(materialSelectionSummary!=null)materialSelectionSummary.setText(chosenMaterials.isEmpty()?"点击卡片选择素材":chosenMaterials.size()==1?chosenMaterials.iterator().next():"已选 "+chosenMaterials.size()+" 张素材");
        for(Button b:iconSingle)b.setEnabled(enabled&&chosenIcons.size()==1);
        for(Button b:iconMulti)b.setEnabled(enabled&&!chosenIcons.isEmpty());
        for(Button b:projectSingle)b.setEnabled(enabled&&chosenProjects.size()==1);
        for(Button b:projectMulti)b.setEnabled(enabled&&!chosenProjects.isEmpty());
        for(Button b:materialSingle)b.setEnabled(enabled&&chosenMaterials.size()==1);
        ThemeStore.Theme materialTheme=themes.active();
        ThemeResources materialResources=materialTheme==null?null:new ThemeResources(materialTheme);
        boolean deletable=materialResources!=null&&chosenMaterials.stream().anyMatch(name->!MaterialStore.required(name)&&materialResources.contains(name));
        for(Button b:materialMulti)b.setEnabled(enabled&&deletable);
    }
    private interface BatchItem<T>{void apply(T item)throws Exception;}
    private <T> String runBatch(String title,List<T> items,java.util.function.Function<T,String> label,BatchItem<T> operation)
    {
        int success=0,failed=0;
        for(T item:items){
            String name=label.apply(item);
            postLog(title+" "+(success+failed+1)+"/"+items.size()+"："+name);
            try{operation.apply(item);success++;}
            catch(Exception e){failed++;postLog("失败："+name+"；"+e.getMessage());}
        }
        return title+"：成功 "+success+"，失败 "+failed;
    }
    private void openMultiple(ActivityResultLauncher<String[]> picker)
    {
        picking=true;refresh();
        try{picker.launch(new String[]{"*/*"});}
        catch(Exception e){picking=false;refresh();append(e.getMessage());}
    }
    private String batchImport(List<Uri> uris,boolean projectsOnly)
    {
        return runBatch(projectsOnly?"恢复主题":"导入图标",uris,Uri::toString,uri->{
            if(projectsOnly){projects.restore(uri);return;}
            try(IconImportInspector.Result result=IconImportInspector.inspect(this,uri);java.io.InputStream input=new java.io.FileInputStream(result.archive)){
                if(result.portable)new ThemeArchive(this).readArchive(input);
                else themes.importZip(input,result.name,false);
            }
        });
    }
    private <T> void selectBatch(String title,List<T> items,java.util.function.Function<T,String> label,java.util.function.Consumer<List<T>> done)
    {
        if(busy||picking)return;
        if(items.isEmpty()){Toast.makeText(this,"没有可操作的项目",Toast.LENGTH_SHORT).show();return;}
        String[] labels=new String[items.size()];boolean[] checked=new boolean[items.size()];
        for(int i=0;i<labels.length;i++)labels[i]=label.apply(items.get(i));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setMultiChoiceItems(labels,checked,(d,w,v)->checked[w]=v)
            .setNeutralButton("全选",null).setNegativeButton("取消",null).setPositiveButton("继续",null).create();
        dialog.setOnShowListener(d->{
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
                boolean all=true;for(boolean value:checked)if(!value)all=false;
                for(int i=0;i<checked.length;i++){checked[i]=!all;dialog.getListView().setItemChecked(i,!all);}
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                List<T> selected=new ArrayList<>();for(int i=0;i<checked.length;i++)if(checked[i])selected.add(items.get(i));
                if(selected.isEmpty()){Toast.makeText(this,"请至少选择一项",Toast.LENGTH_SHORT).show();return;}
                dialog.dismiss();done.accept(selected);
            });
        });dialog.show();
    }
    private void iconAction(int w)
    {
        List<ThemeStore.Theme> selected=selectedIcons();if(selected.isEmpty())return;
                if(w<=1||w==4){
                    List<String> ready=new ArrayList<>();
                    runTask(()->runBatch("构建",selected,icon->icon.name,icon->{
                        packs.ensureBuilt(icon,this::postLog);
                        if(packs.failedCount(icon)>0&&!new IconPreferences(this).allowPartial())throw new java.io.IOException("存在失败图标，请先检查或允许部分生成");
                        ready.add(icon.id);
                    }),false,()->{
                        if(w==1)startPackageQueue(ready,true);
                        else if(w==4)launchBatchExport(ready,true);
                    });
                }else if(w==2)startPackageQueue(selected.stream().map(icon->icon.id).collect(java.util.stream.Collectors.toList()),false);
                else if(w==3)launchBatchExport(selected.stream().map(icon->icon.id).collect(java.util.stream.Collectors.toList()),false);
                else if(w==5)runTask(()->runBatch("复制",selected,icon->icon.name,icon->themes.duplicate(icon,icon.name.length()>97?icon.name.substring(0,97)+" 副本":icon.name+" 副本")),false);
                else new AlertDialog.Builder(this).setMessage("删除所选 "+selected.size()+" 套图标资源及其配置？已安装的 APK 保留。")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(a,b)->runTask(()->runBatch("删除",selected,icon->icon.name,icon->{themes.remove(icon);projects.unlinkIcon(icon.id);}),false)).show();
    }
    private void launchBatchExport(List<String> ids,boolean apks)
    {
        if(ids.isEmpty()){append("没有可导出的成功项目");return;}
        batchExportIds=new ArrayList<>(ids);exportLibraryApks=apks;picking=true;refresh();
        try{libraryPicker.launch("Iconomorph-SelectedIcons.zip");}
        catch(Exception e){picking=false;batchExportIds=null;refresh();append(e.getMessage());}
    }
    private void projectAction(int w)
    {
        List<CompleteThemeStore.Project> selected=selectedProjects();if(selected.isEmpty())return;
                if(w==0){
                    batchExportIds=new ArrayList<>();for(CompleteThemeStore.Project project:selected)batchExportIds.add(project.id);
                    picking=true;refresh();
                    try{batchBackupFolder.launch(null);}catch(Exception e){picking=false;batchExportIds=null;refresh();append(e.getMessage());}
                }else if(w==1)runTask(()->runBatch("复制主题",selected,project->project.name,project->projects.duplicate(project,project.name.length()>97?project.name.substring(0,97)+" 副本":project.name+" 副本")),false);
                else new AlertDialog.Builder(this).setMessage("删除所选 "+selected.size()+" 个主题？独立图标资源保留。").setNegativeButton("取消",null)
                    .setPositiveButton("删除",(a,b)->runTask(()->runBatch("删除主题",selected,project->project.name,projects::remove),false)).show();
    }
    private String backupProjects(Uri tree,List<String> ids)
    {
        List<CompleteThemeStore.Project> selected=new ArrayList<>();
        for(CompleteThemeStore.Project project:projects.list())if(ids.contains(project.id))selected.add(project);
        Uri parent=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,android.provider.DocumentsContract.getTreeDocumentId(tree));
        return runBatch("备份主题",selected,project->project.name,project->{
            Uri file=android.provider.DocumentsContract.createDocument(getContentResolver(),parent,"application/zip","Iconomorph-"+project.id+".zip");
            if(file==null)throw new java.io.IOException("无法创建备份文件");
            try{projects.backup(project,file);}catch(Exception e){try{android.provider.DocumentsContract.deleteDocument(getContentResolver(),file);}catch(Exception ignored){}throw e;}
        });
    }
    private void batchMaterials()
    {
        ThemeStore.Theme icon=themes.active();if(icon==null)return;
        ThemeResources resources=new ThemeResources(icon);
        List<String> selected=new ArrayList<>(chosenMaterials);selected.removeIf(name->MaterialStore.required(name)||!resources.contains(name));
        if(selected.isEmpty())return;
        int skipped=chosenMaterials.size()-selected.size();
        new AlertDialog.Builder(this).setMessage("删除 "+selected.size()+" 张素材及相关引用？"+(skipped>0?"\n跳过 "+skipped+" 张必需或尚未设置的素材。":"")).setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->runTask(()->{
            MaterialStore store=new MaterialStore(this,icon);
            return runBatch("删除素材",selected,name->name,store::remove);
        },false)).show();
    }
    private ThemeStore.Theme iconById(String id)
    {
        for(ThemeStore.Theme icon:themes.list())if(icon.id.equals(id))return icon;
        return null;
    }
    private void startPackageQueue(List<String> ids,boolean install)
    {
        if(ids.isEmpty()){append("没有可操作的图标包");return;}
        new AlertDialog.Builder(this).setTitle(install?"批量安装 / 更新":"批量卸载")
            .setMessage("系统将逐个处理 "+ids.size()+" 个图标包，每个包仍需系统确认。")
            .setNegativeButton("取消",null).setPositiveButton("开始",(d,w)->{
                packageQueue.clear();packageQueue.addAll(ids);queueInstall=install;queueSuccess=0;queueFailed=0;pendingPackage=null;
                nextPackageStep();
            }).show();
    }
    private void nextPackageStep()
    {
        if(isFinishing()||isDestroyed())return;
        if(queueInstall&&!installer.canInstall()){
            new AlertDialog.Builder(this).setMessage("请先允许安装未知来源应用，再重新执行批量安装。")
                .setNegativeButton("取消",null).setPositiveButton("授权",(d,w)->installer.requestPermission()).show();
            packageQueue.clear();return;
        }
        while(!packageQueue.isEmpty()){
            ThemeStore.Theme icon=iconById(packageQueue.removeFirst());
            if(icon==null){queueFailed++;continue;}
            String pkg=PackManager.packageFor(icon);
            try{
                Intent intent;
                if(queueInstall){
                    java.io.File apk=packs.generatedApk(icon);
                    if(!apk.isFile())throw new java.io.IOException("APK 不存在");
                    PackageInfo archive=getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(),0);
                    if(archive==null||!pkg.equals(archive.packageName))throw new java.io.IOException("APK 包名校验失败");
                    pendingVersion=android.os.Build.VERSION.SDK_INT>=28?archive.getLongVersionCode():archive.versionCode;
                    Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".fileprovider",apk);
                    intent=new Intent(Intent.ACTION_INSTALL_PACKAGE).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    intent.setClipData(android.content.ClipData.newRawUri("APK",uri));
                }else{
                    try{getPackageManager().getPackageInfo(pkg,0);}catch(android.content.pm.PackageManager.NameNotFoundException e){queueSuccess++;continue;}
                    intent=new Intent(Intent.ACTION_DELETE,Uri.parse("package:"+pkg));
                }
                intent.putExtra(Intent.EXTRA_RETURN_RESULT,true);
                pendingPackage=pkg;picking=true;refresh();packageAction.launch(intent);return;
            }catch(Exception e){queueFailed++;pendingPackage=null;picking=false;append("操作失败："+icon.name+"；"+e.getMessage());}
        }
        picking=false;refresh();append("批量"+(queueInstall?"安装":"卸载")+"结束：状态符合 "+queueSuccess+"，失败或取消 "+queueFailed);
    }
    private void finishPackageStep(int resultCode)
    {
        String pkg=pendingPackage;pendingPackage=null;picking=false;
        if(pkg!=null){
            boolean installed=false;long version=0;
            try{PackageInfo info=getPackageManager().getPackageInfo(pkg,0);installed=true;version=android.os.Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
            boolean matches=queueInstall?installed&&version>=pendingVersion:!installed;
            if(matches&&resultCode==RESULT_OK)queueSuccess++;
            else if(matches&&!queueInstall)queueSuccess++;
            else{queueFailed++;append("系统未确认完成："+pkg+"；当前状态"+(matches?"符合预期":"不符合预期"));}
        }
        refresh();
        if(packageQueue.isEmpty()){nextPackageStep();return;}
        new AlertDialog.Builder(this).setCancelable(false).setTitle("继续批量操作？").setMessage("状态符合 "+queueSuccess+"，失败或取消 "+queueFailed+"，剩余 "+packageQueue.size())
            .setNegativeButton("停止",(d,w)->{packageQueue.clear();append("已停止批量操作");}).setPositiveButton("继续",(d,w)->nextPackageStep()).show();
    }
    private void confirmFolderImport(Uri uri)
    {
        runTask(()->{
            ThemeStore.BatchImportResult result=themes.importFolders(uri,this::postLog);
            return "目录导入完成：新增 "+result.imported+" 套，同步 "+result.updated+" 套，失败 "+result.failed+" 套";
        },false);
    }
    private void pickMaterials(ThemeStore.Theme theme,String target){
        if(busy||picking)return;
        materialTarget=target;materialThemeId=theme.id;picking=true;refresh();
        try{materialPicker.launch(new String[]{"image/png"});}
        catch(Exception e){picking=false;materialTarget=null;materialThemeId=null;refresh();append(e.getMessage());}
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putBoolean("picker_pending",picking);state.putString("material_target",materialTarget);state.putString("material_theme_id",materialThemeId);state.putBoolean("export_library_apks",exportLibraryApks);state.putStringArrayList("chosen_icons",new ArrayList<>(chosenIcons));state.putStringArrayList("chosen_projects",new ArrayList<>(chosenProjects));state.putStringArrayList("chosen_materials",new ArrayList<>(chosenMaterials));state.putString("material_selection_id",materialSelectionId);state.putStringArrayList("batch_export_ids",batchExportIds);state.putStringArrayList("package_queue",new ArrayList<>(packageQueue));state.putBoolean("queue_install",queueInstall);state.putString("pending_package",pendingPackage);state.putLong("pending_version",pendingVersion);state.putInt("queue_success",queueSuccess);state.putInt("queue_failed",queueFailed);if(workspace!=null)state.putInt("workspace_page",workspace.selected());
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
    private Button button(String s,Runnable r){com.google.android.material.button.MaterialButton b=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);b.setText(s);b.setAllCaps(false);b.setCornerRadius(dp(16));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(6);panel.addView(b,lp);b.setOnClickListener(v->{if(!busy&&!picking)r.run();});return b;}
    private void inspectIconImport(Uri uri)
    {
        final IconImportInspector.Result[] result={null};
        runTask(()->{result[0]=IconImportInspector.inspect(this,uri);return "导入预检查完成";},false,()->showImportReview(result[0]));
    }
    private void showImportReview(IconImportInspector.Result result)
    {
        if(result==null)return;
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(8),dp(20),dp(8));
        TextView summary=new TextView(this);summary.setText(result.summary()+"\n"+(result.portable?"备份归档将恢复为独立资源。":"同名资源按所选文件同步，移除源文件中不存在的原始素材，保留自定义 PNG 和配置。")+"\n预检查仅验证归档结构；PNG 解码在正式导入时验证。");content.addView(summary);
        EditText name=new EditText(this);name.setSingleLine(true);name.setText(result.name);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});content.addView(name);
        CheckBox defaults=new CheckBox(this);defaults.setText("缺失底板 / 蒙版时使用默认图层");defaults.setVisibility(!result.portable&&(!result.pattern()||!result.mask())?View.VISIBLE:View.GONE);content.addView(defaults);
        boolean[] accepted={false};
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("导入预检查").setView(content).setNegativeButton("取消",null).setPositiveButton("导入",null).create();
        dialog.setOnDismissListener(d->{if(!accepted[0])result.close();});
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=name.getText().toString().trim();
            if(value.isEmpty()){name.setError("请输入名称");return;}
            if(!result.portable&&(!result.pattern()||!result.mask())&&!defaults.isChecked()){name.setError("请补齐图层或允许使用默认图层");return;}
            Runnable proceed=()->{
                if(busy||picking||MUTATION.get())return;
                boolean useDefaults=defaults.isChecked();accepted[0]=true;dialog.dismiss();
                runTask(()->{
                    try(java.io.InputStream input=new java.io.FileInputStream(result.archive)){
                        ThemeStore.Theme icon;
                        if(result.portable){icon=new ThemeArchive(this).readArchive(input);themes.rename(icon,value);}
                        else icon=themes.importZip(input,value,useDefaults);
                        return "已导入："+value+" · "+new ThemeResources(icon).getCount()+" PNG";
                    }finally{result.close();}
                },false);
            };
            proceed.run();
        }));dialog.show();
    }
    private void editProject(boolean copy,boolean create)
    {
        CompleteThemeStore.Project project=projects.active();
        if(!create&&project==null)return;
        EditText input=new EditText(this);input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        input.setText(create?"":project.name+(copy?" 副本":""));input.setHint("主题名称");
        new AlertDialog.Builder(this).setTitle(create?"创建空白主题":copy?"复制当前主题":"重命名当前主题").setView(input)
            .setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{
                String name=input.getText().toString().trim();
                runTask(()->{if(create)projects.create(name,"","");else if(copy)projects.duplicate(project,name);else projects.rename(project,name);return "主题已保存";},false);
            }).show();
    }
    private void deleteTheme()
    {
        CompleteThemeStore.Project project=projects.active();if(project==null)return;
        new AlertDialog.Builder(this).setTitle("删除当前主题").setMessage("删除「"+project.name+"」？独立图标素材及已安装图标包不受影响。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->runTask(()->{projects.remove(project);return "主题已删除";},false)).show();
    }
    private void showSettingsTab(boolean icons)
    {
        iconSettingsSelected=icons;themeSettings.setVisibility(icons?View.GONE:View.VISIBLE);iconSettings.setVisibility(icons?View.VISIBLE:View.GONE);
    }
    private void showStorage()
    {
        if(busy||picking||isFinishing()||isDestroyed())return;
        final StorageManager.Report[] result={null};
        runTask(()->{result[0]=new StorageManager(this).inspect();return "存储统计完成";},false,()->showStorageReport(result[0]));
    }
    private void showStorageReport(StorageManager.Report report)
    {
        if(report==null||isFinishing()||isDestroyed())return;
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(8),dp(20),dp(12));
        TextView headline=new TextView(this);headline.setText("已统计数据："+format(report.total())+"\n设备可用空间："+format(report.available)+"\n图标资源："+report.icons+" 套 · 主题："+report.projects+" 套 · 本地 APK："+report.generated+" 个");content.addView(headline);
        String[] names={"原始 PNG 素材","自定义 PNG","其他素材目录数据","生成 APK","渲染缓存","临时文件及其他缓存","配置文件","旧版外部文件"};
        long[] sizes={report.materials,report.custom,report.otherSources,report.apk,report.render,report.temp,report.config,report.legacy};
        long total=Math.max(1,report.total());
        for(int i=0;i<names.length;i++){
            TextView row=new TextView(this);row.setText(names[i]+"："+format(sizes[i]));row.setPadding(0,dp(10),0,dp(2));content.addView(row);
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);bar.setProgress((int)Math.round(1000.0*sizes[i]/total));content.addView(bar);
        }
        TextView note=new TextView(this);note.setText("\n统计不包含应用安装体积、已安装图标包或 Android Keystore。旧版外部文件仅统计，不自动删除。");content.addView(note);
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("存储管理").setView(scroll).setNegativeButton("关闭",null).create();
        String[] actions={"清理渲染缓存","清理生成 APK","清理临时文件及其他缓存","批量导出图标资源","刷新统计","查看存储路径"};
        for(int i=0;i<actions.length;i++){
            final int action=i;
            Button button=new com.google.android.material.button.MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);button.setText(actions[i]);content.addView(button);
            button.setOnClickListener(v->{dialog.dismiss();if(action<3)confirmStorageClear(action);else if(action==3)chooseLibraryExport();else if(action==4)showStorage();else showStoragePaths();});
        }
        dialog.show();
    }
    private void confirmStorageClear(int category)
    {
        String[] messages={"删除所有增量渲染缓存，下一次构建需要重新渲染。","删除本地生成 APK 和构建记录（保留版本号）。已安装 APK 不受影响。","删除临时文件及其他应用缓存，不删除渲染缓存或生成 APK。"};
        new AlertDialog.Builder(this).setTitle("确认清理").setMessage(messages[category]+"\n原始素材、自定义图片、主题配置及签名密钥均保留。")
            .setNegativeButton("取消",(d,w)->showStorage()).setPositiveButton("清理",(d,w)->runTask(()->"已释放："+format(new StorageManager(this).clear(category)),false,()->showStorage())).show();
    }
    private void chooseLibraryExport()
    {
        if(themes.list().isEmpty()){Toast.makeText(this,"没有可导出的图标资源",Toast.LENGTH_SHORT).show();return;}
        new AlertDialog.Builder(this).setTitle("批量导出图标资源").setItems(new String[]{"全部图标素材及配置（ZIP）","素材及配置 + 已生成且验签通过的 APK"},(d,w)->{
            batchExportIds=null;exportLibraryApks=w==1;
            new AlertDialog.Builder(this).setMessage("导出合集 ZIP。每套资源为独立 ZIP，可解压后单独导入；不包含主题项目或签名私钥。"+(exportLibraryApks?"\nAPK 为现有构建产物，不重新生成，可能不是最新版本。":""))
                .setNegativeButton("取消",null).setPositiveButton("导出",(a,b)->{picking=true;refresh();try{libraryPicker.launch("Iconomorph-IconLibrary.zip");}catch(Exception e){picking=false;refresh();append(e.getMessage());}}).show();
        }).setNegativeButton("取消",null).show();
    }
    private void showStoragePaths()
    {
        String paths="图标素材：\n"+new java.io.File(getFilesDir(),"UserThemes")+"\n\n生成 APK：\n"+new java.io.File(getFilesDir(),"GeneratedPacks")+"\n\n渲染缓存：\n"+new java.io.File(getCacheDir(),"RenderedIcons")+"\n\n配置文件：\n"+getApplicationInfo().dataDir+"/shared_prefs";
        TextView text=new TextView(this);text.setText(paths);text.setTextIsSelectable(true);text.setPadding(dp(20),dp(12),dp(20),dp(12));
        new AlertDialog.Builder(this).setTitle("存储路径").setView(text).setNeutralButton("复制",(d,w)->{
            android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Iconomorph paths",paths));
        }).setPositiveButton("关闭",null).show();
    }

    private void configureIconPreferences()
    {
        if(busy||picking)return;
        IconPreferences prefs=new IconPreferences(this);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(8),dp(20),dp(8));
        CheckBox reuse=new CheckBox(this);reuse.setText("复用已验证的最新 APK");reuse.setChecked(prefs.reuse());content.addView(reuse);
        CheckBox partial=new CheckBox(this);partial.setText("部分图标失败时允许直接安装");partial.setChecked(prefs.allowPartial());content.addView(partial);
        TextView label=new TextView(this);label.setText("默认预览应用包名");content.addView(label);
        EditText pkg=new EditText(this);pkg.setSingleLine(true);pkg.setText(prefs.previewPackage());content.addView(pkg);
        new AlertDialog.Builder(this).setTitle("图标构建与预览偏好").setView(content).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{
            String value=pkg.getText().toString().trim();if(value.isEmpty())value="com.android.contacts";
            prefs.setPreviewPackage(value);prefs.setReuse(reuse.isChecked());prefs.setAllowPartial(partial.isChecked());closeComposition();refresh();
        }).show();
    }
    private void configureProject()
    {
        CompleteThemeStore.Project project=projects.active();if(project==null||busy||picking)return;
        List<ThemeStore.Theme> icons=themes.list();
        String[] choices=new String[icons.size()+1];choices[0]="不关联图标";int selected=0;
        for(int i=0;i<icons.size();i++){choices[i+1]=icons.get(i).name;if(icons.get(i).id.equals(project.iconId))selected=i+1;}
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(8),dp(20),dp(8));
        EditText description=new EditText(this);description.setHint("主题描述");description.setText(project.description);description.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1000)});content.addView(description);
        EditText author=new EditText(this);author.setHint("作者");author.setSingleLine(true);author.setText(project.author);author.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});content.addView(author);
        EditText version=new EditText(this);version.setHint("主题版本");version.setSingleLine(true);version.setText(project.version);version.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});content.addView(version);
        Spinner spinner=new Spinner(this);spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices));spinner.setSelection(selected);content.addView(spinner);
        new AlertDialog.Builder(this).setTitle("主题设置").setView(content).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{
            int index=spinner.getSelectedItemPosition();String id=index<=0?"":icons.get(index-1).id;
            String desc=description.getText().toString(),authorValue=author.getText().toString(),versionValue=version.getText().toString();
            runTask(()->{projects.configure(project,id,desc,authorValue,versionValue);return "主题设置已保存";},false);
        }).show();
    }
    private void showIconAudit()
    {
        ThemeStore.Theme icon=themes.active();if(icon==null||busy||picking)return;
        final IconAudit[] report={null};
        runTask(()->{report[0]=IconAudit.inspect(this,icon);return "素材检查完成";},false,()->{
            IconAudit audit=report[0];if(audit==null)return;
            new AlertDialog.Builder(this).setTitle("图标适配统计").setMessage(audit.summary()+"\n（覆盖率基于配置推算，不代表实际构建成功率）")
                .setPositiveButton("查看问题",(d,w)->{
                    StringBuilder detail=new StringBuilder();
                    for(String line:audit.missing)detail.append("失效引用：").append(line).append('\n');
                    for(String line:audit.unused)detail.append("未使用候选：").append(line).append('\n');
                    for(String line:audit.duplicates)detail.append("重复内容：").append(line).append('\n');
                    TextView text=new TextView(this);text.setText(detail.length()==0?"未发现问题":detail.toString());text.setTextIsSelectable(true);
                    text.setPadding(dp(16),dp(8),dp(16),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(text);
                    new AlertDialog.Builder(this).setTitle("检查详情").setView(scroll).setPositiveButton("关闭",null).show();
                }).setNegativeButton("关闭",null).show();
        });
    }
    private void createBlankIcon()
    {
        if(busy||picking)return;
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("图标资源名称");
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        new AlertDialog.Builder(this).setTitle("创建空白图标").setView(name).setNegativeButton("取消",null)
            .setPositiveButton("创建",(d,w)->{
                String value=name.getText().toString().trim();
                if(value.isEmpty()){append("请输入名称");return;}
                runTask(()->{themes.createTemplate(value);return "空白图标已创建";},false);
            }).show();
    }
    private void showIconMenu(ThemeStore.Theme icon)
    {
        if(busy||picking)return;
        new AlertDialog.Builder(this).setTitle(icon.name).setItems(new String[]{"详细信息","重命名","复制图标资源","导出","删除图标资源"},(d,w)->{
            if(w==0)new AlertDialog.Builder(this).setTitle(icon.name).setMessage("PNG 数量："+new ThemeResources(icon).getCount()+"\n包名："+PackManager.packageFor(icon)).setPositiveButton("关闭",null).show();
            else if(w==1||w==2){
                EditText name=new EditText(this);name.setSingleLine(true);name.setText(icon.name+(w==2?" 副本":""));
                name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
                new AlertDialog.Builder(this).setTitle(w==1?"重命名":"复制图标").setView(name).setNegativeButton("取消",null)
                    .setPositiveButton("保存",(a,b)->{String value=name.getText().toString().trim();runTask(()->{if(w==1)themes.rename(icon,value);else themes.duplicate(icon,value);return "已保存图标资源";},false);}).show();
            }else if(w==3){themes.select(icon);refresh();chooseIconExport();}
            else{
                new AlertDialog.Builder(this).setMessage("删除图标资源及配置？已安装 APK 保留；关联主题将解除关联。")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(a,b)->runTask(()->{
                        themes.remove(icon);projects.unlinkIcon(icon.id);return "图标资源已删除";
                    },false)).show();
            }
        }).setNegativeButton("关闭",null).show();
    }
    private void showOrphanPacks()
    {
        if(busy||picking)return;
        Set<String> known=new HashSet<>();for(ThemeStore.Theme icon:themes.list())known.add(PackManager.packageFor(icon));
        List<PackageInfo> orphan=new ArrayList<>();
        for(PackageInfo info:getPackageManager().getInstalledPackages(0))if(PackManager.isManagedPackage(info.packageName)&&!known.contains(info.packageName))orphan.add(info);
        if(orphan.isEmpty()){Toast.makeText(this,"没有残留图标包",Toast.LENGTH_SHORT).show();return;}
        String[] labels=new String[orphan.size()];
        for(int i=0;i<labels.length;i++){PackageInfo info=orphan.get(i);labels[i]=(info.applicationInfo==null?info.packageName:info.applicationInfo.loadLabel(getPackageManager()))+"\n"+info.packageName;}
        new AlertDialog.Builder(this).setTitle("残留图标包").setItems(labels,(d,w)->new AlertDialog.Builder(this).setMessage("确认卸载 "+labels[w]+"？")
            .setNegativeButton("取消",null).setPositiveButton("卸载",(a,b)->{try{installer.uninstall(orphan.get(w).packageName);}catch(Exception ex){append(ex.getMessage());}}).show()).setNegativeButton("关闭",null).show();
    }
    private void buildAndInstall()
    {
        if(themes.active()==null)return;
        runTask(()->{packs.ensureBuilt(this::postLog);return packs.getFailedCount()==0?"图标包已准备":"部分图标生成失败："+packs.getFailedCount();},true);
    }
    private void chooseIconExport()
    {
        if(themes.active()==null||busy||picking)return;
        new AlertDialog.Builder(this).setTitle("导出当前图标包").setItems(new String[]{"ZIP（素材与配置，可重新导入）","APK（安装包）"},(d,w)->{
            if(w==0){picking=true;refresh();try{iconZipPicker.launch("Iconomorph-Icons.zip");}catch(Exception e){picking=false;refresh();append(e.getMessage());}}
            else runTask(()->{packs.ensureBuilt(this::postLog);return "APK 已准备";},false,this::export);
        }).setNegativeButton("取消",null).show();
    }
    private void install(){try{if(!packs.hasGeneratedApk()){append("请先生成图标包");return;}if(installer.install(packs.getGeneratedApk()))append("已启动系统安装器");else append("授权后请点击安装 / 更新已生成 APK");}catch(Exception e){append("安装失败："+e.getMessage());}}
    private void export(){try{picking=true;refresh();exportPicker.launch(exporter.createExportIntent("IconomorphPack-"+packs.getGeneratedVersionCode()+".apk"));}catch(Exception e){picking=false;refresh();append("导出失败："+e.getMessage());}}
    private interface Job{String run()throws Exception;}
    private void runTask(Job job,boolean installAfter){runTask(job,installAfter,null);}
    private void runTask(Job job,boolean installAfter,Runnable after)
    {
        if(busy||picking||!MUTATION.compareAndSet(false,true))return;
        busy=true;taskMessage="正在准备任务…";refresh();
        WORKER.execute(()->{
            String result;boolean ok=false;
            try{result=job.run();ok=true;}
            catch(Exception e){
                android.util.Log.e("Iconomorph","Operation failed",e);
                result="操作失败："+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
            }finally{MUTATION.set(false);}
            final String message=result;final boolean success=ok;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                busy=false;taskMessage="";append(message);refresh();
                Runnable completion=()->{
                    if(!success){showTaskError("操作失败",message);return;}
                    if(installAfter){pendingInstall=true;maybeInstall();}
                    else if(after!=null){Toast.makeText(this,message,Toast.LENGTH_LONG).show();after.run();}
                    else Toast.makeText(this,message,Toast.LENGTH_LONG).show();
                };
                if(resumed)completion.run();else deferredAction=completion;
            });
        });
    }
    private void showTaskError(String title,String message)
    {
        if(isFinishing()||isDestroyed())return;
        new AlertDialog.Builder(this).setTitle(title).setMessage(message==null?"未知错误":message).setPositiveButton("关闭",null).show();
    }
    private void maybeInstall()
    {
        if(!resumed||!pendingInstall||isFinishing()||isDestroyed())return;
        pendingInstall=false;
        if(packs.getFailedCount()==0||new IconPreferences(this).allowPartial()){install();return;}
        new AlertDialog.Builder(this).setTitle("部分图标未生成")
                .setMessage("未生成的图标将保留原生表现（取决于启动器）。是否安装当前图标包？")
                .setNegativeButton("取消",null).setPositiveButton("安装",(d,w)->install()).show();
    }
    private void postLog(String s){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()){append(s);if(busy){taskMessage=s;workspace.showTask(true,taskMessage);}}});}
    private void append(String s){if(editorStatus!=null)editorStatus.setText(String.valueOf(s));if(log!=null){log.append(String.valueOf(s)+"\n");if(log.length()>16000)log.setText(log.getText().subSequence(log.length()-12000,log.length()));}}
    private String format(long bytes){return bytes>=1048576?String.format(Locale.ROOT,"%.2f MB",bytes/1048576.0):bytes>=1024?String.format(Locale.ROOT,"%.2f KB",bytes/1024.0):bytes+" B";}
    private void refresh(){refresh(true);}
    private void refresh(boolean scan){if(status==null||progress==null)return;ThemeStore.Theme active=themes.active();boolean enabled=!busy&&!picking;
        String id=active==null?"":active.id;
        if(!id.equals(statusThemeId)){statusThemeId=id;changeStatus="尚未检查";selectedStale=true;}
        if(scan){if(enabled)requestStatus(active);else{statusGeneration++;if(statusFuture!=null)statusFuture.cancel(false);}}
        boolean generated=packs.hasGeneratedApk();PackageInfo installed=packs.getInstalledInfo();String installedLabel=installed==null?"未安装":String.valueOf(installed.applicationInfo==null?PackManager.PACKAGE_NAME:installed.applicationInfo.loadLabel(getPackageManager()))+" / "+packs.getInstalledVersionCode();status.setText("当前素材："+(active==null?"未导入":active.name+"（"+new ThemeResources(active).getCount()+" PNG）")+"\n已安装图标包："+installedLabel+"\n本地生成："+(generated?packs.getGeneratedThemeName()+" / "+packs.getMappingCount()+" 个映射 / "+packs.getFailedCount()+" 个失败 / "+format(packs.getGeneratedApkSize()):"无")+"\n应用变更："+(busy?"处理中…":changeStatus)+"\n生成数据占用："+(busy?"处理中…":cacheStatus));updatePageSummaries(active,installedLabel,generated);refreshCatalogs();if(workspace.selected()==3){if(busy||picking)closeComposition();else loadComposition();}CompleteThemeStore.Project project=projects.active();
        dashboardBuild.setEnabled(enabled);dashboard.setActionsEnabled(enabled);dashboard.update(projects.list().size(),themes.list().size(),active==null?"未选择":active.name,installedLabel,generated?format(packs.getGeneratedApkSize()):"尚未生成",busy);editorPark.setEnabled(enabled);
        if(busy)editorStatus.setText("处理中…");importButton.setEnabled(enabled);folderButton.setEnabled(enabled);
        templateButton.setEnabled(enabled);assetsButton.setEnabled(enabled&&active!=null);restoreButton.setEnabled(enabled);
        iconsButton.setEnabled(enabled&&active!=null);scaleButton.setEnabled(enabled&&active!=null);storageButton.setEnabled(enabled);
        selectionButtons();refreshButton.setEnabled(enabled);projectSettingsButton.setEnabled(enabled&&project!=null);
        progress.setVisibility(busy?View.VISIBLE:View.GONE);
        workspace.showTask(busy,taskMessage);
    }
    private void requestStatus(ThemeStore.Theme active)
    {
        if(statusWorker.isShutdown())return;
        int version=++statusGeneration;
        if(statusFuture!=null)statusFuture.cancel(false);
        statusWorker.purge();
        statusFuture=statusWorker.submit(()->{
            String changes,cache;boolean stale;
            try{changes=packs.getAppChangeStatus();cache=format(packs.getCacheSize());stale=active!=null&&packs.needsBuild(active);}
            catch(RuntimeException e){changes="检查失败";cache="统计失败";stale=true;}
            String nextChanges=changes,nextCache=cache;boolean nextStale=stale;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()||version!=statusGeneration||busy||picking)return;
                changeStatus=nextChanges;cacheStatus=nextCache;selectedStale=nextStale;refresh(false);
            });
        });
    }

    private void confirmEditorExit(Runnable action)
    {
        CompositionDialog editor=compositionEditor;
        if(editor==null||!editor.hasUnsavedChanges()){action.run();return;}
        if(leavePromptOpen)return;
        leavePromptOpen=true;
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("合成参数尚未保存").setMessage("保存修改后继续，或放弃本次修改。")
            .setNegativeButton("取消",null).setNeutralButton("放弃",(d,w)->{closeComposition();action.run();if(workspace.selected()==3&&!busy&&!picking)loadComposition();})
            .setPositiveButton("保存并继续",(d,w)->{try{editor.saveChanges();action.run();}catch(RuntimeException e){showTaskError("保存失败",e.getMessage());}}).create();
        dialog.setOnDismissListener(d->leavePromptOpen=false);dialog.show();
    }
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
        if(workspace==null||projectCatalog==null||editorCatalog==null||materialCatalog==null)return;
        int page=workspace.selected();
        ThemeStore.Theme active=themes.active();
        List<ThemeStore.Theme> icons=themes.list();
        List<CompleteThemeStore.Project> allProjects=projects.list();
        chosenIcons.retainAll(icons.stream().map(icon->icon.id).collect(java.util.stream.Collectors.toSet()));
        chosenProjects.retainAll(allProjects.stream().map(project->project.id).collect(java.util.stream.Collectors.toSet()));
        String id=active==null?"":active.id;
        if(!id.equals(materialSelectionId)){materialSelectionId=id;chosenMaterials.clear();}
        List<CatalogView.Item> items=new ArrayList<>();
        if(page==1){
            CompleteThemeStore.Project current=projects.active();
            for(CompleteThemeStore.Project project:allProjects){
                ThemeResources resources=null;
                for(ThemeStore.Theme icon:icons)if(icon.id.equals(project.iconId)){resources=new ThemeResources(icon);break;}
                items.add(new CatalogView.Item(project.id,project.name,current!=null&&current.id.equals(project.id)?"当前主题":"主题项目",resources,resources==null?null:resources.coverName(),()->toggle(chosenProjects,project.id),0,chosenProjects.contains(project.id)));
            }
            projectList.setVisibility(View.VISIBLE);projectCatalog.submit(items);
        }else if(page==2){
            for(ThemeStore.Theme icon:icons){
                boolean current=active!=null&&active.id.equals(icon.id),installed=false;
                long version=0;
                try{PackageInfo info=getPackageManager().getPackageInfo(PackManager.packageFor(icon),0);installed=true;version=android.os.Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
                ThemeResources resources=new ThemeResources(icon);
                boolean generated=packs.generatedApk(icon).isFile();
                int local=getSharedPreferences("pack_"+icon.id,0).getInt("version_code",0);
                boolean stale=(current&&selectedStale)||local!=version||!generated||!getSharedPreferences("pack_"+icon.id,0).contains("input_state");
                int state=installed?(stale?3:1):generated?4:2;
                String label=state==3?"待更新":state==1?"已安装":state==4?"已生成":"未安装";
                items.add(new CatalogView.Item(icon.id,icon.name,(current?"当前 · ":"")+label,resources,resources.coverName(),()->toggle(chosenIcons,icon.id),state,chosenIcons.contains(icon.id)));
            }
            editorCatalog.submit(items);
        }else if(page==4){
            if(active!=null){
                ThemeResources resources=new ThemeResources(active);
                List<String> names=new ArrayList<>(Arrays.asList("icon_pattern.png","icon_mask.png","icon_border.png"));names.addAll(resources.getIconNames());chosenMaterials.retainAll(names);
                for(String name:names)items.add(new CatalogView.Item(name,name,resources.contains(name)?"PNG 素材":"尚未设置",resources,name,()->toggle(chosenMaterials,name),0,chosenMaterials.contains(name)));
            }else chosenMaterials.clear();
            materialCatalog.submit(items);
        }
        selectionButtons();
    }

    @Override protected void onDestroy(){closeComposition();lifecycleHandler.removeCallbacks(waitForMutation);statusGeneration++;if(statusFuture!=null)statusFuture.cancel(false);statusWorker.shutdownNow();deferredAction=null;super.onDestroy();}

    private void updatePageSummaries(ThemeStore.Theme active,String installed,boolean generated)
    {
        String name=active==null?"尚未选择图标":active.name;
        int count=active==null?0:new ThemeResources(active).getCount();
        iconSummary.setText(name+" · "+count+" PNG");
        materialSummary.setText(name+" · "+count+" PNG");
        packSummary.setText(name+"\n安装状态："+installed+"\n本地 APK："+(generated?format(packs.getGeneratedApkSize()):"尚未生成"));
        CompleteThemeStore.Project project=projects.active();
        String linked="未关联";
        if(project!=null&&!project.iconId.isEmpty())for(ThemeStore.Theme icon:themes.list())if(icon.id.equals(project.iconId))linked=icon.name;
        projectSettingsSummary.setText(project==null?"尚未创建主题":project.name+" · "+project.version+"\n作者："+project.author+"\n关联图标："+linked+"\n"+project.description);
        if(active==null)compositionSummary.setText("请先导入图标");
        else{
            IconConfig config=new IconConfig(this,active);CompositionSettings s=config.getComposition();
            compositionSummary.setText(name+" · "+s.size+" × "+s.size+" px\n默认缩放："+Math.round(config.getDefaultScale()*100)+"%");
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
    @Override protected void onResume(){super.onResume();resumed=true;refresh();maybeInstall();if(deferredAction!=null){Runnable action=deferredAction;deferredAction=null;action.run();}}
    @Override protected void onPause(){resumed=false;super.onPause();}
    @Override public void onBackPressed(){if(busy||picking){Toast.makeText(this,"请等待当前文件操作结束",Toast.LENGTH_SHORT).show();return;}if(workspace!=null&&workspace.selected()!=0){if(workspace.selected()==3||workspace.selected()==4)workspace.select(2);else workspace.select(0);return;}super.onBackPressed();}
}
