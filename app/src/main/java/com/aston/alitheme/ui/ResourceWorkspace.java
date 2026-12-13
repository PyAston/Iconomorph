package com.aston.alitheme.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** Resource library and contextual actions share the same views in either window layout. */
final class ResourceWorkspace extends LinearLayout
{
    final LinearLayout library, inspector;
    private final View separator;
    private boolean expanded;

    ResourceWorkspace(Context context)
    {
        super(context);
        library = new LinearLayout(context);
        inspector = new LinearLayout(context);
        separator = new View(context);
        library.setOrientation(VERTICAL);
        inspector.setOrientation(VERTICAL);
        inspector.setPadding(dp(12), dp(12), dp(12), dp(12));
        android.util.TypedValue surface = new android.util.TypedValue();
        context.getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurfaceVariant, surface, true);
        android.graphics.drawable.GradientDrawable background = new android.graphics.drawable.GradientDrawable();
        background.setColor(surface.resourceId == 0 ? surface.data : androidx.core.content.ContextCompat.getColor(context, surface.resourceId));
        background.setCornerRadius(dp(18));
        inspector.setBackground(background);
        arrange(false);
    }

    private int dp(int value)
    {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void arrange(boolean wide)
    {
        if (getChildCount() != 0 && expanded == wide)
        {
            return;
        }
        expanded = wide;
        removeAllViews();
        setOrientation(wide ? HORIZONTAL : VERTICAL);
        if (wide)
        {
            addView(library, new LayoutParams(0, -2, 1));
            addView(separator, new LayoutParams(dp(16), 1));
            addView(inspector, new LayoutParams(dp(320), -2));
        }
        else
        {
            addView(library, new LayoutParams(-1, -2));
            addView(separator, new LayoutParams(1, dp(12)));
            addView(inspector, new LayoutParams(-1, -2));
        }
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight)
    {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width > 0)
        {
            post(() -> arrange(getWidth() >= dp(720)));
        }
    }
}
