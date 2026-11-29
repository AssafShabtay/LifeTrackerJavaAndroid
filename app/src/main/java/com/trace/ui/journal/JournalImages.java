package com.trace.ui.journal;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.util.LruCache;
import android.util.Size;
import android.view.View;
import android.widget.ImageView;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.WeakHashMap;

final class JournalImages {
    private final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(8*1024*1024) {
        @Override protected int sizeOf(String key,Bitmap bitmap) {return bitmap.getAllocationByteCount();}
    };
    private final ExecutorService pool=Executors.newFixedThreadPool(2);
    private final WeakHashMap<ImageView,Future<?>> requests=new WeakHashMap<>();

    private int generation;

    void show(ImageView view,String value) {
        if(view==null) return;
        Future<?> previous=requests.remove(view);
        if(previous!=null) previous.cancel(false);
        view.setTag(value);
        view.setImageDrawable(null);
        view.setVisibility(View.GONE);
        if(value==null) return;
        Bitmap hit=cache.get(value);
        if(hit!=null) {requests.put(view,null);view.setImageBitmap(hit);view.setVisibility(View.VISIBLE);return;}
        ContentResolver resolver=view.getContext().getApplicationContext().getContentResolver();
        int token=generation;
        requests.put(view,pool.submit(() -> {
            try {
                Uri uri=Uri.parse(value);
                Bitmap b=null;
                if(Build.VERSION.SDK_INT>=29) {
                    try { b=resolver.loadThumbnail(uri,new Size(960,640),null); } catch(Exception ignored) { }
                }
                if(b==null) {
                    BitmapFactory.Options options=new BitmapFactory.Options(); options.inJustDecodeBounds=true;
                    try(InputStream in=resolver.openInputStream(uri)) {BitmapFactory.decodeStream(in,null,options);}
                    options.inJustDecodeBounds=false; options.inSampleSize=1;
                    while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1600) options.inSampleSize*=2;
                    try(InputStream in=resolver.openInputStream(uri)) {b=BitmapFactory.decodeStream(in,null,options);}
                }
                if(b==null) return;
                Bitmap bitmap=b;
                view.post(() -> {
                    if(token!=generation || !value.equals(view.getTag())) return;
                    cache.put(value,bitmap);
                    view.setImageBitmap(bitmap);
                    view.setVisibility(View.VISIBLE);
                });
            } catch(Exception ignored) { /* Text and the attachment's recovery action remain accessible. */ }
        }));
    }
    void clear() {
        generation++;
        for (ImageView view : requests.keySet()) if (view != null) view.setImageDrawable(null);
        for (Future<?> request : requests.values()) if (request != null) request.cancel(false);
        requests.clear();
        cache.evictAll();
    }
    void close() {clear();pool.shutdownNow();}
}
