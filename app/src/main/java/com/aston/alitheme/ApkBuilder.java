
package com.aston.alitheme;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class ApkBuilder
{
    private static final int MIN_SDK = 26;
    private static final int TARGET_SDK = 35;

    private static final String PACK_ACTIVITY =
            "com.aston.alitheme.pack.PackActivity";

    private final Context context;

    public ApkBuilder(Context context)
    {
        this.context = context.getApplicationContext();
    }

    public void build(IconPackData pack, File output) throws IOException
    {
        ApkZip zip;
        Arsc arsc;
        IconPackBuilder builder;
        int drawableType;
        int xmlType;
        int stringType;
        int iconRes;
        int labelRes;
        byte[] appFilterBin;
        byte[] drawableBin;

        if (pack.drawables.isEmpty())
        {
            throw new IOException("Empty icon pack");
        }

        zip = new ApkZip();
        arsc = new Arsc(pack.packageName);
        builder = new IconPackBuilder(context);

        drawableType = arsc.addType("drawable", true);
        xmlType = arsc.addType("xml", false);
        stringType = arsc.addType("string", false);

        iconRes = 0;

        // 1. 写入所有 PNG 资源
        for (Map.Entry<String, byte[]> entry :
                pack.drawables.entrySet())
        {
            String name;
            String path;
            int id;

            name = entry.getKey();
            path = "res/drawable-nodpi/" + name + ".png";

            id = arsc.addEntry(drawableType, name, path);

            if (iconRes == 0 || name.equals(pack.coverName))
            {
                iconRes = id;
            }

            zip.put(path, entry.getValue());
        }

        // 2. 生成二进制 XML
        appFilterBin = Axml.encode(
                buildAppFilter(pack), false);

        drawableBin = Axml.encode(
                buildDrawableXml(pack), false);

        arsc.addEntry(xmlType, "appfilter",
                "res/xml/appfilter.xml");

        arsc.addEntry(xmlType, "drawable",
                "res/xml/drawable.xml");

        zip.put("res/xml/appfilter.xml", appFilterBin);
        zip.put("res/xml/drawable.xml", drawableBin);

        // 3. 保留普通 XML 版本
        zip.put("assets/appfilter.xml",
                builder.buildAppFilter(pack)
                        .getBytes(StandardCharsets.UTF_8));

        zip.put("assets/drawable.xml",
                builder.buildDrawableXml(pack)
                        .getBytes(StandardCharsets.UTF_8));

        // 4. 添加应用名称资源
        labelRes = arsc.addEntry(
                stringType, "app_name", pack.displayName);

        // 5. 生成 AndroidManifest.xml
        zip.put("AndroidManifest.xml",
                Axml.encode(
                        buildManifest(pack, labelRes, iconRes),
                        true));

        // 6. 生成 Android 资源表
        zip.put("resources.arsc", arsc.encode());

        // 7. 添加图标包入口 DEX
        zip.put("classes.dex", readAsset("pack_classes.dex"));

        // 8. 输出未签名 APK
        zip.write(output);
    }

    private Axml.Node buildManifest(
            IconPackData pack, int labelRes, int iconRes)
    {
        Axml.Node manifest;
        Axml.Node application;
        Axml.Node activity;

        manifest = new Axml.Node("manifest",
                Axml.Attr.plain("package", pack.packageName),
                Axml.Attr.integer("versionCode",
                        android.R.attr.versionCode,
                        pack.versionCode),
                Axml.Attr.str("versionName",
                        android.R.attr.versionName,
                        pack.versionName));

        manifest.add(new Axml.Node("uses-sdk",
                Axml.Attr.integer("minSdkVersion",
                        android.R.attr.minSdkVersion,
                        MIN_SDK),
                Axml.Attr.integer("targetSdkVersion",
                        android.R.attr.targetSdkVersion,
                        TARGET_SDK)));

        application = new Axml.Node("application",
                Axml.Attr.ref("label",
                        android.R.attr.label, labelRes),
                Axml.Attr.ref("icon",
                        android.R.attr.icon, iconRes),
                Axml.Attr.bool("allowBackup",
                        android.R.attr.allowBackup, false));

        activity = new Axml.Node("activity",
                Axml.Attr.str("name",
                        android.R.attr.name, PACK_ACTIVITY),
                Axml.Attr.bool("exported",
                        android.R.attr.exported, true),
                Axml.Attr.ref("theme",
                        android.R.attr.theme,
                        android.R.style.Theme_NoDisplay));

        // ADW 图标包协议
        activity.add(buildFilter(
                "org.adw.launcher.THEMES",
                "android.intent.category.DEFAULT"));

        // Nova 图标包协议
        activity.add(buildFilter(
                "com.novalauncher.THEME",
                "android.intent.category.DEFAULT"));

        activity.add(buildFilter(
                "android.intent.action.MAIN",
                "com.teslacoilsw.launcher.THEME"));

        // Apex 图标包协议
        activity.add(buildFilter(
                "android.intent.action.MAIN",
                "com.anddoes.launcher.THEME"));

        // LauncherPro 图标包协议
        activity.add(buildFilter(
                "android.intent.action.MAIN",
                "com.fede.launcher.THEME_ICONPACK"));

        // GO Launcher 图标包协议
        activity.add(buildFilter(
                "com.gau.go.launcherex.theme",
                "android.intent.category.DEFAULT"));

        application.add(activity);
        manifest.add(application);

        return manifest;
    }

    private Axml.Node buildFilter(String action, String category)
    {
        Axml.Node filter;

        filter = new Axml.Node("intent-filter");

        filter.add(new Axml.Node("action",
                Axml.Attr.str("name",
                        android.R.attr.name, action)));

        filter.add(new Axml.Node("category",
                Axml.Attr.str("name",
                        android.R.attr.name, category)));

        return filter;
    }

    private Axml.Node buildAppFilter(IconPackData pack)
    {
        Axml.Node root;

        root = new Axml.Node("resources");

        for (Map.Entry<String, String> entry :
                pack.mappings.entrySet())
        {
            root.add(new Axml.Node("item",
                    Axml.Attr.plain("component",
                            entry.getKey()),
                    Axml.Attr.plain("drawable",
                            entry.getValue())));
        }

        return root;
    }

    private Axml.Node buildDrawableXml(IconPackData pack)
    {
        Axml.Node root;

        root = new Axml.Node("resources");

        for (String name : pack.drawables.keySet())
        {
            if (name.equals(pack.backgroundName) || name.equals(pack.coverName))
            {
                continue;
            }

            root.add(new Axml.Node("item",
                    Axml.Attr.plain("drawable", name)));
        }

        return root;
    }

    private byte[] readAsset(String name) throws IOException
    {
        ByteArrayOutputStream output;
        byte[] buffer;
        int length;

        output = new ByteArrayOutputStream();
        buffer = new byte[8192];

        try (InputStream input = context.getAssets().open(name))
        {
            while ((length = input.read(buffer)) != -1)
            {
                output.write(buffer, 0, length);
            }
        }

        return output.toByteArray();
    }
}
