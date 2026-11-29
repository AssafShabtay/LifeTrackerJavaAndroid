package com.trace.memory.engine;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import com.trace.data.db.ActivityDatabase;
import com.trace.memory.data.MemoryRepository;
import java.io.InputStream;

/** Stores URI references. MediaStore enforces the current full or selected-media grant on every query. */
public final class MediaLibrary {
    public static final class Asset {
        public Uri uri;
        public String kind;
        public long time;
        public Double lat, lng;
    }

    private final Context context;
    private final MemoryRepository memories;
    public MediaLibrary(Context context,ActivityDatabase db) {
        this.context=context.getApplicationContext();
        memories=new MemoryRepository(db);
    }
    public static SharedPreferences settings(Context c) { return c.getSharedPreferences("journal_capture",Context.MODE_PRIVATE); }
    private static boolean granted(Context c,String permission) { return c.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED; }
    public static boolean readable(Context c) {
        if(Build.VERSION.SDK_INT<33) return granted(c,Manifest.permission.READ_EXTERNAL_STORAGE);
        return granted(c,Manifest.permission.READ_MEDIA_IMAGES)||granted(c,Manifest.permission.READ_MEDIA_VIDEO)||
                (Build.VERSION.SDK_INT>=34 && granted(c,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED));
    }

    public Asset inspect(Uri uri,long fallback) {
        Asset a=new Asset(); a.uri=uri; a.time=fallback;
        String mime=context.getContentResolver().getType(uri);
        a.kind=mime!=null && mime.startsWith("video/")?"video":"image";
        try(Cursor c=context.getContentResolver().query(uri,new String[]{MediaStore.MediaColumns.DATE_TAKEN},null,null,null)) {
            if(c!=null && c.moveToFirst() && c.getLong(0)>0) a.time=c.getLong(0);
        } catch(RuntimeException ignored) { /* Document providers need not implement MediaStore columns. */ }
        if("image".equals(a.kind)) {
            try(InputStream input=context.getContentResolver().openInputStream(uri)) {
                if(input!=null) {
                    ExifInterface exif=new ExifInterface(input);
                    float[] gps=new float[2];
                    if(exif.getLatLong(gps)) {a.lat=(double)gps[0]; a.lng=(double)gps[1];}
                    String date=exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
                    if(a.time==fallback && date!=null) {
                        java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss",java.util.Locale.US);
                        format.setLenient(false);
                        java.util.Date parsed=format.parse(date);
                        if(parsed!=null) a.time=parsed.getTime();
                    }
                }
            } catch(Exception ignored) { /* Cloud, redacted and non-EXIF media still work. */ }
        }
        return a;
    }

    public boolean scanNew() {
        if(!enabled()) return false;
        boolean images=scan(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image",0,0,true);
        boolean videos=scan(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"video",0,0,true);
        return images||videos;
    }
    public void scanRange(long from,long until) {
        if(!enabled()) return;
        scan(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image",from,until,false);
        scan(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,"video",from,until,false);
    }
    private boolean enabled() { return settings(context).getBoolean("library",false)&&readable(context); }

    private boolean scan(Uri base,String kind,long from,long until,boolean incremental) {
        SharedPreferences prefs=settings(context);
        long date=prefs.getLong(kind+"_added",-1),last=prefs.getLong(kind+"_id",-1);
        String where=incremental?"(date_added>? OR (date_added=? AND _id>?))":"datetaken>=? AND datetaken<?";
        String[] args=incremental?new String[]{""+date,""+date,""+last}:new String[]{""+from,""+until};
        boolean legacyCoordinates=Build.VERSION.SDK_INT<29;
        String[] projection=legacyCoordinates?new String[]{"_id","datetaken","date_added","latitude","longitude"}:
                new String[]{"_id","datetaken","date_added"};
        int count=0;
        try(Cursor c=context.getContentResolver().query(base,projection,where,args,"date_added ASC,_id ASC")) {
            while(c!=null && c.moveToNext()) {
                if(!enabled()) return false;
                long id=c.getLong(0),taken=c.getLong(1);
                if(taken>0) {
                    Double lat=legacyCoordinates&&!c.isNull(3)?c.getDouble(3):null;
                    Double lng=legacyCoordinates&&!c.isNull(4)?c.getDouble(4):null;
                    long target=memories.suggest(taken,lat,lng);
                    if(target==0 && lat==null && "image".equals(kind) && memories.number(
                            "SELECT count(*) FROM experiences WHERE hidden=0 AND startTime<=? AND endTime>=?",taken,taken)>1) {
                        try {
                            Asset metadata=inspect(ContentUris.withAppendedId(base,id),taken);
                            target=memories.suggest(taken,metadata.lat,metadata.lng);
                        } catch(SecurityException ignored) { /* Selected-media grant was changed. */ }
                    }
                    if(target!=0) memories.addItem(target,kind,null,ContentUris.withAppendedId(base,id).toString(),taken,true);
                }
                last=id; date=c.getLong(2); count++;
                if(incremental && count>=200) break;
            }
        } catch(SecurityException e) {return false;}
        if(incremental && count>0) prefs.edit().putLong(kind+"_added",date).putLong(kind+"_id",last).apply();
        return incremental && count==200;
    }
}
