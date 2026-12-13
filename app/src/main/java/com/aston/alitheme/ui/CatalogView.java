package com.aston.alitheme.ui;
import com.aston.alitheme.data.ThemeResources;
import com.aston.alitheme.R;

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
        final int state;final boolean selected;
        Runnable longAction;
        Item(String key,String title,String subtitle,ThemeResources resources,String image,Runnable action){
            this(key,title,subtitle,resources,image,action,0,false);
        }
        Item(String key,String title,String subtitle,ThemeResources resources,String image,Runnable action,int state,boolean selected){
            this.key=key;this.title=title;this.subtitle=subtitle;this.resources=resources;this.image=image;this.action=action;this.state=state;this.selected=selected;
        }
    }
    private final List<Item> items=new ArrayList<>(),visible=new ArrayList<>();
    private final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(8*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private final EditText search;
    private final boolean compact;
    private static final java.util.concurrent.ThreadPoolExecutor THUMBNAILS=new java.util.concurrent.ThreadPoolExecutor(2,2,30,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(128),new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
    private volatile int generation;
    private final Set<String> failed=new HashSet<>();
    private final Runnable retryVisible=this::retryThumbnails;
    private final Set<String> loading=new HashSet<>();
    private final Map<String,List<java.lang.ref.WeakReference<ImageView>>> targets=new HashMap<>();
    private final TextView empty;
    private final FrameLayout gridFrame;
    private final GridView grid;
    private final BaseAdapter adapter;
    private final TextView count;

    CatalogView(Context context){this(context,false);}
    CatalogView(Context context,boolean compact)
    {
        super(context);this.compact=compact;setOrientation(VERTICAL);
        search=new EditText(context);search.setSingleLine(true);search.setHint(R.string.search_name);addView(search);
        count=new TextView(context);addView(count);
        grid=new GridView(context);grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(compact?124:144));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(dp(8));grid.setVerticalSpacing(dp(8));
        grid.setNestedScrollingEnabled(true);
        gridFrame=new FrameLayout(context);
        android.graphics.drawable.GradientDrawable outline=new android.graphics.drawable.GradientDrawable();
        outline.setColor(android.graphics.Color.TRANSPARENT);outline.setCornerRadius(dp(12));
        android.util.TypedValue color=new android.util.TypedValue();
        context.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOutline,color,true);
        outline.setStroke(dp(1),color.resourceId!=0?androidx.core.content.ContextCompat.getColor(context,color.resourceId):color.data);
        gridFrame.setBackground(outline);gridFrame.setPadding(dp(8),dp(8),dp(8),dp(8));
        gridFrame.addView(grid,new FrameLayout.LayoutParams(-1,dp(384)));
        empty=new TextView(context);empty.setText(R.string.empty_catalog);empty.setGravity(Gravity.CENTER);
        gridFrame.addView(empty,new FrameLayout.LayoutParams(-1,dp(56)));
        addView(gridFrame,new LayoutParams(-1,-2));
        gridFrame.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol)resizeGrid();});
        adapter=new BaseAdapter(){
            public int getCount(){return visible.size();}
            public Object getItem(int p){return visible.get(p);}
            public long getItemId(int p){return p;}
            public View getView(int p,View old,ViewGroup parent){return tile(visible.get(p),old);}
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p,v,pos,id)->visible.get(pos).action.run());
        grid.setOnItemLongClickListener((p,v,pos,id)->{Runnable action=visible.get(pos).longAction;if(action==null)return false;action.run();return true;});
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter();}
            public void afterTextChanged(Editable s){}
        });
    }

    private String thumbnailKey(Item item)
    {
        java.io.File file=item.resources==null||item.image==null?null:item.resources.getFile(item.image);
        return item.key+"|"+(file==null?"none":file.getAbsolutePath()+"|"+file.lastModified()+"|"+file.length());
    }
    List<String> visibleKeys()
    {
        List<String> result=new ArrayList<>();for(Item item:visible)result.add(item.key);return result;
    }
    void submit(List<Item> next)
    {
        Set<String> keys=new HashSet<>();for(Item item:next)keys.add(thumbnailKey(item));
        failed.retainAll(keys);
        items.clear();items.addAll(next);filter();
    }
    private void retryThumbnails(){if(isAttachedToWindow())adapter.notifyDataSetChanged();}
    @Override protected void onDetachedFromWindow()
    {
        generation++;loading.clear();targets.clear();removeCallbacks(retryVisible);
        super.onDetachedFromWindow();
    }
    @Override protected void onAttachedToWindow()
    {
        super.onAttachedToWindow();if(adapter!=null)adapter.notifyDataSetChanged();
    }

    private void filter()
    {
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for(Item item:items)if((item.title+" "+item.subtitle).toLowerCase(Locale.ROOT).contains(query))visible.add(item);
        int selected=0;for(Item item:items)if(item.selected)selected++;
        count.setText("显示 "+visible.size()+" / "+items.size()+" · 已选 "+selected);
        adapter.notifyDataSetChanged();
        resizeGrid();
    }

    private void resizeGrid()
    {
        boolean hasItems=!visible.isEmpty();
        empty.setVisibility(hasItems?View.GONE:View.VISIBLE);
        grid.setVisibility(hasItems?View.VISIBLE:View.GONE);
        search.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
        int width=gridFrame.getWidth()-gridFrame.getPaddingLeft()-gridFrame.getPaddingRight();
        if(width<=0)width=dp(Math.max(100,getResources().getConfiguration().screenWidthDp-64));
        int columns=Math.max(1,(width+dp(8))/(dp(compact?124:144)+dp(8)));
        int rows=(visible.size()+columns-1)/columns;
        int maxRows=getResources().getConfiguration().screenWidthDp>=1000?5:3;
        int displayed=Math.min(maxRows,Math.max(1,rows));
        int height=displayed*dp(compact?132:164)+Math.max(0,displayed-1)*dp(8);
        android.view.ViewGroup.LayoutParams lp=grid.getLayoutParams();
        if(lp.height!=height){lp.height=height;grid.setLayoutParams(lp);}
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
            card.setLayoutParams(new AbsListView.LayoutParams(-1,dp(compact?132:164)));
            LinearLayout content=new LinearLayout(getContext());content.setOrientation(VERTICAL);content.setGravity(Gravity.CENTER);
            content.setPadding(dp(8),dp(8),dp(8),dp(8));
            ImageView image=new ImageView(getContext());image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            content.addView(image,new LayoutParams(dp(compact?56:76),dp(compact?56:76)));
            TextView title=new TextView(getContext()),subtitle=new TextView(getContext());
            title.setTextSize(compact?12:14);subtitle.setTextSize(11);
            for(TextView t:new TextView[]{title,subtitle}){
                t.setGravity(Gravity.CENTER);t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                content.addView(t,new LayoutParams(-1,-2));
            }
            card.addView(content,new FrameLayout.LayoutParams(-1,-1));
            holder=new Holder(image,title,subtitle);card.setTag(holder);
        }
        String key=thumbnailKey(item);
        Bitmap bitmap=cache.get(key);holder.image.setTag(key);
        if(bitmap==null){
            holder.image.setImageResource(R.drawable.iconomorph_launcher);
            if(item.resources!=null&&item.image!=null)requestThumbnail(item,holder.image);
        }else holder.image.setImageBitmap(bitmap);
        holder.title.setText((item.selected?"✓ ":"")+item.title);holder.subtitle.setText(item.subtitle);
        android.util.TypedValue value=new android.util.TypedValue();
        getContext().getTheme().resolveAttribute(com.google.android.material.R.attr.colorOutline,value,true);
        int outline=value.resourceId!=0?androidx.core.content.ContextCompat.getColor(getContext(),value.resourceId):value.data;
        getContext().getTheme().resolveAttribute(com.google.android.material.R.attr.colorPrimary,value,true);
        int primary=value.resourceId!=0?androidx.core.content.ContextCompat.getColor(getContext(),value.resourceId):value.data;
        getContext().getTheme().resolveAttribute(item.selected?com.google.android.material.R.attr.colorSecondaryContainer:com.google.android.material.R.attr.colorSurface,value,true);
        card.setCardBackgroundColor(value.resourceId!=0?androidx.core.content.ContextCompat.getColor(getContext(),value.resourceId):value.data);
        card.setStrokeColor(item.selected?primary:item.state==1?0xff39865b:item.state==3?0xffc28a28:item.state==4?0xff527ca6:outline);
        card.setStrokeWidth(dp(item.selected?2:1));
        getContext().getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurfaceVariant,value,true);
        holder.subtitle.setTextColor(item.state==1?0xff39865b:item.state==3?0xffa66d16:item.state==4?0xff527ca6:value.resourceId!=0?androidx.core.content.ContextCompat.getColor(getContext(),value.resourceId):value.data);
        card.setContentDescription((item.selected?"已选中，":"")+item.title+"，"+item.subtitle);
        return card;
    }

    private void requestThumbnail(Item item,ImageView image)
    {
        String key=thumbnailKey(item);int version=generation;
        if(failed.contains(key))return;
        List<java.lang.ref.WeakReference<ImageView>> list=targets.computeIfAbsent(key,k->new ArrayList<>());
        list.removeIf(ref->ref.get()==null||ref.get()==image);
        list.add(new java.lang.ref.WeakReference<>(image));
        if(!loading.add(key))return;
        try{
            THUMBNAILS.execute(()->{
                if(version!=generation)return;
                Bitmap result=null;
                try{result=item.resources.getThumbnail(item.image,96);}catch(RuntimeException ignored){}
                Bitmap bitmap=result;
                android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
                handler.post(()->{
                    if(version!=generation){if(bitmap!=null)bitmap.recycle();return;}if(!isAttachedToWindow()){loading.remove(key);targets.remove(key);if(bitmap!=null)bitmap.recycle();return;}
                    loading.remove(key);
                    List<java.lang.ref.WeakReference<ImageView>> waiting=targets.remove(key);
                    if(bitmap==null){failed.add(key);return;}
                    cache.put(key,bitmap);
                    if(waiting!=null)for(java.lang.ref.WeakReference<ImageView> ref:waiting){
                        ImageView target=ref.get();if(target!=null&&key.equals(target.getTag()))target.setImageBitmap(bitmap);
                    }
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException e){loading.remove(key);targets.remove(key);removeCallbacks(retryVisible);postDelayed(retryVisible,250);}
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}
