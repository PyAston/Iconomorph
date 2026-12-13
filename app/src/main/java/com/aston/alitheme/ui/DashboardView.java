package com.aston.alitheme.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.aston.alitheme.R;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;

/** Dashboard reads existing state; it never owns or mutates theme resources. */
final class DashboardView extends LinearLayout
{
    final TextView status, log;
    final ProgressBar progress;
    final Button refresh;
    private final TextView projects, icons, active, installed, apk, task;
    private final LinearLayout shortcuts;
    private final List<Button> actions = new ArrayList<>();

    DashboardView(Context context)
    {
        super(context);
        setOrientation(VERTICAL);
        ResourceWorkspace split = new ResourceWorkspace(context);
        addView(split,new LayoutParams(-1,-2));
        LinearLayout overview = split.library;
        TextView heading = label(getContext().getString(R.string.overview),20);
        heading.setTypeface(null,Typeface.BOLD);
        overview.addView(heading);
        LinearLayout metrics = new LinearLayout(context);
        overview.addView(metrics,new LayoutParams(-1,-2));
        projects = metric(metrics,getContext().getString(R.string.theme_count));
        icons = metric(metrics,getContext().getString(R.string.icon_count));
        LinearLayout current = new LinearLayout(context);
        current.setOrientation(VERTICAL);
        current.setPadding(dp(16),dp(12),dp(16),dp(12));
        current.setBackground(surface(com.google.android.material.R.attr.colorPrimaryContainer));
        LayoutParams currentParams = new LayoutParams(-1,-2);
        currentParams.topMargin=dp(12);
        overview.addView(current,currentParams);
        current.addView(label(getContext().getString(R.string.current_icons),13));
        active=label(getContext().getString(R.string.not_selected),20);
        active.setTypeface(null,Typeface.BOLD);
        current.addView(active);
        installed=label("",14);
        apk=label("",14);
        current.addView(installed);
        current.addView(apk);
        for(TextView view:new TextView[]{active,installed,apk,(TextView)current.getChildAt(0)})
            view.setTextColor(color(com.google.android.material.R.attr.colorOnPrimaryContainer));
        LinearLayout detail=split.inspector;
        detail.addView(label(getContext().getString(R.string.shortcuts),18));
        shortcuts=new LinearLayout(context);
        shortcuts.setOrientation(VERTICAL);
        detail.addView(shortcuts);
        refresh=new MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        refresh.setText(getContext().getString(R.string.refresh));
        refresh.setAllCaps(false);
        detail.addView(refresh,new LayoutParams(-1,dp(48)));
        task=label(getContext().getString(R.string.ready),14);
        detail.addView(task);
        progress=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        detail.addView(progress,new LayoutParams(-1,dp(6)));
        status=label("",13);
        status.setTextIsSelectable(true);
        detail.addView(status);
        LinearLayout logs=new LinearLayout(context);
        logs.setOrientation(VERTICAL);
        logs.setPadding(dp(12),dp(12),dp(12),dp(12));
        logs.setBackground(surface(com.google.android.material.R.attr.colorSurfaceVariant));
        LayoutParams logParams=new LayoutParams(-1,-2);
        logParams.topMargin=dp(16);
        addView(logs,logParams);
        LinearLayout logHeader=new LinearLayout(context);
        logHeader.setGravity(Gravity.CENTER_VERTICAL);
        logs.addView(logHeader);
        TextView logTitle=label(getContext().getString(R.string.operation_log),18);
        logHeader.addView(logTitle,new LayoutParams(0,-2,1));
        Button clear=new MaterialButton(context,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        clear.setText(getContext().getString(R.string.clear_log));
        logHeader.addView(clear);
        log=label("",13);
        log.setTextIsSelectable(true);
        logs.addView(log);
        clear.setOnClickListener(v->log.setText(""));
    }

    Button action(String title,int icon,Runnable action)
    {
        MaterialButton button=new MaterialButton(getContext(),null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(title);
        button.setAllCaps(false);
        button.setIconResource(icon);
        button.setIconSize(dp(20));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setCornerRadius(dp(12));
        LinearLayout row;
        int count=shortcuts.getChildCount();
        if(count==0||((LinearLayout)shortcuts.getChildAt(count-1)).getChildCount()==2)
        {
            row=new LinearLayout(getContext());
            shortcuts.addView(row);
        }
        else row=(LinearLayout)shortcuts.getChildAt(count-1);
        LayoutParams params=new LayoutParams(0,dp(52),1);
        params.setMargins(dp(2),dp(2),dp(2),dp(2));
        row.addView(button,params);
        button.setOnClickListener(v->action.run());
        actions.add(button);
        return button;
    }

    void setActionsEnabled(boolean enabled)
    {
        for(Button button:actions)button.setEnabled(enabled);
    }

    void update(int projectCount,int iconCount,String name,String installedLabel,String apkLabel,boolean busy)
    {
        projects.setText(String.valueOf(projectCount));
        icons.setText(String.valueOf(iconCount));
        active.setText(name);
        installed.setText(getContext().getString(R.string.installed_status,installedLabel));
        apk.setText(getContext().getString(R.string.local_apk,apkLabel));
        task.setText(busy?getContext().getString(R.string.task_running):getContext().getString(R.string.ready));
    }

    private TextView metric(LinearLayout row,String title)
    {
        LinearLayout tile=new LinearLayout(getContext());
        tile.setOrientation(VERTICAL);
        tile.setPadding(dp(16),dp(12),dp(16),dp(12));
        tile.setBackground(surface(com.google.android.material.R.attr.colorSurfaceVariant));
        LayoutParams params=new LayoutParams(0,-2,1);
        params.setMargins(dp(2),dp(8),dp(2),dp(2));
        row.addView(tile,params);
        TextView value=label("0",28);
        value.setTypeface(null,Typeface.BOLD);
        tile.addView(value);
        tile.addView(label(title,13));
        return value;
    }

    private TextView label(String value,int size)
    {
        TextView view=new TextView(getContext());
        view.setText(value);
        view.setTextSize(size);
        return view;
    }

    private int color(int attr)
    {
        android.util.TypedValue value=new android.util.TypedValue();
        getContext().getTheme().resolveAttribute(attr,value,true);
        return value.resourceId==0?value.data:androidx.core.content.ContextCompat.getColor(getContext(),value.resourceId);
    }

    private GradientDrawable surface(int attr)
    {
        GradientDrawable background=new GradientDrawable();
        background.setColor(color(attr));
        background.setCornerRadius(dp(16));
        return background;
    }

    private int dp(int value)
    {
        return Math.round(value*getResources().getDisplayMetrics().density);
    }
}
