package com.aston.alitheme.ui;
import com.aston.alitheme.R;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.google.android.material.button.MaterialButton;

/** Responsive workspace shell: rail on wide windows, two-row navigation on compact windows. */
final class WorkspaceLayout extends LinearLayout
{
    private static final int[] TITLES={R.string.nav_home,R.string.nav_themes,R.string.nav_apps,R.string.nav_layers,R.string.nav_materials,R.string.nav_publish};
    private static final int[] SUBTITLES={R.string.sub_home,R.string.sub_themes,R.string.sub_apps,R.string.sub_layers,R.string.sub_materials,R.string.sub_packs};
    private static final int[] ICONS={R.drawable.nav_home,R.drawable.nav_themes,R.drawable.nav_apps,R.drawable.nav_layers,R.drawable.nav_materials,R.drawable.nav_packs};
    private final MaterialButton settings;
    void onSettings(Runnable action){settings.setOnClickListener(v->action.run());}
    private final LinearLayout nav,body,frame;
    private final ScrollView scroll;
    private final LinearLayout[] pages=new LinearLayout[TITLES.length];
    private static final int[] PRIMARY_PAGES={0,1,2,5};
    private static final int[] PRIMARY_TITLES={R.string.nav_home,R.string.nav_themes,R.string.nav_editor,R.string.nav_publish};
    private final MaterialButton[] tabs=new MaterialButton[PRIMARY_PAGES.length];
    private final MaterialButton[] editorTabs=new MaterialButton[3];
    private final LinearLayout editorNavigation;
    private int lastEditorPage=2;
    private final TextView pageTitle,pageSubtitle,taskMessage;
    private final LinearLayout taskBar;
    private java.util.function.IntPredicate navigationGuard;
    void setNavigationGuard(java.util.function.IntPredicate guard){navigationGuard=guard;}
    private int selected;
    private boolean wide;
    private java.util.function.IntConsumer pageListener;
    void onPageChanged(java.util.function.IntConsumer listener){pageListener=listener;}

    WorkspaceLayout(Context context)
    {
        super(context);
        setOrientation(VERTICAL);
        setBackgroundColor(color(android.R.attr.colorBackground));
        LinearLayout toolbar=new LinearLayout(context);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(20),dp(12),dp(20),dp(12));
        ImageView logo=new ImageView(context);
        logo.setImageResource(R.drawable.iconomorph_launcher);
        toolbar.addView(logo,new LayoutParams(dp(36),dp(36)));
        TextView brand=label("Iconomorph",22);
        brand.setTypeface(null,Typeface.BOLD);
        LayoutParams bp=new LayoutParams(-2,-2);bp.leftMargin=dp(12);
        toolbar.addView(brand,bp);
        toolbar.addView(new View(context),new LayoutParams(0,1,1));
        settings=new MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        settings.setText("");settings.setIconResource(R.drawable.nav_settings);settings.setIconSize(dp(24));
        settings.setIconPadding(0);settings.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        settings.setMinWidth(0);settings.setMinimumWidth(0);settings.setPadding(0,0,0,0);
        settings.setStrokeWidth(0);settings.setContentDescription(context.getString(R.string.settings));
        toolbar.addView(settings,new LayoutParams(dp(48),dp(48)));
        addView(toolbar,new LayoutParams(-1,-2));

