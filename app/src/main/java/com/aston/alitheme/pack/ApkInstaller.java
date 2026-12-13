package com.aston.alitheme.pack;


import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import java.io.File;

public class ApkInstaller
{
    private static final String APK_MIME =
            "application/vnd.android.package-archive";

    private final Activity activity;

    public ApkInstaller(Activity activity)
    {
        this.activity = activity;
    }

    // 检查是否允许安装未知来源应用
    public boolean canInstall()
    {
        return activity.getPackageManager().canRequestPackageInstalls();
    }

    // 打开安装权限设置
    public void requestPermission()
    {
        Intent intent;

        intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
        intent.setData(Uri.parse("package:" + activity.getPackageName()));
        activity.startActivity(intent);
    }

    // 安装或更新APK
    public boolean install(File apk)
    {
        Uri uri;
        Intent intent;

        if (apk == null || !apk.isFile() || apk.length() == 0)
        {
            throw new IllegalArgumentException("APK file unavailable");
        }

        if (!canInstall())
        {
            requestPermission();
            return false;
        }

        uri = FileProvider.getUriForFile(
                activity,
                activity.getPackageName() + ".fileprovider",
                apk);

        intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, APK_MIME);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(android.content.ClipData.newRawUri("APK", uri));

        activity.startActivity(intent);

        return true;
    }

    // 卸载指定图标包
    public void uninstall(String packageName)
    {
        Intent intent;

        if (!PackManager.isManagedPackage(packageName))
        {
            throw new IllegalArgumentException("Invalid pack package");
        }

        intent = new Intent(Intent.ACTION_DELETE);
        intent.setData(Uri.parse("package:" + packageName));

        activity.startActivity(intent);
    }

    // 打开主题公园
    public boolean openThemePark()
    {
        PackageManager pm;
        Intent intent;

        pm = activity.getPackageManager();

        intent = pm.getLaunchIntentForPackage(
                "com.samsung.android.themedesigner");

        if (intent == null)
        {
            return false;
        }

        activity.startActivity(intent);

        return true;
    }
}
