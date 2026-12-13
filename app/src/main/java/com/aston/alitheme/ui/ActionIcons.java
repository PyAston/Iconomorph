package com.aston.alitheme.ui;

import com.aston.alitheme.R;

/** Shared vector assets for common resource commands. */
final class ActionIcons
{
    private ActionIcons() {}
    static int forLabel(String label)
    {
        switch(label)
        {
            case "导入文件": case "导入目录": return R.drawable.action_import;
            case "导出": case "备份": return R.drawable.action_export;
            case "构建": return R.drawable.action_build;
            case "删除": return R.drawable.action_delete;
            case "复制": return R.drawable.action_copy;
            case "编辑图标": case "重命名": case "详情 / 编辑": return R.drawable.action_edit;
            case "详情": return R.drawable.action_info;
            case "安装": return R.drawable.action_install;
            case "卸载": return R.drawable.action_remove;
            case "设为当前": return R.drawable.action_check;
            default: return 0;
        }
    }
}
