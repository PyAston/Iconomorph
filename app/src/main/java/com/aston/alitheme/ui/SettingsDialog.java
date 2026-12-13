package com.aston.alitheme.ui;
import com.aston.alitheme.R;

import android.content.Intent;
import android.net.Uri;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

final class SettingsDialog
{
    private final AppCompatActivity activity;
    SettingsDialog(AppCompatActivity activity){this.activity=activity;}
    static void applyAppearance(android.content.Context context){
        int mode=context.getSharedPreferences("ui_settings",0).getInt("night_mode",AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        AppCompatDelegate.setDefaultNightMode(mode);
    }
    void show(){
        String[] items={activity.getString(R.string.appearance),activity.getString(R.string.language),activity.getString(R.string.about)};
        new AlertDialog.Builder(activity).setTitle(R.string.settings).setItems(items,(d,w)->{
            if(w==0)appearance();else if(w==1)language();else about();
        }).setNegativeButton(R.string.close,null).show();
    }
    private void appearance(){
        int[] modes={AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,AppCompatDelegate.MODE_NIGHT_NO,AppCompatDelegate.MODE_NIGHT_YES};
        int selected=0;
        for(int i=0;i<modes.length;i++)if(modes[i]==AppCompatDelegate.getDefaultNightMode())selected=i;
        String[] items={activity.getString(R.string.follow_system),activity.getString(R.string.light),activity.getString(R.string.dark)};
        new AlertDialog.Builder(activity).setTitle(R.string.appearance).setSingleChoiceItems(items,selected,(d,w)->{
            activity.getSharedPreferences("ui_settings",0).edit().putInt("night_mode",modes[w]).apply();d.dismiss();
            AppCompatDelegate.setDefaultNightMode(modes[w]);
        }).setNegativeButton(R.string.close,null).show();
    }
    private void language(){
        String[] tags={"","zh-CN","en"};
        String current=AppCompatDelegate.getApplicationLocales().toLanguageTags();
        int selected=current.startsWith("zh")?1:current.startsWith("en")?2:0;
        String[] items={activity.getString(R.string.follow_system),activity.getString(R.string.chinese),activity.getString(R.string.english)};
        new AlertDialog.Builder(activity).setTitle(R.string.language).setSingleChoiceItems(items,selected,(d,w)->{
            d.dismiss();AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[w]));
        }).setNegativeButton(R.string.close,null).show();
    }
    private void about(){
        String version="";
        try{version=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException e){version="";}
        new AlertDialog.Builder(activity).setTitle(R.string.about)
                .setMessage("Iconomorph "+version+"\n\n"+activity.getString(R.string.about_text))
                .setPositiveButton(R.string.project_site,(d,w)->{
                    try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/PyAston/Iconomorph")));}
                    catch(android.content.ActivityNotFoundException e){Toast.makeText(activity,"https://github.com/PyAston/Iconomorph",Toast.LENGTH_LONG).show();}
                }).setNegativeButton(R.string.close,null).show();
    }
}
