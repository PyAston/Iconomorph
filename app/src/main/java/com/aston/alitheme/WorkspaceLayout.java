package com.aston.alitheme;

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
    static final String[] TITLES={"工作台","主题管理","应用图标","合成引擎","素材管理","图标包"};
    static final String[] SUBTITLES={
        "管理当前主题与生成状态","创建、导入与维护主题","浏览和配置设备应用图标",
        "调整图层与渲染参数","编辑用户提供的图片素材","构建、安装与维护独立图标包"};
    private final LinearLayout nav,body,frame;
    private final ScrollView scroll;
    private final LinearLayout[] pages=new LinearLayout[TITLES.length];
    private final MaterialButton[] tabs=new MaterialButton[TITLES.length];
    private final TextView pageTitle,pageSubtitle;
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
        scroll=new ScrollView(context);scroll.setFillViewport(true);
        body.addView(scroll,new LayoutParams(-1,0,1));
        for(int i=0;i<TITLES.length;i++){
            final int page=i;
            pages[i]=new LinearLayout(context);pages[i].setOrientation(VERTICAL);
            pages[i].setPadding(dp(20),dp(4),dp(20),dp(24));
            tabs[i]=new MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
            tabs[i].setText(TITLES[i]);tabs[i].setAllCaps(false);
            tabs[i].setMinWidth(0);tabs[i].setMinimumWidth(0);
            tabs[i].setInsetTop(0);tabs[i].setInsetBottom(0);
            tabs[i].setCornerRadius(dp(20));tabs[i].setStrokeWidth(0);
            tabs[i].setOnClickListener(v->select(page));
        }
        arrange();
        select(0);
    }

    LinearLayout page(int index){return pages[index];}
    int selected(){return selected;}

    void select(int index)
    {
        if(index<0||index>=pages.length)return;
        selected=index;
        scroll.removeAllViews();
        scroll.addView(pages[index],new ScrollView.LayoutParams(-1,-2));
        scroll.scrollTo(0,0);
        pageTitle.setText(TITLES[index]);pageSubtitle.setText(SUBTITLES[index]);
        for(int i=0;i<tabs.length;i++){
            boolean active=i==index;
            tabs[i].setSelected(active);
            tabs[i].setBackgroundTintList(ColorStateList.valueOf(color(active?
                    com.google.android.material.R.attr.colorSecondaryContainer:
                    com.google.android.material.R.attr.colorSurfaceVariant)));
            tabs[i].setTextColor(color(active?com.google.android.material.R.attr.colorOnSecondaryContainer:
                    com.google.android.material.R.attr.colorOnSurfaceVariant));
        }
        if(pageListener!=null)pageListener.accept(index);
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
            frame.addView(nav,new LayoutParams(dp(184),-1));
            frame.addView(body,new LayoutParams(0,-1,1));
            for(MaterialButton tab:tabs){
                LayoutParams lp=new LayoutParams(-1,dp(52));lp.bottomMargin=dp(5);nav.addView(tab,lp);
            }
        }else{
            frame.setOrientation(VERTICAL);
            frame.addView(body,new LayoutParams(-1,0,1));
            frame.addView(nav,new LayoutParams(-1,-2));
            for(int r=0;r<2;r++){
                LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER);
                nav.addView(row,new LayoutParams(-1,-2));
                for(int i=r*3;i<r*3+3;i++)row.addView(tabs[i],new LayoutParams(0,dp(44),1));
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