        frame=new LinearLayout(context);
        addView(frame,new LayoutParams(-1,0,1));
        nav=new LinearLayout(context);
        nav.setPadding(dp(8),dp(8),dp(8),dp(8));
        nav.setBackgroundColor(color(com.google.android.material.R.attr.colorSurfaceVariant));
        body=new LinearLayout(context);
        body.setOrientation(VERTICAL);
        pageTitle=label("",26);pageTitle.setTypeface(null,Typeface.BOLD);
        pageSubtitle=label("",14);
        pageSubtitle.setTextColor(color(com.google.android.material.R.attr.colorOnSurfaceVariant));
        LinearLayout heading=new LinearLayout(context);heading.setOrientation(VERTICAL);
        heading.setPadding(dp(24),dp(16),dp(24),dp(12));
        heading.addView(pageTitle);heading.addView(pageSubtitle);
        body.addView(heading);
        taskBar=new LinearLayout(context);taskBar.setOrientation(VERTICAL);taskBar.setPadding(dp(20),dp(6),dp(20),dp(8));
        taskBar.setBackgroundColor(color(com.google.android.material.R.attr.colorSecondaryContainer));
        taskMessage=label("",13);taskMessage.setTextColor(color(com.google.android.material.R.attr.colorOnSecondaryContainer));
        taskMessage.setMaxLines(2);taskMessage.setEllipsize(android.text.TextUtils.TruncateAt.END);taskBar.addView(taskMessage);
        ProgressBar taskProgress=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);taskProgress.setIndeterminate(true);
        taskBar.addView(taskProgress,new LayoutParams(-1,dp(6)));taskBar.setVisibility(View.GONE);body.addView(taskBar);
        editorNavigation=new LinearLayout(context);editorNavigation.setPadding(dp(16),0,dp(16),dp(8));
        for(int i=0;i<editorTabs.length;i++){
            final int page=i+2;
            MaterialButton tab=new MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
            tab.setText(TITLES[page]);tab.setAllCaps(false);tab.setMinWidth(0);tab.setMinimumWidth(0);
            tab.setCornerRadius(dp(16));tab.setTextSize(13);tab.setPadding(dp(4),0,dp(4),0);
            tab.setOnClickListener(v->select(page));
            editorTabs[i]=tab;
            LayoutParams lp=new LayoutParams(0,dp(48),1);lp.setMargins(dp(2),0,dp(2),0);
            editorNavigation.addView(tab,lp);
        }
        body.addView(editorNavigation,new LayoutParams(-1,-2));
        scroll=new ScrollView(context);scroll.setFillViewport(true);
        body.addView(scroll,new LayoutParams(-1,0,1));
        for(int i=0;i<TITLES.length;i++){
            pages[i]=new LinearLayout(context);pages[i].setOrientation(VERTICAL);
            pages[i].setPadding(dp(20),dp(4),dp(20),dp(24));
        }
        for(int i=0;i<tabs.length;i++){
            final int primary=PRIMARY_PAGES[i];
            tabs[i]=new MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
            tabs[i].setText(PRIMARY_TITLES[i]);tabs[i].setAllCaps(false);tabs[i].setIconResource(ICONS[primary]);tabs[i].setIconSize(dp(20));tabs[i].setIconPadding(dp(6));
            tabs[i].setMinWidth(0);tabs[i].setMinimumWidth(0);
            tabs[i].setInsetTop(0);tabs[i].setInsetBottom(0);
            tabs[i].setCornerRadius(dp(20));tabs[i].setStrokeWidth(0);
            tabs[i].setOnClickListener(v->select(primary==2?lastEditorPage:primary));
        }
        arrange();
        select(0);
    }

    LinearLayout page(int index){return pages[index];}
    int selected(){return selected;}

    void select(int index)
    {
        if(index<0||index>=pages.length)return;
        if(selected==index&&scroll.getChildCount()>0)return;
        if(navigationGuard!=null&&!navigationGuard.test(index))return;
        selected=index;
        boolean editor=index>=2&&index<=4;
        if(editor)lastEditorPage=index;
        editorNavigation.setVisibility(editor?View.VISIBLE:View.GONE);
        for(int i=0;i<editorTabs.length;i++){
            boolean active=index==i+2;
            editorTabs[i].setSelected(active);
            editorTabs[i].setBackgroundTintList(ColorStateList.valueOf(color(active?com.google.android.material.R.attr.colorSecondaryContainer:com.google.android.material.R.attr.colorSurface)));
            editorTabs[i].setTextColor(color(active?com.google.android.material.R.attr.colorOnSecondaryContainer:com.google.android.material.R.attr.colorOnSurface));
        }
        scroll.removeAllViews();
        scroll.addView(pages[index],new ScrollView.LayoutParams(-1,-2));
        scroll.scrollTo(0,0);
        pageTitle.setText(editor?R.string.nav_editor:index==5?R.string.nav_publish:TITLES[index]);pageSubtitle.setText(SUBTITLES[index]);
        for(int i=0;i<tabs.length;i++){
            boolean active=PRIMARY_PAGES[i]==(editor?2:index);
            tabs[i].setSelected(active);
            tabs[i].setBackgroundTintList(ColorStateList.valueOf(color(active?
                    com.google.android.material.R.attr.colorSecondaryContainer:
                    com.google.android.material.R.attr.colorSurfaceVariant)));
            int tint=color(active?com.google.android.material.R.attr.colorOnSecondaryContainer:com.google.android.material.R.attr.colorOnSurfaceVariant);
            tabs[i].setTextColor(tint);tabs[i].setIconTint(ColorStateList.valueOf(tint));
        }
        if(pageListener!=null)pageListener.accept(index);
    }

    void showTask(boolean running,String message)
    {
        taskBar.setVisibility(running?View.VISIBLE:View.GONE);
        if(running)taskMessage.setText(message==null||message.isEmpty()?getContext().getString(R.string.task_preparing):message);
    }

    void arrange()
    {
        boolean next=getResources().getConfiguration().screenWidthDp>=720;
        if(frame.getChildCount()>0&&next==wide)return;
        wide=next;
        for(MaterialButton tab:tabs){
            if(tab.getParent() instanceof ViewGroup)((ViewGroup)tab.getParent()).removeView(tab);
        }
        frame.removeAllViews();nav.removeAllViews();
        nav.setOrientation(VERTICAL);
        if(wide){
            frame.setOrientation(HORIZONTAL);
            frame.addView(nav,new LayoutParams(dp(156),-1));
            frame.addView(body,new LayoutParams(0,-1,1));
            for(MaterialButton tab:tabs){
                tab.setIconGravity(MaterialButton.ICON_GRAVITY_START);tab.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);tab.setTextSize(14);tab.setPadding(dp(12),0,dp(8),0);
                LayoutParams lp=new LayoutParams(-1,dp(52));lp.bottomMargin=dp(5);nav.addView(tab,lp);
            }
        }else{
            frame.setOrientation(VERTICAL);
            frame.addView(body,new LayoutParams(-1,0,1));
            frame.addView(nav,new LayoutParams(-1,-2));
            LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER);
            nav.addView(row,new LayoutParams(-1,-2));
            for(MaterialButton tab:tabs){
                tab.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_TOP);tab.setIconPadding(dp(2));
                tab.setGravity(Gravity.CENTER);tab.setTextSize(10);tab.setPadding(dp(2),0,dp(2),0);
                tab.setMaxLines(2);row.addView(tab,new LayoutParams(0,dp(64),1));
            }
        }
    }

    @Override protected void onConfigurationChanged(Configuration configuration)
    {
        super.onConfigurationChanged(configuration);arrange();
    }

    TextView label(String text,int size)
    {
        TextView view=new TextView(getContext());view.setText(text);view.setTextSize(size);
        view.setTextColor(color(com.google.android.material.R.attr.colorOnSurface));return view;
    }

    int color(int attr)
    {
        TypedValue value=new TypedValue();
        if(!getContext().getTheme().resolveAttribute(attr,value,true))return 0xff808080;
        if(value.resourceId!=0)return androidx.core.content.ContextCompat.getColor(getContext(),value.resourceId);
        return value.data;
    }

    int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
