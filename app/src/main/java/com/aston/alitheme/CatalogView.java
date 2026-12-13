package com.aston.alitheme;

import android.content.Context;
import android.graphics.Bitmap;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.google.android.material.card.MaterialCardView;
import java.util.*;

/** Bounded, recyclable thumbnail catalog, usable inside a workspace page. */
final class CatalogView extends LinearLayout
{
    static final class Item
    {
        final String key,title,subtitle;
        final ThemeResources resources;
        final String image;
        final Runnable action;
        Item(String key,String title,String subtitle,ThemeResources resources,String image,Runnable action){
            this.key=key;this.title=title;this.subtitle=subtitle;this.resources=resources;this.image=image;this.action=action;
        }
    }
    private final List<Item> items=new ArrayList<>(),visible=new ArrayList<>();
    private final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(8*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private final EditText search;
    private final GridView grid;
    private final BaseAdapter adapter;
    private final TextView count;

    CatalogView(Context context)
    {
        super(context);setOrientation(VERTICAL);
        search=new EditText(context);search.setSingleLine(true);search.setHint(R.string.search_name);addView(search);
        count=new TextView(context);addView(count);
        grid=new GridView(context);grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(144));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(dp(8));grid.setVerticalSpacing(dp(8));
        grid.setNestedScrollingEnabled(true);
        addView(grid,new LayoutParams(-1,dp(384)));
        adapter=new BaseAdapter(){
            public int getCount(){return visible.size();}
            public Object getItem(int p){return visible.get(p);}
            public long getItemId(int p){return p;}
            public View getView(int p,View old,ViewGroup parent){return tile(visible.get(p),old);}
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p,v,pos,id)->visible.get(pos).action.run());
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter();}
            public void afterTextChanged(Editable s){}
        });
    }

    void submit(List<Item> next)
    {
        cache.evictAll();items.clear();items.addAll(next);filter();
    }

    private void filter()
    {
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for(Item item:items)if((item.title+" "+item.subtitle).toLowerCase(Locale.ROOT).contains(query))visible.add(item);
        count.setText("显示 "+visible.size()+" / "+items.size());
        adapter.notifyDataSetChanged();
    }

    private static final class Holder
    {
        final ImageView image;
        final TextView title,subtitle;
        Holder(ImageView image,TextView title,TextView subtitle){this.image=image;this.title=title;this.subtitle=subtitle;}
    }

    private View tile(Item item,View old)
    {
        MaterialCardView card;
        Holder holder;
        if(old instanceof MaterialCardView && old.getTag() instanceof Holder){
            card=(MaterialCardView)old;holder=(Holder)card.getTag();
        }else{
            card=new MaterialCardView(getContext());card.setRadius(dp(18));card.setCardElevation(0);card.setStrokeWidth(dp(1));
            card.setLayoutParams(new AbsListView.LayoutParams(-1,dp(164)));
            LinearLayout content=new LinearLayout(getContext());content.setOrientation(VERTICAL);content.setGravity(Gravity.CENTER);
            content.setPadding(dp(8),dp(8),dp(8),dp(8));
            ImageView image=new ImageView(getContext());image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            content.addView(image,new LayoutParams(dp(76),dp(76)));
            TextView title=new TextView(getContext()),subtitle=new TextView(getContext());
            title.setTextSize(14);subtitle.setTextSize(11);
            for(TextView t:new TextView[]{title,subtitle}){
                t.setGravity(Gravity.CENTER);t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                content.addView(t,new LayoutParams(-1,-2));
            }
            card.addView(content,new FrameLayout.LayoutParams(-1,-1));
            holder=new Holder(image,title,subtitle);card.setTag(holder);
        }
        Bitmap bitmap=cache.get(item.key);
        if(bitmap==null&&item.resources!=null&&item.image!=null){
            bitmap=item.resources.getThumbnail(item.image,96);
            if(bitmap!=null)cache.put(item.key,bitmap);
        }
        if(bitmap==null)holder.image.setImageResource(R.drawable.iconomorph_launcher);else holder.image.setImageBitmap(bitmap);
        holder.title.setText(item.title);holder.subtitle.setText(item.subtitle);
        card.setContentDescription(item.title+"，"+item.subtitle);
        return card;
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}
