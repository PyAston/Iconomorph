
package com.aston.alitheme.icon;
import com.aston.alitheme.data.ThemeResources;

import java.util.HashMap;
import java.util.Map;

public class IconMatcher
{
    private final ThemeResources theme;
    private final Map<String, String> aliases;

    public IconMatcher(ThemeResources theme)
    {
        this.theme = theme;
        aliases = new HashMap<>();
        initAliases();
    }

    private void initAliases()
    {
        // 相机
        aliases.put("com.sec.android.app.camera",
                "com.android.camera");

        // 相册
        aliases.put("com.sec.android.gallery3d",
                "com.miui.gallery");

        // 时钟
        aliases.put("com.sec.android.app.clockpackage",
                "com.android.deskclock");

        // 文件管理
        aliases.put("com.sec.android.app.myfiles",
                "com.android.fileexplorer");

        // 计算器
        aliases.put("com.sec.android.app.popupcalculator",
                "com.miui.calculator");

        // 联系人
        aliases.put("com.samsung.android.app.contacts",
                "com.android.contacts");

        // 电话
        aliases.put("com.samsung.android.dialer",
                "com.android.contacts.activities.TwelveKeyDialer");

        // 短信
        aliases.put("com.samsung.android.messaging",
                "com.android.mms");

        // 笔记
        aliases.put("com.samsung.android.app.notes",
                "com.miui.notes");

        // 日历
        aliases.put("com.samsung.android.calendar",
                "com.android.calendar");

        // 浏览器
        aliases.put("com.sec.android.app.sbrowser",
                "com.android.browser");

        // 应用商店
        aliases.put("com.sec.android.app.samsungapps",
                "com.xiaomi.market");

        // 录音机
        aliases.put("com.sec.android.app.voicenote",
                "com.android.soundrecorder");

        // 天气
        aliases.put("com.sec.android.daemonapp",
                "com.miui.weather2");

        // 三星阅读
        aliases.put("com.mci.smagazine", "com.chaozh.iReaderFree");

        // S 换机助手
        aliases.put("com.sec.android.easyMover", "com.miui.huanji");

        // 三星健康
        aliases.put("com.sec.android.app.shealth", "com.xiaomi.hm.health");

        // 三星商城
        aliases.put("com.jv.samsungeshop", "com.xiaomi.shop");

        // 主题公园
        aliases.put("com.samsung.android.themedesigner", "com.android.thememanager");

        // SmartThings
        aliases.put("com.samsung.android.oneconnect", "com.xiaomi.smarthome");

        // 哔哩哔哩备用映射
        aliases.put("com.bilibili.app.in", "tv.danmaku.bili");
    }

    public String match(AppScanner.AppEntry app)
    {
        String[] candidates;
        String alias;

        candidates = new String[]
                {
                        app.packageName + "#" + app.activityName + ".png",
                        app.activityName + ".png",
                        app.packageName + ".png"
                };

        for (String candidate : candidates)
        {
            if (theme.contains(candidate))
            {
                return candidate;
            }
        }

        alias = aliases.get(app.packageName);

        if (alias != null && theme.contains(alias + ".png"))
        {
            return alias + ".png";
        }

        return null;
    }

    public boolean hasMatch(AppScanner.AppEntry app)
    {
        return match(app) != null;
    }
}
