package com.aston.alitheme;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.List;

public class AppScanner
{
    private final PackageManager pm;

    public AppScanner(Context context)
    {
        pm = context.getPackageManager();
    }

    public static class AppEntry
    {
        public final String name;
        public final String packageName;
        public final String activityName;
        public final String resourcePackageName;
        public final int iconResId;

        public AppEntry(String name, String packageName, String activityName,
                        String resourcePackageName, int iconResId)
        {
            this.name = name;
            this.packageName = packageName;
            this.activityName = activityName;
            this.resourcePackageName = resourcePackageName;
            this.iconResId = iconResId;
        }

        public String getComponent()
        {
            return "ComponentInfo{" + packageName + "/" + activityName + "}";
        }

        public String getResourceName()
        {
            return packageName.replace('.', '_').toLowerCase(java.util.Locale.ROOT);
        }
    }

    public List<AppEntry> scan()
    {
        Intent intent;
        List<ResolveInfo> results;
        List<AppEntry> apps;

        intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        results = pm.queryIntentActivities(intent, 0);
        apps = new ArrayList<>();

        for (ResolveInfo result : results)
        {
            String name;
            String packageName;
            String activityName;
            String resourcePackageName;
            int iconResId;

            if (result.activityInfo == null)
            {
                continue;
            }

            CharSequence label = result.loadLabel(pm);
            name = label == null ? result.activityInfo.packageName : label.toString();
            packageName = result.activityInfo.packageName;
            activityName = result.activityInfo.name;
            iconResId = result.getIconResource();
            resourcePackageName = result.resolvePackageName != null
                    ? result.resolvePackageName : packageName;

            apps.add(new AppEntry(name, packageName, activityName,
                    resourcePackageName, iconResId));
        }

        apps.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return apps;
    }
}
